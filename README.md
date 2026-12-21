<p align="center">
  <img src="docs/images/banner.svg" alt="Milo: server lag, smoothed out" width="100%">
</p>

<p align="center">
  <img alt="Minecraft 26.4.1 and 26.4" src="https://img.shields.io/badge/Minecraft-26.4.1%20%7C%2026.4-3fb950">
  <img alt="Fabric" src="https://img.shields.io/badge/loader-Fabric-dbd0b4">
  <img alt="Client-side only" src="https://img.shields.io/badge/side-client%20only-58a6ff">
  <img alt="License Apache 2.0" src="https://img.shields.io/badge/license-Apache%202.0-blue">
</p>

<p align="center">
  <a href="#features">Features</a> ·
  <a href="#install">Install</a> ·
  <a href="#is-it-safe-to-use-on-servers">Server safety</a> ·
  <a href="#settings">Settings</a> ·
  <a href="#honest-limitations">Limitations</a> ·
  <a href="https://github.com/Akira-official/milo/issues/new/choose">Report a problem</a>
</p>

---

**Milo** is a client-side Fabric mod that makes a laggy server *feel* smooth. Other players and mobs keep
moving evenly instead of freezing and jumping. Your arrows, thrown items, chests and levers respond the moment
you use them instead of one round trip later. The sky keeps its pace on a slow server. A small HUD shows
your real ping and the server's real TPS.

Everything Milo does happens on your screen only. **It never sends, changes, delays or reorders a single
packet**, so the server and any anti-cheat see exactly what a vanilla client sends, and the server always
has the final say.

<p align="center">
  <img src="docs/images/results.svg" alt="Measured with the test rig: frozen frames at 10 TPS drop from 47.6% to 0.04%, with jitter from 11.2% to 0%, sky back-jumps from 31.2 per minute to 0, and the hit flash appears after 2 ms instead of 259 ms" width="100%">
</p>

## How it works

When you click, vanilla Minecraft sends the action to the server and mostly waits for the answer before
showing anything. Milo shows the result straight away, while the very same packet travels to the server.
When the answer comes back, Milo keeps what the server agrees with and smoothly puts back anything it refused.

<p align="center">
  <img src="docs/images/how-it-works.svg" alt="Timeline: vanilla shows your click after one round trip; with Milo you see it at once, and the server's answer keeps it or eases it back" width="100%">
</p>

## Features

Every feature has its own switch in the settings screen and in `config/milo.json`, and all are on by default.

### Smooth other players and mobs

| Feature | What you get |
|---|---|
| **Smooth entity motion** | Players, mobs and projectiles keep moving evenly when updates arrive late, bunched or at low TPS. A small playback buffer (35–100 ms, sized from your measured jitter) switches on only when delivery gets uneven. Entities walking in a straight line keep going through a late update. |
| **Synced effects** | Swings, hurt flashes and sounds of other entities are delayed by the same buffer, so they line up with the smoothed movement. |
| **Visual clock** | On a slow server the sun, moon, clouds, weather and walking animations keep normal speed instead of slowing down and jumping back. |

<p align="center">
  <img src="docs/images/motion-low-tps.svg" alt="Recorded pig position at 10 TPS: vanilla stops and jumps, Milo moves evenly" width="100%">
</p>

<details>
<summary><b>More recorded charts:</b> network jitter and the sky</summary>
<br>
<p align="center">
  <img src="docs/images/motion-jitter.svg" alt="Recorded pig position with 120 ms jitter: vanilla stalls, Milo moves evenly" width="100%">
  <img src="docs/images/clock-low-tps.svg" alt="Recorded drawn game time at 10 TPS: vanilla jumps back every two seconds, Milo keeps an even pace" width="100%">
</p>
</details>

### Instant actions

