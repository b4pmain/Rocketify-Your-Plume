# Rocketify Plume v0.2 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix the v0.1.x in-game bugs and add v0.2:
- the sky depth pass;
- collision with other ships;
- no blink on power changes;
- the new length model;
- the None style;
- 8 Hz collision;
- streaks and the new look, with a real shock-cell diamond structure;
- render distance beyond 256;
- clustering across ships;
- the NewtonThree debug cone.

**Architecture:** This extends the v0.1.x mod in place.
- Pure maths stays in `math/` and the Minecraft-free cluster and collision helpers, all unit-tested.
- Client rendering stays behind the existing render types.
- Clustering moves to one world-space pass.
- Collision gains a per-sublevel re-cast.
- NewtonThree gets a client-only debug renderer.

**Tech Stack:**
- NeoForge 1.21.1 (compile 21.1.238, range `[21.1.234,)`), ModDevGradle, Parchment, Java 21.
- Mixin + MixinExtras (`remap = false` for CPS and Create targets).
- JUnit 5.
- Sable 2.0.6+, CPS 1.1.5, Iris API (compileOnly via the Modrinth maven).

**Spec:** `docs/superpowers/specs/2026-11-30-rocketify-plume-v0.2-design.md` (binding). It builds on `docs/superpowers/specs/2026-11-30-rocketify-plume-design.md`.

## Global Constraints

- **Branches:**
  - Rocketify work is on `feat/plume-v0.2.0` in `E:/IntelliJ/Rocketify-Your-Plume`.
  - NewtonThree work is on `feat/rocketify-cone` in `E:/IntelliJ/NewtonThree`. Never commit to either repo's `main`. Never push.
- **Build environment:**
  - JAVA_HOME=`C:/Users/Ezekiel/.gradle/jdks/eclipse_adoptium-21-amd64-windows.2`.
  - Pass `--no-configuration-cache` to gradle.
  - Stop only processes you started.
- **Commits:** every commit ends with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **Server safety:** common code and server-loaded mixins never reference `net.minecraft.client.*`, `dev.rocketify.plume.client.*` or `ClientConfig`.
- **Server values on the client:** client code reads server values only through `config/SyncedServerValues`. Server code reads `ServerConfig` directly.
- **No per-frame or per-tick allocation** in steady state on render and tick paths. Scratch arrays and pooled objects only.
- **Pure helpers:** the maths for every new behaviour lives in a pure static helper (no Minecraft types) with JUnit tests.
- **Length:** hard cap `PlumeMath.HARD_MAX_LENGTH = 200`. Defaults: `minPlumeLength` 4, `singleEngineMaxLength` 20, `multiblockMaxLength` 40, `clusterMaxLength` 100 (each in 1–200). `N_FULL = 33`.
- **Collision:** `collisionRaysPerSecond` default 8, range 0–20, fractional scheduling.
- **Fade:** `fadeTicks` default 10 (range 0–40). Easing τ = 0.08 s.
- **Shape:** diamond-waist peak 1.4 at t = 1/3. Diamond widest radius = 0.75 × local plume radius. Cell length ≈ 2 × local diameter, growing 8% per cell; dark length = bright length.
- **Texture scroll:** ×32 relative to v0.1.x.
- **Tail:** starts at t = 0.7, jitter ±20%, changes every 2 ticks.
- **Render distance:** `maxRenderDistance` range 16–16384, default 256.
- **Depth pass:** only when a shaderpack is in use, never in the shadow pass, drawn at the latest world render stage. Config `depthPass` default true.
- **NewtonThree is GPL.** Rocketify code is written fresh, with no copying from NewtonThree. NewtonThree reaches Rocketify only via its existing MethodHandles bridge.
- **Release jars:** Rocketify `rocketify-plume-0.2.0.jar` (`mod_version=0.2.0`). NewtonThree stays at 0.2.0, with no further bump unless a task says so.

## Review Focus

1. **Ships moving apart while clustered.** The plume stays attached to the leader's ship every frame, and the cluster splits at the next rebuild with no blink. Pinned in Task 8 (`clusterSplitsWhenFramesSeparate`) and Task 9 (`leaderChangeInheritsDrawnState`).
2. **A sublevel removed mid-plume.** The ship is disassembled or unloaded while it hosts a member or a collision target. There is no crash, the plume drops or re-leads cleanly, and the stale collision hit clears. Pinned in Task 8 (`deadMemberDropsFromCluster`) and Task 10 (`removedTargetIgnored`).
3. **Shaderpack toggled at runtime.** The depth pass turns on and off with the pack, takes effect the next frame, and leaves no stale queued geometry. Pinned in Task 6 (`queueClearedEveryFrame`).
4. **Old v0.1.x config files.** Removed keys (`maxPlumeLength`, `clusterLengthGain`) and out-of-range values load without errors, and defaults apply. Pinned in Task 1 (`ConfigRangeTest.newLengthKeysHaveRanges`).
5. **Style changed to None while a plume is fading.** The plume fades or stops at once, never draws a None plume, and CPS stays suppressed. Pinned in Task 2 (`noneNeverTracked`) and Task 9 (`styleNoneDropsWithoutHold`).

