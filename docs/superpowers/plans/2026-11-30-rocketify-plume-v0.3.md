# Rocketify Plume v0.3.0 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:**
- Plume tails bend away from sideways motion: 30 to 100 m/s, up to 60°, at 1/√n strength for clusters.
- The style tool gets an Alt+scroll picker with a coloured strip above the hotbar.
- Right-click applies the selected style.
- The tool gets its new icon.

**Architecture:**
- The bend maths lives in `PlumeMath`, pure.
- The registry computes a per-cluster world bend target each tick from centroid motion.
- The renderer eases the bend per frame and passes a plume-local bend vector through `PlumeShape`.
- `PlumeMeshBuilder` offsets rings past the bend start.
- The picker is made of:
  - an item data component;
  - an optional client-to-server payload;
  - a client scroll handler and GUI layer.

**Tech Stack:** NeoForge 21.1 (ModDevGradle), Java 21, JUnit 5.

**Spec:** `docs/superpowers/specs/2026-11-30-rocketify-plume-v0.3-design.md`

## Global Constraints

- **Branch:**
  - Work on `feat/plume-v0.3.0` in `E:/IntelliJ/Rocketify-Your-Plume`. It was cut from `agy-0.3.0`.
  - Never commit to `main` or `agy-0.3.0`. Never push or merge.
- **Build:**
  - JAVA_HOME=`C:/Users/Ezekiel/.gradle/jdks/eclipse_adoptium-21-amd64-windows.2`.
  - Pass `--no-configuration-cache` to gradle.
  - Never run runServer.
  - Stop any runClient you start.
- **Commits** end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **Server safety:** common code and server-loaded mixins never reference `net.minecraft.client.*`, `dev.rocketify.plume.client.*` or `ClientConfig`.
- **Server values on the client** are read only through `config/SyncedServerValues`.
- **No per-frame or per-tick allocation** in steady state on render and tick paths.
- **Pure helpers:** the maths for every new behaviour is a pure static helper with JUnit tests.
- **Bend values:**
  - Speed band: 30 m/s gives 0 and 100 m/s gives 1, with smoothstep between.
  - Cluster scale: `1/√n`, where n is the cluster's engine-equivalents and a single engine is 1.
  - `bendMaxAngleDeg`: default 60, range 0–80.
  - `plumeBend`: default true.
  - Bend start: `max(0.7, end of last emitted diamond cell)` as a fraction of length.
  - Easing τ: 0.25 s.
  - Teleport guard: speed above 1000 m/s counts as 0.
- **Network:**
  - New payload ID `rocketify_plume:select_style`, sent client to server, on the existing optional registrar.
  - The client sends only if `connection.hasChannel(...)`.
  - `server_values_v2` is unchanged.
- **Picker order:** Plasma, Traditional, RCS, Ion, Vent, None (enum order), wrapping around.

## Review Focus

1. **A plume flying straight along its axis at high speed.** Expect no bend: the perpendicular component is about 0. Test: Task 2 `axialMotionDoesNotBend`.
2. **The first tick of a fresh or re-formed cluster, and teleports.** Expect no spike. Tests: Task 2 `freshClusterHasNoBend` and `teleportIgnored`.
3. **A hit plume.** Expect the splash to stay at the straight-ray cut and the bend to be zeroed. Test: Task 3 `hitPlumeIsStraight`.
4. **Alt+scroll with the tool not in the main hand, or Alt not held.** Expect the hotbar to scroll normally. Test: Task 5 pure decision `PickerInput.consume(...)`.
5. **A 0.3.0 client on a server without the payload.** Expect no disconnect and no send. Test: Task 4 code path guarded by `hasChannel`, checked in review.

---

### Task 1: Bend maths

**Files:**
- Modify: `src/main/java/dev/rocketify/plume/math/PlumeMath.java`
- Test: `src/test/java/dev/rocketify/plume/math/PlumeMathTest.java`

**Interfaces:**
- Produces:
  - `PlumeMath.BEND_SPEED_MIN = 30`, `BEND_SPEED_MAX = 100`, `BEND_TAIL_START = 0.7`.
  - `double bendStrength(double perpSpeed, double engineEquivalent)`: smoothstep(30, 100) × `1/√max(1, n)`; 0 for NaN.
  - `double bendWeight(double t, double startT)`: 0 for `t ≤ startT`. Rises to 1 at `t = 1`, monotonic, with zero slope at `startT`. Use `u²` where `u = (t − startT)/(1 − startT)`; this gives zero slope and is tip-weighted.
  - `double bendTipOffset(double length, double startT, double angleRad)`: the lateral offset at t = 1. It is chosen so the tangent at the tip is `angleRad`. For `w = u²`, `offset(t) = A·u²` with `A = L·(1 − startT)·tan(angle)/2`.
  - `double bendStartT(double lastDiamondEndT)`: `max(0.7, lastDiamondEndT)`, clamped to ≤ 0.95.

