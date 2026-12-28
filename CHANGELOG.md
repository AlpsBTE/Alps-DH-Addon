# Changelog

## 1.0.0 (unreleased)

First stable release. From here on, addon channel protocol v1, the `/dhaddon` commands and the `-Dstackedhorizons.extendedHeight` flag only change in a breaking way with a 2.0.

### Changed

- Renamed project to Stacked Horizons, with the new mod ID `stacked-horizons`.
- The flag `-Dalpsdhaddon.extendedHeight` is now `-Dstackedhorizons.extendedHeight`
- Updated project icon

## 0.3.2-beta (2026-12-27)

### Added

- Support for Distant Horizons 3.5.0; 3.4.0 and 3.4.1 still work

### Fixed

- Peaks from other stack layers keep their extra LOD detail when you zoom in

## 0.3.1-beta (2026-12-17)

### Added

- Support for Distant Horizons 3.4.1; 3.4.0 still works

### Fixed

- Stack LODs are drawn at the right height without the server, for example in [Flashback](https://modrinth.com/mod/flashback) replays. Before, layers above the first one were drawn too high

## 0.3.0-beta (2026-12-10)

### Changed

- Requires Distant Horizons 3.4.0; 3.3.4 is no longer supported
- Requires the server plugin [Alps-Distant-Horizons](https://github.com/AlpsBTE/Alps-Distant-Horizons) 0.15.0-alps.5 or newer

## 0.2.0-beta (2026-12-09)

### Added

- Extended height: the LOD window holds 8191 blocks instead of 4095, so summits in taller stacks are no longer cut off. The server turns it on per stack, and existing local LODs stay valid
- `-Dalpsdhaddon.extendedHeight=false` keeps DH's own data layout; extended-height stacks then show per-world LODs

## 0.1.0-beta (2026-11-28)

First beta, for Minecraft 26.3 and Distant Horizons 3.3.4.

### Added

- Worlds stacked on top of each other render as one continuous horizon
- The server's combined stack LODs are no longer overwritten locally
- Peaks from other layers no longer disappear at the edge of the view
- The neighbouring layer's LODs can render close to the camera
- `/dhaddon` command for status, stacks and debug info