---

### Task 1: Length model

**Files:**
- Modify:
  - `math/PlumeMath.java`
  - `config/ServerConfig.java`
  - `network/ServerValuesPayload.java`
  - `config/SyncedServerValues.java`
  - `network/PlumeNetwork.java`
  - `api/RocketifyPlumeApi.java`
  - `client/cluster/PlumeCluster.java`
  - `client/cluster/PlumeRegistry.java` (refresh fills `maxMemberWidth`)
  - `client/render/RocketifyPlumeRenderer.java` (`lengthOf`)
  - `mixin/client/SafeBlockEntityRendererMixin.java` (reach uses the new maximum)
- Test:
  - `math/PlumeMathTest.java`
  - `api/ApiMathTest.java`
  - `config/SyncedServerValuesTest.java`
  - `config/ConfigRangeTest.java`

**Interfaces:**
- Produces:
  - `PlumeMath.HARD_MAX_LENGTH = 200.0` and `PlumeMath.N_FULL = 33.0` (public static final double);
  - `PlumeMath.engineBaseMax(int width, double singleMax, double multiMax) -> double`: `width <= 1 ? singleMax : multiMax`;
  - `PlumeMath.clusterMax(double baseMax, double clusterMax, double n, double n1, double nFull) -> double`, implementing spec §6.7. Returns `baseMax` if `clusterMax < baseMax` or `n <= n1`, and `clusterMax` if `log2(nFull/n1) <= 0`;
  - `PlumeMath.plumeLength(double power, double minLen, double maxLen, double lengthMul) -> double`: `min(lengthFor(power, min(minLen, maxLen), maxLen) · lengthMul, HARD_MAX_LENGTH)`;
  - `ServerConfig.SINGLE_ENGINE_MAX_LENGTH`, `MULTIBLOCK_MAX_LENGTH`, `CLUSTER_MAX_LENGTH` (DoubleValue); `MAX_PLUME_LENGTH` and `CLUSTER_LENGTH_GAIN` removed;
  - `ServerValuesPayload(boolean override, double minLength, double singleMax, double multiMax, double clusterMax)`;
  - `SyncedServerValues.set(boolean, double, double, double, double)`, plus accessors `singleEngineMaxLength()`, `multiblockMaxLength()` and `clusterMaxLength()`. `maxPlumeLength()` and `clusterLengthGain()` are removed;
  - `PlumeCluster.maxMemberWidth` (int, the largest member width);
  - `RocketifyPlumeApi.plumeLength(be)`: a lone thruster with `M = engineBaseMax(width)`. It reads `SyncedServerValues` when `be.getLevel() != null && be.getLevel().isClientSide()`, otherwise `ServerConfig`. Pure helper `static double length(float power, PlumeStyle style, int width, double min, double singleMax, double multiMax)`.

- [ ] **Step 1: Write the failing tests** in `PlumeMathTest`:
  - `singleEngineFullPower`: `plumeLength(1, 4, clusterMax(20,100,1,1,33), 1) == 20`;
  - `multiblockAlone`: `clusterMax(40,100,9,9,33) == 40`;
  - `fullPadReachesClusterMax`: `clusterMax(20,100,33,1,33) == 100`;
  - `twoTripleBlocks`: `clusterMax(40,100,18,9,33) ≈ 40 + 60·(1/log2(33/9))` (≈72.0, tolerance 1e-6);
  - `clusterMaxBelowBaseClamps`: `clusterMax(40,10,33,1,33) == 40`;
  - `hardCap`: `plumeLength(1, 4, 200, 1.5) == 200`;
  - `powerScales`: `plumeLength(1/15.0, 4, 20, 1) == 4`.
  
  In `ApiMathTest`: update `length(...)` cases:
  - `length(1f, PLASMA, 1, 4, 20, 40) == 20`;
  - `length(1f, PLASMA, 3, 4, 20, 40) == 40`;
  - `length(1f, RCS, 1, 4, 20, 40) == 10`.
  
  In `ConfigRangeTest.newLengthKeysHaveRanges`: each new key's range is 1–200 and defaults are 20 / 40 / 100.
  
  In `SyncedServerValuesTest`: the mirror and fallback cover the new accessors.
- [ ] **Step 2:** Run `./gradlew test --no-configuration-cache`. Expected: compile FAIL on the new symbols.
- [ ] **Step 3: Implement.**
  - Write the helpers and config keys with comments.
  - Update the payload codec and `PlumeNetwork` sends.
  - Change `lengthOf(cluster)`:
    - `base = engineBaseMax(c.maxMemberWidth, …)`;
    - `M = clusterMax(base, clusterMax, c.engineEquivalent, maxMemberWidth², N_FULL)`;
    - `plumeLength(c.power, min, M, style.lengthMul)`.
  - The bbox reach in `SafeBlockEntityRendererMixin` uses `HARD_MAX_LENGTH`-bounded `clusterMaxLength()` instead of the removed max/gain.
