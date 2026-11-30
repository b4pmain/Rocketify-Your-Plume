# Rocketify Plume 0.2.0 release checklist

Jar: `build/libs/rocketify-plume-0.2.0.jar` (from `./gradlew clean test build --no-configuration-cache`; all unit tests must pass).

Run the in-game list once with vanilla rendering and once with Iris + Solas. Tick each line per run.

| Check | Vanilla | Iris + Solas |
| --- | --- | --- |
| Plume visible against the sky in all three `renderMode` values | [ ] | [ ] |
| Water, glass and particles visible behind the plume; vanilla (no shaders) unchanged | [ ] | [ ] |
| A plume hitting another ship cuts, and its splash lies on that ship (needs `maxRaysPerTick` >= 10; not yet verified in a world with two ships) | [ ] | [ ] |
| No blink on shutdown, startup or throttle change (`fadeTicks` 10) | [ ] | [ ] |
| The None style hides the plume entirely | [ ] | [ ] |
| Streak colours: Plasma orange/purple, Traditional orange + blue/purple, Vent white, Ion none | [ ] | [ ] |
| Shock cells: dark cell first, then a diamond; cells grow and fade; edge pinches at each diamond | [ ] | [ ] |
| Length model: 1 engine = 20, one multiblock = 40, 33 engines = 100 (defaults) | [ ] | [ ] |
| Render distance beyond 256 (and its real limit) | [ ] | [ ] |
| A cross-ship cluster stays attached while both ships move | [ ] | [ ] |
| NewtonThree `debugCone` matches the push (singleplayer/LAN) | [ ] | [ ] |
| Each of the other styles (Plasma, Traditional, RCS, Ion, Vent) | [ ] | [ ] |
| Redstone levels 1 / 8 / 15 | [ ] | [ ] |
| A computer-controlled throttle | [ ] | [ ] |
| A vector thruster gimballing | [ ] | [ ] |
| A thruster on a moving sublevel | [ ] | [ ] |
| Toggling the override live | [ ] | [ ] |
| Dedicated server: toggling the override live by editing the server config file (it reloads on save; not `/reload`) reaches connected clients. A ServerValuesPayload is sent on login and on server config reload. | [ ] | [ ] |
| Liquid vector thruster plume visible from more than 64 blocks and with its nozzle off-screen | [ ] | [ ] |
| A thruster Ponder scene shows a plume (Rocketify or CPS) and does not crash | [ ] | [ ] |
| NewtonThree cone scaling with `scaleConeWithPlume` true and false | [ ] | [ ] |

Solas depth pass:

- [ ] With `depthPass` true under Solas, no sky is drawn over the plume. Note any halo or outline.
- [ ] Known limitation: the pass is written at AFTER_WEATHER, so it reaches `depthtex0` but not `depthtex1`. A pack that detects sky from `depthtex1` may still show the bug.

Config upgrade:

- [ ] Start with a 0.1.0 config: `maxPlumeLength` and `clusterLengthGain` are dropped from the server file and the new length keys appear.
- [ ] An existing client config keeps `collisionRaysPerSecond = 5`; setting it to 8 by hand gives 8 Hz.
- [ ] If Sable lacks the internal flag used for ship collision, one warning is logged and collision falls back to the world only.

Carried over from 0.1.0:

- [ ] `./gradlew runServer` dedicated-server smoke test (accept the EULA in `run/eula.txt` yourself): the server starts with no mixin or class-loading errors from rocketify_plume.
- [ ] If the pack updates CPS to 1.1.6 or newer: the mixin targets still apply (`AbstractThrusterBlockEntity` write/read/tick/emitResolvedParticles, `ThrusterPlumeRenderer.render`, `LiquidVectorThrusterRenderer`) and the plumes still replace the stock ones.
- [ ] Splash placement on oblique ground looks right (vanilla and Solas).
- [ ] A plume hitting the ground and a wall (splash), 2x2 and large clusters, a multiblock thruster, and startup/shutdown fade, as in [the 0.1.0 table](release-checklist-0.1.0.md), still look right.
- [ ] Which `renderMode` looks best under Solas?
- [ ] Frame rate with about 30 engines.

Performance (spark, 33 engines firing, `/spark profiler` for 30 s):

- [ ] RocketifyPlumeRenderer + PlumeRegistry + PlumeCollision < 1 ms/frame. Measured: ______
