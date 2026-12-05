# Rocketify Plume v0.7.0 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make each plume cheaper to build at the same look, keep collision working for every engine, keep merged single engines shorter than multiblocks, and make the fiery tail and splash move smoothly.

**Architecture:**
- The mesh builder computes each grid point once and tees the outer shell into the depth queue.
- It skips invisible geometry and blends its random noise between time steps.
- The renderer picks the level of detail by screen size with hysteresis, and eases the collision cut over time.
- Collision gets a tighter search box, partial casts and a rotating start.
- `PlumeMath.clusterMax` gets a progress exponent.

**Tech Stack:** NeoForge 21.1 (Minecraft 1.21.1), Java 21, ModDevGradle, JUnit 5. Sable and CPS are compile dependencies.

**Spec:** `docs/superpowers/specs/2026-12-06-rocketify-plume-v0.7-design.md`

All paths below are under `src/main/java/dev/rocketify/plume/`, and tests are under `src/test/java/dev/rocketify/plume/`.

## Global Constraints

- **Server safety:** common code never references client classes or `ClientConfig`.
- **Allocation:** none per frame or per tick in steady state, on the mesh, renderer, cluster or collision paths.
- **Pure helpers:** pure helpers get JUnit tests. `PlumeMeshBuilder` stays free of Minecraft imports.
- **Builds:** `JAVA_HOME=C:/Users/Ezekiel/.gradle/jdks/eclipse_adoptium-21-amd64-windows.2`, run `./gradlew test --no-configuration-cache` and `./gradlew build --no-configuration-cache`.
- **Never:**
  - run runServer;
  - push or merge;
  - copy jars anywhere.
- **Commits:** every commit ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **Persisted data:** `PlumeStyle` ordinals and network formats do not change. No new server config keys.
- **Look:**
  - nothing visible is removed: the streak shell, flutter, nozzle glow, axial gradient, sheath, diamonds and pinch, bend and splash all stay;
  - no frame skipping or mesh caching.
- **Exact values (from the spec):**
  - jitter rates 24/s raging and 12/s other;
  - `CUT_TAU = 0.04` s (RCS ÷3);
  - LOD `REF = 20`, `REF_MIN = 2`, size `= max(length, 4·baseRadius)`, hysteresis 10%;
  - cluster progress exponent 3 when `maxMemberWidth == 1`, else 1;
  - collision box radius `baseRadius·RIM_SCALE + 1`.

## Review Focus

1. **The seam column (j = segments) in the grid refactor.** It shares column 0's hashes but has its own u and cos/sin. A wrong seam shows as a visible crack, and the golden hash must catch it.
2. **The depth tee under FAR and under a hit.** FAR tees the body, not the sheath. A hit tees the splash. With no depth sink, nothing is teed.
3. **Invisible skipping must never skip a shell that has any visible vertex.** This includes the RCS `tipAlphaScale` (alpha rises or falls along t), so the check takes the maximum over all rings.
4. **Smooth noise at a step boundary.** At `frac = 0` the value equals the step's hash, so there is no jump when f increments. Test both sides of a boundary.
5. **The rotating hook start with 0 clusters.** No division by zero. Every cluster is still visited exactly once per tick.

---

### Task 1: Golden mesh test, then grid-once mesh build

**Files:**
- Create: `src/test/java/dev/rocketify/plume/client/render/PlumeMeshGoldenTest.java`
- Modify: `client/render/PlumeMeshBuilder.java`

**Interfaces:**
- Produces: `PlumeMeshGoldenTest.streamHash(PlumeShape, Lod, float time) -> long`. This is a test helper: an FNV-1a 64-bit hash over the vertex stream, using `Float.floatToRawIntBits` of x, y, z, u, v and the int ARGB of every vertex, in order. Task 4 reuses it.
- No public API change to `PlumeMeshBuilder`.

- [ ] **Step 1: Write the golden test against the unchanged 0.6.6 builder.**
  - It covers 12 cases:
    - each of the 8 styles at NEAR, unbent, unhit, power 1, brightness 1, `textured = true`;
    - Methalox at MID, bent (`bendX = 0.6`, `bendZ = 0.8`, `bendAngleRad = 0.5`);
    - Traditional at NEAR, hit (`cut = 0.6·length`, `splashRadius = 6`, normal (0, 1, 0));
    - Plasma at FAR;
    - Plasma NEAR with `textured = false`.
  - Use the same `length = 20`, `baseRadius = 1`, `seed = 12345` and `maxDiamonds = 8` throughout, with `time = 3.37f`.
  - Run it once to print the 12 hashes. Paste them in as the `EXPECTED` constants, so the test pins 0.6.6's exact output.