- [ ] **Step 4:** Run `./gradlew test --no-configuration-cache`. Expected: PASS.
- [ ] **Step 5:** Commit `feat: v0.2 length model with hard 200 m cap`.

---

### Task 2: None style

**Files:**
- Modify:
  - `style/PlumeStyle.java`
  - `style/StyleTable.java`
  - `client/cluster/PlumeTracking.java`
  - `api/RocketifyPlumeApi.java`
  - `src/main/resources/assets/rocketify_plume/lang/en_us.json`
  - `item/RocketifyPlumeItem.java` (only if the cycle message needs it)
- Test: `style/StyleTest.java`, `api/ApiMathTest.java`, `client/cluster/PlumeTrackingTest.java` (new)

**Interfaces:**
- Produces:
  - `PlumeStyle.NONE`, the last constant;
  - `StyleTable.of(NONE)`: params with widthMul 0, lengthMul 0, no diamonds, no streaks;
  - `PlumeTracking.shouldTrack(boolean overrideOn, boolean active, PlumeStyle style) -> boolean` (pure, static).

- [ ] **Step 1: Write the failing tests.**
  - `StyleTest.cycleIncludesNone`: `VENT.next() == NONE`, `NONE.next() == PLASMA`, `PLASMA.prev() == NONE`.
  - `StyleTest.byIdOutOfRangeFallsBack`: `byId(99) == PLASMA` (the existing default).
  - `PlumeTrackingTest.noneNeverTracked`: `shouldTrack(true, true, NONE) == false`, `shouldTrack(true, true, PLASMA) == true`, `shouldTrack(false, true, PLASMA) == false`.
  - `ApiMathTest.noneHasNoPlume`: `length(1f, NONE, 1, 4, 20, 40) == 0` and `maxRadius(NONE, 1) == 0`.
- [ ] **Step 2:** Run the tests. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - `PlumeTracking.track(be)` uses `shouldTrack(SyncedServerValues.overrideActive(), PlumeActivity.isActive(be), ThrusterStyles.effectiveStyle(be))`.
  - The CPS-cancel mixins are unchanged: they still cancel whenever the override is on.
  - Add a lang entry for None.
- [ ] **Step 4:** Run `./gradlew test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat: None plume style`.

---

### Task 3: Fractional collision rate (8 Hz default)

**Files:**
- Modify: `client/collision/RayBudget.java`, `client/collision/PlumeCollision.java`, `config/ClientConfig.java`
- Test: `client/collision/RayBudgetTest.java`

**Interfaces:**
- Produces:
  - `RayBudget.isDue(long gameTime, int phase, int raysPerSecond) -> boolean`: `floor((t+phase)·r/20) != floor((t−1+phase)·r/20)` for r in 1..20, false for r ≤ 0, and r clamped to 20;
  - `RayBudget.shouldCast(boolean pending, long gameTime, long lastRayTime, int phase, int raysPerSecond) -> boolean`, with the same semantics as now, using the rate;
  - `RayBudget.phase(long seed)` returns [0, 20);
  - `intervalFor` is removed.

- [ ] **Step 1: Write the failing tests.**
  - `exactCountPerSecond`: for every r in 1..20 and phase in {0, 7, 19}, the number of due ticks among t = 100..119 equals r.
  - `eightHzGapsAreTwoOrThree`: at r = 8, the gaps between due ticks over 200 ticks are only 2 or 3.
  - `zeroNeverDue`.
  - `phaseInRange`: `phase(seed)` stays in [0, 20) across 1000 seeds.
  - Keep and adapt the existing `shouldCastNeverTwiceForOneGameTime` and pending tests.
- [ ] **Step 2:** Run the tests. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - `collisionRaysPerSecond` default 8, comment updated.
  - `PlumeCollision` passes the rate instead of an interval; 0 still disables collision.
- [ ] **Step 4:** Run `./gradlew test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat: fractional collision rate, 8 Hz default`.

---

### Task 4: New look (no core, 1.4× widening, fast flow, chaotic tail, Plasma palette, streak shell)

**Files:**
- Modify:
  - `math/PlumeMath.java` (`diamondProfile` peak 1.4)
  - `style/StyleParams.java`
  - `style/StyleTable.java`
  - `client/render/PlumeMeshBuilder.java`
  - `tools/gen_textures.py`
  - `src/main/resources/assets/rocketify_plume/textures/plume/streaks.png`, `cloud.png` (regenerated)
- Test: `math/PlumeMathTest.java`, `style/StyleTest.java`, `client/render/PlumeMeshBuilderTest.java`, `api/ApiMathTest.java`

