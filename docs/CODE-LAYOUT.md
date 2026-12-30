# Code layout

Main package: `com.beyondthecosmos` in `src/main/java`.

| Package | Contents |
| --- | --- |
| `space` | Worlds, orbits, gravity, time warp, travel between worlds, settings |
| `space.sable` | Ships: crossings, docking, air, crash damage (needs Sable) |
| `rocketry` | Engines, fuel, RCS, decouplers, parachutes, landing legs |
| `suit`, `rooms`, `gravity`, `power` | Space suit and oxygen, sealed rooms, artificial gravity, energy |
| `workbench`, `ores` | Part crafting, ores and lost missions |
| `world` | Terrain generation and weather |
| `client` | Rendering, HUD, map, controls |
| `mixin` | Changes to Minecraft and other mods |

Tests are in `src/smoke/java` and `src/aeronautics/java`. They are compiled only with `-PcosmosSmoke` and are left out of the jar.

## Things to know

- Positions in the space dimension are local to a slot. Use `SpaceFrame.toTrue` and `toLocal` to convert.
- Planets are placed by the space clock (`SpaceTime`), not by the day time.
- Create and Create Aeronautics are optional. Only load classes that use them after checking they are installed.
- The client moves the player in space (`SpaceCarry`). Flight from other mods is recognised in `OtherFlight`.
- Textures are painted by the programs in `tools`. The `Build-*-Art.ps1` scripts run them.
