# Rocketify Plume Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a NeoForge 1.21.1 mod that replaces Create Propulsion: Simulated's thruster plumes with a cheap, Iris/Solas-compatible mesh rocket plume. The plume has mach diamonds, engine clustering and collision splash. NewtonThree gets an option to scale its push cone from it.

**Architecture:**
- A mixin cancels CPS's `ThrusterPlumeRenderer.render` (client) and `emitResolvedParticles` (server) when the override is on, and draws our own mesh from inside CPS's block entity renderers. That way Sable's sublevel transform and vector gimbal come for free.
- The mesh goes through custom `RenderType`s built from vanilla shader shards, so Iris redirects them to shaderpack programs.
- All maths (length, profile, diamonds, clustering, splash, ray budget) lives in pure, unit-tested classes. Minecraft-facing code is thin adapters.

**Tech Stack:** Java 21, NeoForge 21.1.238 (ModDevGradle 2.0.148, Parchment 2024.11.17), Mixin + MixinExtras, CPS 1.1.5, Sable 2.0.6, Create 6.0.10, Iris 1.8.14-beta.1 / Sodium 0.8.12 (optional), JUnit 5.

**Spec:** `docs/superpowers/specs/2026-11-30-rocketify-plume-design.md`. Read it before any task. Section numbers below (§n) refer to it.

## Global Constraints

- Project root: `E:\IntelliJ\Rocketify-Your-Plume`. Package `dev.rocketify.plume`.
- Mod metadata:
  - mod id `rocketify_plume`, display name `Rocketify Plume`;
  - version `0.1.0`, jar `rocketify-plume-0.1.0.jar` (`base.archivesName = 'rocketify-plume'`);
  - author `itsRobby8158`, license `MIT`.
