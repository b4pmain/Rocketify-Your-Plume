# Rocketify Plume 0.7.0 release checklist

Jar: `build/libs/rocketify-plume-0.7.0.jar` (from `./gradlew build --no-configuration-cache`; all unit tests must pass).

Nothing below has been measured yet. Write the numbers in the blanks.

## Frame rate

- [ ] Same scene as the 0.6.6 baseline: 6, 21 and 42 unmerged engines, standing still looking at the plumes. 0.6.6 baseline, vanilla CPS against Rocketify: baseline 141/141, 6 engines 134/98, 21 engines 116/47, 42 engines 105/27.
  Measured 0.7.0: 6 ______ 21 ______ 42 ______. It must be faster than 0.6.6 at every count.
  Expectation: at 42 full-throttle unmerged engines the vertex count is unchanged from 0.6.6, so the gain comes only from the mesh build and the removed depth rebuild; Iris's per-vertex cost is untouched.
- [ ] A `Render thread` spark profile (`/spark profiler start --thread Render thread --interval 1`, 60 s) for the 42-engine run, with Rocketify and with CPS only. Record the share of `RocketifyPlumeRenderer.render` and `PlumeMeshBuilder.build`.
- [ ] Big-cluster scene: merged clusters with plumes of 128 to 300 blocks of reach (clusters of 16 to 33+ engines, and several multiblock clusters). FPS ______. No stutter when the plumes are large on screen.
- [ ] Performance (spark, 33 engines firing, 30 s): RocketifyPlumeRenderer + PlumeRegistry + PlumeCollision lower than 0.6.6 at every engine count. Measured: ______

## Look

- [ ] Side by side with 0.6.6: no lost detail near the plume.
- [ ] A/B "reads as fire, not jelly": watch Methalox, Traditional and Solid tails and the splash at 12/s and at 24/s (the 0.7.0 rates for the other styles and for raging styles). The flutter is smooth, not stop-motion, and does not look like slow wobbling jelly. Note which rate looks better if either does.
- [ ] Diamond flicker at 20/s looks smooth and not weaker than before.
- [ ] The splash tongues and billow are smooth where a plume hits the ground.

## Level of detail

- [ ] No more popping than 0.6.6 when walking toward a plume, and when walking away.
- [ ] Throttle sweep (redstone 1→15) at 10, 26 and 40 blocks: detail does not change with throttle; sheath and diamonds stay.
- [ ] LOD stability during ignition and during fade-out: the level does not flip back and forth while the length grows or the plume fades out (the 10% hysteresis holds).
- [ ] RCS plumes drop detail sooner than main engines, and still look fine at the distance where they do.
- [ ] A 20-block plume at normal distances behaves as in 0.6.6. Long plumes are not coarser than in 0.6.6.

## Collision

- [ ] Collision works on all engines of a 6+ unmerged-engine ship near other ships (6, 10 and 21 engines).
- [ ] Run with the JVM flag `-Drocketify.debugCollision=true`, near several other ships. Record from the once-a-second log:
  casts made ______, casts refused ______ (retries count as refused), mean candidates per cast ______, max candidates per cast ______, clusters pending ______.
  Pending clusters should drop back to 0 and refused casts should not stay high.
- [ ] A plume does not cast against its own ship. The code relies on `frame()` being the same object as the sublevel from `getAllIntersecting`; check that the plume does not cut against the ship it is attached to, including when the thruster is on a moving sublevel.
- [ ] A plume that hit another ship keeps its cut when clusters rebuild (no flash of an uncut plume every `clusterRebuildTicks`).
- [ ] No cut flicker near a ship edge when the ray budget is short (try `maxRaysPerTick` 20 and 256).
- [ ] The collision cut eases smoothly at 30, 60 and uncapped FPS; RCS snaps to the cut.

## Lengths