**Interfaces:**
- Produces:
  - `StyleParams` gains three trailing components: `boolean streaks`, `int streakArgbA`, `int streakArgbB`;
  - `StyleTable.peakRadiusFactor` returns 1.4 for DIAMOND_WAIST;
  - `PlumeMeshBuilder.build` emits shells in the order body → streak (if `style.streaks()`) → sheath → diamonds → splash. There is no core shell;
  - `maxVertices` counts 3 shells: body, streak and sheath.
- Texture layout: `streaks.png` and `cloud.png` become **two-column atlases**:
  - u ∈ [0, 0.5) holds the existing texture;
  - u ∈ [0.5, 1) holds sparse, thin, bright flow lines on transparency;
  - both repeat along v.
  - Body and sheath map u into [0, 0.5); the streak shell maps u into [0.5, 1).
  - One render type per mode stays as is, so there is no extra buffer.
  - In LIGHTNING mode (no texture), the streak shell gets line structure from per-column vertex alpha: a hash per column, with alternate columns near 0.

- [ ] **Step 1: Write the failing tests.**
  - `PlumeMathTest.diamondProfilePeak14`: `diamondProfile(1/3.0) == 1.4`, `diamondProfile(0) == 1`, `diamondProfile(1) == 1`.
  - `ApiMathTest`: `maxRadius(PLASMA, 1) == 0.4·1.4 = 0.56` and `maxRadius(PLASMA, 2) == 1.12` (ION unchanged at 0.48).
  - `PlumeMeshBuilderTest.noCoreShell`: the first emitted quads are the body. For Plasma at NEAR, the vertex count equals `3·shellQuads·4 + diamonds + splash`.
  - `PlumeMeshBuilderTest.ionHasNoStreakShell`: Ion emits 2 shells.
  - `PlumeMeshBuilderTest.streakShellUsesRightHalfU`: every streak-shell vertex has u ≥ 0.5. Every body vertex has u < 0.5.
  - `PlumeMeshBuilderTest.scrollIs32x`: the v offset at time t equals `frac(t · scrollSpeed · 32)` for the body.
  - `PlumeMeshBuilderTest.tailJitterBounded`: tail ring radii stay within ±20% of the unjittered radius, and jitter is identical within a 2-tick window and differs across windows.
  - `StyleTest.plasmaHasNoGreen`: for every Plasma colour (body, sheath, diamond, fringe, streakA, streakB), G ≤ max(R, B).
  - `StyleTest.streakFlags`: Plasma, Traditional and Vent have streaks; Ion does not.
- [ ] **Step 2:** Run the tests. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - **Palette.** Plasma becomes blue-purple, using spec §6.6 starting values.
  - **Body brightness.** Raise each style's body alpha so the total brightness is similar without the core. Starting point: `bodyAlpha_new = min(1, bodyAlpha + 0.15)`, tuned in game.
  - **Streak tints.** Use the spec §6.9 values. RCS keeps streaks with subtle tints.
  - **Streak shell.** Radius 0.85 × body radius, alpha `bodyAlpha × 0.6`, scrolling at 1.5× the body. Each column gets a per-column speed hash in ±15%.
  - **Tail.** t ≥ 0.7, jitter ±20%, `jitterFrame = floor(time·10)`, summed from two hash frequencies. Tail alpha is multiplied by noise in [0.4, 1].
  - **Textures.** Regenerate with `gen_textures.py`. Keep the script deterministic.
- [ ] **Step 4:** Run `./gradlew test`, then `./gradlew runClient` briefly to check the textures load (no missing-texture errors in the log).
- [ ] **Step 5:** Commit `feat: v0.2 plume look — streak shell, no core, faster flow, chaotic tail`.

---

### Task 5: Shock-cell diamond structure

**Files:**
- Modify: `math/PlumeMath.java` (replace `diamonds`), `client/render/PlumeMeshBuilder.java` (placement, size, pinch alignment)
- Test: `math/PlumeMathTest.java`, `client/render/PlumeMeshBuilderTest.java`

**Interfaces:**
- Produces: `PlumeMath.diamondCells(double length, double baseRadius, double cut, int maxDiamonds, double[] outCenterT, double[] outHalfLengthT, double[] outRadius, double[] outAlpha) -> int`.
  - The cells are laid out from the nozzle:
    - with `s` = start distance of cell `i` (`s₀ = 0`) and `D(s)` = the unpinched local diameter `2·baseRadius·diamondProfile(s/length)`,
    - the cell length is `L_i = 2·D(s)·1.08^i`;
    - the dark part is `[s, s + L_i/2)` and the bright diamond is `[s + L_i/2, s + L_i)`;
    - the diamond centre is at `s + 0.75·L_i`, with half-length `L_i/4`;
    - the widest radius is `0.75 · D(centre)/2`;
    - alpha is `0.92^i`.
  - A cell is emitted only if `s + L_i ≤ min(cut, length)`. Then `s += L_i`, up to `maxDiamonds` cells.
- Pinch: the outer radius is pinched (−12%) at each diamond centre and relaxed (+0%) at each dark-cell centre, smoothly (cosine) between. This replaces the old pinch positions.

