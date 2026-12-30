# Testing

Tests need `-PcosmosSmoke`. Set `JAVA_HOME` to a Java 21 or newer JDK first.

| What | Command |
| --- | --- |
| Compile the mod and the tests | `.\gradlew.bat -PcosmosSmoke compileJava` |
| GameTests | `.\gradlew.bat -PcosmosSmoke runGameTestServer` |
| Some GameTests only | add `-PgameTestBatches=config,coupling` |
| One client test | `.\gradlew.bat -PcosmosSmoke -PsmokeOnly=<mode> runSmokeClient` |
| Dedicated server | `.\gradlew.bat -PcosmosSmoke runServerSmoke` |
| The shader pack (needs Iris in `run-shaders`) | `tools\Run-ShaderPacks.ps1 -Mode <mode>` |

A client test passes when its log says `COSMOS_SMOKE: PASS`. Most modes also have a `-round` version for realistic planets.

## Common modes

| Area | Modes |
| --- | --- |
| Crossings and arrival | `crossing`, `crossing-round`, `arrival`, `fall`, `homecoming-round`, `quitaboard-round` |
| Ships | `craftcross`, `craftland`, `craftspeed`, `walls-round`, `hull-round`, `lookdown-round`, `cabineyes-round`, `dismount` |
| Rockets | `rocket`, `engine`, `fuel`, `legs`, `launchsmoke` |
| Space suit and rooms | `suit`, `suit-round`, `rooms` |
| Flight from other mods | `ringflight`, `ringflight-round` |
| Worlds | `moon`, `mars`, `venus`, `mercury`, `jupiter-round`, `saturn-round`, `titan`, `belt`, `gargantua-round` |
| Map and time warp | `map`, `mapwarp-round`, `warp-round` |
| Settings | `config` |

`ringflight` uses a stand-in for Create: Lanterns. To test the real mod, put its jar in `<folder>/mods` and add `-PsmokeGameDir=<folder>`.

## Useful switches

| Switch | Effect |
| --- | --- |
| `-PnoCreate`, `-PnoAeronautics` | Run without those mods. Use a separate `-PsmokeGameDir`. |
| `-PsmokeGameDir=<folder>` | Use another game folder. |
| `-PsmokeGameTime=<ticks>` | Start the world at a later time. |
| `-PsmokeWarp=<n>` | Run under time warp. |

## In-game commands

Operators only.

| Command | Effect |
| --- | --- |
| `/cosmos tp <world> [x z]` | Go to a world's surface. |
| `/cosmos view <world> [radii]` | Go to space in front of a world. |
| `/cosmos wormhole [near\|far] [seconds]` | Start on a course into the wormhole. |
| `/cosmos gargantua [radii]` | Start falling into Gargantua. |