- [ ] **Step 2: Run it.** `./gradlew test --tests '*PlumeMeshGoldenTest' --no-configuration-cache`. Expected: PASS against 0.6.6.
- [ ] **Step 3: Commit.** `test: pin 0.6.6 plume vertex stream`
- [ ] **Step 4: Refactor `shell`.**
  - Fill per-shell scratch arrays once per grid point (k in 0..rings−1, j in 0..segments): x, z, argb, u.
  - Emit quads from them in the same vertex order.
  - Hoist `chaosStart`, `powerClamped`, `powerFlutterMul`, `jitterAmp` and the tail-ramp setup to per-shell. Compute the axial gradient per ring.
  - Replace the two `new float[]` in `nozzleGlow` with no allocation.
  - The arrays are sized `MAX_RINGS × (MAX_SEGMENTS + 1)` and allocated once per builder.
- [ ] **Step 5: Run the full suite.** Expected: all green, including the 12 golden hashes, unchanged.
- [ ] **Step 6: Commit.** `perf: compute each plume grid point once`

### Task 2: Depth hull teed from the colour build

**Files:**
- Modify: `client/render/PlumeMeshBuilder.java`, `client/render/RocketifyPlumeRenderer.java`
- Test: `client/render/PlumeMeshBuilderTest.java`

**Interfaces:**
- Produces: `PlumeMeshBuilder.build(PlumeShape s, Lod lod, float timeSeconds, PlumeVertexSink out, @Nullable PlumeVertexSink depthOut) -> int`.
  - It returns the colour vertex count.
  - With a non-null `depthOut`, it also writes the outermost shell (the sheath, or the body at FAR) and the splash positions to `depthOut`.
- The existing 4-argument `build` delegates with `null`.
- `buildDepthHull` is unchanged.

- [ ] **Step 1: Write failing tests.**
  - `depthTeeMatchesDepthHull`: NEAR, FAR and NEAR-hit. The positions teed into a recording sink equal the `buildDepthHull` positions for the same shape and time.
  - `noDepthSinkTeesNothing`: with `null`, the colour output equals the 4-argument build (the golden hash is still unchanged).
- [ ] **Step 2: Run.** Expected: FAIL (no such method).
- [ ] **Step 3: Implement.**
  - The tee writes the same x, y, z as the colour vertex, in the same order.
  - The renderer sets the `DEPTH_QUEUE` matrix before building, then passes `DEPTH_QUEUE` when `depthPassActive()`. It no longer calls `queueDepthHull`/`buildDepthHull` there.
- [ ] **Step 4: Run the full suite.** Expected: green.
- [ ] **Step 5: Commit.** `perf: depth hull reuses the colour pass outer shell`

### Task 3: Skip invisible geometry

**Files:**
- Modify: `client/render/PlumeMeshBuilder.java`
- Test: `client/render/PlumeMeshBuilderTest.java`

**Interfaces:** none new. `build` returns fewer vertices when parts are invisible.

- [ ] **Step 1: Write failing tests.**
  - `fadedPlumeWritesNothing`: brightness 0.001, Plasma NEAR. Build returns 0, and the sink gets 0 vertices.
  - `invisibleSheathSkipped`: a shape whose sheath alpha rounds to 0 while the body does not. The vertex count drops by exactly one shell, `(rings−1)·segments·4`.
  - `visibleShapesUnchanged`: every golden case keeps its hash.
- [ ] **Step 2: Run.** Expected: FAIL.
- [ ] **Step 3: Implement.**
  - A shell is skipped when, for every ring, `ringAlpha[k] × (argbAlphaByte) < 0.5`. Use the shell's base ARGB, plus the maximum over the gradient colours when `axialGradient`.
  - A diamond is skipped when `alpha × diamondArgb alpha byte < 0.5`.
  - Glow and splash use the same rule.
  - A skipped shell tees nothing to the depth sink.
- [ ] **Step 4: Run the full suite.** Expected: green.
- [ ] **Step 5: Commit.** `perf: skip plume parts that would draw at zero alpha`

### Task 4: Smooth flutter and splash, time-based cut ease

**Files:**
- Modify:
  - `client/render/PlumeMeshBuilder.java`
  - `client/render/RocketifyPlumeRenderer.java`
  - `math/PlumeMath.java`