- [ ] **Step 1: Write the failing tests** in `PlumeMathTest`:
  - `firstDiamondSetBack`: the first diamond's start (`centre − halfLength`) is > 0, and equals half of the first cell.
  - `diamondWidthThreeQuarters`: the radius equals `0.75·localRadius(centre)`, with tolerance 1e-9.
  - `cellsGrowEightPercent`: `L_{i+1}/L_i ≈ 1.08 · D(s_{i+1})/D(s_i)`.
  - `noDiamondPastCut`: with cut = 10, every `centre + halfLength ≤ 10/length`.
  - `respectsMaxDiamonds`.
  - `alphaFalls`.
  
  In `PlumeMeshBuilderTest`:
  - `diamondVerticesWithinCut`;
  - `pinchMinAtDiamondCentre`: the outer-shell radius at the diamond centre ring is less than the radius at the dark-cell centre.
- [ ] **Step 2:** Run the tests. Expected: FAIL.
- [ ] **Step 3:** Implement.
  - The diamond mesh stays as two 8-segment cones, sized by `outRadius`/`outHalfLengthT` and tinted by `outAlpha`.
  - The fringe blend is kept.
- [ ] **Step 4:** Run `./gradlew test`. Expected: PASS.
- [ ] **Step 5:** Commit `feat: shock-cell diamond structure`.

---

### Task 6: Sky depth pass (shaders only)

**Files:**
- Create: `client/render/PlumeDepthQueue.java`
- Modify:
  - `client/render/PlumeRenderTypes.java` (depth types)
  - `client/render/PlumeMeshBuilder.java` (`buildDepthHull`)
  - `client/render/RocketifyPlumeRenderer.java`
  - `client/RocketifyPlumeClient.java` (stage listener)
  - `compat/IrisCompat.java` (`shaderPackInUse()`, `renderingShadowPass()` if missing)
  - `config/ClientConfig.java` (`DEPTH_PASS`)
- Test: `client/render/PlumeDepthQueueTest.java`, `client/render/PlumeMeshBuilderTest.java`

**Interfaces:**
- Produces:
  - `PlumeRenderTypes.depth(RenderMode mode) -> RenderType`: same shader shard and format as the mode, `DEPTH_WRITE`, no transparency, `NO_CULL`, `TRANSLUCENT_TARGET`;
  - `PlumeMeshBuilder.buildDepthHull(PlumeShape s, Lod lod, float timeSeconds, PlumeVertexSink out) -> int`: only the outermost shell drawn at that LOD (the sheath, or the body at FAR) plus the splash when hit, with exactly the same geometry as `build`;
  - `PlumeDepthQueue` (pure, no Minecraft types):
    - a `PlumeVertexSink` that stores vertex positions already transformed by a supplied 4×4 matrix (`float[16]`) into a growable `float[]`;
    - methods `beginFrame()`, `setMatrix(float[] m)`, `vertexCount()`, `positions()`;
    - `beginFrame()` clears without reallocating.
- **Flow:**
  - **Gate.** In `RocketifyPlumeRenderer.render`, when `DEPTH_PASS && IrisCompat.shaderPackInUse() && !IrisCompat.renderingShadowPass()`, also run `buildDepthHull` into the queue, using the current `ms.last().pose()`.
  - **Flush.** `RocketifyPlumeClient` listens to `RenderLevelStageEvent` at `AFTER_LEVEL` and flushes the queue through `depth(mode)` with the stage's model-view, then calls `beginFrame()`.
  - **Fallback stage.** If `AFTER_LEVEL` does not write into Iris's depthtex0 before composite, use `AFTER_WEATHER`, and record why in the report.
  - **Clear every frame.** The queue is also cleared at `AFTER_SKY` (frame start), so a frame with no flush cannot leak geometry.

- [ ] **Step 1: Write the failing tests.**
  - `PlumeDepthQueueTest.transformsPositions`: an identity matrix stores the input, and a translate matrix offsets it.
  - `PlumeDepthQueueTest.queueClearedEveryFrame`: `beginFrame` resets `vertexCount` to 0, and capacity is reused (same array instance after the second frame).
  - `PlumeMeshBuilderTest.depthHullIsOutermostShell`: at NEAR, the depth hull's vertex count is `shellQuads·4 (+ splash)`, and its positions equal the sheath positions from `build` for the same shape and time.
- [ ] **Step 2:** Run the tests. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - Without a shaderpack, nothing is queued and nothing is drawn.
  - Verify in the dev client with `IrisCompat` forced on, if practical. Otherwise state that verification is the user's Solas check.
- [ ] **Step 4:** Run `./gradlew test` and `./gradlew runClient`. The log must show no render errors.
- [ ] **Step 5:** Commit `fix: depth pass keeps plumes visible against the sky under shaders`.

---

### Task 7: Render distance beyond 256