- Minecraft `[1.21.1]`. Compile against NeoForge `21.1.238`; `neo_version_range=[21.1.234,)`.
- Required dependencies: `createpropulsion [1.1.5,)`, `sable [2.0.6,)`, `create [6.0.6,)`. Optional: `iris`, `sodium`, `newtonthree`.
- The mod is installed on both sides. Visual code lives only under `dev.rocketify.plume.client` and is never class-loaded on a dedicated server.
- Iris classes are touched only inside `dev.rocketify.plume.compat.IrisCompat`, behind `ModList.get().isLoaded("iris")`.
- No particles. No per-frame allocations in render paths: reuse scratch arrays and objects.
- Plume length range is 1–200. Defaults: min 4, max 20.
- Base nozzle radius is 0.4 m (0.8 m width), peaking at 2× at t = 1/3.
- The CPS colour inputs (dye, fluid tint, particle type, creative PlumeType) are ignored.
- **Deviation from §10, decided while planning:** `clusterLengthGain` moves to the **server** config. `RocketifyPlumeApi.plumeLength` runs on the server and needs it, and the server config syncs to clients.
- Write all code fresh. NewtonThree is GPL; this repo is MIT. Reuse ideas from NewtonThree, not text.
- Commit after every task with a conventional message ending in `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- Run Gradle from the project root: `./gradlew <task>` (Git Bash) or `.\gradlew.bat <task>` (PowerShell).

## Review Focus

1. **A thruster on a moving or rotating sublevel.** The plume must stay glued to the nozzle. The splash must sit on the hit surface even though rays are cast in world space. Covered in Task 10 by `PlumeCollisionMathTest.normalBackToLocal`.
2. **Thruster removed or chunk unloaded while it is part of a cluster.** The leader must hand over and no stale plume may draw. Covered in Task 9 by `PlumeRegistryTest.prunesDeadSources` and `leaderReassignedWhenLeaderDies`.
3. **Fading out (power below level 1) and power 0.** The plume shrinks smoothly to nothing, and an idle thruster costs nothing: no registry entry, no rays. Covered in Task 2 by `lengthShrinksBelowLevelOne` / `zeroPowerZeroLength`, and in Task 9 by `inactiveSourceNotClustered`.
4. **Bad config values (`minPlumeLength > maxPlumeLength`, max = 200).** No crash and no inverted plume. Covered in Task 2 by `swapsMinMax` and `maxLength200`.
5. **The override toggled at runtime with `/config` or a file reload.** CPS visuals return with no relog, and Rocketify state clears. Covered in Task 9 by `PlumeRegistryTest.clearEmptiesEverything`, plus the in-game checklist in Task 12.

---

## File Structure

```
build.gradle, settings.gradle, gradle.properties, gradlew(.bat), gradle/wrapper/*, .gitignore, LICENSE, README.md
libs/compile/   iris-neoforge-1.8.14-beta.1+mc1.21.1.jar, sodium-neoforge-0.8.12+mc1.21.1.jar   (compileOnly, from Copycats-Shaders/libs)
libs/runtime/   iris + sodium full jars from the modpack mods folder                     (localRuntime, dev client only)
tools/gen_textures.py                                   one-off PNG generator (stdlib only)
src/main/java/dev/rocketify/plume/
  RocketifyPlume.java                 @Mod entry: configs, registries, client bootstrap
  config/ServerConfig.java            synced SERVER config (override, min/max length, clusterLengthGain)
  config/ClientConfig.java            CLIENT config + RenderMode enum
  style/PlumeStyle.java               enum of 5 styles + cycling + id
  style/ThrusterKind.java             exact-class thruster kinds -> default style
  style/StyleParams.java              record of per-style look/size parameters
  style/StyleTable.java               PlumeStyle -> StyleParams
  style/RocketifyStyleHolder.java     duck interface implemented by the BE mixin
  style/ThrusterStyles.java           kindOf(be), effectiveStyle(be)
  math/PlumeMath.java                 pure maths: length, profile, diamonds, splash, cone angle
  item/RocketifyPlumeItem.java        right-click cycling
  registry/ModItems.java              DeferredRegister items + creative tab
  api/RocketifyPlumeApi.java          stable server-side API for NewtonThree
  compat/IrisCompat.java              guarded Iris calls
  client/PlumeActivity.java           active check + visual power for a BE
  client/cluster/PlumeSource.java     interface the registry clusters over
  client/cluster/ThrusterPlumeSource.java  BE adapter for PlumeSource
  client/cluster/ClusterBuilder.java  pure union-find
  client/cluster/PlumeCluster.java    merged cluster params (mutable, reused)
  client/cluster/PlumeRegistry.java   tracks sources, rebuilds clusters, leader lookup
  client/collision/RayBudget.java     pure per-tick ray budget + phase scheduling
  client/collision/PlumeCollision.java raycasts per cluster, cached cut + normal
  client/render/PlumeVertexSink.java  vertex output interface (test-friendly)
  client/render/PlumeShape.java       mutable per-draw shape description
  client/render/Lod.java              enum NEAR/MID/FAR with ring/segment counts
  client/render/PlumeMeshBuilder.java shells, diamonds, splash -> sink
  client/render/PlumeRenderTypes.java RenderType per RenderMode
  client/render/RocketifyPlumeRenderer.java  entry point called from the CPS hook
  mixin/AbstractThrusterBlockEntityMixin.java  style NBT, client registry tick, particle cancel
  mixin/client/ThrusterPlumeRendererMixin.java cancel + redirect CPS render
  mixin/client/SafeBlockEntityRendererMixin.java  inflate render bbox
src/main/resources/
  rocketify_plume.mixins.json
  assets/rocketify_plume/lang/en_us.json
  assets/rocketify_plume/models/item/rocketify_plume.json
  assets/rocketify_plume/textures/plume/{streaks,cloud,glow}.png
src/main/templates/META-INF/neoforge.mods.toml
src/test/java/dev/rocketify/plume/...  (tests named per task)
```

NewtonThree changes (Task 11) are in `E:\IntelliJ\NewtonThree` on branch `feat/rocketify-cone`.

---

### Task 1: Project scaffold that builds and launches

**Files:**
- Create: everything in the root list above, plus `RocketifyPlume.java`, `neoforge.mods.toml`, `rocketify_plume.mixins.json` (empty mixin lists), `LICENSE` (MIT, "Copyright (c) 2026 itsRobby8158"), `README.md` (one paragraph plus build command).
- Copy from `E:\IntelliJ\NewtonThree`: `gradlew`, `gradlew.bat`, `gradle/wrapper/*`, `settings.gradle`, `.gitignore`. Use `build.gradle` and `gradle.properties` as the template.
- Test: `src/test/java/dev/rocketify/plume/SmokeTest.java`

**Interfaces:**
- Produces: `RocketifyPlume.MOD_ID = "rocketify_plume"`, and a `RocketifyPlume(IEventBus modBus, ModContainer container)` constructor that later tasks extend.

- [ ] **Step 1:** Write `gradle.properties`.
  - Copy NewtonThree's file, then change: `neo_version=21.1.238`, `neo_version_range=[21.1.234,)`, `mod_id=rocketify_plume`, `mod_name=Rocketify Plume`, `mod_license=MIT`, `mod_authors=itsRobby8158`, `mod_version=0.1.0`, `mod_group_id=dev.rocketify.plume`.
  - Keep `create_version`, `ponder_version`, `flywheel_version`, `sable_version`, `sable_companion_version`, `bundled_version` and `cps_version` unchanged.
- [ ] **Step 2:** Write `build.gradle` from NewtonThree's. Changes:
  - `base { archivesName = 'rocketify-plume' }`.
  - `compileOnly fileTree(dir: 'libs/compile', include: '*.jar')`.
  - `localRuntime fileTree(dir: 'libs/runtime', include: '*.jar')`.
  - Keep all CPS, Sable, Create, Ponder and runtime-stack dependencies and repositories.
  - Keep MixinExtras and JUnit.
  - Update the `generateModMetadata` description in the template accordingly.
- [ ] **Step 3:** Copy the jars.
  - Into `libs/compile/`: `iris-neoforge-1.8.14-beta.1+mc1.21.1.jar` and `sodium-neoforge-0.8.12+mc1.21.1.jar` from `E:\IntelliJ\Copycats-Shaders\libs`.
  - Into `libs/runtime/`: the same two names from `E:\curseforge\minecraft\Instances\Aeronautics Make It Real\mods`.
  - If the dev client later fails to start with Iris, delete `libs/runtime/*` and note it in the README. Testing with shaders then happens in the modpack instead.
- [ ] **Step 4:** Write `neoforge.mods.toml`.
  - Use NewtonThree's template with its comments stripped.
  - Description: "Rocket-engine plumes for Create Propulsion: Simulated thrusters, built for shaderpacks."
  - Required: neoforge, minecraft, createpropulsion `[1.1.5,)`, sable `[2.0.6,)`, create `[6.0.6,)`.
  - Optional (`type="optional"`): `iris`, `sodium`, `newtonthree`, all `ordering="AFTER"`.
  - `[[mixins]] config="rocketify_plume.mixins.json"`.
- [ ] **Step 5:** Write the failing test: `SmokeTest.modIdIsStable()` asserts `RocketifyPlume.MOD_ID.equals("rocketify_plume")`.
- [ ] **Step 6:** Run `./gradlew test`. Expected: FAIL, because `RocketifyPlume` does not exist.
- [ ] **Step 7:** Implement `RocketifyPlume` with `@Mod(MOD_ID)` and an empty constructor body (registrations come in later tasks). Mixin config: package `dev.rocketify.plume.mixin`, `"mixins": []`, `"client": []`, `compatibilityLevel JAVA_21`, `injectors.defaultRequire 1`.
- [ ] **Step 8:** Run `./gradlew test build`. Expected: BUILD SUCCESSFUL, and `build/libs/rocketify-plume-0.1.0.jar` exists.
- [ ] **Step 9:** Run `./gradlew runClient --no-configuration-cache` and open the Mods screen. Expected: "Rocketify Plume 0.1.0 by itsRobby8158" is listed, and CPS loads. Close the client.
- [ ] **Step 10:** Commit: `build: scaffold Rocketify Plume project`.

---

### Task 2: PlumeMath (all pure maths)

**Files:**
- Create: `src/main/java/dev/rocketify/plume/math/PlumeMath.java`
- Test: `src/test/java/dev/rocketify/plume/math/PlumeMathTest.java`

**Interfaces:**
- Produces (all `public static`, `double` unless noted):
  - `lengthFor(double n, double min, double max)`.
    - `n` is normalized thrust in [0,1]. Swap if min > max, then clamp both to [1,200].
    - For n ≥ 1/15: `min + (max−min)·(n − 1/15)/(14/15)`.
    - For 0 < n < 1/15: `min·n·15`, a linear shrink to 0.
    - For n ≤ 0: `0`.
  - `engineEquivalent(int width)`: returns `width*width`, with width clamped to ≥ 1.
  - `clusterLengthFactor(double engineEquivalent, double gain)`: `1 + gain·log2(max(1, N))`.
  - `diamondProfile(double t)`: returns the radius multiplier f(t), with f(0)=1, f(1/3)=2, f(1)=1, using smoothstep halves (code below).
  - `wideningProfile(double t, double endScale)`: `1 + (endScale−1)·smoothstep(0,1,t)`.
  - `splashRadius(double radiusAtHit, double remaining, double spread, double maxRadius)`: `clamp(radiusAtHit + remaining·spread, radiusAtHit, maxRadius)`.
  - `int diamonds(double length, double baseRadius, int maxDiamonds, double[] outT, double[] outScale)`. Placement:
    - the first diamond at t = 0.12;
    - next centre = previous + 0.9·(2·baseRadius·diamondProfile(t))·1.08^i / length;
    - scale = 0.88^i;
    - stop at t > 0.92, at `maxDiamonds`, or when the arrays are full;
    - returns the count.
  - `coneHalfAngleDeg(double maxRadius, double length)`: `toDegrees(atan2(maxRadius, max(length, 1e-6)))`.

```java
static double smoothstep(double a, double b, double x) { double t = clamp((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t); }
public static double diamondProfile(double t) {
    t = clamp(t, 0, 1);
    return t <= 1.0 / 3 ? 1 + smoothstep(0, 1.0 / 3, t) : 2 - smoothstep(1.0 / 3, 1, t);
}
```

- [ ] **Step 1:** Write the failing tests (tolerance 1e-9 unless stated):

```java
@Test void levelOneIsMin()        { assertEquals(4,  PlumeMath.lengthFor(1.0/15, 4, 20), 1e-9); }
@Test void levelFifteenIsMax()    { assertEquals(20, PlumeMath.lengthFor(1.0, 4, 20), 1e-9); }
@Test void levelEightIsMid()      { assertEquals(12, PlumeMath.lengthFor(8.0/15, 4, 20), 1e-9); }
@Test void lengthShrinksBelowLevelOne() { assertEquals(2, PlumeMath.lengthFor(0.5/15, 4, 20), 1e-9); }
@Test void zeroPowerZeroLength()  { assertEquals(0, PlumeMath.lengthFor(0, 4, 20), 1e-9); }
@Test void swapsMinMax()          { assertEquals(20, PlumeMath.lengthFor(1.0, 20, 4), 1e-9); assertEquals(4, PlumeMath.lengthFor(1.0/15, 20, 4), 1e-9); }
@Test void maxLength200()         { assertEquals(200, PlumeMath.lengthFor(1.0, 4, 500), 1e-9); }
@Test void multiblockLength()     { assertEquals(29.5098, 20 * PlumeMath.clusterLengthFactor(PlumeMath.engineEquivalent(3), 0.15), 1e-3); }
@Test void singleEngineNoGain()   { assertEquals(1, PlumeMath.clusterLengthFactor(1, 0.15), 1e-9); }
@Test void profileEndpoints()     { assertEquals(1, PlumeMath.diamondProfile(0), 1e-9); assertEquals(2, PlumeMath.diamondProfile(1.0/3), 1e-9); assertEquals(1, PlumeMath.diamondProfile(1), 1e-9); }
@Test void wideningEnds()         { assertEquals(1, PlumeMath.wideningProfile(0, 2), 1e-9); assertEquals(2, PlumeMath.wideningProfile(1, 2), 1e-9); }
@Test void splashClamped()        { assertEquals(12, PlumeMath.splashRadius(0.8, 100, 0.35, 12), 1e-9); assertEquals(0.8 + 3.5, PlumeMath.splashRadius(0.8, 10, 0.35, 12), 1e-9); }
@Test void diamondsMonotonicAndCapped() {
    double[] t = new double[16], s = new double[16];
    int n = PlumeMath.diamonds(20, 0.4, 8, t, s);
    assertTrue(n >= 3 && n <= 8);
    assertEquals(0.12, t[0], 1e-9); assertEquals(1, s[0], 1e-9);
    for (int i = 1; i < n; i++) { assertTrue(t[i] > t[i-1]); assertTrue(s[i] < s[i-1]); assertTrue(t[i] <= 0.92); }
    assertEquals(2, PlumeMath.diamonds(200, 0.4, 2, t, s));
}
@Test void coneAngle() { assertEquals(45, PlumeMath.coneHalfAngleDeg(10, 10), 1e-9); }
```

- [ ] **Step 2:** Run `./gradlew test --tests '*PlumeMathTest'`. Expected: FAIL (does not compile).
- [ ] **Step 3:** Implement `PlumeMath` (final class, private constructor) with the signatures above.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat: plume maths (length, profiles, diamonds, splash)`.

---

### Task 3: Styles, kinds and configs

**Files:**
- Create: `style/PlumeStyle.java`, `style/ThrusterKind.java`, `style/StyleParams.java`, `style/StyleTable.java`, `config/ServerConfig.java`, `config/ClientConfig.java`
- Modify: `RocketifyPlume.java` (register configs)
- Test: `src/test/java/dev/rocketify/plume/style/StyleTest.java`

**Interfaces:**
- Produces:
  - `enum PlumeStyle { PLASMA, TRADITIONAL, RCS, ION, VENT }`, in exactly this order, with:
    - `PlumeStyle next()`, `PlumeStyle prev()` (both wrap);
    - `byte id()` (the ordinal);
    - `static PlumeStyle byId(int id)` (out of range → `PLASMA`);
    - `String langKey()` = `"rocketify_plume.style." + name().toLowerCase(Locale.ROOT)`.
  - `enum ThrusterKind { ION, SOLID, OTHER }` with `PlumeStyle defaultStyle()`: ION→ION, SOLID→TRADITIONAL, OTHER→PLASMA.
  - `enum ProfileKind { DIAMOND_WAIST, WIDENING }`.
  - `record StyleParams(float widthMul, float lengthMul, ProfileKind profile, float endScale, boolean diamonds, int coreArgb, int bodyArgb, int sheathArgb, int diamondArgb, int fringeArgb, float bodyAlpha, float scrollSpeed, boolean cloudTexture)`.
  - `StyleTable.of(PlumeStyle) -> StyleParams`, and `double StyleTable.peakRadiusFactor(StyleParams)`: 2.0 for DIAMOND_WAIST, otherwise `endScale`.
  - `ServerConfig.SPEC`, with:
    - `OVERRIDE_CPS_PLUMES` (bool, true);
    - `MIN_PLUME_LENGTH` (4.0, 1–200);
    - `MAX_PLUME_LENGTH` (20.0, 1–200);
    - `CLUSTER_LENGTH_GAIN` (0.15, 0–2).
  - `ClientConfig.SPEC`: `RENDER_MODE` (enum `RenderMode { BEACON, EYES, LIGHTNING }`, BEACON) plus every other client key in §10 with its default. Ranges:

    | Key | Range |
    | --- | --- |
    | `maxRenderDistance` | 16–1024 |
    | `lodNear` | 8–512 |
    | `lodFar` | 16–1024 |
    | `maxDiamonds` | 0–32 |
    | `brightness` | 0–4 |
    | `clusterRadius` | 0.25–8 |
    | `clusterMaxAngleDeg` | 0–90 |
    | `clusterWidthScale` | 0.1–4 |
    | `clusterRebuildTicks` | 1–100 |
    | `collisionRaysPerSecond` | 0–20 (0 = no collision) |
    | `maxRaysPerTick` | 0–4096 |
    | `splashSpread` | 0–2 |
    | `splashMaxRadius` | 0–64 |

- Starting values for `StyleTable` (to be tuned in game):

  | Style | widthMul | lengthMul | profile | endScale | diamonds | core | body | sheath | diamond | fringe | bodyAlpha | scroll | cloud |
  |---|---|---|---|---|---|---|---|---|---|---|---|---|---|
  | PLASMA | 1 | 1 | DIAMOND_WAIST | 1 | yes | 0xFFE8F0FF | 0xFF6FA8FF | 0xFF3050C0 | 0xFFFFFFFF | 0xFFFF9A3C | 0.75 | 1.0 | no |
  | TRADITIONAL | 1 | 1 | DIAMOND_WAIST | 1 | yes | 0xFFFFF4D8 | 0xFFFF8A2A | 0xFFB0401A | 0xFFFFF6C8 | 0xFFFF7A1A | 0.8 | 1.0 | no |
  | RCS | 0.5 | 0.5 | DIAMOND_WAIST | 1 | yes | 0xFFFFFFFF | 0xFFF2F4FF | 0xFFC8CCD8 | 0xFFFFFFFF | 0xFFDDE4FF | 0.7 | 1.4 | no |
  | ION | 0.6 | 0.7 | WIDENING | 2.0 | no | 0xFFEAF2FF | 0xFF9EC4FF | 0xFF6C8CD0 | — | — | 0.35 | 0.8 | no |
  | VENT | 1 | 1 | WIDENING | 2.5 | no | 0xFFF4F4F4 | 0xFFE6E6E6 | 0xFFCCCCCC | — | — | 0.45 | 0.4 | yes |

- [ ] **Step 1:** Write the failing tests:
  - `cycleForwardWraps`: PLASMA.next()==TRADITIONAL, VENT.next()==PLASMA.
  - `cycleBackwardWraps`: PLASMA.prev()==VENT.
  - `byIdRoundTrip`: for every style, `byId(s.id())==s`, and `byId(99)==PLASMA`.
  - `defaultStyles`: ION→ION, SOLID→TRADITIONAL, OTHER→PLASMA.
  - `rcsIsHalfSize`: `StyleTable.of(RCS).widthMul()==0.5f && lengthMul()==0.5f`.
  - `onlyDiamondStylesHaveDiamonds`: PLASMA, TRADITIONAL and RCS do; ION and VENT don't.
  - `peakFactor`: PLASMA → 2.0, VENT → 2.5.
- [ ] **Step 2:** Run `./gradlew test --tests '*StyleTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement the classes above.
  - In `RocketifyPlume`: `container.registerConfig(ModConfig.Type.SERVER, ServerConfig.SPEC)` and `container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC)`.
  - Every config key gets a `.comment(...)` with the §10 meaning.
- [ ] **Step 4:** Run `./gradlew test`. Expected: PASS.
- [ ] **Step 5:** Commit: `feat: plume styles, style table and configs`.

---

### Task 4: Per-thruster style storage and the Rocketify Plume item

**Files:**
- Create: `style/RocketifyStyleHolder.java`, `style/ThrusterStyles.java`, `item/RocketifyPlumeItem.java`, `registry/ModItems.java`, `mixin/AbstractThrusterBlockEntityMixin.java`, `assets/rocketify_plume/lang/en_us.json`, `assets/rocketify_plume/models/item/rocketify_plume.json`
- Modify: `RocketifyPlume.java`, `rocketify_plume.mixins.json` (add `AbstractThrusterBlockEntityMixin` to `"mixins"`)

**Interfaces:**
- Consumes: `PlumeStyle`, `ThrusterKind`, `ServerConfig.OVERRIDE_CPS_PLUMES`.
- Produces:
  - `interface RocketifyStyleHolder`:
    - `@Nullable PlumeStyle rocketify$explicitStyle()`;
    - `void rocketify$setStyle(PlumeStyle style)`.
  - `ThrusterStyles.kindOf(AbstractThrusterBlockEntity be) -> ThrusterKind`. Uses **exact class** checks: `be.getClass() == IonThrusterBlockEntity.class || be.getClass() == VectorThrusterBlockEntity.class` → ION; `be instanceof SolidFuelThrusterBlockEntity` → SOLID; everything else → OTHER.
  - `ThrusterStyles.effectiveStyle(AbstractThrusterBlockEntity be) -> PlumeStyle`: the explicit style, or `kindOf(be).defaultStyle()`.
  - `ModItems.ROCKETIFY_PLUME` (`DeferredItem<RocketifyPlumeItem>`), and `ModItems.register(IEventBus)`, which also registers the creative tab `rocketify_plume:main`.

- [ ] **Step 1: Mixin.** `@Mixin(value = AbstractThrusterBlockEntity.class, remap = false)`, implementing `RocketifyStyleHolder`:
  - Field `@Unique byte rocketify$style = -1`, where −1 means unset.
  - `@Inject(method="write", at=@At("TAIL"))`: when ≥ 0, `compound.putByte("RocketifyStyle", ...)`.
  - `@Inject(method="read", at=@At("TAIL"))`: when present, set it; otherwise −1.
  - Both inject into `write(CompoundTag, HolderLookup.Provider, boolean)` and `read(CompoundTag, HolderLookup.Provider, boolean)`, so saves and the client sync packet both carry it.
- [ ] **Step 2: Item.** Override `useOn(UseOnContext ctx)`:
  - On the client, return `InteractionResult.SUCCESS` (no logic).
  - On the server, resolve the BE at the clicked pos. If it is not an `AbstractThrusterBlockEntity`, return `PASS`.
  - If it is not the controller (`!be.isController()`), redirect to the BE at its `controllerPos`.
    - CPS keeps `controllerPos` in a `protected BlockPos` field that is null on the controller itself.
    - Expose it with a `@Accessor("controllerPos")` method `rocketify$controllerPos()` on a new `mixin/ThrusterControllerAccessor` interface, registered in `"mixins"`.
  - If `!OVERRIDE_CPS_PLUMES.get()`: action-bar message `rocketify_plume.message.override_off`, return `FAIL`.
  - Otherwise: the style becomes `player.isShiftKeyDown() ? current.prev() : current.next()`. Then `setChanged()`, `level.sendBlockUpdated(pos, state, state, 3)`, and an action-bar message `rocketify_plume.message.style` with the style's translated name.
- [ ] **Step 3: Assets.**
  - Item model: `{"parent":"minecraft:item/generated","textures":{"layer0":"minecraft:item/stick"}}`.
  - Lang keys:
    - `item.rocketify_plume.rocketify_plume` = "Rocketify Plume";
    - the five style names: "Plasma", "Traditional", "RCS", "Ion", "Vent";
    - `rocketify_plume.message.style` = "Plume style: %s";
    - `rocketify_plume.message.override_off` = "Rocketify override is off";
    - `itemGroup.rocketify_plume.main` = "Rocketify Plume".
- [ ] **Step 4:** Run `./gradlew build`. Expected: SUCCESS.
- [ ] **Step 5: In game** (`runClient`):
  - Place a CPS thruster and right-click it with the item 6 times. The action bar shows Traditional, RCS, Ion, Vent, Plasma, Traditional.
  - Shift-right-click shows Plasma.
  - Save, quit and reload: the next click continues from the saved style.
- [ ] **Step 6:** Commit: `feat: per-thruster plume style and Rocketify Plume item`.

---

### Task 5: Suppress CPS plumes and widen render culling

**Files:**
- Create: `mixin/client/ThrusterPlumeRendererMixin.java`, `mixin/client/SafeBlockEntityRendererMixin.java`, `client/render/RocketifyPlumeRenderer.java` (stub)
- Modify: `mixin/AbstractThrusterBlockEntityMixin.java`, `rocketify_plume.mixins.json` (add `"client": ["client.ThrusterPlumeRendererMixin", "client.SafeBlockEntityRendererMixin"]`)

**Interfaces:**
- Consumes: `ServerConfig.OVERRIDE_CPS_PLUMES`, `ServerConfig.MAX_PLUME_LENGTH`, `ServerConfig.CLUSTER_LENGTH_GAIN`.
- Produces: `RocketifyPlumeRenderer.render(AbstractThrusterBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer)`. It is a stub in this task, and Task 8 fills it in.

- [ ] **Step 1:** In `ThrusterPlumeRendererMixin` (`@Mixin(value = ThrusterPlumeRenderer.class, remap = false)`), inject at HEAD of `render(AbstractThrusterBlockEntity, float, PoseStack, MultiBufferSource)`, cancellable. When the override is on: call `RocketifyPlumeRenderer.render(...)`, then `ci.cancel()`.
- [ ] **Step 2:** In `AbstractThrusterBlockEntityMixin`, inject at HEAD of the private `emitResolvedParticles(Level, BlockPos, BlockState)`, cancellable. Cancel when the override is on.
- [ ] **Step 3:** In `SafeBlockEntityRendererMixin` (`@Mixin(value = SafeBlockEntityRenderer.class, remap = false)`), inject at RETURN of `getRenderBoundingBox(BlockEntity)`, cancellable with a return value.
  - Act only when the BE is an `AbstractThrusterBlockEntity` and the override is on.
  - Set the return value to `original.inflate(reach)`, where `reach = MAX_PLUME_LENGTH · (1 + CLUSTER_LENGTH_GAIN·log2(max(1, width²·4))) + ClientConfig.SPLASH_MAX_RADIUS + 2`. The ×4 leaves headroom for clustering; reaching the server config on the client is fine because it is synced.
  - CPS's bbox is cached by Create. If `getRenderBoundingBox` is cached and not re-evaluated, inject into `CachedRenderBBBlockEntity.getRenderBoundingBox()` at RETURN instead. Verify which one actually runs by checking that a 20-block plume is not culled when the thruster block leaves the screen in Task 8.
- [ ] **Step 4:** Run `./gradlew build`. Expected: SUCCESS, and no mixin apply errors in `runClient` logs (search for `rocketify_plume.mixins.json`).
- [ ] **Step 5: In game**, with a fuelled, powered thruster:
  - With the override true: no CPS particles and no CPS mesh plume.
  - Set `overrideCpsPlumes=false` in `saves/<world>/serverconfig/rocketify_plume-server.toml`. CPS particles return within a second, with no relog.
- [ ] **Step 6:** Commit: `feat: suppress CPS plume paths behind the override`.

---

### Task 6: Activity and visual power

**Files:**
- Create: `client/PlumeActivity.java`, `ThrusterPower.java` (common package `dev.rocketify.plume`; the server-side API in Task 11 uses it too)
- Test: none. These are one-line delegations to CPS accessors. They are covered by Task 8's in-game checks and by Review Focus 3 in Task 9.

**Interfaces:**
- Produces:
  - `PlumeActivity.isActive(AbstractThrusterBlockEntity be) -> boolean`:
    - `be.isController() && be.getUnobstructedBlocks() > 0 && (be.getPower() > 1e-5f || be.isFadingOut())`;
    - plus the fuel check by type:

      | Type | Check |
      | --- | --- |
      | `SolidFuelThrusterBlockEntity` | `getBurnTime() > 0 && validFuel()` |
      | `LiquidVectorThrusterBlockEntity` | `validFluid()` |
      | creative or creative vector | always true |
      | `IonThrusterBlockEntity` (including plain vector) | `getFuelAmountMb() > 0` |
      | `ThrusterBlockEntity` | `validFluid()` |
      | otherwise | `isVisuallyActive()` |

    - Check the subclasses in that order, because creative and liquid vector extend the ion type.
    - Creative `PlumeType` is ignored on purpose.
  - `ThrusterPower.visual(AbstractThrusterBlockEntity be) -> float`: `be.isFadingOut() ? be.getEffectiveThrottle() : be.getPower()`, clamped to [0,1].
    - It lives in the common package, so the server can call it.
    - Client code calls `ThrusterPower.visual` directly; there is no `PlumeActivity.visualPower`.

- [ ] **Step 1:** Implement both methods.
- [ ] **Step 2:** Run `./gradlew build`. Expected: SUCCESS.
- [ ] **Step 3:** Commit: `feat: plume activity check`.

---

### Task 7: Mesh builder (pure geometry to a sink)

**Files:**
- Create: `client/render/PlumeVertexSink.java`, `client/render/PlumeShape.java`, `client/render/Lod.java`, `client/render/PlumeMeshBuilder.java`
- Test: `src/test/java/dev/rocketify/plume/client/render/PlumeMeshBuilderTest.java`

**Interfaces:**
- Consumes: `PlumeMath`, `StyleParams`, `StyleTable`.
- Produces:
  - `interface PlumeVertexSink { void vertex(float x, float y, float z, int argb, float u, float v); }`. Quads are emitted as 4 consecutive vertices.
  - `enum Lod { NEAR(32,16), MID(16,10), FAR(8,6); final int rings, segments; static Lod forDistance(double d, double near, double far) }`.
  - `final class PlumeShape`: mutable, reused, public fields.
    - `StyleParams style`;
    - `float length` (full, before the cut), `float baseRadius` (radius at t=0, already including width/cluster multipliers);
    - `float cut` (≤ length; distance where geometry stops);
    - `boolean hit`, `float nx, ny, nz` (hit normal in plume-local space, where the plume runs along −Y from the origin);
    - `float splashRadius`, `float brightness`, `int seed`, `int maxDiamonds`;
    - `PlumeShape reset()`.
  - `PlumeMeshBuilder` (instance, owns its scratch arrays):
    - `int build(PlumeShape s, Lod lod, float timeSeconds, PlumeVertexSink sink)` returns the vertices written;
    - `static int maxVertices(Lod lod, int maxDiamonds)` returns the upper bound.

**Geometry contract** (local space; the plume axis is −Y from the origin; the renderer rotates −Y onto the exhaust direction):
- **Rings.** Ring k sits at `y = −cut·k/(rings−1)`. Its radius is `baseRadius · profile(t)`, with t = |y|/length.
  - `profile` is `diamondProfile` for DIAMOND_WAIST, otherwise `wideningProfile(t, endScale)`.
  - The radius is multiplied by `(1 − 0.08·pinch(t))`, where `pinch` is 1 at each diamond centre and falls off linearly to 0 within ±0.35 of the diamond spacing.
  - When `hit`, the last 15% of rings before `cut` flare by up to 1.6×.
- **Shells.** Each shell uses `lod.rings` rings over its own length and `lod.segments` segments, giving (rings−1)·segments quads.
  - Core: radius × 0.35, length = min(cut, 0.4·length), colour `coreArgb`.
  - Body: radius × 1, colour `bodyArgb`.
  - Sheath: radius × 1.25, colour `sheathArgb`, alpha × 0.35. Omitted at FAR.
  - Alpha per ring: `bodyAlpha · brightness`, fading linearly to 0 over t ∈ [0.7, 1].
  - Ring vertices at t > 0.7 are jittered radially by up to ±12%, using `hash(seed, k, segment, floor(time·8))`.
- **UVs.** u = segment/segments; v = t·length/2 − time·scrollSpeed. The texture repeats every 2 blocks.
- **Diamonds** (only when `style.diamonds()` and LOD ≠ FAR). Use `PlumeMath.diamonds` with t ≤ cut/length.
  - Each diamond is a double cone: 8 segments, half-length = 0.45·local radius·scale, equator radius = 0.55·local radius·scale.
  - Tips use `diamondArgb`, the equator blends 30% toward `fringeArgb`.
  - Alpha = scale · brightness · (0.85 + 0.15·flicker), where flicker = hash(seed, i, floor(time·20)) in [0,1].
  - The uv is fixed at the glow texture centre (0.5, 0.5).
- **Splash** (when `hit && splashRadius > 0`). 3 rings × `segments`, in the plane through `(0, −cut, 0)` with normal `(nx, ny, nz)`, radii {radius at cut, 0.6·splashRadius, splashRadius}.
  - Alpha is 0.9, 0.5 and 0 across the rings, × brightness.
  - Colour is `bodyArgb`.
  - v scrolls outward with time.

- [ ] **Step 1:** Write the failing tests, using a recording sink that stores vertices in lists:
  - `vertexCountMultipleOfFour`: every build's count % 4 == 0.
  - `respectsMaxVertices`: for each Lod and `maxDiamonds=8`, `build(...) ≤ maxVertices(lod, 8)`.
  - `stopsAtCut`: with `cut=5`, `length=20`, `hit=false`, no vertex has `y < −5 − 1e-4` (diamond tips included).
  - `noDiamondsForIon`: with the ION style, the vertex count equals the NEAR shell count for the same rings and segments, and no vertex has the colour `0xFFFFFFFF`.
  - `radiusPeaksAtThird`: with PLASMA, no hit and `baseRadius=0.4`, the max |x| of body-shell vertices near t=1/3 is in [0.8·0.92, 0.8·1.12] (pinch and jitter allowed). At t=0 it is ≈ 0.4 ± 0.02.
  - `splashLiesOnPlane`: with `hit`, `cut=6` and normal (0,1,0), the last `3·segments·4` vertices have y = −6 ± 1e-4, and the max radial distance is ≤ `splashRadius` + 1e-4.
  - `farHasNoSheathOrDiamonds`: the FAR count equals 2 shells × (8−1)·6 quads × 4.
- [ ] **Step 2:** Run `./gradlew test --tests '*PlumeMeshBuilderTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement against the contract.
  - Precompute sin/cos per segment count once per `Lod`.
  - Diamond t and scale go into reused `double[32]` scratch arrays.
  - No `new` inside `build`.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat: plume mesh builder`.

---

### Task 8: Render types, textures, Iris compat and drawing a single plume

**Files:**
- Create: `client/render/PlumeRenderTypes.java`, `compat/IrisCompat.java`, `tools/gen_textures.py`, `assets/rocketify_plume/textures/plume/{streaks,cloud,glow}.png`
- Modify: `client/render/RocketifyPlumeRenderer.java` (real implementation)

**Interfaces:**
- Consumes:
  - `PlumeActivity`, `ThrusterStyles.effectiveStyle`, `StyleTable`, `PlumeMath`, `PlumeMeshBuilder`, `PlumeShape`, `Lod`, `ClientConfig`, `ServerConfig`;
  - the CPS accessors `getParticleDebugNozzlePositionLocal()`, `getParticleDebugExhaustDirectionLocal()`, `getBlockPos()` and the `width` field.
- Produces:
  - `PlumeRenderTypes.get(RenderMode mode, boolean cloud) -> RenderType`.
  - `IrisCompat.isShadowPass() -> boolean`: false when Iris is absent.
  - `RocketifyPlumeRenderer.render(...)`, which draws one plume per active controller. Task 9 adds clustering and Task 10 adds collision.

- [ ] **Step 1: Textures.** `tools/gen_textures.py` uses only Python stdlib (`zlib`, `struct`) to write greyscale+alpha PNGs:
  - `streaks.png` 64×128: vertical streak noise, tileable in v;
  - `cloud.png` 64×64: soft blobs;
  - `glow.png` 32×32: a radial falloff.
  
  Run `python tools/gen_textures.py src/main/resources/assets/rocketify_plume/textures/plume`, and commit both the script and the PNGs.
- [ ] **Step 2: Render types.** `PlumeRenderTypes extends RenderType` (private constructor; only for access to the protected shards). One cached type per (mode, texture), created with `RenderType.create("rocketify_plume_<mode>_<tex>", fmt, VertexFormat.Mode.QUADS, 4096, false, true, state)`.

  | Mode | Format | Shader shard |
  | --- | --- | --- |
  | BEACON | `DefaultVertexFormat.BLOCK` | `RENDERTYPE_BEACON_BEAM_SHADER` |
  | EYES | `DefaultVertexFormat.NEW_ENTITY` | `RENDERTYPE_EYES_SHADER` |
  | LIGHTNING | `DefaultVertexFormat.POSITION_COLOR` | `RENDERTYPE_LIGHTNING_SHADER` |

  For every mode: `TextureStateShard(texture, false, false)` (no texture for LIGHTNING), `LIGHTNING_TRANSPARENCY` (additive), `NO_CULL`, `COLOR_WRITE`, `NO_LIGHTMAP` for BEACON and LIGHTNING, `TRANSLUCENT_TARGET`.
- [ ] **Step 3: IrisCompat.** It holds `static final boolean LOADED = ModList.get().isLoaded("iris")`, and `isShadowPass()` returns `LOADED && Inner.shadow()`. The nested `Inner` class is the only place that references `net.irisshaders.iris.api.v0.IrisApi`.
- [ ] **Step 4: Renderer.** Steps inside `render(...)`:
  - Return early when: `IrisCompat.isShadowPass()`; `!PlumeActivity.isActive(be)`; or the camera distance to the BE exceeds `MAX_RENDER_DISTANCE`. Camera distance comes from `Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()`, projected with `Sable.HELPER.projectOutOfSubLevel(level, Vec3.atCenterOf(pos))`.
  - Fill a static reused `PlumeShape`:
    - length = `PlumeMath.lengthFor(visualPower, MIN, MAX) · style.lengthMul · clusterLengthFactor(engineEquivalent(width), CLUSTER_LENGTH_GAIN)`;
    - `baseRadius = 0.4 · style.widthMul · width`;
    - cut = length, hit = false;
    - `seed = pos.hashCode()`;
    - `brightness = BRIGHTNESS`.
  - Pose:
    - `ms.pushPose()`;
    - translate to `nozzleLocal − blockPos` (the BER pose origin is the block corner);
    - rotate −Y onto `exhaustDirLocal` with `new Quaternionf().rotationTo(0,-1,0, dx,dy,dz)`.
  - Build with `Lod.forDistance` and `time = (level.getGameTime() + partialTicks) / 20f`.
  - The sink adapter writes to `buffer.getBuffer(PlumeRenderTypes.get(mode, style.cloudTexture()))`:
    - `addVertex(pose, x, y, z).setColor(argb)`;
    - `.setUv(u, v)`, `.setUv1(0,0)` ("overlay"), `.setLight(0xF000F0)`, `.setNormal(pose, 0, 1, 0)`;
    - elements the format lacks are ignored by `BufferBuilder`. If it throws "Not filled all elements" for a mode, write only that format's elements in a per-mode adapter.
  - `ms.popPose()`.
- [ ] **Step 5:** Run `./gradlew build`. Expected: SUCCESS.
- [ ] **Step 6: In game, without shaders.**
  - A thruster at redstone 1 gives about 4 blocks; at 15, about 20 blocks. Measure with F3 and blocks.
  - The plume is 0.8 m wide at the nozzle, widest at about 1/3, with visible diamonds for Plasma, Traditional and RCS. Ion and Vent have no diamonds.
  - Cycle all 5 styles with the item.
  - Looking away so the thruster block is off-screen while the plume is on-screen: the plume stays visible. If it doesn't, apply the Task 5 Step 3 fallback.
  - A vector thruster's plume follows the gimbal.
  - A thruster on a flying Sable ship stays attached.
- [ ] **Step 7: In game, with Iris + Solas** (in the modpack: copy `build/libs/rocketify-plume-0.1.0.jar` into the instance `mods` folder):
  - Repeat Step 6 for each `renderMode` (BEACON, EYES, LIGHTNING), changed in `config/rocketify_plume-client.toml`.
  - Note which modes render and glow. If BEACON is not the best, change the default in `ClientConfig` to the best mode.
- [ ] **Step 8:** Commit: `feat: Iris-friendly plume rendering`.

---

### Task 9: Clustering

**Files:**
- Create: `client/cluster/PlumeSource.java`, `client/cluster/ThrusterPlumeSource.java`, `client/cluster/ClusterBuilder.java`, `client/cluster/PlumeCluster.java`, `client/cluster/PlumeRegistry.java`
- Modify:
  - `mixin/AbstractThrusterBlockEntityMixin.java`: at TAIL of `tick()` when `level.isClientSide`, call `PlumeRegistry.INSTANCE.track(be)`.
  - `RocketifyPlume.java`: client-only listeners:
    - `ClientTickEvent.Post` → `PlumeRegistry.INSTANCE.tick(gameTime)`;
    - `LevelEvent.Unload` (client level) → `clear()`;
    - `ModConfigEvent.Reloading` → `clear()`.
  - `RocketifyPlumeRenderer.java`: use the cluster.
- Test: `src/test/java/dev/rocketify/plume/client/cluster/ClusterBuilderTest.java`, `PlumeRegistryTest.java`

**Interfaces:**
- Produces:
  - `interface PlumeSource`:
    - `boolean alive()`, `boolean active()`;
    - `Object frame()`: the containing sublevel, or the level for static thrusters;
    - `long sortKey()`: `BlockPos.asLong`;
    - `double nx(), ny(), nz()`: nozzle in frame-local coords;
    - `double dx(), dy(), dz()`: unit exhaust direction;
    - `int width()`, `float power()`, `PlumeStyle style()`.
  - `ClusterBuilder.build(int n, double[] pos /*3n*/, double[] dir /*3n*/, double[] mergeRadius /*n*/, double maxAngleDeg, int[] outClusterId) -> int`. It returns the cluster count. Members of different frames are never passed together, because the registry calls it once per frame. Join rule (spec §8):

```java
boolean join = dist(i, j) <= Math.max(mergeRadius[i], mergeRadius[j]) + 0.05
            && dot(dir[i], dir[j]) >= Math.cos(Math.toRadians(maxAngleDeg));