- [ ] **Step 1: Write the failing tests.**
  - `bendStrengthBand`:
    - `bendStrength(30, 1) == 0`
    - `bendStrength(100, 1) == 1`
    - `bendStrength(200, 1) == 1`
    - `bendStrength(65, 1) == 0.5` (±1e-9)
    - `bendStrength(20, 1) == 0`
  - `bendStrengthClusterScale`: `bendStrength(100, 4) == 0.5`, and `bendStrength(100, 0.5) == 1` (n floors at 1).
  - `bendStrengthNaN`: `bendStrength(NaN, 1) == 0`.
  - `bendWeightShape`:
    - 0 at `startT` and below;
    - 1 at t = 1;
    - monotonic over 100 samples;
    - finite-difference slope at `startT + 1e-6` is below 1e-3.
  - `bendTipAngle`: for L = 20, startT = 0.7, angle = 60°, the finite-difference slope of `A·u²` against axial distance at t = 1 equals `tan 60°` (±1e-6).
  - `bendStartTFloor`: `bendStartT(0.4) == 0.7`, `bendStartT(0.8) == 0.8` and `bendStartT(0.99) == 0.95`.
- [ ] **Step 2:** Run `./gradlew test --tests '*PlumeMathTest' --no-configuration-cache`. Expected: FAIL (compile).
- [ ] **Step 3: Implement** the functions in `PlumeMath`.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5: Commit** `feat: plume bend maths`.

---

### Task 2: Cluster bend target

**Files:**
- Modify:
  - `client/cluster/PlumeCluster.java`
  - `client/cluster/PlumeRegistry.java`
  - `config/ClientConfig.java` (`PLUME_BEND`, `BEND_MAX_ANGLE_DEG`)
- Test:
  - `client/cluster/PlumeRegistryTest.java`
  - `config/ConfigRangeTest.java`

**Interfaces:**
- Consumes: Task 1 `bendStrength`.
- Produces on `PlumeCluster`:
  - `double bendTx, bendTy, bendTz`: the world-space target bend vector, refreshed each tick in `refresh()`. Its direction is opposite the velocity component perpendicular to the world axis, and its magnitude is `bendStrength(|v⊥|, engineEquivalent)`.
  - `float bendX, bendY, bendZ`: the world-space drawn bend, eased by the renderer (Task 3). Like `drawnLength`, it is kept out of `reset()`. It is carried by `inheritDrawnState` and cleared by `resetDrawn()`.
- Velocity is `(c − prevC)·20`. Rules:
  - A cluster on its first sample, where prev equals current, gives zero velocity.
  - Speed above 1000 m/s gives a zero target.
- No allocation.

- [ ] **Step 1: Write the failing tests** in `PlumeRegistryTest`, using `FakeSource`/`FakeFrame` world positions.
  - `sidewaysMotionBends`: axis −Y, source moves +X by 5 m per tick (100 m/s). After the tick, `bendTx ≈ −1`, `bendTy ≈ 0`, `bendTz ≈ 0`.
  - `axialMotionDoesNotBend`: axis −Y, source moves −Y by 5 m per tick. The bend target magnitude is below 1e-9.
  - `slowMotionDoesNotBend`: 1 m per tick (20 m/s) sideways gives a zero target.
  - `freshClusterHasNoBend`: the first tick after a source appears gives a zero target.
  - `teleportIgnored`: a 100 m jump in one tick gives a zero target.
  - `clusterBendsLess`: 4 coincident sources moving 5 m per tick sideways give target magnitude 0.5.
  - `drawnBendInherited`: set `bendX = 0.3` on a cluster, force a rebuild with the same leader, and the result is still 0.3.
- [ ] **Step 2:** Add `ConfigRangeTest.bendConfig`: `plumeBend` default true; `bendMaxAngleDeg` default 60, range 0–80.
- [ ] **Step 3:** Run `./gradlew test --tests '*PlumeRegistryTest' --tests '*ConfigRangeTest' --no-configuration-cache`. Expected: FAIL.
- [ ] **Step 4: Implement.**
- [ ] **Step 5:** Run the same command. Expected: PASS.
- [ ] **Step 6: Commit** `feat: cluster bend target from sideways speed`.

---

### Task 3: Bent mesh and renderer

**Files:**
- Modify:
  - `client/render/PlumeShape.java`
  - `client/render/PlumeMeshBuilder.java`
  - `client/render/RocketifyPlumeRenderer.java`
  - `mixin/client/SafeBlockEntityRendererMixin.java`
