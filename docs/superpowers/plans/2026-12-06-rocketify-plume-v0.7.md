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
  - jitter rates 24/s raging and 12/s other, diamond flicker 20/s, all blended with the variance-preserving blend from spec §4.5;
  - `CUT_TAU = 0.04` s (RCS ÷3);
  - LOD `REF = 20`, `REF_MIN = 2`, size `= max(shape.length, 4·baseRadius)`, hysteresis 10%, coarsen-only (never finer than the 0.6.6 `forDistance(d)`);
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
- Produces: `PlumeMeshGoldenTest.streamHash(PlumeShape, Lod, float time) -> long`, a test helper. It is an FNV-1a 64-bit hash over `Float.floatToRawIntBits` of x, y, z, u, v and the int ARGB of every vertex, in order. Later tasks reuse it.
- No public API change.

- [ ] **Step 1: Write the golden test against the unchanged 0.6.6 builder.** It covers 15 cases, all with `length = 20`, `baseRadius = 1`, `seed = 12345`, `maxDiamonds = 8` and `time = 3.37f`:
  - each of the 7 drawn styles (all but NONE) at NEAR: unbent, unhit, power 1, brightness 1, `textured = true`;
  - Methalox at MID, bent (`bendX = 0.6`, `bendZ = 0.8`, `bendAngleRad = 0.5`);
  - Traditional at NEAR, hit (`cut = 0.6·length`, `splashRadius = 6`, normal (0, 1, 0));
  - Traditional at FAR, hit (same values);
  - Plasma at FAR;
  - Plasma at NEAR with `textured = false`;
  - Methalox at NEAR with power 0.5;
  - Plasma at NEAR with `expansionFactor = 0.5` and brightness 0.7;
  - Vent at MID with power 0.3.

  NONE is left out, because it is never drawn (its `widthMul` is 0). Record the hashes by running the test once, then paste them in as constants. Add a comment that they were recorded on the pinned Adoptium 21 JDK, because `Math.sin`, `Math.cos` and `Math.exp` can differ by 1 ulp between vendors.
- [ ] **Step 2: Run it.** `./gradlew test --tests '*PlumeMeshGoldenTest' --no-configuration-cache`. Expected: PASS.
- [ ] **Step 3: Commit.** `test: pin 0.6.6 plume vertex stream`
- [ ] **Step 4: Refactor**, keeping each float expression and its evaluation order exactly. The review note M1 lists the hazards.
  - **Shell grid.** Fill per-shell scratch grids once per grid point, for k in 0..rings−1 and j in 0..segments: x, z, argb, u. Emit the quads from the grids in today's order.
    - Column `segments` reuses column 0's r, alpha and argb, with its own u, cos and sin.
    - v is `ringHalfD[k] − columnScroll` per ring.
  - **Per shell:** `chaosStart`, `powerClamped`, `powerFlutterMul`, `jitterAmp`.
  - **Per ring:**
    - `ramp`, keeping the division by `max(1e-4f, 1 − chaosStart)`;
    - `whipX` and `whipZ`: hoist only the prefix `baseRadius·0.45f·tailChaos·powerFlutterMul`, then multiply by `ramp·ramp`;
    - the axial gradient and the sheath lerp;
    - the streak `flowCell`.
  - **Body jitter reused by the streak shell.** Store the body shell's per-(k, column) jitter factor `max(0.15f, 1f + jitterAmp·ramp·(2h − 1))` and its alpha noise factor. The streak shell reuses them, since its `jitterKey` is the same.
  - **Splash grid.** Fill a grid of 4 radii × (segments + 1) once, holding the tongue-scaled radius and the lift.
  - **`nozzleGlow`** allocates nothing.
  - The scratch arrays are sized from `MAX_RINGS` and `MAX_SEGMENTS + 1`, and allocated once per builder.
- [ ] **Step 5: Run the full suite.** Expected: all green, and the golden hashes unchanged.
- [ ] **Step 6: Commit.** `perf: compute each plume grid point once`