```

  - `PlumeCluster` (mutable): `PlumeSource leader`, `int count`, `double engineEquivalent`, centroid `cx, cy, cz`, unit average direction `ax, ay, az`, `double baseRadius`, `float power` (mean), `PlumeStyle style` (most common; ties go to the leader's).
  - `PlumeRegistry`:
    - `static final PlumeRegistry INSTANCE`;
    - `void track(AbstractThrusterBlockEntity be)`: wraps it in a `ThrusterPlumeSource`, keyed by identity;
    - `void add(PlumeSource s)`: the test seam;
    - `void tick(long gameTime)`;
    - `@Nullable PlumeCluster clusterFor(PlumeSource s)`;
    - `boolean isLeader(PlumeSource s)`;
    - `void clear()`, `int trackedCount()`;
    - `@Nullable PlumeSource sourceFor(AbstractThrusterBlockEntity be)`.
- Registry rules:
  - In `tick`, first prune sources with `!alive() || !active()`. Then, if `gameTime % CLUSTER_REBUILD_TICKS == 0` or membership changed since the last build, rebuild every frame.
  - `mergeRadius = CLUSTER_RADIUS · width`.
  - Leader = the lowest `sortKey`.
  - `baseRadius = (max over members of the distance from the centroid perpendicular to the axis + 0.4·leaderWidth) · CLUSTER_WIDTH_SCALE`. For a single member it is exactly `0.4·width`, with the scale not applied.
  - `engineEquivalent` = the sum of `width²`.
  - Rebuild uses reused arrays that grow geometrically; nothing is allocated per tick once sized.

- [ ] **Step 1:** Write the failing `ClusterBuilderTest` tests (all directions (0,−1,0) and `maxAngle 10` unless stated):
  - `twoByTwoIsOneCluster`: x/z positions (0,0), (1,0), (0,1), (1,1), radius 1 each → 1 cluster.
  - `gapSplits`: (0,0) and (2,0), radius 1 → 2.
  - `singleJoinsTwoByTwoByTwo`: radii 1 and 2, centres 1.5 apart → 1.
  - `adjacentTwoByTwoByTwo`: radius 2 each, 2.0 apart → 1.
  - `twoByTwoByTwoWithGap`: radius 2 each, 3.0 apart → 2.
  - `adjacentThreeByThreeByThree`: radius 3 each, 3.0 apart → 1.
  - `angleSplits`: two at distance 1 with directions 20° apart → 2.
  - `chainMergesPad`: 33 engines on a ring/grid layout, each with at least one neighbour at 1 m → 1.
- [ ] **Step 2:** Write the failing `PlumeRegistryTest` tests, using a `FakeSource` record implementing `PlumeSource`, and calling `add`/`tick`:
  - `prunesDeadSources`: after `alive=false` and a `tick`, `trackedCount()==0`.
  - `inactiveSourceNotClustered`: `active=false` → `clusterFor` returns null and the source is pruned.
  - `leaderReassignedWhenLeaderDies`: in a 2×2, kill the lowest key and tick → the next lowest is the leader.
  - `separateFramesNeverMerge`: two adjacent sources with different `frame()` objects → two clusters.
  - `clusterParams`: a 2×2 of width-1 sources (all power 1, one RCS and three PLASMA) → count 4, engineEquivalent 4, style PLASMA, baseRadius = (√0.5 + 0.4)·scale.
  - `clearEmptiesEverything`: after `clear()`, `trackedCount()==0`.

  Tests construct the registry with `new PlumeRegistry(() -> radius, () -> angle, () -> rebuildTicks, () -> widthScale)`. `INSTANCE` uses `ClientConfig` suppliers.
- [ ] **Step 3:** Run `./gradlew test --tests '*Cluster*' --tests '*PlumeRegistryTest'`. Expected: FAIL.
- [ ] **Step 4:** Implement `ClusterBuilder` (union-find with path compression, O(n²) pair check per frame), `PlumeCluster`, `PlumeRegistry` and `ThrusterPlumeSource`.
  - `ThrusterPlumeSource`: `alive() = !be.isRemoved() && be.getLevel() == Minecraft.getInstance().level`; `active() = PlumeActivity.isActive(be)`; `frame() = Sable.HELPER.getContaining(be)`, or the level when null.
  - Its nozzle and direction come from the CPS local accessors.
- [ ] **Step 5:** Run the same tests. Expected: PASS.
- [ ] **Step 6:** Renderer.
  - If `!isLeader(source)` → return.
  - Otherwise translate to the cluster centroid instead of the leader's nozzle, and rotate onto the cluster axis.
  - `length = lengthFor(cluster.power) · style.lengthMul · clusterLengthFactor(cluster.engineEquivalent, gain)`.
  - `baseRadius = cluster.baseRadius · style.widthMul`.
  - The centroid is in frame-local coords, and the BER pose is the leader block's corner, so translate by `centroid − leaderBlockPos`.
- [ ] **Step 7: In game.**
  - A 2×2 pad gives one wide plume.
  - Four thrusters with 1-block gaps give 4 plumes.
  - A 3×3×3 thruster next to a single thruster gives one merged plume.
  - Breaking the leader thruster: the plume survives from the new leader.
  - Toggling the override with the config: no stale plumes.
- [ ] **Step 8:** Commit: `feat: engine clustering`.

---

### Task 10: Collision raycasts and splash

**Files:**
- Create: `client/collision/RayBudget.java`, `client/collision/PlumeCollision.java`
- Modify:
  - `RocketifyPlume.java`: on `ClientTickEvent.Pre`, `RayBudget.INSTANCE.reset(MAX_RAYS_PER_TICK)`.
  - `PlumeRegistry.java`: after the rebuild in `tick`, call `PlumeCollision.update(cluster, gameTime)` for each cluster.
  - `PlumeCluster.java`: add `float cutTarget, cutRendered; boolean hit; float hnx, hny, hnz; boolean hasResult`.
  - `RocketifyPlumeRenderer.java`: ease and apply the cut and splash.
- Test: `src/test/java/dev/rocketify/plume/client/collision/RayBudgetTest.java`, `PlumeCollisionMathTest.java`

**Interfaces:**
- Produces:
  - `RayBudget`:
    - `static final RayBudget INSTANCE`;
    - `void reset(int perTick)`;
    - `boolean tryConsume(int n)`;
    - `static boolean isDue(long gameTime, int phase, int interval)`: `(gameTime + phase) % interval == 0`, with interval clamped to ≥ 1;
    - `static int intervalFor(int raysPerSecond)`: `raysPerSecond <= 0 ? -1 : max(1, round(20f / raysPerSecond))`, where −1 means disabled;
    - `static int phase(long key)`: a mixed hash, non-negative.
  - `PlumeCollision`:
    - `static void update(PlumeCluster c, long gameTime)`;
    - `static Vec3 toLocalNormal(@Nullable Pose3dc pose, Vec3 worldNormal)`: identity when pose is null; otherwise `pose.transformNormalInverse(worldNormal)`. This is the pure seam.
- Update rules:
  - If the interval is −1: `hit=false`, `cutTarget = length`.
  - When due and the budget allows 5 rays:
    - Build the local origin (the centroid, offset 0.05 along the axis) and the axis.
    - Project the origin and axis to world space with `SimulatedThrustAdapter.projectToWorld(level, leaderPos, originLocal, axisLocal)`.
    - Cast the centre ray plus 4 rim rays, offset by `baseRadius·1.6` along two perpendiculars: each is `level.clip(new ClipContext(start, start + dir·length, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()))`.
    - `cutTarget` = the min hit distance over all rays, or the length if none hit. `hit` = any ray hit.
    - The hit normal comes from the nearest hit face's direction, converted with `toLocalNormal(subLevel == null ? null : subLevel.logicalPose(), …)` and then into plume-local space (the inverse of the renderer's axis rotation).
  - If the budget refuses, keep the previous result and retry next tick.
  - The length used here is the cluster's current full length, the same formula as the renderer: extract `RocketifyPlumeRenderer.lengthOf(PlumeCluster)` as a static helper and use it in both places.
- Renderer:
  - `cutRendered += (cutTarget − cutRendered) · 0.35` per frame; on the first result, set it directly.
  - `shape.cut = cutRendered`, `shape.hit = hit && cutRendered < length − 0.05`.
  - `shape.splashRadius = PlumeMath.splashRadius(radiusAtCut, length − cutRendered, SPLASH_SPREAD, SPLASH_MAX_RADIUS)`.
  - The normal goes from the cluster fields.
- Also check whether `level.clip` hits other Sable sublevels: put a ship in the plume and watch whether the plume cuts. Record the result in README "Known limitations".

- [ ] **Step 1:** Write the failing tests:
  - `RayBudgetTest.consumesUntilEmpty`: `reset(10)`; `tryConsume(5)` is true twice, then false.
  - `RayBudgetTest.zeroBudgetRefuses`.
  - `RayBudgetTest.intervalFor`: 5 → 4, 20 → 1, 0 → −1, 3 → 7.
  - `RayBudgetTest.isDueSpreadsPhases`: phases 0..3 with interval 4 fire on different ticks.
  - `PlumeCollisionMathTest.normalBackToLocal`: with a `Pose3d` at an arbitrary position and rotated 90° about Z, `toLocalNormal(pose, pose.transformNormal(n)) ≈ n` for n = (0,1,0), within 1e-9.
  - `PlumeCollisionMathTest.nullPoseIdentity`.

  (`Pose3d` is from sable-companion, already on the compile classpath. Add `testImplementation "dev.ryanhcode.sable-companion:sable-companion-common-${minecraft_version}:${sable_companion_version}"` if the test classpath lacks it.)
- [ ] **Step 2:** Run `./gradlew test --tests '*RayBudgetTest' --tests '*PlumeCollisionMathTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement `RayBudget`, `PlumeCollision` and the renderer changes.
- [ ] **Step 4:** Run `./gradlew test`. Expected: PASS for the whole suite.
- [ ] **Step 5: In game.**
  - A thruster pointing at the ground 6 blocks away: the plume stops at the ground and a splash spreads on it.
  - Raising power grows the splash.
  - Pointing at a wall gives a vertical splash.
  - On a rotating ship, the splash stays on the ground surface.
  - With `collisionRaysPerSecond=0`, plumes pass through blocks (collision disabled).