**Files:**
- Create: one client mixin per remaining CPS thruster renderer that defines `getViewDistance` (find them in the decompiled CPS 1.1.5 source), e.g. `mixin/client/ThrusterRendererViewMixin.java`
- Modify:
  - `mixin/client/LiquidVectorThrusterRendererMixin.java`
  - `config/ClientConfig.java` (range 16–16384)
  - `rocketify_plume.mixins.json`
- Test: `config/ConfigRangeTest.java`

**Interfaces:**
- Produces:
  - `@ModifyReturnValue` on each renderer's `getViewDistance()`: returns `MAX_RENDER_DISTANCE` when `SyncedServerValues.overrideActive()`, otherwise the original;
  - LiquidVector's added `getViewDistance()` returns `MAX_RENDER_DISTANCE` when the override is on.
- Constraint: renderers that do not override `getViewDistance` get the method added, as with LiquidVector, or are covered by a mixin on their nearest CPS superclass that does. Pick one per class and record which.

- [ ] **Step 1:** Write the failing test `ConfigRangeTest.renderDistanceRange`: range 16–16384, default 256.
- [ ] **Step 2:** Run it. Expected: FAIL.
- [ ] **Step 3: Implement.** Mixins are `remap = false`. Do not allocate a CallbackInfoReturnable.
- [ ] **Step 4:** Run `./gradlew test`, then `./gradlew runClient` and check the log for each new mixin applied.
- [ ] **Step 5:** Commit `feat: plume render distance up to 16384`.

---

### Task 8: Clustering across sublevels (world space)

**Files:**
- Modify:
  - `client/cluster/PlumeSource.java`
  - `client/cluster/ThrusterPlumeSource.java`
  - `client/cluster/PlumeRegistry.java`
  - `client/cluster/PlumeCluster.java`
  - `client/render/RocketifyPlumeRenderer.java`
  - `client/collision/PlumeCollision.java`
  - `mixin/client/SafeBlockEntityRendererMixin.java`
- Test: `client/cluster/PlumeRegistryTest.java`, `client/cluster/ClusterBuilderTest.java`

**Interfaces:**
- Produces:
  - `PlumeSource` adds world-space accessors `wx() wy() wz() wdx() wdy() wdz()`, filled in `sample()`:
    - `ThrusterPlumeSource` applies its sublevel's `logicalPose()` (position via the pose transform, direction via `transformNormal`);
    - a world thruster copies its local values.
  - `PlumeRegistry.rebuild` groups **all** sources in one `ClusterBuilder.build` call on world coordinates. The `frame()` grouping is removed; `frame()` stays on the interface for rendering only.
  - `PlumeCluster`: `cx,cy,cz` and `ax,ay,az` become **world-space**, refreshed every tick from the members' world values.
  - `PlumeCluster.reach` (double): the distance from the leader's world nozzle to the centroid, plus `lengthOf(cluster)`.
  - `RocketifyPlumeRenderer`: each frame, converts the cluster's world centroid and axis into the leader's frame-local space with the leader sublevel's render pose for `partialTicks`. Find the Sable render-pose accessor; fall back to `logicalPose()` if none, and record which. Then it draws as before.
  - `PlumeCollision`: casts from the world centroid and axis directly; `projectToWorld` is no longer needed.
  - `SafeBlockEntityRendererMixin`: inflates by the leader cluster's `reach + splashMaxRadius + 2` when the BE leads a cluster.
- Test helper: `FakeSource` gains world coords, and its local values can be derived from a frame offset or rotation in tests.

- [ ] **Step 1: Write the failing tests** in `PlumeRegistryTest`:
  - `mergesAcrossFrames`: two sources in different frames, world nozzles 0.5 m apart, axes 9° apart → one cluster.
  - `angleLimit`: the same at 11° → two clusters (`clusterMaxAngleDeg` = 10).
  - `centroidIsWorldSpace`: the cluster `cx` equals the mean of the world nozzle x values.
  - `clusterSplitsWhenFramesSeparate`: after moving one source 10 m away and a rebuild tick → two clusters. Between rebuilds, the centroid updates every tick.
  - `deadMemberDropsFromCluster`: `alive() == false` on a non-leader → after the next tick the cluster count drops and there is no exception. Same with the leader dead → a new leader is chosen.
- [ ] **Step 2:** Run the tests. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - The per-tick cost stays one pose transform per source, with no allocation.
  - Keep the `ClusterBuilder` maths unchanged.
- [ ] **Step 4:** Run `./gradlew test` and `./gradlew runClient` (no errors).
- [ ] **Step 5:** Commit `feat: cluster plumes across sublevels in world space`.

---

### Task 9: No blink: fade hold and easing

**Files:**
- Modify:
  - `client/cluster/PlumeRegistry.java`
  - `client/cluster/PlumeCluster.java`
  - `client/cluster/PlumeTracking.java`
  - `client/render/RocketifyPlumeRenderer.java`
  - `config/ClientConfig.java` (`FADE_TICKS`)
  - `math/PlumeMath.java` (`ease`)
