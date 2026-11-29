# Rocketify Plume — Design

Date: 2026-11-30
Author: itsRobby8158
Status: approved 2026-11-30

## 1. Intent

Create Propulsion: Simulated (CPS) 1.1.5 draws thruster exhaust in two ways:

- a particle trail, which lags badly with many engines;
- a 3D mesh that uses CPS's own GLSL shader.

The mesh does not render with Iris shaderpacks (the user plays with Solas 3.6+), and neither path looks like a rocket engine.

Rocketify Plume replaces both with a rocket-engine plume that:

- renders correctly with Iris and Solas, which is the core objective;
- is cheap to draw;
- has mach diamonds;
- merges clustered engines into one bigger plume;
- is cut off by obstacles and splashes outward along the surface it hits;
- drives NewtonThree's push cone, so the physics matches what you see.

Reference look: the three screenshots in the original request.

- A 33-engine cluster: one wide plume with a long train of diamonds.
- A horizontal plume: blue-white at the nozzle, pink-white diamonds, faded and streaky toward the tail.
- A plume hitting the ground: a blown-out bright core.

## 2. Goals, non-goals, anti-goals

### Goals

- One server-config switch, `overrideCpsPlumes`.
  - On: every CPS thruster shows a Rocketify plume, and neither CPS path renders, whatever CPS's creative "plume type" is set to (Plasma, Ion, Plume or None).
  - Off: CPS behaves exactly as stock.
- Five plume styles with distinct looks (section 5), set per thruster with a new item.
- Plume length scales with the thruster's normalized thrust. With defaults, redstone level 1 gives 4 blocks and level 15 gives 20 blocks. Min and max are configurable within 1–200.
- Width profile: 0.8 m at the nozzle, 1.6 m at one third of the length, then pinching back toward 0.8 m at the tail. The tail fades into loose streaks, not a hard edge.
- Mach diamonds on the Plasma, Traditional and RCS styles.
- Clustering: thrusters on the same sublevel, pointing the same way, with nozzles within 1 m of each other (chained), merge into one wider plume. All growth rules are client-config tunables, so they can be tuned in game.
- Collision: the plume stops where it hits a block and spreads into a flat splash on that surface.
- NewtonThree option `scaleConeWithPlume` (true/false): when true and Rocketify is installed, NewtonThree's push cone takes its length and radius from Rocketify.
- Performance:
  - no particles;
  - no work for idle thrusters;
  - no per-frame allocations;
  - capped raycasts;
  - the Iris shadow pass is skipped.

### Non-goals (v0.1.0)