- [ ] **Step 6:** Commit: `feat: plume collision and splash`.

---

### Task 11: Public API and NewtonThree cone scaling

**Files (Rocketify):**
- Create: `api/RocketifyPlumeApi.java`
- Test: `src/test/java/dev/rocketify/plume/api/ApiMathTest.java`

**Files (NewtonThree, `E:\IntelliJ\NewtonThree`, new branch `feat/rocketify-cone` from `main`):**
- Create: `src/main/java/dev/newtonthree/plume/RocketifyBridge.java`, `src/test/java/dev/newtonthree/plume/RocketifyBridgeTest.java`
- Modify: `NewtonConfig.java` (add `SCALE_CONE_WITH_PLUME`), `plume/PlumeSampler.java:72-73`, `README.md` (config table row + a sentence), `src/main/templates/META-INF/neoforge.mods.toml` (optional dependency `rocketify_plume`, `ordering="NONE"`)

**Interfaces:**
- Produces (Rocketify):
  - `RocketifyPlumeApi.isOverrideActive() -> boolean`;
  - `plumeLength(AbstractThrusterBlockEntity be) -> double`: `PlumeMath.lengthFor(ThrusterPower.visual(be), MIN, MAX) · style.lengthMul · clusterLengthFactor(engineEquivalent(be.width), CLUSTER_LENGTH_GAIN)`;
  - `plumeMaxRadius(AbstractThrusterBlockEntity be) -> double`: `0.4 · style.widthMul · width · StyleTable.peakRadiusFactor(style)`;
  - `static double length(float power, PlumeStyle style, int width, double min, double max, double gain)` and `static double maxRadius(PlumeStyle style, int width)`: pure helpers that the two methods above delegate to.