- [ ] A 2x2 cluster of single engines is shorter than a 2x2x2 multiblock (31 against 40 at level 15).
- [ ] Merged singles at level 15 with the defaults: 2 engines about 21, 4 about 31, 9 about 65, 16 about 110, 33 about 200.
- [ ] A cluster that contains a multiblock engine is unchanged from 0.6.6 (four 2x2 multiblocks about 145).
- [ ] Length model: 1 engine = 20, one multiblock = 40 (defaults).

## Iris / Sodium / Solas

Run each line once with vanilla rendering and once with Iris + Solas.

| Check | Vanilla | Iris + Solas |
| --- | --- | --- |
| Plume visible against the sky in all three `renderMode` values | [ ] | [ ] |
| Plumes are not painted over by the sky; the depth pass still works (`depthPass` true) | n/a | [ ] |
| Depth pass: note any halo or outline | n/a | [ ] |
| Water, glass and particles visible behind the plume; vanilla unchanged | [ ] | [ ] |
| No blink on shutdown, startup or throttle change (`fadeTicks` 10) | [ ] | [ ] |
| A plume that faded to zero alpha leaves no depth-pass ghost | n/a | [ ] |
| The None style hides the plume entirely | [ ] | [ ] |
| Shock cells: dark cell first, then a diamond; cells grow and fade; edge pinches at each diamond | [ ] | [ ] |
| Each style: Plasma, Methalox, Traditional, Solid, RCS, Ion, Vent | [ ] | [ ] |
| Redstone levels 1 / 8 / 15 | [ ] | [ ] |

## Carried over from the 0.3.0 checklist (still open)

- [ ] Known limitation: the depth pass is written at AFTER_WEATHER, so it reaches `depthtex0` but not `depthtex1`. A pack that detects sky from `depthtex1` may still show sky over the plume.
- [ ] A plume hitting another ship cuts, and its splash lies on that ship (needs `maxRaysPerTick` >= 10; not yet verified in a world with two ships).
- [ ] Render distance beyond 256 (and its real limit).
- [ ] A cross-ship cluster stays attached while both ships move.
- [ ] NewtonThree `debugCone` matches the push (singleplayer/LAN), and cone scaling with `scaleConeWithPlume` true and false.
- [ ] A computer-controlled throttle.
- [ ] A vector thruster gimballing.
- [ ] A thruster on a moving sublevel.
- [ ] Toggling the override live.
- [ ] Dedicated server: editing the server config file reaches connected clients without relogging (it reloads on save, not `/reload`).
- [ ] Liquid vector thruster plume visible from more than 64 blocks and with its nozzle off-screen.
- [ ] A thruster Ponder scene shows a plume (Rocketify or CPS) and does not crash.
- [ ] Config upgrade: an existing client config keeps its old values (for example `collisionRaysPerSecond = 5`); setting it by hand takes effect.
- [ ] If Sable lacks the internal flag used for ship collision, one warning is logged and collision falls back to the world only.
- [ ] `./gradlew runServer` dedicated-server smoke test (accept the EULA in `run/eula.txt` yourself): the server starts with no mixin or class-loading errors from rocketify_plume.
- [ ] If the pack updates CPS to 1.1.6 or newer: the mixin targets still apply (`AbstractThrusterBlockEntity` write/read/tick/emitResolvedParticles, `ThrusterPlumeRenderer.render`, `LiquidVectorThrusterRenderer`) and the plumes still replace the stock ones.
- [ ] Splash placement on oblique ground looks right (vanilla and Solas).
- [ ] A plume hitting the ground and a wall (splash), 2x2 and large clusters, a multiblock thruster, and startup/shutdown fade, as in [the 0.1.0 table](release-checklist-0.1.0.md), still look right.
- [ ] Which `renderMode` looks best under Solas?
- [ ] The 0.3.5 to 0.6.6 features have had no written checklist: bend (8 to 45 m/s, starts at 25% of the length), altitude expansion, nozzle glow at every level of detail, picker sounds, Methalox and Solid. Look at each once.

## Not tested in 0.7.0 (deferred, Ruling P-5)

Calm-ring detail (item 7), frame skipping (item 8), a lower default view distance (item 9) and the always-visible engine bell (F-1) are not in this release.
