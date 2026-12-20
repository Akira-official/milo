# Milo

Milo is a client-side Fabric mod for Minecraft **26.4.1** that makes a lagging server *look* smoother:
entities keep moving when the server stutters, rejected actions ease back instead of snapping, and the sky
keeps its pace. A small HUD shows measured ping and server TPS.

Everything Milo does is visual. **It never sends, changes, delays or reorders a packet.** The server and
any anti-cheat see exactly the same traffic as from a vanilla client, and the server's state always wins.

## Features

Every feature has its own switch, in the settings screen and in `config/milo.json`.

| Feature | What you see | What it does not do |
|---|---|---|
| **Smooth block reverts** | When the server rejects a block you broke or placed, the block eases back over 150 ms instead of popping back in one frame. | It does not predict anything beyond what vanilla already predicts. |
| **Smooth entity motion** | Other players, mobs and projectiles keep moving evenly when updates arrive late, bunched or at low TPS, instead of freezing and jumping. A playback buffer turns on only once uneven delivery is seen, and sizes itself from the measured jitter: 50 ms on a steady connection, up to 100 ms on a shaky one. When updates stop, entities coast along their last direction for at most 150 ms and 0.5 blocks. | Hitboxes, targeting and collisions stay at the vanilla position. Only the drawn model is moved. |
| **Inventory correction highlight** | Vanilla already shows your click immediately. When the server overrules it, the corrected slots flash amber, so a rejected click is noticeable. | Nothing is predicted beyond vanilla. |
| **Visual clock** | At low TPS the sun, moon, clouds, weather, glints, beacon beams and walking animations keep normal speed. Without Milo they slow down and jump backwards about once a second. | Game time used by logic stays the server's. The drawn sky may drift at most 30 s (configurable) from server time, then eases back. |
| **Instant hit feedback** | The hit sound and red flash (and crit particles) play when you attack, not one round trip later. If the server does not confirm the hit within 1.5 × ping + 100 ms (250–1000 ms), the flash ends early. | Knockback, damage and health are never faked. The server's own copy of the sound or crit is skipped, so nothing plays twice. |
| **Smooth setbacks** | When the server pulls you back (an anti-cheat setback or a lag correction of up to 4 blocks), the view glides to the corrected spot over 120 ms instead of jumping. | Your real position is corrected at once and the server is answered exactly as vanilla answers it. Longer jumps are real teleports and are shown at once. |
| **Lag notice** | A short notice at the top of the screen while the server runs below 75 % of its tick rate or sends nothing at all, so you know the lag is not your game. Works with the HUD off. | It never guesses: it appears only on measured slowness or silence, and a server deliberately set to a lower `/tick rate` is not called lagging. |
| **Connection HUD** | Ping (average of the last 8 readings) and jitter, server TPS, the round-trip time of your last block action, stalls in the last minute, a 30-second bar graph of TPS and ping, and an overall grade (Lag: Low / Moderate / High) that covers both server and connection. Move it with the *Move connection HUD* key or from the settings. Hidden while F3 is open. | It sends no ping packets of its own. A value it has not measured yet shows as `-`. |

### Where the numbers come from

* **Ping** is the latency the server reports for you in the player list. The server measures it with its
  keep-alive packets, so it includes server-side delay. If you open the F3 network chart, its pong
  measurements are used too.
* **TPS** is measured from the server's time updates, which carry the game tick and arrive every 20 ticks.
* **Jitter** is the variation in the spacing of those updates. A lasting change in TPS does not count as
  jitter.
* **Stalls** are updates that arrived late and were followed by one that arrived early: data held up in the
  network, not a slow server.
* **Packet loss** is not shown. Minecraft runs over TCP, so a client cannot observe lost packets, only
  their delayed retransmission, which shows up as a stall.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.20.1 or newer for Minecraft 26.4.1.