- Produces (NewtonThree):
  - `RocketifyBridge.available() -> boolean`. It resolves once, lazily: `ModList.get().isLoaded("rocketify_plume")`, then `MethodHandles.publicLookup().findStatic` for the three API methods. Any exception → unavailable, with one warning logged.
  - `RocketifyBridge.length(be) -> double` and `RocketifyBridge.maxRadius(be) -> double`.
  - `RocketifyBridge.halfAngleDeg(double maxRadius, double length) -> double`: `toDegrees(atan2(maxRadius, max(length, 1e-6)))`.
  - `NewtonConfig.SCALE_CONE_WITH_PLUME`: a `BooleanValue`, key `scaleConeWithPlume`, default `false`, comment "Take plume length/width from Rocketify Plume when it is installed and its override is on."

- [ ] **Step 1 (Rocketify):** Write the failing `ApiMathTest` tests:
  - `length(1f, PLASMA, 1, 4, 20, 0.15) == 20`;
  - `length(1f, RCS, 1, 4, 20, 0.15) == 10`;
  - `length(1f, PLASMA, 3, 4, 20, 0.15) ≈ 29.5098`;
  - `maxRadius(PLASMA, 1) == 0.8`;
  - `maxRadius(PLASMA, 2) == 1.6`;
  - `maxRadius(ION, 1) == 0.4·0.6·2.0 = 0.48`.