- Test: `client/render/PlumeMeshBuilderTest.java`

**Interfaces:**
- Consumes:
  - Task 1 `bendWeight`, `bendTipOffset`, `bendStartT`.
  - Task 2 `bendT*` / `bend*` on `PlumeCluster`.
- Produces on `PlumeShape`:
  - `float bendX, bendZ`: the plume-local lateral unit direction × strength. Both are 0 when not bending.
  - `float bendAngleRad`: max angle × strength.
- In `PlumeMeshBuilder`:
  - Compute `startT` from the emitted diamond cells.
  - Offset every shell ring at fraction t by `bendTipOffset(L, startT, bendAngleRad)·bendWeight(t, startT)·(dirX, dirZ)`. Apply it to the body, streak and sheath shells, and therefore to `buildDepthHull` as well.
  - Diamonds whose centre is past `startT` get the same offset at their centre t.
  - If `shape.hit`, force the bend to 0.
- In `RocketifyPlumeRenderer`:
  - Ease `cluster.bend*` toward `bendT*` with `PlumeMath.ease`, τ = 0.25 s, using the same frame dt as `easeDrawn`.
  - Rotate the world bend vector into plume-local space with the same rotation used for the axis.
  - Drop the axial component, and fill the shape.
  - If `!PLUME_BEND`, or the angle is 0, the bend is 0.
- In `SafeBlockEntityRendererMixin`: when the leader cluster's drawn bend magnitude is > 0, inflate the bounding box by an extra `length·tan(bendMax)`. Otherwise leave the bound unchanged.

- [ ] **Step 1: Write the failing tests.**
  - `straightWhenNoBend`: with bend 0, positions are identical to the existing `build` output, byte for byte, against a run with the bend fields left at default.
  - `tipShiftsOppositeTravel`: with `bendX = 1`, `bendZ = 0` and angle 60°:
    - the last ring's centroid x is about `bendTipOffset(...)` and has the sign of `bendX`;
    - rings at t ≤ startT have centroid x of 0 (±1e-6).
  - `diamondsStayStraight`: with bend on, every diamond vertex is identical to the no-bend build when the diamond centre is ≤ startT.
  - `hitPlumeIsStraight`: with `hit = true` and bend on, positions equal the no-bend hit build.
  - `depthHullMatchesBentShell`: the bent depth hull positions equal the bent outer-shell positions from `build`.
- [ ] **Step 2:** Run `./gradlew test --tests '*PlumeMeshBuilderTest' --no-configuration-cache`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4:** Run `./gradlew test` (full suite) and `./gradlew runClient` to the main menu, then stop it. Expected: PASS, and no errors in the log.
- [ ] **Step 5: Commit** `feat: plume tail bends with sideways motion`.

---

### Task 4: Selected style component, payload, right-click and icon

**Files:**
- Create:
  - `registry/ModDataComponents.java`
  - `network/SelectStylePayload.java`
  - `src/main/resources/assets/rocketify_plume/textures/item/rocketify_plume.png`, moved with `git mv` from repo-root `rocketify.png`
- Modify:
  - `style/PlumeStyle.java` (codec and stream codec)
  - `RocketifyPlume.java` (register components)
  - `network/PlumeNetwork.java` (register `playToServer` on the existing optional registrar; handler)
  - `item/RocketifyPlumeItem.java`
  - `assets/rocketify_plume/models/item/rocketify_plume.json`
  - `assets/rocketify_plume/lang/en_us.json`
- Test: `style/StyleTest.java`

**Interfaces:**
- Produces:
  - `ModDataComponents.SELECTED_STYLE : DeferredHolder<DataComponentType<?>, DataComponentType<PlumeStyle>>`. It is persistent and network-synced, and the default when absent is PLASMA.
  - `PlumeStyle.CODEC` (by lowercase name) and `PlumeStyle.STREAM_CODEC` (by ordinal).
  - `PlumeStyle.cycle(PlumeStyle s, int steps)`: wraps in either direction.
  - `RocketifyPlumeItem.selectedStyle(ItemStack)`.
  - `SelectStylePayload(PlumeStyle style)` with ID `rocketify_plume:select_style`. The server handler sets the component on the main-hand stack only if that stack is the tool.
  - `PlumeNetwork.sendSelectStyle(PlumeStyle)`: client-callable, client-safe placement. Sends only when `connection.hasChannel(SelectStylePayload.TYPE)`.
- `useOn`:
  - Applies `selectedStyle(ctx.getItemInHand())` to the controller BE in place of `next()`/`prev()`.
  - Keeps the controller redirect, the override-off message and the action-bar confirmation.
  - Adds a tooltip line with lang key `item.rocketify_plume.rocketify_plume.tooltip`: "Alt + scroll to choose a style; right-click a thruster to apply".