### Task 2: Depth hull teed from the colour build

**Files:**
- Modify: `client/render/PlumeMeshBuilder.java`, `client/render/RocketifyPlumeRenderer.java`
- Test: `client/render/PlumeMeshBuilderTest.java`

**Interfaces:**
- Produces: `PlumeMeshBuilder.build(PlumeShape s, Lod lod, float timeSeconds, PlumeVertexSink out, @Nullable PlumeVertexSink depthOut) -> int`.
  - It returns the colour vertex count.
  - With a non-null `depthOut`, it also writes the outermost shell (the sheath, or the body at FAR) and the splash positions, in `buildDepthHull`'s order.
- The 4-argument `build` delegates with `null`. `buildDepthHull` stays as the reference.

- [ ] **Step 1: Write failing tests.**
  - `depthTeeMatchesDepthHull`: NEAR, FAR, NEAR hit, FAR hit, and NEAR bent. The teed positions equal the `buildDepthHull` positions.
  - `depthTeeLeavesColourUnchanged`: the colour stream (hashed) with a recording depth sink equals the stream with `null`.
- [ ] **Step 2: Run.** Expected: FAIL.
- [ ] **Step 3: Implement.**
  - The renderer sets `DEPTH_QUEUE`'s matrix, then passes `DEPTH_QUEUE` to `build` when `depthPassActive()`.
  - It no longer calls `buildDepthHull` on that path.
- [ ] **Step 4: Run the full suite.** Expected: green.
- [ ] **Step 5: Commit.** `perf: depth hull reuses the colour pass outer shell`

### Task 3: Skip invisible geometry

**Files:**
- Modify: `client/render/PlumeMeshBuilder.java`
- Test: `client/render/PlumeMeshBuilderTest.java`

**Interfaces:** none new.

- [ ] **Step 1: Write failing tests.**
  - `fadedPlumeWritesNothing`: Plasma NEAR at brightness 0.001. It returns 0, and no depth is teed.
  - `invisibleSheathSkipped`: Ion NEAR at brightness 0.006. The colour count is one shell, `(rings−1)·segments·4`, less than at brightness 1, and the depth tee still holds the full sheath.
  - `golden`: every golden case keeps its hash. They are all visible.
- [ ] **Step 2: Run.** Expected: FAIL.
- [ ] **Step 3: Implement.** A part is skipped when `Math.round(alphaByte × clamp01(maxAlpha)) == 0`, exactly as `withAlpha` would round.
  - **Shells:** `maxAlpha` is the largest `ringAlpha[k]` over the rings, and `alphaByte` is the largest alpha byte among the shell's possible colours.
    - Body and sheath: the base ARGB, plus the gradient and sheath-lerp endpoints when `axialGradient`.
    - Streak shell: the largest byte among A, B and C. When `tailStreakBoost`, `maxAlpha` uses `ringAlpha[k]·(1 + 0.9·tailBoost(t))`.
  - **Diamonds:** `max(alphaByte(diamond), alphaByte(equatorArgb))` against the diamond alpha × 1.0 (the largest flicker).
  - **Glow and splash:** their own colours and alphas.
  - **Depth tee:** whenever any colour geometry is emitted, the tee (and `buildDepthHull`) still writes the full outer shell, even when that shell's colour is skipped. When nothing is emitted, nothing is teed.
- [ ] **Step 4: Run the full suite.** Expected: green.
- [ ] **Step 5: Commit.** `perf: skip plume parts that would draw at zero alpha`

### Task 4: Smooth flutter, splash and diamond flicker

**Files:**
- Modify: `client/render/PlumeMeshBuilder.java`, `math/PlumeMath.java`
- Test:
  - `math/PlumeMathTest.java`
  - `client/render/PlumeMeshBuilderTest.java`
  - `client/render/PlumeMeshGoldenTest.java`

