# Test plan and results

All numbers below come from the scripted test rig in `src/rig`, run on one machine (Windows 11,
12-core CPU, RX 6600, Java 25) against a local dedicated server. Each scenario is run twice: once as
**vanilla** (Milo disabled with `-Dfabric.debug.disableModIds=milo`) and once with **Milo**. Everything
else is identical.

## How the rig works

* **Server** (`./gradlew runRigServer`): a flat 26.4.1 dedicated server on `127.0.0.1:25570`, with the
  rig mod `milo_rig` (dev only, never shipped). When the player joins it sets up a fixed scene:
  * a pig with no AI walking back and forth along x at exactly 0.2 blocks per server tick;
  * a gold block to break, a spot to place stone, and a cow to hit, with every break and place
    **refused**, so each action is a rejected prediction;
  * a chest whose click is overruled by the server.

  It also records every **serverbound packet** it receives (`packets.txt`).
* **Latency proxy** (`LagProxy`, inside the rig server): the client connects to `127.0.0.1:25599`, which
  forwards to the server with a delay per direction and optional jitter, keeping the byte order.
* **Low TPS**: the rig server sleeps inside each tick, so the server really runs at 10 TPS.
* **Client** (`./gradlew runRigClient`): joins automatically, records the drawn pig position, limb
  animation, drawn game time, sun angle, the cow's red overlay and the frame time for **every frame**
  (`frames.csv`), and performs the scripted actions with screenshot bursts.

Timeline, in seconds after joining:

| Phase | Time | Server | Network (each direction) |
|---|---|---|---|
| SETTLE | 0–12 | 20 TPS | 40 ms |
| STEADY | 12–27 | 20 TPS | 40 ms |
| LOW_TPS | 27–52 | **10 TPS** | 40 ms |
| RECOVER | 52–60 | 20 TPS (the server catches up) | 40 ms |
| JITTER | 60–80 | 20 TPS | 40 ms **± 120 ms jitter** |
| ACTIONS | 80–100 | 20 TPS | **100 ms** |

Analysis skips the first 3 s of each phase and the ends of the pig's track (|x| > 7.3), where it turns.

## Reproduce

Requirements: JDK 25, bash (Git Bash on Windows) and Node.js.

```powershell
"eula=true" | Out-File -Encoding ascii rig-work/server/eula.txt   # accepts the Minecraft EULA for the local test server
bash src/rig/run-scenario.sh baseline -Pbaseline
bash src/rig/run-scenario.sh milo
node tools/analyze.js baseline milo
```

Compatibility run with Sodium, Lithium, Iris, Mod Menu and Cloth Config:

```powershell
./gradlew copyCompatMods
bash src/rig/run-scenario.sh compat -Pcompat
```

Frame cost with 300 more walking mobs and an uncapped frame rate:

```powershell
$env:RIG_CROWD = 300; bash src/rig/run-scenario.sh crowd-baseline -Pbaseline; bash src/rig/run-scenario.sh crowd-milo
```

Results go to `rig-work/client/results/<label>/`.

### Metrics

* **frozen %**: frames in which the moving pig did not move at all. It never stops in the middle of its
  track, so every such frame is a visible freeze.
* **speed CV**: coefficient of variation of the drawn speed per frame. The true speed is constant, so lower
  is smoother.
* **reversals**: frames in which the pig moved backwards in the middle of its track.
* **limb cycles/s**: speed of the walking animation.
* **clock back-jumps/min**, **sun backward frames**: how often the drawn game time or sun went backwards.
* **visual ticks/s**: how fast drawn time advances (20 is normal speed).
* **frame ms**: time between frames.

## Results

### Entity motion buffer

| Phase | | frozen % | speed CV | reversals |
|---|---|---|---|---|
| STEADY | vanilla | 0.38 | 0.115 | 0 |
| | Milo | 0.46 | 0.107 | 0 |
| LOW_TPS | vanilla | **47.6** | 2.74 | 0 |
| | Milo | **0.04** | 1.20 | 1 |
| JITTER | vanilla | **11.2** | 0.429 | 0 |
| | Milo | **0** | **0.183** | 0 |

At 10 TPS vanilla draws the pig frozen in almost half of all frames: it moves for one client tick, then
waits for the next update. Milo plays the same positions over the time they actually took. Under jitter,
Milo removes every freeze and halves the speed variation. With even delivery (STEADY) Milo stays out of
the way: the buffer is off, and the result equals vanilla within noise.