- [ ] **Step 2:** Run `./gradlew test --tests '*ApiMathTest'`. Expected: FAIL.
- [ ] **Step 3:** Implement `RocketifyPlumeApi`. Run `./gradlew test`. Expected: PASS.
- [ ] **Step 4:** Commit (Rocketify): `feat: public plume API for NewtonThree`.
- [ ] **Step 5 (NewtonThree):** Run `git -C E:/IntelliJ/NewtonThree checkout -b feat/rocketify-cone`. Write the failing `RocketifyBridgeTest`:
  - `halfAngle`: `halfAngleDeg(10, 10) == 45`.
  - `unavailableWithoutRocketify`: in unit tests `ModList.get()` is null. The bridge must catch that and report `available() == false` without throwing.
- [ ] **Step 6:** Run `./gradlew test --tests '*RocketifyBridgeTest'` in NewtonThree. Expected: FAIL.
- [ ] **Step 7:** Implement `RocketifyBridge` and the config key. In `PlumeSampler`, replace the two `final double` lines with:

```java
double length = NewtonConfig.PLUME_LENGTH.get();
double halfAngle = NewtonConfig.PLUME_HALF_ANGLE_DEG.get();
if (NewtonConfig.SCALE_CONE_WITH_PLUME.get() && RocketifyBridge.available()) {
    double l = RocketifyBridge.length(be);
    if (l > 0) { halfAngle = RocketifyBridge.halfAngleDeg(RocketifyBridge.maxRadius(be), l); length = l; }
}
```

  The bridge's `available()` already includes `isOverrideActive()`. Keep the variables effectively final after this block if later lambdas need that; otherwise copy them to `final` locals.