| Feature | What you get |
|---|---|
| **Instant projectiles** | Arrows, tridents, snowballs, eggs, ender pearls, potions and bottles o' enchanting fly the moment you shoot or throw them, with their sound. The server's real projectile takes over once it catches up. |
| **Instant containers** | Chests, barrels, ender chests and shulker boxes show their screen, lid and sound on click. The contents fill in when the server sends them. |
| **Instant hit feedback** | The hit sound, red flash and crit particles play when you attack, not one round trip later. |
| **Instant block drops** | A broken block shows its drop at once, once the server has dropped exactly the same thing for that block and tool twice in a row. |
| **Instant item toss** | Items you drop with the drop key fly at once. |
| **Instant levers** | Levers flip and click at once, as doors, trapdoors and buttons already do in vanilla. |
| **Instant hunger bar** | The bar fills the moment you finish eating. |

### Smooth corrections

| Feature | What you get |
|---|---|
| **Smooth block reverts** | A block the server refused grows back over 150 ms instead of popping back in one frame. |
| **Smooth setbacks** | When the server pulls you back (up to 4 blocks), the view glides there over 120 ms instead of snapping. Your real position is corrected at once. |
| **Inventory correction highlight** | Slots the server overruled flash amber, so a refused click is noticeable. |

### Know what is lagging

| Feature | What you get |
|---|---|
| **Connection HUD** | Ping and jitter, server TPS, the round-trip time of your last action, network stalls, a 30-second graph and an overall lag grade. Drag it anywhere with the *Move connection HUD* key. |
| **Lag notice** | A short notice at the top of the screen while the server is running slow or sending nothing, so you know it is not your game. |