**Interfaces:**
- Produces: `PlumeMath.smoothNoise(float h0, float h1, float frac) -> float`.
  - `s = f²(3 − 2f)`, with `f` clamped to [0, 1].
  - It returns `clamp(0.5 + ((h0 − 0.5)(1 − s) + (h1 − 0.5)s) / sqrt((1 − s)² + s²), 0, 0x1.fffffep-1f)`.

- [ ] **Step 1: Write failing tests.**
  - `PlumeMathTest.smoothNoiseEndpoints`: frac 0 gives h0, frac 1 gives h1, and the result always lies in [0, 1).
  - `PlumeMathTest.smoothNoiseKeepsSpread`: over 10,000 hash pairs, the standard deviation at frac 0.5 is within 10% of the one at frac 0.
  - `PlumeMeshBuilderTest.flutterContinuousAcrossStep`: Methalox NEAR, built at `f/24 ∓ 1e-4` for f = 100. Every vertex moves less than 0.02 blocks.
  - Rewrite `tailJitterBounded`'s window part: two times inside one step differ by less than the blend allows, and the jitter keeps its old bounds.
- [ ] **Step 2: Run.** Expected: FAIL.
- [ ] **Step 3: Implement.**
  - Named constants: `RAGING_JITTER_RATE = 24`, `JITTER_RATE = 12`, `DIAMOND_FLICKER_RATE = 20`.
  - `jitterFrame = floor(t·rate)` and `jitterFrac = t·rate − jitterFrame`.
  - Blend each fine, coarse, noise, whip, tongue, billow and flicker hash between frames f and f+1 with `smoothNoise`, once per grid point, ring or diamond, using Task 1's grids.
- [ ] **Step 4: Re-pin every golden hash.** Every case flutters, so all of them change. Report the new constants.
- [ ] **Step 5: Run the full suite.** Expected: green.
- [ ] **Step 6: Commit.** `feat: smooth plume flutter, splash and diamond flicker`

### Task 5: Level of detail by on-screen size, coarsen-only, with hysteresis

**Files:**
- Modify:
  - `client/render/Lod.java`
  - `client/cluster/PlumeCluster.java` (add `byte lastLod = -1`, cleared in `resetDrawn`, never in `reset`)
  - `client/cluster/PlumeRegistry.java` (carry `lastLod` in `inheritDrawnState`, with an `oldLod` scratch array grown with the others)
  - `client/render/RocketifyPlumeRenderer.java`
- Test: create `client/render/LodTest.java`, and add to `client/cluster/PlumeRegistryTest.java`.

**Interfaces:**
- Produces:
  - `Lod.effectiveDistance(double d, double length, double baseRadius) -> double`, which returns `d × 20 / max(2, max(length, 4·baseRadius))`;
  - `Lod.select(double dEff, double near, double far, int previousOrdinal) -> Lod`;
  - `Lod.coarser(Lod a, Lod b) -> Lod`.
- `select` rules:
  - swap the thresholds if they are reversed;
  - boundary i is scaled by 1.1 when `previous` is on its finer side, and by 0.9 otherwise;
  - `previousOrdinal < 0` gives plain `forDistance`.
- The renderer uses `Lod.coarser(Lod.select(effectiveDistance(d, shape.length, shape.baseRadius), near, far, cluster.lastLod), Lod.forDistance(d, near, far))`.

- [ ] **Step 1: Write failing tests.**
  - `singleEnginePlumeUnchanged`: length 20, radius 1, so `dEff == d`.
  - `longPlumeNeverFinerThanDistance`: length 100 at d 128 is MID (the `forDistance` result), not NEAR.
  - `rcsGoesFarSooner`: length 4, radius 0.5, d 40 is FAR (far 128).
  - Hysteresis (near 48, far 128):

    | Previous | dEff | Result |
    | --- | --- | --- |
    | NEAR | 50 | NEAR |
    | NEAR | 53 | MID |
    | MID | 45 | MID |
    | MID | 43 | NEAR |
    | NEAR | 130 | MID |
    | FAR | 50 | MID |
    | FAR | 40 | NEAR |

  - `swappedThresholds`.
  - `noPreviousIsForDistance`.
  - `PlumeRegistryTest.lastLodSurvivesTicksAndRebuild`: it survives 2 ticks and a rebuild with the same leader.
