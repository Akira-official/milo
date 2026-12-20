# Vanilla audit: what the 26.4.1 client already does

Source: Minecraft 26.4.1, decompiled with Vineflower through `./gradlew genSources`.
Class names are Mojang names. 26.x ships unobfuscated, so there is no mapping layer.

## Summary

| Area | Vanilla already does | Gap Milo fills |
|---|---|---|
| Break / place | Full prediction with sequence numbers and rollback | Rollback is a one-frame snap |
| Entity movement | Interpolates over a **fixed number of client ticks** | Runs dry and freezes when the server is slower than 20 TPS or packets bunch up |
| Container clicks | Full prediction. The result is on screen before the packet is sent | A correction swaps items with no cue |
| Client tick rate | Runs at 20 TPS whatever the server load is | Time is pulled backwards once a second when the server is slow |
| Attacks | Swing only. Crit particles against *players* only | No sound, flash or crit on mobs until the round trip completes |
| Ping display | Tab-list value. F3 chart sends extra ping packets while open | No rolling average, TPS estimate or stall indicator |

## 1. Block actions

`MultiPlayerGameMode.startPrediction` bumps a sequence number, applies the change locally and sends the
packet. `BlockStatePredictionHandler` remembers the last server-verified state for each touched position.
Server updates for a predicted position are stored, not shown, until `ClientboundBlockChangedAckPacket`
arrives. `endPredictionsUpTo` then calls `ClientLevel.syncBlockState`.

* Correct predictions cost nothing: `syncBlockState` returns early when the states already match.
* A rejected prediction is `setBlock(pos, serverState, 19)`, visible on the next section rebuild. If the
  restored block overlaps the player, vanilla also moves the player back. Milo does not touch that.

**Conclusion:** do not predict blocks. Only animate inside `syncBlockState`, when a full block appears or vanishes.

## 2. Entity movement

Two systems, chosen by `Entity.createInterpolationHandler`:

* `SteppedInterpolationHandler` (living entities, players). Packets carry a `PositionPath` with
  intermediate positions and server-tick offsets. The client plays the whole queue over `updateInterval`
  *client* ticks (3 for players).
* `LinearInterpolationHandler` (boats, minecarts, XP orbs, fishing hooks). Lerps to the target over 3 client ticks.
* `NO_OP` (arrows and other projectiles, items). The client simulates physics and a server update overwrites the position.

Neither looks at how fast the server is really ticking. At 10 TPS a 3-tick update arrives every 300 ms but is
played in 150 ms, so the entity moves, freezes, moves, freezes. Late packets do the same at 20 TPS.

`getRelativeTickSpeed()` only reacts to `/tick rate` above 20, not to lag.

**Conclusion:** a real gap. Milo plays the same data against an estimate of the server's actual rate.

## 3. Container clicks

`MultiPlayerGameMode.handleContainerInput` runs `containerMenu.clicked(...)` locally, diffs the slots and sends
hashes of the predicted result. The server replies only where it disagrees, using
`ClientboundContainerSetSlotPacket`, `...SetContentPacket` or `...SetCursorItemPacket`.

**Conclusion:** instant click feedback already exists, so rebuilding it would be duplication. The gap is the
correction, which silently swaps the item. Milo marks corrected slots with a short fade.

Not predicted by vanilla, and deliberately left alone because the result is decided by the server: recipe-book
placement, enchanting, stonecutter and similar button clicks.

## 4. Time and animation

`Minecraft.runTick` drives ticks from wall time through `DeltaTracker.Timer`. Server lag does not slow the client.
Only an explicit `/tick rate` does, through `ClientboundTickingStatePacket`, and Milo leaves that alone.

* **Particles already run at full speed** on a lagging server. No work is needed.
* Clouds, rain, snow, enchantment glint, beacon beams and end gateways use `Level.getGameTime()`.
  The client adds 1 per client tick, then `ClientboundSetTimePacket` (every 20 *server* ticks) overwrites it.
  At 10 TPS the client runs 40 ticks between packets and is pulled back 20. This is a visible jump.
* Sun, moon, stars, sky and fog colour come from timelines sampled on `ClientClockManager`. It is advanced by
  game-time deltas, so it is pulled back by the same amount.
* Limb swing comes from distance moved per client tick, so server-simulated mobs shuffle in slow motion.
  Other players are simulated by their own clients and are not slowed.

Timelines also feed `gameplay/*` attributes, such as bed rules. Changing those could change client behaviour
and therefore packets, so Milo offsets `visual/*` attributes only.

## 5. Attacks

`MultiPlayerGameMode.attack` sends the packet and runs `Player.attack` locally. On the client:

* `Entity.hurtClient` returns `false` for mobs, so nothing else happens. `RemotePlayer` returns `true`, which
  gives crit particles only.
* `playServerSideSound` goes to `ClientLevel.playSeededSound` with `except = null`, which the client ignores.
  Attack sounds are heard only when the server sends them back.
* The red flash is `hurtTime > 0`, set by `ClientboundDamageEventPacket`.

**Conclusion:** a real gap. The server's matching sound and crit must be de-duplicated or the player hears both.

## 6. Connection metrics without sending anything

`PingDebugMonitor` sends `ServerboundPingRequestPacket` each tick **only while the F3 network chart is open**.
Using it elsewhere would add packets and break hard rule 2. What is available passively:

| Metric | Source | Notes |
|---|---|---|
| Ping | `PlayerInfo.latency` for the local player | Measured by the server from keep-alives. Updates slowly |
| Ping | F3 pongs, when the user opens that chart | Vanilla's own traffic |
| Action delay | Block sequence sent to its ack | True round trip plus server tick wait |
| TPS | Game-time delta / arrival time of `ClientboundSetTimePacket` | Timestamped on the network thread |
| Packet loss | **Not observable.** TCP retransmits below the game | Loss looks like a stall followed by a burst |