- Item model: layer0 is `rocketify_plume:item/rocketify_plume`.

- [ ] **Step 1: Write the failing tests** in `StyleTest`.
  - `cycleWraps`:
    - `cycle(PLASMA, -1) == NONE`
    - `cycle(NONE, 1) == PLASMA`
    - `cycle(RCS, 2) == VENT`
  - `codecRoundTrip`: each style encodes and decodes through `CODEC` (JsonOps) unchanged.
- [ ] **Step 2:** Run `./gradlew test --tests '*StyleTest' --no-configuration-cache`. Expected: FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4:** Run the full test suite, then `runClient` to the menu. Check in the log that the payload registers and there are no errors. Stop runClient.
- [ ] **Step 5: Commit** `feat: selected style on the tool, applied on right-click, new icon`.

---

### Task 5: Alt+scroll picker and overlay

**Files:**
- Create:
  - `client/picker/PickerInput.java` (pure decision)
  - `client/picker/StylePickerOverlay.java`
- Modify: `client/RocketifyPlumeClient.java` (scroll listener; `RegisterGuiLayersEvent` on the mod bus, `registerAbove(VanillaGuiLayers.HOTBAR, ...)`)
- Test: `client/picker/PickerInputTest.java`

**Interfaces:**
- Consumes: Task 4 `selectedStyle`, `cycle`, `sendSelectStyle`.
- Produces:
  - `PickerInput.consume(boolean holdingTool, boolean altDown, double scrollDelta) -> int steps`:
    - 0 means do not consume.
    - Otherwise returns `-sign(scrollDelta)` (scroll down moves to the next style) and the event is cancelled.
  - The scroll listener, on `InputEvent.MouseScrollingEvent`. When `steps != 0`:
    - set the component client-side for instant feedback;
    - send the payload;
    - cancel the event.

    Alt is detected with `InputConstants.isKeyDown` on `GLFW_KEY_LEFT_ALT` or `GLFW_KEY_RIGHT_ALT`. It is not a keymapping.
  - The overlay:
    - draws nothing unless the tool is in the main hand and no screen is open;
    - otherwise draws a centred label of the selected style name in its colour, above the hotbar and the held-item name;
    - with Alt down, draws a horizontal strip of all six names: selected bright and boxed, the others dimmed (Create-like).
  - Colours:
    - from `StyleTable.of(style).bodyArgb()`, with RGB lifted to a minimum luminance so it stays readable;
    - None is 0xAAAAAA;
    - the colour helper is pure and lives in `PickerInput`, as `labelColor(int argb)`.

- [ ] **Step 1: Write the failing tests.**
  - `noToolNoConsume`: `consume(false, true, 1) == 0`.
  - `noAltNoConsume`: `consume(true, false, 1) == 0`.
  - `scrollDownNext`: `consume(true, true, -1) == 1`.
  - `scrollUpPrev`: `consume(true, true, 1) == -1`.
  - `zeroDelta`: `consume(true, true, 0) == 0`.
  - `labelColorReadable`: for every style's `bodyArgb`, the relative luminance of `labelColor` is ≥ 0.35, and its alpha is 0xFF.
- [ ] **Step 2:** Run `./gradlew test --tests '*PickerInputTest' --no-configuration-cache`. Expected: FAIL.
- [ ] **Step 3: Implement.** No allocation per frame in the overlay: cache the `Component`s per style.
- [ ] **Step 4:** Run the full test suite, then `runClient` to the menu with no errors. Stop runClient.
- [ ] **Step 5: Commit** `feat: Alt+scroll style picker overlay`.

---

### Task 6: Docs and release build

**Files:**
- Modify: `README.md`
- Create: `docs/superpowers/release-checklist-0.3.0.md`

- [ ] **Step 1: README.**
  - Plume bend: what it does, the 30–100 m/s band, 1/√n for clusters, `plumeBend` and `bendMaxAngleDeg`, and that hit plumes stay straight.
  - The tool section: Alt+scroll picker, right-click applies, the new icon.
  - Config tables: add the two new keys, copied from `ClientConfig`.
- [ ] **Step 2: Checklist.** Turn spec §7 into checkboxes. Carry over the still-open lines from `release-checklist-0.2.0.md`.
- [ ] **Step 3: Build.** Run `./gradlew clean test build --no-configuration-cache`. Expected: all tests pass and `build/libs/rocketify-plume-0.3.0.jar` exists. Then run `runClient` to the menu with no errors, and stop it.
- [ ] **Step 4: Commit** `docs: v0.3.0 README and release checklist`.