- Clustering across different sublevels. This is planned for later; the design leaves room for it (section 8).
- A custom GLSL shader path, Veil shaders, heat-shimmer or refraction effects.
- Changes to thrust, damage, fuel or sound.
- Any colouring from CPS: thruster dyes (CPS's dyeing is broken), fluid tints and particle types are all ignored. Only the Rocketify style sets the colour.
- Cluster-aware NewtonThree cones. The cone follows the single thruster in v0.1.0.

### Anti-goals (failure even if it "works")

- The plume is invisible, black or unlit under Iris + Solas.
- Any CPS plume (particles or mesh) still shows while the override is on.
- A noticeable FPS drop with a few dozen engines firing.

## 3. Constraints and facts found

- Target: Minecraft 1.21.1, NeoForge. The user's pack runs NeoForge 21.1.238, CPS 1.1.5, Sable 2.0.6, Iris 1.8.14-beta.1, Sodium 0.8.12 and Veil 4.2.0.
- **Iris** redirects only vanilla core shaders to shaderpack programs, for example:

  | Vanilla shader | Iris key | Shaderpack program |
  | --- | --- | --- |
  | beacon beam | `BEACON` | `gbuffers_beaconbeam` |
  | eyes | `ENTITIES_EYES` / `ENTITIES_EYES_TRANS` | `gbuffers_spidereyes` |
  | lightning | `LIGHTNING` | |

  A mod's own `ShaderInstance` is not redirected, which is why CPS's mesh plume fails. Iris's public API (`IrisApi.getInstance()`) exposes `isShaderPackInUse()` and `isRenderingShadowPass()`.
- **CPS internals** (decompiled 1.1.5):
  - Every thruster renderer (`ThrusterRenderer`, `IonThrusterRenderer`, `SolidFuelThrusterRenderer`, `CreativeThrusterRenderer`, `LiquidVectorThrusterRenderer`) calls the static `ThrusterPlumeRenderer.render(be, partialTicks, ms, buffer)`. Because these are block entity renderers, Sable already supplies the sublevel transform.
  - Particles are emitted on the server, in `AbstractThrusterBlockEntity.tick()` → `emitResolvedParticles(...)`, when `PropulsionConfig.useShaderPlumes()` is false. Suppressing them therefore needs a server-side hook.
  - `ThrusterPlumeResolver.resolve(be)` decides whether a plume is active. It checks controller, fuel and fade state, and returns `active` and `power`. It treats creative `PlumeType.NONE` as inactive. Rocketify must ignore that rule and use its own activity check.
  - Useful public accessors:
    - `getPower()`, `getEffectiveThrottle()`, `isFadingOut()`;
    - `isController()` and the `width` field (multiblock thrusters N×N×N);
    - `getParticleDebugNozzlePositionLocal()` and `getParticleDebugExhaustDirectionLocal()`. These handle vector-thruster gimbal.
  - World-space ray: `getWorldExhaustRay()`.
  - Obstruction: the server raycasts every 20 ticks, up to `OBSTRUCTION_SCAN_LENGTH` blocks, and syncs a whole-block count readable as `getUnobstructedBlocks()`. This is too coarse and too short for plumes up to 200 blocks. It is used only as a "fully blocked → no plume" shortcut.
  - The render bounding box is block ± 32 blocks, which is too small for long plumes.
- NewtonThree reads a fixed `plumeLength` (default 16) and `plumeHalfAngleDeg` in `PlumeSampler`, on the server.

## 4. Approaches considered

| | Approach | Trade-off | Verdict |
| --- | --- | --- | --- |
| **A** | **Mesh only, drawn through a vanilla render type Iris already redirects.** Diamonds and streaks come from geometry, vertex colours and scrolling textures. Full-bright, so Solas treats it as emissive and adds bloom. | Works the same with and without shaderpacks. Fine detail is limited to textures and mesh resolution; there are no per-pixel procedural effects. | **Chosen by the user.** |
| B | Custom GLSL plume without a shaderpack, approach A when a pack is active. | Best vanilla look, but roughly twice the work and two looks to tune. The user plays with Solas, so the fancy path would rarely be seen. | Rejected |
| C | Veil's shader and post-processing system. | Only partly compatible with Iris, and couples us to Veil internals. | Rejected |

## 5. Plume styles

Each style is a parameter set: colours, size multipliers, profile, diamond settings and textures. The parameters live in one table in code so they are easy to tune.

| Style | Look | Diamonds | Size |
| --- | --- | --- | --- |
| **Plasma** | Methalox, Raptor-3-like: blue core and sheath, diamonds white-blue with an orange fringe | Yes | 1.0× |
| **Traditional** | Like Plasma, but orange dominates; diamonds white-yellow with orange | Yes | 1.0× |
| **RCS** | White, crisp, small | Yes | 0.5× width and length |
| **Ion** | Bluish-white, faint, fans outward; no tight waist | No | Proposal: 0.6× width at the nozzle, 0.7× length |
| **Vent** | Cloudy white, billows and expands; low alpha, soft cloud texture | No | 1.0× |

- Ion's profile widens steadily to about 2× its start width at the tail.
- Vent's profile widens steadily, and its texture scrolls slower than the others.
- Default style when a thruster has never been set (builder's call, fixed after the builder check):
  - Decide by **exact class**, not `instanceof`. In CPS, `VectorThrusterBlockEntity extends IonThrusterBlockEntity`, and both the liquid and creative vector thrusters extend `VectorThrusterBlockEntity`.
  - Exact `IonThrusterBlockEntity` or exact `VectorThrusterBlockEntity` (ion-fuelled) → Ion.
  - `SolidFuelThrusterBlockEntity` → Traditional.
  - Everything else (liquid thruster, liquid vector, creative, creative vector) → Plasma.

## 6. The "Rocketify Plume" item

- Item id `rocketify_plume:rocketify_plume`, named "Rocketify Plume". Its model uses the vanilla `minecraft:item/stick` texture for now.
- Right-click a CPS thruster to cycle forward through Plasma → Traditional → RCS → Ion → Vent. Shift-right-click cycles backward.
- On a multiblock thruster, the click applies to its controller.
- The new style is shown in the action bar.
- The item works only when the override is on; otherwise it shows a "override is off" message.
- Storage: a mixin adds a `RocketifyStyle` byte to `AbstractThrusterBlockEntity.write/read`. That method handles both saves and client sync (`clientPacket`), so the style survives reloads and Sable assembly, and reaches clients.
- After a change, the server calls the block entity's existing sync (`notifyUpdate` / `sendBlockUpdated`).
- The block entity carries an accessor interface `RocketifyStyleHolder`, the same pattern NewtonThree uses for `PlumeCacheHolder`.
- The item lives in its own small creative tab.

## 7. Rendering (approach A)

### Hooking

- Client mixin into `ThrusterPlumeRenderer.render`: at HEAD, when the override is on, cancel CPS's render and call `RocketifyPlumeRenderer.render(be, partialTicks, ms, buffer)` instead. This inherits each renderer's pose, including Sable sublevel transforms and vector-thruster gimbal.
- Server mixin into `AbstractThrusterBlockEntity.emitResolvedParticles`: cancel when the override is on.
- Extend the render bounding box so plumes up to `maxPlumeLength` (plus the splash) are not culled.
  - Mixin the thruster block entity's or renderer's bounding-box method, whichever one NeoForge 21.1 and Sodium actually use; the builder should verify this.
  - Only when the override is on.
- Skip all plume drawing while `IrisApi.isRenderingShadowPass()` is true. Iris is an optional dependency, so the call goes through a guarded compat class that is loaded only if Iris is present.

### Render types

- Custom `RenderType`s built from **vanilla** shader shards, so Iris redirects them, with:
  - the plume texture;
  - translucent or additive blending;
  - no depth write;
  - no backface culling;
  - full-bright light (`0xF000F0`).
- A client config `renderMode` chooses between three render types so the best one can be found in game under Solas:

  | `renderMode` | Vanilla shader | Iris key |
  | --- | --- | --- |
  | `BEACON` (default) | beacon beam | `BEACON` |
  | `EYES` | eyes | `ENTITIES_EYES_TRANS` |
  | `LIGHTNING` | lightning (untextured) | `LIGHTNING` |

- The vertex writer always sets position, colour, UV, overlay, light and normal. Elements a given format does not use are ignored.

### Geometry per plume

All geometry is in the block's local render space, starting at the nozzle position and running along the exhaust direction from CPS's accessors.

1. **Core shell.** Narrow and very bright. Its length is about 40% of the plume.
2. **Body shell.**
   - Follows the width profile.
   - Has a scrolling streak texture (UV v-offset driven by time), so it reads as flowing exhaust.
   - Alpha fades to zero over the last 30%.
   - The tail rings get a small per-vertex jitter so the end looks like ragged streaks.
3. **Sheath shell.** About 1.25× the body radius, faint, with a softer texture and a slower scroll.
4. **Mach diamonds** (diamond styles only).
   - Each diamond is a double cone: two 8-sided cones joined base to base, bright, with an optional additive halo quad.
   - Placement: first at about 0.12·L, spaced about 0.9 × the local plume diameter. Spacing grows by about 8% per diamond, and size and brightness drop by about 12% per diamond.
   - Count is capped by length and by `maxDiamonds`.
   - The body shell pinches slightly (about 8%) at each diamond node, so the plume reads as shock cells.
   - Each diamond flickers slightly in brightness and size, using cheap deterministic noise from time and a position hash.

### Profile function

`radius(t)` for t ∈ [0,1] along the length is a smooth curve: 0.4 m at t=0, 0.8 m at t=1/3, 0.4 m at t=1. Radius is half the stated widths. Each value is multiplied by:

- the style's width multiplier;
- the CPS multiblock `width`;
- the cluster width factor.

Ion and Vent use their own widening profiles.

### Length

`L = lerp(minPlumeLength, maxPlumeLength, (n − 1/15) / (14/15))`, clamped, where `n` is the visual normalized thrust in [0,1].

- `n` is `getEffectiveThrottle()` while fading or starting up, otherwise `getPower()`. This covers redstone, peripheral/digital control and the startup and shutdown fades.
- With the defaults: level 1 → 4 blocks, level 15 → 20 blocks.
- The result is multiplied by the style's length multiplier and the cluster length factor. A lone multiblock thruster uses the cluster factor with N = `width²` (section 8).
- The mapping is a pure function in `PlumeMath`, so the server, the client and NewtonThree all get the same number.

### Detail and level of detail

- Rings along the length and segments around the circumference are chosen by camera distance:
  - near: 32 × 16;
  - mid: 16 × 10;
  - far: 8 × 6, with no sheath and diamonds merged into the core brightness.
- Sin/cos tables are precomputed.
- Vertices are written straight into the `VertexConsumer` with no allocation.
- A rough budget is about 1.5k vertices per near plume.

### Textures

Three small textures in `assets/rocketify_plume/textures/plume/`, generated procedurally once at dev time:

- `streaks.png` (tileable along v);
- `cloud.png`;
- `glow.png` (radial).

Colour comes from vertex colour, so the textures are greyscale.

### Activity

Rocketify's own check is:

- `be.isController()`;
- `getUnobstructedBlocks() > 0`;
- (power > 0 or fading);
- the per-type fuel validity CPS uses (`validFluid`, solid fuel burn time, ion fuel);
- creative thrusters are always active when powered, whatever their `PlumeType`.

## 8. Clustering (client)

- A client-side `PlumeRegistry`.
  - Active thrusters register from a client-tick hook (the `isClientSide` branch of `AbstractThrusterBlockEntity.tick`).
  - They unregister when they go inactive or are removed.
  - The registry is grouped by "frame": the containing Sable sublevel, or the world for static thrusters.
- Every `clusterRebuildTicks` (default 10), and immediately when membership changes, clusters are rebuilt per frame with union-find:
  - Two thrusters join if their exhaust directions are within `clusterMaxAngleDeg` (default 10°).
  - **Each thruster has a merge radius of `clusterRadius` × its CPS multiblock `width`:** 1 m for a single thruster, 2 m for 2×2×2, 3 m for 3×3×3. This was decided by the user.
  - Two thrusters join when the distance between their nozzle centres is at most the **larger** of their two merge radii, plus a 0.05 m tolerance. Checks:
    - adjacent singles: 1 m ≤ 1 m;
    - a single next to a 2×2×2: 1.5 m ≤ 2 m;
    - adjacent 2×2×2s: 2 m ≤ 2 m;
    - adjacent 3×3×3s: 3 m ≤ 3 m.
  - Chaining means a 2×2 block and a 33-engine pad each form one cluster.
- The **leader** is the member with the lowest `BlockPos`. It renders the merged plume; other members render nothing.
- The merged plume uses these rules, all client-config tunables:
  - Axis: the average direction; origin: the centroid of the nozzles.
  - Base radius: (max member distance from the centroid, perpendicular to the axis) + the single-engine radius, × `clusterWidthScale`.
  - Length: × (1 + `clusterLengthGain` · log2(N)), with default gain 0.15.
    - N is the **engine-equivalent count**: the sum of `width²` over the members.
    - So a single 3×3×3 thruster counts as N = 9 and gets the same length as nine single engines in a 3×3 grid. A lone multiblock gets this length gain too, through `PlumeMath`, so NewtonThree's cone follows it. This is the designer's call and needs confirming in game.
  - Power: the mean of member powers.
  - Style: the most common member style, with ties going to the leader's.
  - Diamonds scale with the merged radius.
- Room for cross-sublevel clustering later: the clustering step works on world-space nozzle positions and directions per frame. Merging frames is then a change to grouping, not a rewrite.

## 9. Collision and splash (client)

- Per cluster leader, cast rays at `collisionRaysPerSecond` (default 5 Hz, i.e. every 4 ticks, staggered by a position hash).
  - Rays use the CPS world-space exhaust ray (`getWorldExhaustRay()` maths, applied to the cluster origin).
  - Each ray is `level.clip(ClipContext.Block.COLLIDER)` up to L.
  - Five rays: centre plus four rim rays at the max radius.
  - A global client ray budget, `maxRaysPerTick` (default 256), caps the cost.
- Cached result: hit distance `d` and the hit-face normal. The rendered cut length eases toward `d` over about 3 frames so it does not pop.
- The builder must verify whether Sable's clip already includes other sublevels. If it doesn't, a ship in the plume does not cut it in v0.1.0; record this as a known gap.
- If `getUnobstructedBlocks() == 0`, there is no plume at all (CPS already zeroes thrust).
- When `d < L`:
  - the shells end at `d`, and the last 15% before the hit flares outward;
  - a **splash** disc is drawn on the hit plane, a ring mesh of 2–3 rings × 16 segments.
- Splash radius = clamp(radius at d + (L − d) × `splashSpread` (default 0.35), up to `splashMaxRadius` (default 12)).
- The splash brightness fades toward the rim, and its texture scrolls outward.
- Splash colour follows the style; Vent and Ion splashes are softer.

## 10. Configuration

### Server config (`rocketify_plume-server.toml`)

NeoForge syncs this to clients, and NewtonThree reads it.

| Key | Default | Range | Meaning |
| --- | --- | --- | --- |
| `overrideCpsPlumes` | true | | Master switch. Off means stock CPS. |
| `minPlumeLength` | 4.0 | 1–200 | Length at redstone level 1. |
| `maxPlumeLength` | 20.0 | 1–200 | Length at level 15. If min > max, they are swapped when read. |

### Client config (`rocketify_plume-client.toml`)

| Key | Default | Meaning |
| --- | --- | --- |
| `renderMode` | BEACON | BEACON / EYES / LIGHTNING |
| `maxRenderDistance` | 256 | Blocks |
| `lodNear` / `lodFar` | 48 / 128 | Level-of-detail distance thresholds, in blocks |
| `maxDiamonds` | 8 | |
| `brightness` | 1.0 | Global alpha/colour multiplier |
| `clusterRadius` | 1.0 | |
| `clusterMaxAngleDeg` | 10 | |
| `clusterWidthScale` | 1.0 | |
| `clusterLengthGain` | 0.15 | |
| `clusterRebuildTicks` | 10 | |
| `collisionRaysPerSecond` | 5 | |
| `maxRaysPerTick` | 256 | |
| `splashSpread` | 0.35 | |
| `splashMaxRadius` | 12 | |

## 11. NewtonThree integration

Changes in the NewtonThree repo:

- Rocketify exposes a stable static API `dev.rocketify.plume.api.RocketifyPlumeApi`:
  - `boolean isOverrideActive()`;
  - `double plumeLength(AbstractThrusterBlockEntity be)`, which includes the style multiplier and a lone multiblock's own `width²` factor, but not clustering with other thrusters or collision;
  - `double plumeMaxRadius(AbstractThrusterBlockEntity be)`.
  - It reads the server config and the stored style, and runs on the server.
- NewtonThree adds `scaleConeWithPlume` (boolean, default **false**, so existing behaviour is unchanged) to `newtonthree-common.toml`.
- In `PlumeSampler`, when the option is true, `ModList.isLoaded("rocketify_plume")` and `isOverrideActive()`:
  - length = `plumeLength(be)`;
  - half-angle = `atan(plumeMaxRadius(be) / length)`;
  - otherwise the current config values are used.
- NewtonThree calls Rocketify through a small isolated adapter class. It uses reflection or method handles resolved once at load, so NewtonThree still builds and runs without Rocketify. NewtonThree stays GPL-3.0; Rocketify is MIT. Calling a public API does not mix their code.

## 12. Project setup

- Location: `E:\IntelliJ\Rocketify-Your-Plume`, a new git repo.
- Gradle setup copied from NewtonThree (ModDevGradle 2.0.148, Parchment 2024.11.17, Java 21, the same mavens) but with fresh code.
- Mod metadata:
  - mod id `rocketify_plume`, display name "Rocketify Plume";
  - version `0.1.0`, jar `rocketify-plume-0.1.0.jar`;
  - author `itsRobby8158`, license MIT;
  - group/package `dev.rocketify.plume`.
- NeoForge compile version 21.1.238; `neo_version_range=[21.1.234,)`.
- Required dependencies:
  - CPS (`createpropulsion`) `[1.1.5,)`;
  - Sable `[2.0.6,)`;
  - Create `[6.0.6,)`.
- Optional dependencies: Iris, Sodium and NewtonThree.
- Compile-only jars: Iris 1.8.14-beta.1 and Sodium 0.8.12 from `E:\IntelliJ\Copycats-Shaders\libs` (copied into this repo's `libs/`). Iris and Sodium are also used as `localRuntime` so the dev client can test with shaders.
- Mixins:
  - `rocketify_plume.mixins.json`, with a `client` section and a common section;
  - MixinExtras, as in NewtonThree.

## 13. Testing

### Unit tests (JUnit, pure maths)

- The length mapping (level 1 → 4, level 15 → 20, clamps, min > max swap).
- The profile curve (end points, the 1/3 peak).
- Diamond placement (count caps, monotonic spacing).
- Union-find clustering:
  - 2×2 → 1 cluster;
  - a 1-block gap → 2 clusters;
  - angle split;
  - multiblock merge radii (single + 2×2×2 join; adjacent 3×3×3s join; two 2×2×2s with a 1 m gap do not).
- Splash radius.

### In-game checklist

Run once with vanilla rendering and once with Iris + Solas:

- each of the 5 styles;
- redstone levels 1/8/15;
- a computer-controlled throttle;
- startup and shutdown fade;
- a multiblock thruster;
- a vector thruster gimballing;
- a thruster on a moving sublevel;
- 2×2 and large clusters;
- a plume hitting the ground and a wall (splash);
- toggling the override live;
- a creative thruster set to None;
- NewtonThree cone scaling with `scaleConeWithPlume` true and false;
- frame rate with about 30 engines.

## 14. Left to the builder

- Final colours, textures, diamond tuning and cluster growth. The user will tune these in game.
- Which bounding-box hook to mixin under NeoForge 21.1 with Sodium.
- Whether Sable's `level.clip` sees other sublevels.
- The exact Iris compat guard pattern.
