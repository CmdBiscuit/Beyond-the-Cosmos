# Beyond the Cosmos

A space exploration mod for **Minecraft 1.21.1** on **NeoForge 21.1.232 or later**. Build your own rocket, fly it off Earth, and explore the solar system without loading screens.

**Version 0.1.0, early release.** Expect bugs, and back up your worlds.

## What you need

| Mod | Version | |
| --- | --- | --- |
| Sable | 2.0.6 or later | Required |
| Dimensional Sable | 1.1.0 or later | Required |
| Create | 6.0.10 or later | Optional |
| Create Aeronautics | 1.3.2 or later | Optional |

## What's in it

- **Two looks.** Each world asks once whether you want cube planets or realistic round ones.
- **Worlds to land on:** the Moon, Mercury, Venus, Mars, Io, Europa, Ganymede, Callisto, Titan, Rhea, Dione and Iapetus.
- **Jupiter and Saturn,** gas giants to orbit and fly down into. They have clouds and no ground.
- **The asteroid belt,** with rocks to mine, plus Ceres, Vesta, Pallas and Hygiea.
- **Gargantua,** a black hole with three worlds (Pantagruel, Panurge and Thélème), reached through a wormhole near Saturn.
- **Rockets:** engines, fuel and oxidizer tanks, RCS, decouplers, docking ports, parachutes, heat shields and landing legs.
- **Real orbits:** a map with maneuver planning, and time warp.
- **Life in space:** space suits with oxygen and thrusters, sealed rooms, solar and fusion power, and artificial gravity.
- **Ores and lost missions** to find, with blueprints for better parts.

## Your first rocket

1. Craft a **Workbench**. It makes the mod's other parts.
2. Build a rocket with a **Rocket Control Panel**, thrusters, a **Fuel Tank** and an **Oxidizer Tank**. Add **RCS Thruster Blocks** and a **Monopropellant Tank** to steer in space.
3. Hold the **Thruster Linker**. Right-click the panel, then each thruster and RCS block.
4. Turn the build into a craft:
   - **With Create Aeronautics:** use its Physics Assembler.
   - **Without it:** sneak-right-click the panel with the linker, then do it again within five seconds.
5. Right-click the panel to take the controls, raise the throttle and press **Space** to light the engines.
6. Climb. In a new world with default settings, space begins at Y 5,800 on Earth.

## Main controls

You can change these under **Options > Controls**.

| At the rocket's controls | Key |
| --- | --- |
| Light the engines, then drop a stage | Space |
| Throttle up / down | Left Shift / Left Ctrl |
| Full throttle / cut | Z / X |
| RCS on or off | R |
| Pitch, yaw, roll | W S, A D, Q E |
| Hold direction (SAS) on or off | F |
| Parachutes | P |
| Landing legs | G |
| Leave the controls | Backspace |

| Anywhere | Key |
| --- | --- |
| Map | M |
| Time warp faster / slower / normal | . / , / ; |
| Suit thrusters on or off | R |
| Suit roll / brake | Z C / X |

Settings are under **Mods > Beyond the Cosmos > Config**. There you can turn off things like rocket fuel and the need for oxygen.

## Known problems

- A ship leaving a world gains a lot of speed: about 22 times off the Moon and 12 times off Earth.
- In a ship that leans far over, passengers who aren't at the controls can be pushed outside.
- Multiplayer and a full Survival playthrough have had little testing.

## Building from source

You need a Java 21 JDK. On Windows, double-click `Run Client.cmd` to play or `Build Mod.cmd` to build. Or use Gradle:

```powershell
.\gradlew.bat runClient
.\gradlew.bat build
```

The finished mod is `build/libs/beyond-the-cosmos-0.1.0.jar`. The jar ending in `-sources` is for developers only.

Add `-PnoAeronautics` to run without Create Aeronautics, or `-PnoCreate` to run without both. See `docs/TESTING.md` for the tests and `docs/CODE-LAYOUT.md` for the code layout.

## Credits and license

License: All Rights Reserved. `TEMPLATE_LICENSE.txt` is the MIT license of the NeoForge starter template.

- **Realistic planets:** photographs from [Solar System Scope](https://www.solarsystemscope.com/textures/), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), based on NASA elevation and imagery data and adapted for the mod.
- **Saturn's moons Rhea, Dione and Iapetus:** NASA/JPL/Space Science Institute (Cassini; Photojournal PIA14928, PIA12814, PIA11116).
- **Jupiter's moons:** NASA/JPL/USGS Astrogeology Science Center (Voyager and Galileo global mosaics).
