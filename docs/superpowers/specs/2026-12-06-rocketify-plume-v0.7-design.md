# Rocketify Plume v0.7.0: faster plumes, fair collision, shorter merged engines, smooth flutter

Status: the user asked for these on 2026-12-06 ("bump all of these into 0.7.0 ... lets do a final review and we get to building this").
Base: `main` at 0.6.6 (`5c94339`). Branch: `feat/plume-v0.7.0`.
Background: `docs/superpowers/optimization-plan.md` and `docs/superpowers/changes-0.3.5-0.6.6.md`.

## 1. Why

- **Frame time.** Unmerged plumes are expensive. With 42 engines the frame rate drops from 141 FPS to 27, while CPS particles alone give 105.
- **What the render-thread profile shows.** In the 42-engine re-test, Rocketify takes 75% of the render thread:

  | Part | Share of the render thread |
  | --- | --- |
  | Mesh build (`RocketifyPlumeRenderer.render`) | 31.6% |
  | `ringVertex` alone | 18.4% (self) |
  | `shell` loop | 9.2% (self) |
  | Rebuilding the depth hull (`buildDepthHull`) | 8.2% |
  | Copying the queued vertices into Iris's extended `BufferBuilder` (`flushVertexQueue`) | 34.2% |
  | Iris per-vertex extras (mid-block, tangent, face normal) | about 32% |
  | Copying the depth hull (`flushDepthHulls`) | 9.1% |
  | Collision | 0.26% |

- **Collision stops working** after 2–3 unmerged engines.
- **Merged single engines outgrow multiblocks.** A 2x2 of 1x1 engines reaches 91 blocks; a 2x2x2 multiblock reaches 40.
- **The fiery tail and splash look stop-motion.** They jump to new random shapes 10–18 times a second while everything else moves smoothly. Players called it goofy.

## 2. Goals, non-goals and anti-goals

- **Goals**
  - Less render-thread time per plume, at the same look.
  - Collision that keeps working for every engine.
  - Merged single engines shorter than a multiblock of the same area.
  - A flutter and splash that move smoothly.
- **Non-goals**
  - Fixing the frame rate completely. The user said it is fine if it is not fixed, as long as 0.7.0 is cheaper than 0.6.6.
  - Changing the vertex format or shader programs used under Iris.
  - F-1 (the engine glow drawn to 16384) and lowering `maxRenderDistance`. Both are deferred to a later version.
- **Anti-goals.** The release fails if:
  - any of the following is lost or reduced: the streak shell, the tail flutter, the nozzle glow, the axial gradient, the sheath, the diamonds and their pinch, the bend, the splash;
  - anything adds render-thread cost or visible lag. That includes skipping frames, caching old meshes, and level-of-detail popping;
  - the smoothing makes the tail look like jelly instead of fire.

## 3. Approaches

**Optimization, ranked by measured cost.**
- **Chosen:**
  1. compute each grid point once;
  2. hoist the per-shell constants;
  3. no per-frame allocation;
  4. reuse the outer shell for the depth hull;
  5. skip invisible geometry;
  6. pick the level of detail by screen size, with hysteresis.
- **Rejected:**
  - **Fewer rings in the calm front (item 7).** The front quarter holds the diamond pinch and, since 0.3.5, the bend start, so fewer rings there would visibly flatten the pinch.
  - **Rebuilding far plumes every 2nd or 3rd frame (item 8).** It risks visible lag, an anti-goal.
  - **Lowering the default view distance (item 9).** Deferred together with F-1, since the two only make sense as a pair.
  - **A cheaper vertex format for the colour or depth pass under Iris.** It is the largest remaining cost, but the 0.3.0 depth pass deliberately uses the mode's own format so Iris picks the same shaderpack program, and Solas broke without it. Changing that needs an in-game shaderpack test cycle of its own; it is recorded as a follow-up idea.

**Collision.** Shrink the search box, cast partially when the budget is short, and rotate who goes first.
- Rejected: raising `maxRaysPerTick`. It hides the starvation without fixing it.

**Length.** A slower growth curve applies only when every member is a 1x1 engine.
- Rejected: lowering `clusterMaxLength`. That also shortens multiblock clusters, which the user did not ask for.

**Flutter.** Blend each random value between two time steps (value noise in time) and raise the step rates a little.
- Rejected:
  - a higher step rate alone, which still pops;
  - a vertex shader, which would fight Iris (the 0.3.0 decision).

## 4. Design

### 4.1 Mesh build without changing a vertex (items 1–3)

