# Changelog

## 1.0.0 (2026-12-21), for Minecraft 26.4.1

First release.

### Added
- Smooth block reverts: a block the server refuses to let you break or place eases back over 150 ms.
- Entity motion buffer for other players, mobs and projectiles. It turns on when deliveries arrive early
  or late, sizes itself from the measured jitter (35–100 ms), lets entities moving in a steady straight
  line run on for up to 100 ms through a late update, and coasts entities for at most 150 ms and
  0.5 blocks when updates stop. Their swings, hurt flashes and sounds are delayed to match.
- Instant projectiles: arrows, tridents and thrown items fly at once; the server's projectile takes over.
- Instant containers: chests, barrels, ender chests and shulker boxes show their screen and lid at once.
- Instant block drops, learned from what the server dropped for the same block and tool.
- Instant item toss, levers and hunger bar.
- Smooth setbacks: the view glides across server position corrections of up to 4 blocks.
- Lag notice at the top of the screen while the server is measurably slow or silent.
- Inventory correction highlight: slots the server changed after your click flash amber.
- Visual clock: sky, clouds, weather, glints, beacon, end gateway and banner animations, and walking
  animations keep normal speed while the server is slow.
- Instant hit feedback: local hit sound, red flash and crit particles. The server's duplicate is skipped.
- Connection HUD with measured ping, jitter, TPS, action round trip, stalls, a 30-second history graph and an overall grade (Lag: Low / Moderate / High) that covers both server and connection.
  It is movable and can be turned off.
- Settings screen through Mod Menu and Cloth Config (both optional), and `config/milo.json` with a switch
  for every feature.
- Fail-safe per feature: an error turns off only the feature that caused it.
- Debug logging of predictions made and rejected per feature.