Every number is measured, never estimated. Ping is the figure the server reports for you, TPS is measured
from the server's time updates, and anything not measured yet shows as `-`. Packet loss is not shown:
Minecraft runs over TCP, so a client cannot observe it.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.20.1 or newer.
2. Put the Milo jar and [Fabric API](https://modrinth.com/mod/fabric-api) in your `mods` folder.
   Use `milo-1.0.0+mc26.4.1.jar` for Minecraft 26.4.1 and `milo-1.0.0+mc26.4.jar` for 26.4.
3. Optional: add [Mod Menu](https://modrinth.com/mod/modmenu) and [Cloth Config](https://modrinth.com/mod/cloth-config)
   for the in-game settings screen.

Java 25 is required, as for Minecraft 26.4 itself. Until the first release is published, build the jar
yourself (see [Building](#building)).

## Is it safe to use on servers?

* **Works everywhere.** Milo runs only on your game, so it works on vanilla, Paper, Spigot, Purpur and Fabric
  servers and behind proxies like Velocity. The server needs nothing installed.
* **Anti-cheat sees a vanilla client.** Milo sends exactly the packets vanilla sends, at the same moments.
  This was checked by recording every packet the test server received with and without Milo.
* **Server rules still apply.** Some competitive servers allow only approved mods. Milo is visual only, but
  check the rules first. Like every Fabric client, your game tells the server it is "fabric" when it joins,
  and a few strict servers refuse all modded clients for that.

## Settings

Open the settings from Mod Menu, or edit `config/milo.json`, which is created on first launch. Values
outside their range are clamped, and an unreadable file is replaced by defaults (the old one is kept as
`milo.json.broken`).

<details>
<summary><b>All settings</b></summary>
<br>

| Key | Default | Range |
|---|---|---|
| `blockRevert.enabled`, `.durationMs` | `true`, `150` | 50–400 ms |
| `entityBuffer.enabled` | `true` | |
| `entityBuffer.adaptive` | `true` | size the buffer from measured jitter |
| `entityBuffer.bufferMs` | `75` | 50–100 ms; used when `adaptive` is off |
| `entityBuffer.alwaysOn` | `false` | buffer even when delivery is even |
| `entityBuffer.players`, `.mobs`, `.projectiles` | `true` | |
| `entityBuffer.extrapolationMs` | `150` | 0–250 ms |
| `entityBuffer.maxExtrapolationBlocks` | `0.5` | 0–1 |
| `entityBuffer.maxOffsetBlocks` | `3.0` | 0.5–5; safety limit from the vanilla position |
| `entityBuffer.syncEffects` | `true` | delay swings, hurt flashes and sounds with the movement |
| `entityBuffer.steadyPrediction` | `true` | straight-line run-on of up to 100 ms; lets the buffer go down to 35 ms |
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
| `debug` | `false` | logs predictions made and refused per feature every 10 s |

</details>

If a feature ever throws an error, Milo logs it once and switches only that feature off until the next
launch. The rest keep working, and the game falls back to vanilla behaviour for that feature.

## Compatibility

Tested together with Sodium, Lithium, Iris, Mod Menu and Cloth Config: every Milo hook applied and every
measurement matched the run without them ([docs/results.md](docs/results.md)).

* Other mods that smooth or replace entity interpolation can stack with Milo's buffer. Turn one of them off.
* Mods that replace the sky or time rendering, and shader packs that animate from their own world-time value,
  may ignore the visual clock.

## Honest limitations

* **Drawn position vs. hitbox.** While the entity buffer is on, a fast entity can be drawn up to about 100 ms
  behind its hitbox. Turn the buffer off for competitive PvP.
* **Projectiles are a prediction of a random throw.** Vanilla adds a little random spread to every shot, so
  the stand-in and the real projectile can land a few tenths of a block apart; the stand-in then glides onto
  the real one. If the real one hits something the stand-in missed, you see that one round trip later, as in
  vanilla. The stand-in itself never hits or damages anything. Crossbows and riptide are left to vanilla.
* **Containers show the screen, not the contents.** Only the server knows what is inside. On servers whose
  chests open custom menus, the real menu simply replaces the picture. Shulker lids are left to the server,
  because the lid changes the box's collision.
* **Learned drops** are forgotten when you leave the server.
* **Smooth setbacks move only the view**, for 120 ms. You collide and aim from your real position.
* **Server catch-up.** When a stalled server sends a second or more of movement at once, Milo glides through
  it quickly (briefly up to about 20 blocks/s) instead of teleporting.
* **The sky can run ahead** of server time by at most 30 s on a slow server. Clocks and daylight sensors
  still follow the server.

## Building

```powershell
./gradlew build
```

The jar is written to `build/libs/`. For Minecraft 26.4 instead of 26.4.1:

```powershell
./gradlew build "-Pminecraft_version=26.4" "-Pfabric_api_version=0.169.4+26.4"
```

## Test it yourself

`tools/play.sh` starts a local test server with a web control panel, then opens the game and joins it. In
the panel (<http://127.0.0.1:8765/>) you can lower the server's TPS, add delay and jitter, freeze the server,
spawn walking mobs and make the server refuse your actions, all while you play.

```powershell
bash tools/play.sh           # with Milo
bash tools/play.sh vanilla   # the same, without Milo
bash tools/play-paper.sh     # against a Paper server (put a Paper 26.4.1 jar in rig-work/paper)
```

The first time, accept the [Minecraft EULA](https://aka.ms/MinecraftEULA) for the test server with
`echo eula=true > rig-work/server/eula.txt`. How the measurements were made is in
[docs/results.md](docs/results.md), and what vanilla already predicts on its own is in
[docs/vanilla-audit.md](docs/vanilla-audit.md). The charts in this README are drawn from those recordings by
`node tools/readme-images.js`.

## Reporting problems and ideas

Found a bug, a crash, or something that looks off? [Open an issue](https://github.com/Akira-official/milo/issues/new/choose)
and pick **Bug report**. Ideas for making more things feel smooth are welcome too: pick **Feature idea**.
For crashes, please attach `logs/latest.log` or the file from `crash-reports/`.

## License

Apache License 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE). Copyright 2026 Akira-official.