- Test: `client/cluster/PlumeRegistryTest.java`, `math/PlumeMathTest.java`, `config/ConfigRangeTest.java`

**Interfaces:**
- Produces:
  - `PlumeMath.ease(double current, double target, double dtSeconds, double tau) -> double`: `current + (target − current)·(1 − exp(−dt/τ))`. It returns `target` when `dt ≥ 10τ` or `τ ≤ 0`, and `current` when `dt ≤ 0`.
  - The `PlumeRegistry` constructor gains `IntSupplier fadeTicks`.
  - When a tracked source reports `active() == false` and is still `alive()`, its entry enters a fade:
    - its power used for the cluster is `heldPower · remaining/fadeTicks`, where `heldPower` is the last active power;
    - it is pruned when `remaining` hits 0, when it stops being alive, or when its style is NONE (no hold);
    - becoming active again ends the fade, and power continues from the current faded value with no jump.
  - Tracking: `PlumeTracking.track` keeps calling `add` while active. Fading entries stay without being re-added.
  - `PlumeCluster.drawnLength`, `drawnBrightness` (float) and `lastFrameNanos` (long), eased per frame in the renderer with τ = 0.08 s.
  - On rebuild, a new cluster inherits `drawnLength` and `drawnBrightness` from the previous cluster that contained its leader. If the leader was not previously clustered, from any member's previous cluster. Otherwise it starts at 0 length.

- [ ] **Step 1: Write the failing tests.**
  - `PlumeMathTest.easeConverges`:
    - `ease(0, 10, 0.08, 0.08) ≈ 10·(1 − e⁻¹)`;
    - `ease(0, 10, 1, 0.08) == 10`;
    - `ease(3, 10, 0, 0.08) == 3`.
  - `PlumeRegistryTest.fadeHoldsThenDrops`: with fadeTicks 10, a source goes inactive at tick 0. The cluster still exists at ticks 1..9, with power falling linearly. It is gone at tick 10.
  - `PlumeRegistryTest.fadeResumesWithoutJump`: the source goes inactive, then active again at tick 4. Cluster power at tick 5 is ≥ its power at tick 4.
  - `PlumeRegistryTest.styleNoneDropsWithoutHold`: setting the style to NONE removes the source on the next tick.
  - `PlumeRegistryTest.leaderChangeInheritsDrawnState`: set `drawnLength = 15` on a cluster, then force a leader change via the sort key → the new cluster's `drawnLength == 15`.
  - `ConfigRangeTest.fadeTicksRange`: 0–40, default 10.
- [ ] **Step 2:** Run the tests. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - The renderer eases `drawnLength` toward `lengthOf(cluster)` and `drawnBrightness` toward the target brightness, using frame time from `System.nanoTime()`. It draws with the drawn values.
  - A new cluster with `drawnLength == 0` grows in.
- [ ] **Step 4:** Run `./gradlew test`. Expected: PASS.
- [ ] **Step 5:** Commit `fix: plumes fade and ease instead of blinking on state changes`.

---

### Task 10: Collision with other sublevels

**Files:**
- Create: `client/collision/SublevelRays.java` (pure maths helpers)
- Modify: `client/collision/PlumeCollision.java`
- Test: `client/collision/SublevelRaysTest.java`, `client/collision/PlumeCollisionMathTest.java`

**Interfaces:**
- Produces:
  - `SublevelRays.rayBox(double ox, double oy, double oz, double dx, double dy, double dz, double length, double radius, double[] out6)`: the AABB of a cylinder segment;
  - `SublevelRays.toLocal(Pose3dc pose, …)` / `toWorld(...)`: ray origin and direction into plot space, and hit point and normal back, using the pose inverse and `transformNormal`.