The LOW_TPS speed CV and the one reversal both come from the server catching up at 52 s, when it sends
about 1.5 s of movement at once. Milo glides through it (briefly up to about 20 blocks/s) instead of
teleporting. Without that moment the phase is smooth.

### Visual clock (LOW_TPS phase, server at 10 TPS)

| | limb cycles/s | clock back-jumps/min | largest back-jump | sun backward frames | visual ticks/s |
|---|---|---|---|---|---|
| vanilla | 7.9 | 31.2 | 20.8 ticks | 83 | 12.9 |
| Milo | **15.8** | **0** | **0** | **0** | 20.0 |

Vanilla's client ticks at 20 TPS, so every time update from a 10 TPS server pulls drawn time about one
second backwards. The sun visibly rocks back and forth and the walking animation runs at half speed.
With Milo, drawn time runs at normal speed and never goes backwards. It is allowed to run ahead of server
time by at most 30 s.

### Hit feedback (ACTIONS phase, 100 ms each way)

| | attack → red flash |
|---|---|
| vanilla | 259 ms |
| Milo | **2 ms** (next frame) |

### Block reverts and inventory corrections

The server's answer still takes one round trip (vanilla 251–300 ms, Milo 250–253 ms), because nothing is
faked. What changes is how the correction looks:

* **Blocks:** in vanilla the refused gold block reappears at full size in one frame. With Milo it grows
  back over 150 ms (screenshots `break-1…9.png`, `place-1…9.png`). While it grows, break particles inside
  it are lit from the block above, so they are not drawn black.
* **Inventory:** the click shows immediately in both (vanilla already predicts clicks). With Milo the
  overruled slot flashes amber for 400 ms when the server corrects it.

### Frame time

Normal runs are capped at 120 fps; there the mean frame time is 8.36 ms with and without Milo in every
phase.

Uncapped, with 300 extra walking mobs (about 700–780 fps), the mean frame time swings by up to 25 % between
identical runs, so comparing runs cannot resolve a 1 % effect. Milo's cost was therefore measured
directly with Java Flight Recorder (`-Pjfr`), as its share of samples on the game thread:

| | Milo's share of game-thread time | about |
|---|---|---|
| 300 moving mobs, ~700 fps | 2.2–2.4 % | 35 µs per frame, 0.1 µs per moving entity |

Almost all of it is the entity buffer, and almost all of that is the first read of each entity's
playback data, which is a memory access no rearrangement removes. Entities standing still skip the buffer
entirely. As a share of a frame at common frame rates, with 300 entities all moving at once:
0.2 % at 60 fps, 0.5 % at 144 fps. The **1 % target is met at normal frame rates and exceeded only above
roughly 290 fps with hundreds of moving entities**.

### Packets: the server sees identical traffic

`packets.txt` lists every packet the server received. Comparing the vanilla run with the Milo run:

* every packet type appears the same number of times;
* the action packets (`player_action`, `use_item_on`, `attack`, `container_click`, `container_close`) are
  identical field for field and in the same order, including their sequence and state numbers;
* all 97 player movement packets are byte-identical;
* the only differences are in packets vanilla sends based on timing: `client_tick_end` (one per client
  tick, ±1 depending on when the run stops) and `chunk_batch_received`, with the `desiredChunksPerTick`
  value inside it.

Milo has no code path that sends a packet. The HUD does not ping: it uses the latency the server already
reports and pong replies that vanilla requests only while the F3 network chart is open.

### Compatibility

With Sodium 0.9.4, Lithium 0.27.1, Iris 1.12.5, Mod Menu 22.0.0-rc.3 and Cloth Config 26.4.173 loaded
(64 mods in total), all of Milo's mixins applied without errors, and the results matched the run without
them:

| Phase | frozen % | speed CV | limb cycles/s | sun backward frames |
|---|---|---|---|---|
| STEADY | 0.46 | 0.151 | 15.7 | 0 |
| LOW_TPS | 0 | 1.79 | 15.8 | 0 |
| JITTER | 0 | 0.183 | 14.8 | 0 |

Attack → flash was 2 ms. The rig opened Milo's settings screen in this run (`settings.png`).

## Unit tests

`./gradlew test` covers the entity playback track (steady motion, half-speed server, jitter, capped
coasting, continuous corrections, teleports, catch-up bursts) and the TPS, jitter and stall estimator
(half speed, overdue updates, stalls, repeated syncs, tick-rate changes, invalid config values).
