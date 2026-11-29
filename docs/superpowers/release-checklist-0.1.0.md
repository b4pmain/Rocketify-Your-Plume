# Rocketify Plume 0.1.0 release checklist

Jar: `build/libs/rocketify-plume-0.1.0.jar` (from `./gradlew clean test build`; all unit tests must pass).

Run the in-game list (spec section 13) once with vanilla rendering and once with Iris + Solas. Tick each line per run.

| Check | Vanilla | Iris + Solas |
| --- | --- | --- |
| Each of the 5 styles (Plasma, Traditional, RCS, Ion, Vent) | [ ] | [ ] |
| Redstone levels 1 / 8 / 15 | [ ] | [ ] |
| A computer-controlled throttle | [ ] | [ ] |
| Startup and shutdown fade | [ ] | [ ] |
| A multiblock thruster | [ ] | [ ] |
| A vector thruster gimballing | [ ] | [ ] |
| A thruster on a moving sublevel | [ ] | [ ] |
| 2x2 and large clusters | [ ] | [ ] |
| A plume hitting the ground and a wall (splash) | [ ] | [ ] |
| Toggling the override live | [ ] | [ ] |
| Dedicated server: toggling the override live (`/reload` or editing the server toml) reaches connected clients | [ ] | [ ] |
| Liquid vector thruster plume visible from more than 64 blocks and with its nozzle off-screen | [ ] | [ ] |
| A thruster Ponder scene shows a plume (Rocketify or CPS) and does not crash | [ ] | [ ] |
| Splash placement on oblique ground looks right | [ ] | [ ] |
| A creative thruster set to None | [ ] | [ ] |
| NewtonThree cone scaling with `scaleConeWithPlume` true and false | [ ] | [ ] |
| Frame rate with about 30 engines | [ ] | [ ] |

Other checks:

- [ ] `./gradlew runServer` dedicated-server smoke test (accept the EULA in `run/eula.txt` yourself): the server starts with no mixin or class-loading errors from rocketify_plume.
- [ ] If the pack updates CPS to 1.1.6 or newer: the mixin targets still apply (`AbstractThrusterBlockEntity` write/read/tick/emitResolvedParticles, `ThrusterPlumeRenderer.render`, `LiquidVectorThrusterRenderer`) and the plumes still replace the stock ones.

Open questions to settle in game:

- [ ] Do plume rays hit blocks on other Sable sublevels (ship flying through a plume)?
- [ ] Which `renderMode` looks best under Solas?

Performance (spark, about 30 engines firing, `/spark profiler` for 30 s):

- [ ] RocketifyPlumeRenderer + PlumeRegistry + PlumeCollision < 1 ms/frame. Measured: ______
