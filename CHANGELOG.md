# Changelog

## 1.0.0 (2026-12-21), for Minecraft 26.4.1

First release.

### Added
- Smooth block reverts: a block the server refuses to let you break or place eases back over 150 ms.
- Entity motion buffer (50–100 ms, default 75 ms) for other players, mobs and projectiles. It turns on
  when deliveries arrive early or late, and coasts entities for at most 150 ms and 0.5 blocks when
  updates stop.
- Inventory correction highlight: slots the server changed after your click flash amber.
- Visual clock: sky, clouds, weather, glints, beacon, end gateway and banner animations, and walking
  animations keep normal speed while the server is slow.
- Instant hit feedback: local hit sound, red flash and crit particles. The server's duplicate is skipped.
- Connection HUD with measured ping, jitter, TPS, action round trip, stalls and an overall grade (Lag: Low / Moderate / High) that covers both server and connection.
  It is movable and can be turned off.
- Settings screen through Mod Menu and Cloth Config (both optional), and `config/milo.json` with a switch
  for every feature.
- Fail-safe per feature: an error turns off only the feature that caused it.
- Debug logging of predictions made and rejected per feature.