- Test:
  - `math/PlumeMathTest.java`
  - `client/render/PlumeMeshBuilderTest.java`
  - `client/render/PlumeMeshGoldenTest.java`

**Interfaces:**
- Produces: `PlumeMath.smoothNoise(float h0, float h1, float frac) -> float`. It returns `h0 + (h1 − h0)·s`, with `s = frac²(3 − 2·frac)` and `frac` clamped to [0, 1].
- The builder keeps `jitterFrame` (f) and adds `jitterFrac`.

- [ ] **Step 1: Write failing tests.**
  - `PlumeMathTest.smoothNoiseEndpoints`: `smoothNoise(a, b, 0) == a`, `smoothNoise(a, b, 1) == b`, monotonic between them, and clamped outside [0, 1].
  - `PlumeMeshBuilderTest.flutterContinuousAcrossStep`: Methalox NEAR. Build at `time = f/24 − 1e-4` and at `f/24 + 1e-4`, for f = 100. Every vertex moves less than 0.02 blocks.
  - `tailJitterBounded` and `tailAlphaIsRagged` still pass (the bounds are unchanged).
- [ ] **Step 2: Run.** Expected: FAIL.
- [ ] **Step 3: Implement.**
  - Rates: `RAGING_JITTER_RATE = 24`, `JITTER_RATE = 12`.
  - `jitterFrame = floor(time·rate)` and `jitterFrac = time·rate − jitterFrame`.
  - Each jitter, noise, whip, tongue and billow hash becomes `smoothNoise(hash(.., jitterFrame), hash(.., jitterFrame + 1), jitterFrac)`. Do this per grid point (Task 1's grid), so each blended value is computed once.
  - Renderer:
    - replace `CUT_EASE` per frame with `PlumeMath.ease(cutRendered, target, dt, CUT_TAU)`, where `CUT_TAU = 0.04` (RCS: `0.04/3`);
    - pass the existing `dt` into `applyCollision`.
- [ ] **Step 4: Re-record the golden hashes.** Only the cases with a tail or splash may change; Ion, Vent and None at NEAR keep their hash if they have no flutter.
  - State in the report which cases changed and why.
- [ ] **Step 5: Run the full suite.** Expected: green.
- [ ] **Step 6: Commit.** `feat: smooth tail flutter and splash, time-based collision cut ease`

### Task 5: Level of detail by screen size, with hysteresis

**Files:**
- Modify:
  - `client/render/Lod.java`
  - `client/cluster/PlumeCluster.java` (add `Lod lastLod`, null by default; cleared by reset)
  - `client/render/RocketifyPlumeRenderer.java`
- Test: create `client/render/LodTest.java`

**Interfaces:**
- Produces:
  - `Lod.effectiveDistance(double d, double length, double baseRadius) -> double`, which returns `d × 20 / max(2, max(length, 4·baseRadius))`;
  - `Lod.select(double dEff, double near, double far, @Nullable Lod previous) -> Lod`.
- `select` rules:
  - coarser than `previous` only if `dEff > threshold × 1.1`;
  - finer only if `dEff < threshold × 0.9`;
  - with no previous, the plain `forDistance` result.

- [ ] **Step 1: Write failing tests.**
  - `singleEnginePlumeUnchanged`: length 20, radius 1, so `dEff == d`.
  - `longPlumeStaysNear`: length 100 at d 128, so `dEff = 25.6`, which selects NEAR with near 48.
  - `rcsGoesFarSooner`: length 4, radius 0.5 at d 40, so `dEff = 200`, which selects FAR with far 128.
  - `hysteresisHoldsNearThreshold`: previous NEAR at `dEff = 50` (near 48) stays NEAR, and at 53 becomes MID. Previous MID at 45 stays MID, and at 43 becomes NEAR.
  - `noPreviousIsForDistance`.
- [ ] **Step 2: Run.** Expected: FAIL.
- [ ] **Step 3: Implement.** The renderer uses `Lod.select(Lod.effectiveDistance(d, length, shape.baseRadius), near, far, cluster.lastLod)` and stores the result in `cluster.lastLod`.
- [ ] **Step 4: Run the full suite.** Expected: green.
- [ ] **Step 5: Commit.** `perf: pick plume detail by on-screen size with hysteresis`

### Task 6: Collision that keeps working with many engines

**Files:**
- Modify:
  - `client/collision/PlumeCollision.java`
  - `client/collision/SublevelRays.java`
  - `client/cluster/PlumeRegistry.java`
- Test:
  - `client/collision/SublevelRaysTest.java` (create, or extend if present)
  - `client/cluster/PlumeRegistryTest.java`

**Interfaces:**
- Produces:
  - `SublevelRays.affordableCandidates(int remainingAfterWorld, int raysPerTarget, int found) -> int`, which returns `max(0, min(found, remainingAfterWorld / raysPerTarget))`;
  - `PlumeRegistry.hookStart(long gameTime, int clusterCount) -> int`, which returns 0 when the count is 0, and `floorMod(gameTime, count)` otherwise.

- [ ] **Step 1: Write failing tests.**
  - `affordableCandidates`:
    - `(251, 5, 60) -> 50`;
    - `(25, 5, 10) -> 5`;
    - `(0, 5, 3) -> 0`;
    - `(4, 5, 3) -> 0`.
  - `hookStartRotates`:
    - `(0, 0) -> 0`;
    - `(7, 3) -> 1`;
    - `(-1, 3) -> 2`.
  - `PlumeRegistryTest.everyClusterHookedOncePerTick`: 5 clusters over 7 ticks. Each tick hooks each cluster exactly once, and the first one hooked changes from tick to tick.
- [ ] **Step 2: Run.** Expected: FAIL.
- [ ] **Step 3: Implement.**
  - **Search box:** radius `c.baseRadius × RIM_SCALE + 1`.
  - **Casting order:** gather candidates, then `tryConsume(RAYS)` for the world.
    - On failure the cast stays pending, as today.
    - Otherwise take `k = affordableCandidates(RayBudget.INSTANCE.remaining(), RAYS, found)` candidates, `tryConsume(RAYS × k)` them, and cast against the world plus the first k.
    - `RayBudget` gains `remaining()`.
  - **Registry:** the hook loop visits `(start + i) % clusterCount` for i in 0..count−1.
- [ ] **Step 4: Run the full suite.** Expected: green.
- [ ] **Step 5: Commit.** `fix: plume collision keeps working with many unmerged engines`

### Task 7: Merged single engines shorter than multiblocks

**Files:**
- Modify:
  - `math/PlumeMath.java`
  - `client/render/RocketifyPlumeRenderer.java` (`lengthOf`)
  - `config/ServerConfig.java` (comment only)
- Test: `math/PlumeMathTest.java`

**Interfaces:**
- Produces: `PlumeMath.clusterMax(double baseMax, double clusterMax, double n, double n1, double nFull, double progressExponent) -> double`.
- The old 5-argument overload delegates with exponent 1.

- [ ] **Step 1: Write failing tests.** `singleEngineClustersGrowSlower`: base 20, max 200, n1 1, nFull 33, exponent 3. Expect, within 0.5:
  - n = 2 → 21.4;
  - n = 4 → 31.2;
  - n = 9 → 64.6;
  - n = 16 → 109.8;
  - n = 33 → 200.
- `multiblockClustersUnchanged`: with exponent 1, the results equal the 5-argument overload.
- `twoByTwoSinglesShorterThanMultiblock`: `clusterMax(20, 200, 4, 1, 33, 3) < 40`.
- [ ] **Step 2: Run.** Expected: FAIL.
- [ ] **Step 3: Implement.**
  - `lengthOf` passes 3 when `cluster.maxMemberWidth <= 1`, else 1.
  - Update the `clusterMaxLength` comment to say that merged 1x1 engines grow more slowly.
- [ ] **Step 4: Run the full suite.** Expected: green.
- [ ] **Step 5: Commit.** `feat: merged single engines stay shorter than multiblocks`

### Task 8: 0.7.0 version, docs and release build

**Files:**
- Modify:
  - `gradle.properties` (`mod_version=0.7.0`)
  - `README.md`
  - `docs/superpowers/changes-0.3.5-0.6.6.md` (add a 0.7.0 section, or create `changes-0.7.0.md`)
  - `docs/superpowers/optimization-plan.md` (mark items 1–6 done; 7–9 and F-1 open, with reasons)
- Create: `docs/superpowers/release-checklist-0.7.0.md`

- [ ] **Step 1: Update the README:**
  - the merged-length rule, with a table;
  - smooth flutter;
  - collision with many engines;
  - LOD by size;
  - the performance notes.
- [ ] **Step 2: Write the checklist** from spec §7, carrying over the open lines from the 0.3.0 checklist that still apply.
- [ ] **Step 3: Build.** Run `./gradlew build --no-configuration-cache`. Expected: green, with `build/libs/rocketify-plume-0.7.0.jar`.
- [ ] **Step 4: Commit.** `docs: v0.7.0 README, changes and release checklist`