- [ ] **Step 8:** Run `./gradlew test build` in NewtonThree. Expected: PASS, and the jar builds.
- [ ] **Step 9: In game** (both jars in the modpack). With `scaleConeWithPlume=true`:
  - a redstone-1 thruster no longer pushes a target ship 10 blocks away;
  - at level 15 it does.
  
  With `false`, behaviour matches the old fixed 16 blocks.
- [ ] **Step 10:** Commit (NewtonThree, on the branch): `feat: optional cone scaling from Rocketify Plume`.

---

### Task 12: README, release build and full checklist

**Files:**
- Modify: `README.md`.
- Sections:
  - what the mod does;
  - the five styles and the item;
  - the config tables (server and client, copied from `ServerConfig`/`ClientConfig` comments);
  - NewtonThree integration;
  - requirements (NeoForge 21.1.234+, CPS 1.1.5+, Sable 2.0.6+, Create 6.0.6+; Iris/Sodium optional);
  - building;
  - known limitations (cross-sublevel clustering not yet; the result of the sublevel `clip` check from Task 10; the NewtonThree cone ignores clustering);
  - MIT licence and credits.

- [ ] **Step 1:** Write the README.
- [ ] **Step 2:** Run `./gradlew clean test build`. Expected: all tests pass, and `build/libs/rocketify-plume-0.1.0.jar` exists.
- [ ] **Step 3:** Copy the jar into the modpack `mods` folder. Run the spec §13 in-game checklist under Iris + Solas, and record pass or fail for each line in the commit message body.
- [ ] **Step 4:** Check performance with spark (already in the pack): about 30 engines firing, then `/spark profiler` for 30 s. `RocketifyPlumeRenderer` + `PlumeRegistry` + `PlumeCollision` should be below 1 ms per frame combined. Record the number.
- [ ] **Step 5:** Commit: `docs: README and 0.1.0 release checklist`.
