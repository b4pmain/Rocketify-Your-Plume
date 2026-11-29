# Rocketify Plume 0.1.0 release checklist

Jar: `build/libs/rocketify-plume-0.1.0.jar` (85810 bytes). Unit tests: 71 run, 0 failed.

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
| A creative thruster set to None | [ ] | [ ] |
| NewtonThree cone scaling with `scaleConeWithPlume` true and false | [ ] | [ ] |
| Frame rate with about 30 engines | [ ] | [ ] |

Open questions to settle in game:

- [ ] Do plume rays hit blocks on other Sable sublevels (ship flying through a plume)?
- [ ] Which `renderMode` looks best under Solas?

Performance (spark, about 30 engines firing, `/spark profiler` for 30 s):

- [ ] RocketifyPlumeRenderer + PlumeRegistry + PlumeCollision < 1 ms/frame. Measured: ______