2. Put `milo-1.0.0+mc26.4.1.jar` and [Fabric API](https://modrinth.com/mod/fabric-api) in your `mods` folder.
3. Optional: install [Mod Menu](https://modrinth.com/mod/modmenu) and
   [Cloth Config](https://modrinth.com/mod/cloth-config) for the in-game settings screen.
   Without them, edit `config/milo.json`.

Java 25 is required, as for Minecraft 26.4.1 itself. Milo works on any server (vanilla, Paper, Spigot,
Fabric) and needs nothing installed there.

## Configuration

`config/milo.json` is created on first launch. Values outside their range are clamped, and an unreadable
file is renamed to `milo.json.broken` and replaced by defaults.

| Key | Default | Range |
|---|---|---|
| `blockRevert.enabled`, `.durationMs` | `true`, `150` | 50–400 ms |
| `entityBuffer.enabled` | `true` | |
| `entityBuffer.adaptive` | `true` | size the buffer from measured jitter (50–100 ms) |
| `entityBuffer.bufferMs` | `75` | 50–100 ms; used when `adaptive` is off |
| `entityBuffer.alwaysOn` | `false` | buffer even when delivery is even |
| `entityBuffer.players`, `.mobs`, `.projectiles` | `true` | |
| `entityBuffer.extrapolationMs` | `150` | 0–250 ms |
| `entityBuffer.maxExtrapolationBlocks` | `0.5` | 0–1 |
| `entityBuffer.maxOffsetBlocks` | `3.0` | 0.5–5; safety limit from the vanilla position |
| `containerFeedback.enabled`, `.fadeMs` | `true`, `400` | 100–1000 ms |
| `visualClock.enabled`, `.cloudsAndEffects`, `.sky`, `.mobLimbs` | `true` | |
| `visualClock.skyMaxDriftSeconds` | `30` | 0–120 s |
| `hitFeedback.enabled`, `.sound`, `.flash`, `.critParticles` | `true` | |
| `rubberBand.enabled` | `true` | |
| `rubberBand.durationMs` | `120` | 50–300 ms |
| `rubberBand.maxBlocks` | `4.0` | 1–8; longer corrections are not eased |
| `hud.enabled`, `.background`, `.graph` | `true` | |
| `hud.lagIndicator` | `true` | works with `hud.enabled` off |
| `hud.x`, `hud.y` | `0`, `0` | 0–1, fraction of the screen |
| `debug` | `false` | logs predictions made and rejected per feature every 10 s |

If a feature throws an error, Milo logs it once and switches that feature off until the next launch. The
rest keep working, and the game falls back to vanilla behaviour for that feature.

## Compatibility

Tested together with Sodium 0.9.4, Lithium 0.27.1, Iris 1.12.5, Mod Menu 22.0.0-rc.3 and Cloth Config
26.4.173: all of Milo's mixins applied and every measurement matched the run without them
([docs/results.md](docs/results.md)).

Known conflicts and caveats:

* Other mods that change entity interpolation or "smooth" entity movement (for example entity culling or
  interpolation tweaks that replace `InterpolationHandler`) can stack with Milo's buffer. Turn one of them off.
* Mods that replace the sky or time rendering may ignore the visual clock.
* Shader packs that animate from their own world-time uniform are not covered by the visual clock.

## Honest limitations

* **Java 25, not 21.** Minecraft 26.4.1 itself requires Java 25, so the mod targets it too.
* **Drawn position vs. hitbox.** While the entity buffer is active, a fast-moving entity can be drawn up
  to about 75 ms behind its hitbox. This is the trade the buffer makes. Turn it off for competitive PvP.
* **Smooth setbacks move only the view.** For the 120 ms of the glide the camera is a little behind your real
  position, which is where you collide and aim from. Turn it off if you want every setback raw.
* **Server catch-up.** When a stalled server sends a second or more of movement at once, Milo glides
  through it quickly (briefly up to about 20 blocks/s) instead of teleporting. A turn the entity made
  during the stall is compressed into that glide.
* **Ping** is the server's figure and is refreshed only as often as the server sends player-list updates.
* **The sky can run ahead** of server time while the server is slow, by at most `skyMaxDriftSeconds`.
  Clocks and daylight sensors still follow the server.
* **`/tick` commands**: Milo compares against the server's own target rate, so a deliberate `/tick rate`
  is not treated as lag, and a game frozen with `/tick freeze` stays frozen.

## Test it yourself

`tools/play.sh` starts a local test server with a web control panel, then opens the game and joins it.

```powershell
bash tools/play.sh
```

The first time, accept the [Minecraft EULA](https://aka.ms/MinecraftEULA) for the test server with
`echo eula=true > rig-work/server/eula.txt`.

The panel opens at <http://127.0.0.1:8765/>. Everything applies instantly while you play:

* **Tick rate**, 1–20 TPS. The server really runs that slowly, like an overloaded server.
* **Delay** each way and **jitter**, applied by a proxy between the game and the server.
* One-off **lag spikes** (freeze the server 2 or 5 s) and **network stalls** (1 or 3 s).
* Presets such as *Bad wifi* or *Laggy server*, a walking pig, wandering mobs, a switch that makes the
  server refuse block breaks and places, and a chest that refuses clicks.

To feel the difference, play once with Milo and once without, using the same settings:

```powershell
bash tools/play.sh vanilla
```

Closing the game stops the server.

To test against **Paper** instead, put a Paper 26.4.1 jar in `rig-work/paper` and run
`bash tools/play-paper.sh`. A small development plugin (`tools/paper-lag`, not part of Milo) gives Paper
the same panel and lag controls.

## Building

```powershell
./gradlew build
```

The jar is written to `build/libs/`. `docs/results.md` explains how to run the measurement rig.

## License

Apache License 2.0. See [LICENSE](LICENSE).
