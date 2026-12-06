# Rocketify Plume 0.7.0: what changed

0.7.0 is built from `docs/superpowers/specs/2026-12-06-rocketify-plume-v0.7-design.md`. It makes plumes cheaper to build, fixes collision with many engines, shortens merged single engines and makes the fiery flutter smooth. The README describes the resulting behaviour; this file lists the changes, what is not in the release, and what is open. The baseline is 0.6.6 (`5c94339`; see `changes-0.3.5-0.6.6.md`).

Performance has not been measured in game. The 0.6.6 baseline (FPS, vanilla CPS plumes against Rocketify): 0 engines 141 / 141, 6 engines 134 / 98, 21 engines 116 / 47, 42 engines 105 / 27. `release-checklist-0.7.0.md` measures the same scene.

## Performance (optimization plan items 1-6)

- **Grid once.** Each point of the plume grid is computed once per shell, not once for every quad that touches it. The vertex stream is bit-exact with 0.6.6, pinned by a golden test recorded before the change.
- **Depth hull from the colour build.** Under a shaderpack, the outer shell and the splash are written to the depth queue while the colour mesh is built. There is no second mesh build. `buildDepthHull` stays as the reference that a test compares against.
- **Skip invisible parts.** A shell that would draw at zero alpha emits nothing, and so does a plume whose brightness rounds to zero. Diamonds are skipped only as a group, when none of them would be visible; a single faded diamond is still drawn. The depth hull is still written when anything draws.
- **Level of detail by on-screen size.** The effective distance is `distance x REF / max(REF_MIN, size)`, with `REF` 20, `REF_MIN` 2 and `size = max(full-power length, 4 x baseRadius)`.
  - The size uses the cluster's length at full power (power 1), not the eased drawn length, so throttle and ignition never change the level. Sizing by the drawn length dropped the sheath and diamonds of low-throttle plumes at 10 to 50 blocks, and walked a plume through the levels as the throttle moved; 0.6.6 never changed the level on throttle.
  - It only coarsens. The level is the coarser of the size-based pick and 0.6.6's distance pick, so no plume has more detail than in 0.6.6.
  - The first draft let long plumes gain detail. The review found that could cost up to 18 times more vertices on big clusters, so that was removed.
  - There is 10% hysteresis per boundary. The previous level is kept on `PlumeCluster` and survives cluster rebuilds.
  - RCS plumes drop detail sooner.
- **Hoisted constants and no allocation** in `nozzleGlow` and the shell loops.

## Look (V-1)

- Flutter, tip whip, splash tongues and billow, and diamond flicker use a variance-preserving blend of two neighbouring random steps. A plain lerp would halve the spread between steps.
- Rates: 24/s on raging styles (was 18), 12/s on others (was 10). The diamond flicker is 20/s.
- The collision cut eases by time, with `CUT_TAU` 0.04 s, instead of a fixed amount per frame. RCS plumes snap to the cut.

## Collision (C-1)

- **Search box** is `baseRadius x RIM_SCALE + 1`, not `max(rim, 24)`. The splash is drawn at the hit and needs no ray coverage.
- **Fair order.** The per-tick loop starts at a rotating index, so the same clusters do not always spend the budget first.
- **State kept across rebuilds.** Collision state and pending casts follow the cluster leader through `inheritDrawnState`, so a cluster that moved to a new pool slot keeps its cut.
- **Partial casts.**
  - The 5 world rays are paid first.
  - Then a cast takes at most half the remaining budget for ship candidates.
  - The ship hit last time comes first, then candidates by distance along the axis.
  - A starved cast keeps the previous cut if it skipped the last-hit ship and found nothing closer.
- **Debug counters.** With `-Drocketify.debugCollision=true` the log prints once a second: casts made and refused (retries count as refused), the mean and maximum candidates per cast, and the clusters pending.

## Merged single engines (L-1)

A cluster of only 1x1 engines raises its length progress to the power 3 (`PlumeMath.clusterMax` takes a `progressExponent`). With the defaults:

| Merged 1x1 engines | 2 | 4 | 9 | 16 | 33 |
| --- | --- | --- | --- | --- | --- |
| 0.6.6 | 56 | 91 | 133 | 163 | 200 |
| 0.7.0 | 21 | 31 | 65 | 110 | 200 |

A 2x2 of singles (31) is shorter than a 2x2x2 multiblock (40). Clusters containing a multiblock are unchanged.

## Not in 0.7.0 (Ruling P-5)

- Item 7, fewer rings where the plume is calm: deferred, and tuned by eye.
- Item 8, updating far plumes less often: rejected for quality.
- Item 9, a lower default `maxRenderDistance`: deferred by the user.
- F-1, the bright engine bell always visible out to 16384 blocks: deferred; it pairs with item 9.

## Compatibility

- No new config keys. `PlumeStyle` ordinals and the network format are unchanged.
- The `clusterMaxLength` comment and the README now describe the 1x1 rule.

## Open items

- The in-game checks in `release-checklist-0.7.0.md`, including the frame-rate comparison, are not done.
- Whether the collision starvation was the cause is confirmed with the debug counters in game.
- The open lines of the 0.3.0 checklist are carried into the 0.7.0 checklist.
