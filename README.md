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
| **Smooth entity motion** | Other players, mobs and projectiles keep moving evenly when updates arrive late, bunched or at low TPS, instead of freezing and jumping. A playback buffer turns on only once uneven delivery is seen, and sizes itself from the measured jitter: 35 ms on a steady connection, up to 100 ms on a shaky one. An entity moving in a steady straight line keeps going for up to 100 ms when an update is late, which is what lets the buffer stay that small. Their swings, hurt flashes and sounds are delayed by the same buffer, so they line up with the movement. When updates stop, entities coast along their last direction for at most 150 ms and 0.5 blocks. | Hitboxes, targeting and collisions stay at the vanilla position. Only the drawn model is moved. |
| **Inventory correction highlight** | Vanilla already shows your click immediately. When the server overrules it, the corrected slots flash amber, so a rejected click is noticeable. | Nothing is predicted beyond vanilla. |
| **Visual clock** | At low TPS the sun, moon, clouds, weather, glints, beacon beams and walking animations keep normal speed. Without Milo they slow down and jump backwards about once a second. | Game time used by logic stays the server's. The drawn sky may drift at most 30 s (configurable) from server time, then eases back. |
| **Instant hit feedback** | The hit sound and red flash (and crit particles) play when you attack, not one round trip later. If the server does not confirm the hit within 1.5 × ping + 100 ms (250–1000 ms), the flash ends early. | Knockback, damage and health are never faked. The server's own copy of the sound or crit is skipped, so nothing plays twice. |
| **Instant projectiles** | Arrows, tridents, snowballs, eggs, ender pearls, splash and lingering potions and bottles o' enchanting appear and fly the moment you shoot or throw them, with their sound. When the server's projectile arrives one round trip later, it is hidden while it retraces the same flight, then takes over once both have landed, or at once if it went somewhere else. | The stand-in is created at the exact point where vanilla creates the real one on the server, so cooldowns, ammunition and charge are all vanilla's checks. It cannot hit, damage or teleport anything: it disappears where it hits. Crossbows and riptide are left to vanilla. |
| **Instant containers** | Chests, trapped chests, barrels, ender chests and shulker boxes show their screen, sound and lid the moment you click. Your own inventory is shown at once; the container's contents appear when the server sends them. If the server does not open it, the picture fades and the lid closes. | It is only a picture drawn over the game: no screen or menu opens until the server's does, so your mouse look, movement and every packet are exactly as without Milo. Shulker lids are left to the server because they move the box's collision. |
| **Instant block drops** | A broken block shows its drop at once. | Only after the server dropped exactly the same thing for that block and tool twice in a row, so random drops are never guessed. A refused break removes it at once; a different real drop replaces it. |
| **Instant item toss** | An item you drop with the drop key flies at once, with vanilla's throw. | The real item takes over when it arrives. |
| **Instant levers** | Levers flip and click at once, as doors, trapdoors, fence gates and buttons already do in vanilla. | Made inside vanilla's own block prediction, so the server's answer replaces it either way. Redstone it powers still reacts when the server says so. |
| **Instant hunger bar** | The hunger bar fills the moment you finish eating. | Only the bar is drawn early. You stop eating, and the food is used up, when the server says so. |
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
| `entityBuffer.syncEffects` | `true` | delay swings, hurt flashes and entity sounds with the movement |
| `entityBuffer.steadyPrediction` | `true` | straight-line run-on of up to 100 ms; lets the adaptive buffer go to 35 ms |
| `instant.projectiles`, `.containers`, `.blockDrops`, `.itemToss`, `.levers`, `.food` | `true` | |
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
* **Instant projectiles are a prediction of a random throw.** Vanilla adds a little random spread to every
  shot, so the stand-in and the real projectile can land a few tenths of a block apart; the stand-in then glides
  onto the real one. If the real one hits something the stand-in missed (or the other way round), you see the
  real result one round trip later, as in vanilla. While the stand-in flies, the real one is hidden.
* **Instant containers show the screen, not the contents.** What is inside a chest only the server knows. On
  servers whose "chests" are menus of a different size, the real screen simply replaces the picture.
* **Instant drops are learned per session** and forgotten when you leave the server.
* **Synced effects add the buffer's delay** (35–100 ms, only while the buffer is active) to other entities'
  swings and hurt flashes, never to your own.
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

## Reporting problems and ideas

Found a bug, a crash, or something that looks off? [Open an issue](https://github.com/Akira-official/milo/issues/new/choose)
and pick **Bug report**. Ideas for making more things feel smooth are welcome too: pick **Feature idea**.
For crashes, please attach `logs/latest.log` or the file from `crash-reports/`.

## License

Apache License 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
Copyright 2026 Akira-official.