- **Grid once.** `shell` fills per-shell scratch grids once per grid point, for rings × (segments + 1): position x and z, packed ARGB, and u. Then it emits each quad's four vertices from the grids in today's order (k,j), (k,j+1), (k+1,j+1), (k+1,j).
  - The floats must be identical to 0.6.6: same operations, same order, same seam column (j = segments shares the hashes of column 0, and keeps its own u and its own cos/sin).
  - v stays `ringHalfD[k] - scroll`, as it is uniform per ring.
- **Hoisted constants.** Compute `chaosStart`, `powerClamped`, `powerFlutterMul`, `jitterAmp` and the axial-gradient flag once per shell. Compute the axial gradient colour once per ring rather than per vertex, because it depends only on t.
- **No allocation.** `nozzleGlow` uses fixed scratch fields or unrolled constants instead of `new float[]` per call.
- **Proof.** A golden test hashes the full vertex stream (positions, ARGB, u, v, bit for bit) for a fixed set of shapes. It is recorded from 0.6.6 before any change, and it must still pass after this step.

### 4.2 Depth hull from the colour pass (item 4)

- `build` takes an optional second sink for the depth hull. While it builds the outermost shell drawn at this Lod (the sheath, or the body at FAR) and the splash, it also writes those positions to the depth sink. It writes nothing else there.
- The renderer passes `DEPTH_QUEUE` when the depth pass is active, after setting its matrix, and stops calling `buildDepthHull` on that path.
- `buildDepthHull` stays as the reference: a test asserts that the positions teed during `build` equal what it produces.

### 4.3 Skip invisible geometry (item 5)

- A shell whose largest vertex alpha byte would round to 0 emits nothing. The check is the shell's ring alpha × the colour's alpha byte < 0.5 for every ring, before tail noise, since that noise only lowers alpha.
- Likewise for each diamond (alpha × byte < 0.5), and for the whole plume when `brightness` rounds every element to 0.
- The returned vertex counts stay correct. Do not skip the depth hull for a shell that is visible.
- These shapes were invisible anyway, so the look does not change; tests show that a faded shape writes 0 vertices.

### 4.4 Level of detail by screen size (item 6)

- **Coarsen only.** The renderer computes the effective distance `d_eff = d × REF / max(REF_MIN, size)`, where `size = max(shape.length, 4 × baseRadius)`, `REF = 20` and `REF_MIN = 2`.
  - The Lod is the coarser of the hysteresis pick on `d_eff` and the plain `forDistance(d)` of 0.6.6. So no plume ever gets more detail, or more vertices, than in 0.6.6.
  - A 4-block RCS plume at 40 blocks counts as 200 and goes FAR.
  - A 20-block plume behaves as today.
  - Long plumes keep 0.6.6's distance choice.
  - Ruling: the first draft let long plumes gain detail. The review showed that costs up to 18 times more vertices on big clusters, which breaks the "cheaper than 0.6.6" requirement, so size only ever lowers detail.
- **Hysteresis, per boundary.** First swap the thresholds if they are reversed. Each boundary is then scaled by 1.1 when the previous Lod is on its finer side, and 0.9 otherwise. The previous Lod lives on `PlumeCluster`:
  - it is cleared only by `resetDrawn`;
  - it is carried across rebuilds by `inheritDrawnState`, like `drawnLength`;
  - it is stored as a byte ordinal, so `client.cluster` does not depend on `client.render`.
- **Purity.** The rule is a pure function in `Lod`, with tests.

### 4.5 Smooth flutter and splash (V-1)

- **Value noise in time.** Every per-frame random value in the tail, the splash and the diamond flicker is blended with a variance-preserving blend: `0.5 + ((h0 − 0.5)(1 − s) + (h1 − 0.5)s) / sqrt((1 − s)² + s²)`, clamped to [0, 1).
  - `h0 = hash(..., f)` and `h1 = hash(..., f + 1)`.
  - `s = smoothstep(frac)`, where `f = floor(time × rate)` and `frac` is the remainder.
  - A plain lerp would halve the spread mid-step and make the flutter pulse weaker. This blend keeps the spread steady. The blended values are:
  - the fine and coarse radius jitter;
  - the tail alpha noise;
  - the whip X and Z;
  - the splash tongue and billow;
  - the diamond flicker, at 20/s.