- In `PlumeCollision.update`:
  - **Candidates.** Once per cast, gather candidate sublevels with `Sable.HELPER.getAllIntersecting(level, clusterBox)`, where `clusterBox` comes from the cluster's world origin, axis, length and splash radius. Skip:
    - every sublevel that contains a member of the cluster;
    - removed sublevels.
  - **Budget.** All-or-nothing: reserve `RAYS · (1 + candidates)`. If refused, keep the previous result and mark pending.
  - **Per ray:**
    - the world `clip` result;
    - for each candidate, a `clip` in plot space; a hit is converted to world space.
    - The closest hit wins, and its world normal feeds the existing normal chain.
  - **Reuse.** The candidate list is reused scratch (no per-cast allocation beyond Sable's own return value).
- First step: verify in the dev client that `Sable.HELPER.getAllIntersecting` works with the client level. If it does not, find the client equivalent and record it.

- [ ] **Step 1: Write the failing tests.**
  - `SublevelRaysTest.roundTrip`: a pose with a translation (10, 5, −3) and a 30° yaw. `toLocal` then `toWorld` returns the original point and direction (1e-9).
  - `SublevelRaysTest.normalRotates`: a local +Y normal under a 90° roll maps to the expected world axis.
  - `SublevelRaysTest.rayBoxContainsSegment`: the box contains both endpoints inflated by the radius.
  - `PlumeCollisionMathTest.closestHitWins`: a pure helper `closest(double[] distances, int n)` returns the index of the minimum non-negative distance, or −1 when there are no hits.
  - `removedTargetIgnored`: a candidate flagged removed is skipped (test via the pure filter `SublevelRays.accept(boolean removed, boolean ownsMember)`).
- [ ] **Step 2:** Run the tests. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run `./gradlew test` and `./gradlew runClient` (no errors).
- [ ] **Step 5:** Commit `fix: plume collision hits other sublevels`.

---

### Task 11: NewtonThree debug cone

**Files (NewtonThree, branch `feat/rocketify-cone`):**
- Create:
  - `src/main/java/dev/newtonthree/plume/ConeParams.java` (pure)
  - `src/main/java/dev/newtonthree/client/DebugConeRenderer.java`
  - `src/main/java/dev/newtonthree/client/ClientThrusterTracker.java`
  - `src/test/java/dev/newtonthree/plume/ConeParamsTest.java`
- Modify:
  - `NewtonConfig.java` (`DEBUG_CONE`)
  - `NewtonThree.java` (client listener registration behind `Dist.CLIENT`)
  - `plume/PlumeSampler.java` (use `ConeParams`)
  - `mixin/AbstractThrusterBlockEntityMixin.java` (client-side tick notifies the tracker through a client-safe hook)
  - `README.md`

**Interfaces:**
- Consumes: the Task 1 `RocketifyPlumeApi`, which reads synced values on the client.
- Produces:
  - `ConeParams.resolve(double configLength, double configHalfAngle, boolean scale, boolean bridgeAvailable, double bridgeLength, double bridgeMaxRadius) -> double[2] {length, halfAngleDeg}`. It applies the existing rule: use the bridge when `scale && available && bridgeLength > 0`, with the half-angle clamped to [0, 45]. `PlumeSampler` calls it, so behaviour is identical. For zero allocation, the builder may use a reused array or two methods.
  - `NewtonConfig.DEBUG_CONE`: a BooleanValue, key `debugCone`, default false, comment "Draw each active thruster's push cone (debug). Exact in singleplayer/LAN; on a dedicated server it uses your local config values." It lives in the COMMON spec.
  - `DebugConeRenderer`: on `RenderLevelStageEvent` `AFTER_TRANSLUCENT_BLOCKS`, when `DEBUG_CONE` is set, draws with `RenderType.lines()` for each tracked active thruster within 64 blocks:
    - the axis;
    - four generatrix lines;
    - an end-cap ring of 16 segments.
    It uses `getWorldExhaustRay()` and `ConeParams`.
  - `ClientThrusterTracker`: a weak set of client thruster BEs, updated from the client tick and pruned when removed or far away.

- [ ] **Step 1:** Write the failing `ConeParamsTest`:
  - `configWhenNotScaling`;
  - `bridgeWhenScaling`;
  - `halfAngleClamped45`;
  - `zeroBridgeLengthFallsBack`.
  
  Mirror the `PlumeSampler` rules exactly.
- [ ] **Step 2:** Run `./gradlew test --tests '*ConeParamsTest'` in NewtonThree. Expected: FAIL.
- [ ] **Step 3: Implement.**
  - The server sampler behaviour must be byte-identical with `debugCone` off; this is a pure refactor in `PlumeSampler`.
  - No client class is reachable on a dedicated server.
  - README: add a row for `debugCone`, with the dedicated-server note.
- [ ] **Step 4:** Run `./gradlew test build` in NewtonThree. Expected: PASS.
- [ ] **Step 5:** Commit (NewtonThree) `feat: debug cone visualizer`.

---

### Task 12: Docs, version and release build

**Files:**
- Modify:
  - `README.md`
  - `gradle.properties` (`mod_version=0.2.0`)
  - `docs/superpowers/release-checklist-0.1.0.md` → create `docs/superpowers/release-checklist-0.2.0.md` (keep the old file)

- [ ] **Step 1: README.**
  - Document the new length model and keys, noting that the removed keys are dropped from old configs.
  - Document `depthPass`, `fadeTicks`, the 8 Hz collision default, the None style, streaks and the shock cells.
  - Render distance: up to 16384, but limited in practice by chunk and sublevel render range.
  - Clustering now works across ships.
  - NewtonThree's debug cone.
  - Update the known limitations.
- [ ] **Step 2: Checklist.** `release-checklist-0.2.0.md` gets the spec §8 checklist lines as checkboxes, plus the still-open v0.1.0 lines (spark profile, dedicated-server smoke test, CPS 1.1.6).
- [ ] **Step 3: Build.** Run `./gradlew clean test build --no-configuration-cache`. Expected: all tests pass and `build/libs/rocketify-plume-0.2.0.jar` exists. Run `./gradlew runClient` to the main menu with no rocketify_plume or mixin errors.
- [ ] **Step 4:** Commit `docs: v0.2.0 README and release checklist`.