- [ ] **Step 2: Run.** Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run the full suite.** Expected: green.
- [ ] **Step 5: Commit.** `perf: drop plume detail by on-screen size, with hysteresis`

### Task 6: Collision box, fair order, kept state, time-based cut ease, debug counters

**Files:**
- Modify:
  - `client/collision/PlumeCollision.java`
  - `client/cluster/PlumeRegistry.java`
  - `client/cluster/PlumeCluster.java`
  - `client/render/RocketifyPlumeRenderer.java`
- Test: `client/cluster/PlumeRegistryTest.java`, and the collision tests.

**Interfaces:**
- Produces: `PlumeRegistry.hookStart(long gameTime, int clusterCount) -> int`, which returns 0 when the count is 0, and `floorMod(gameTime, count)` otherwise.

- [ ] **Step 1: Write failing tests.**
  - `hookStartRotates`:
    - `(0, 0) -> 0`;
    - `(7, 3) -> 1`;
    - `(-1, 3) -> 2`.
  - `everyClusterHookedOncePerTick`: 5 clusters over 7 ticks. Each is hooked exactly once per tick, and the first one hooked changes.
  - `collisionStateSurvivesSlotMove`: a cluster whose leader moves to another pool slot on a rebuild keeps `hasResult`, `hit`, `cutTarget` and `cutRendered`.
- [ ] **Step 2: Run.** Expected: FAIL.
- [ ] **Step 3: Implement.**
  - **Search box:** radius `c.baseRadius × RIM_SCALE + 1`.
  - **Hook loop:** visits `(start + i) % clusterCount`.
  - **Inherited collision state:** `inheritDrawnState` copies `hasResult`, `hit`, `cutTarget`, `cutRendered`, `cutInitialized`, the hit normal, `lastRayTime` and `collisionLeader` by leader, using scratch arrays, so `syncCollisionLeader` sees the same leader and does not reset.
  - **Cut ease:** replace `CUT_EASE` with `PlumeMath.ease(cutRendered, target, dt, CUT_TAU)`, where `CUT_TAU = 0.04`. RCS keeps today's snap (`dt`-independent, the target is set directly), matching 0.6.6's `min(1, 0.35·3) = 1`.
  - **Debug counters:** when `Boolean.getBoolean("rocketify.debugCollision")`, log once a second: casts made, casts refused, mean and max candidates per cast, and pending clusters. Use fields only; no per-tick allocation.
- [ ] **Step 4: Run the full suite.** Expected: green.
- [ ] **Step 5: Commit.** `fix: fair, stable plume collision and time-based cut ease`

### Task 7: Partial collision casts without flicker