- **Rates.** 24/s on raging styles (was 18) and 12/s on the others (was 10).
- **Cost.** About twice the hashes in the tail rings only. With 4.1 that is still well under 0.6.6's per-vertex hashing.
- **Collision cut ease.** It becomes time-based: `PlumeMath.ease(cutRendered, target, dt, CUT_TAU)`, with `CUT_TAU = 0.04` s (`/3` for RCS), which matches today's 0.35 per frame at 60 FPS. `dt` comes from the frame time the renderer already computes.

### 4.6 Collision that keeps working (C-1)

- **Search box.** The radius is `c.baseRadius × RIM_SCALE + 1` instead of `max(rim, splashMaxRadius)`. The splash is drawn at the hit and needs no ray coverage.
- **Partial casts.** The 5 world rays are paid first; if they cannot be paid, the cast stays pending, as today. Candidates are then taken up to `remaining / 5` instead of all-or-nothing, in the order Sable returns them.
- **Fair order.** `PlumeRegistry.tick` starts its hook loop at a rotating offset (`gameTime % clusterCount`), so the same clusters do not always spend the budget first. This is a pure index helper with a test.
- **No flicker from partial casts.**
  - Candidates are ordered with the cluster's last-hit sublevel first, then by distance along the axis.
  - The list is cut to `k` by removing from the end, which allocates nothing.
  - One cast takes at most half the remaining budget for candidates.
  - If a short cast misses and the previous hit sublevel was skipped, the previous result is kept and the cast stays pending.
- **Keep collision state on rebuilds.** Collision state is inherited by leader in `inheritDrawnState`, so a cluster that only moved to a new pool slot keeps its cut instead of drawing uncut.
- **Debug counters.** Behind the JVM flag `-Drocketify.debugCollision=true`, log once a second: casts refused, the mean and maximum candidates per cast, and the clusters pending. The user can then confirm the starvation diagnosis in game.

### 4.7 Merged single engines shorter than multiblocks (L-1)

- `PlumeMath.clusterMax` gains a `progressExponent`. The renderer passes 3 when `cluster.maxMemberWidth == 1` (every member is 1x1), and 1 otherwise. The progress t becomes `t^exponent`.
- **Result** with defaults (single engine 20, multiblock 40, cluster maximum 200, full at 33):

  | Merged 1x1 engines | 2 | 4 | 9 | 16 | 33 |
  | --- | --- | --- | --- | --- | --- |
  | Length | 21 | 31 | 65 | 110 | 200 |

  - A 2x2 of single engines (31) is now shorter than a 2x2x2 multiblock (40).
  - Clusters that contain a multiblock are unchanged.
- The server-config comment for `clusterMaxLength` and the README say so.

### 4.8 Version and docs

- `mod_version=0.7.0`.
- README: performance notes, the cluster length rule, smooth flutter, collision.
- Changes doc: a 0.7.0 section.
- A release checklist, `docs/superpowers/release-checklist-0.7.0.md`, with:
  - the same 6/21/42-engine FPS and spark re-test;
  - each Iris/Solas check;
  - collision on 3+ engines near other ships;
  - cluster lengths;
  - the flutter look.

## 5. Constraints

- **Server safety:** common code never references client classes or `ClientConfig`.
- **Allocation:** none per frame or per tick in the mesh, renderer, cluster or collision paths, steady state.
- **Pure maths:** helpers stay pure, with JUnit tests. The mesh builder stays free of Minecraft imports.
- **Builds:** `JAVA_HOME=C:/Users/Ezekiel/.gradle/jdks/eclipse_adoptium-21-amd64-windows.2` and `--no-configuration-cache`.
- **Never:**
  - run runServer;
  - push or merge;
  - copy jars into the modpack.
- **Commits:** end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **Persisted data:** keep the ordinals and the network format of `PlumeStyle`. The server config adds no new keys.

## 6. Left to the builder

- The scratch layout for the grids.
- How the depth sink is threaded through `build`.
- The exact hysteresis bookkeeping, as long as it lives on `PlumeCluster` and allocates nothing.

## 7. Release checks (user, in game)

- **Frame rate.** Same scene, 6/21/42 unmerged engines, record FPS and a `Render thread` spark profile. It must be faster than 0.6.6 at every count.
- **Look.** Side by side with 0.6.6: no lost detail. The flutter and splash read as fire, smoothly.
- **Solas / Iris.** The plumes are not painted over by the sky, and the depth pass still works.
- **Collision** works on all engines of a 6+ unmerged-engine ship near other ships.
- **Lengths.** A 2x2 cluster of single engines is shorter than a 2x2x2 multiblock.
- **Level of detail.** No popping when walking toward a plume. RCS clusters drop detail sooner.