**Files:**
- Modify:
  - `client/collision/PlumeCollision.java`
  - `client/collision/SublevelRays.java`
  - `client/collision/RayBudget.java` (add `remaining()`)
  - `client/cluster/PlumeCluster.java` (add `Object lastHitTarget`, cleared in `resetCollision` and inherited with Task 6's fields)
- Test: `client/collision/SublevelRaysTest.java` (create or extend), `RayBudgetTest`.

**Interfaces:**
- Produces:
  - `SublevelRays.affordableCandidates(int remainingAfterWorld, int raysPerTarget, int found) -> int`, which returns `max(0, min(found, (remainingAfterWorld / 2) / raysPerTarget))`;
  - `SublevelRays.keepPrevious(boolean castHit, boolean partial, boolean previousTargetSkipped) -> boolean`, which returns `!castHit && partial && previousTargetSkipped`.

- [ ] **Step 1: Write failing tests.**
  - `affordableCandidates`:
    - `(251, 5, 60) -> 25`;
    - `(30, 5, 10) -> 3`;
    - `(4, 5, 3) -> 0`;
    - `(0, 5, 0) -> 0`.
  - `keepPrevious` truth table: true only for (false, true, true).
- [ ] **Step 2: Run.** Expected: FAIL.
- [ ] **Step 3: Implement.**
  1. **Order the candidates in place, allocation-free:** the `lastHitTarget` sublevel first, then the rest by the distance from the plume origin to their bounds' centre along the axis.
  2. **World rays:** `tryConsume(RAYS)` for the world. On failure the cast stays pending.
  3. **Candidates:** `k = affordableCandidates(remaining(), RAYS, found)`. Remove from the end of `CANDIDATES` down to k (no `subList`), then `tryConsume(RAYS·k)`.
  4. **Cast.** On a hit on a sublevel, store `lastHitTarget`; on a world hit or a miss, set it to null.
  5. **Keep previous:** if `keepPrevious(...)`, keep the previous result and leave `rayPending = true`.
- [ ] **Step 4: Run the full suite.** Expected: green.
- [ ] **Step 5: Commit.** `fix: partial collision casts keep the hit ship first`

### Task 8: Merged single engines shorter than multiblocks

**Files:**
- Modify:
  - `math/PlumeMath.java`
  - `client/render/RocketifyPlumeRenderer.java` (`lengthOf`)
  - `config/ServerConfig.java` (comment only)
- Test: `math/PlumeMathTest.java`

**Interfaces:**
- Produces: `PlumeMath.clusterMax(double baseMax, double clusterMax, double n, double n1, double nFull, double progressExponent) -> double`.
- The 5-argument overload delegates with exponent 1.

- [ ] **Step 1: Write failing tests.**
  - `singleEngineClustersGrowSlower`: base 20, max 200, n1 1, nFull 33, exponent 3. Expect, within 0.5:
    - n = 2 → 21.4;
    - n = 4 → 31.2;
    - n = 9 → 64.7;
    - n = 16 → 109.8;
    - n = 33 → 200.
  - `multiblockClustersUnchanged`: with exponent 1, the results equal the 5-argument overload.
  - `twoByTwoSinglesShorterThanMultiblock`: `clusterMax(20, 200, 4, 1, 33, 3) < 40`.
- [ ] **Step 2: Run.** Expected: FAIL.
- [ ] **Step 3: Implement.**
  - `lengthOf` passes 3 when `cluster.maxMemberWidth <= 1`, else 1.
  - Update the `clusterMaxLength` comment.
- [ ] **Step 4: Run the full suite.** Expected: green.
- [ ] **Step 5: Commit.** `feat: merged single engines stay shorter than multiblocks`

### Task 9: 0.7.0 version, docs and release build

**Files:**
- Modify:
  - `gradle.properties` (`mod_version=0.7.0`)
  - `README.md`
  - `docs/superpowers/optimization-plan.md` (mark items 1–6 done; 7–9 and F-1 open, with reasons)
- Create:
  - `docs/superpowers/changes-0.7.0.md`
  - `docs/superpowers/release-checklist-0.7.0.md`

- [ ] **Step 1: Update the README.** Cover:
  - the merged-length rule, with a table;
  - smooth flutter;
  - collision with many engines;
  - the size-based level of detail (coarsen-only);
  - the performance notes;
  - the `-Drocketify.debugCollision=true` flag.
- [ ] **Step 2: Write the changes doc and the checklist.** The checklist starts from spec §7 and adds:
  - an A/B "reads as fire, not jelly" look at 12/s and 24/s;
  - a big-cluster FPS scene at 128–300 blocks;
  - Lod stability during ignition and fade-out;
  - a collision check with the debug counters, near other ships;
  - checking that a plume does not cast against its own ship (`frame()` is the same object as the sublevel from `getAllIntersecting`);
  - the open lines carried over from the 0.3.0 checklist.
- [ ] **Step 3: Build.** Run `./gradlew build --no-configuration-cache`. Expected: green, with `build/libs/rocketify-plume-0.7.0.jar`.
- [ ] **Step 4: Commit.** `docs: v0.7.0 README, changes and release checklist`
