# Rocketify Plume (v1.0.1)

![Rocketify Plume Hero Banner](docs/assets/hero-banner.jpg)

A NeoForge 1.21.1 mod for **Create Propulsion: Simulated (CPS)** that replaces thruster exhaust with shader-compatible procedural rocket plumes, physically inspired engine audio, and integrated exhaust-impingement physics (NewtonThree).

---

## Key Features

### Shader-Compatible Procedural Plumes
- **Pure vanilla-render-type geometry**: Works seamlessly with Iris and Sodium shaderpacks (no custom shader required). Under deferred shaderpacks, plumes draw after the deferred sky pass and include an optional late depth pass (`depthPass`) plus depth-bias compatibility for SSRD and Distant Horizons (neither is required).
- **8 Plume Styles** with distinct geometry, gradients, shock cells, streaks, and collision meshes:

| Style | Visual Character | Shock Diamonds | Nozzle Glow |
| --- | --- | --- | --- |
| **Plasma** | Blue-violet jet with subtle orange, blue, and purple flow streaks | Yes | Yes |
| **Methalox** | Raptor-inspired: deep indigo-blue throat → purple mid-plume → fiery orange-purple tail, with a vibrant orange ground-burn collision splash | Yes | Yes |
| **Traditional** | Roaring orange kerolox fire with oxidiser blue/purple streaks and high-thrust tip flutter | Yes | Yes |
| **Solid** | Blazing golden SRB exhaust: shock diamonds across the first 3/8, then intense chaotic fiery turbulence | Yes | Yes |
| **RCS** | Cold-gas compressed jet (half size, 3° sea-level spread): 2–3 faint shock diamonds, lightly cloudy translucent throat thickening into turbulent misty white gas, cloudy ground splash, 3× faster transitions | Yes | No |
| **Ion** | Sleek cyan-blue widening beam, subtle and smooth | No | No |
| **Vent** | Cryogenic cold-gas vent (3° sea-level spread, 4× stretched cloud flow): billowy white gas from the nozzle out | No | No |
| **None** | Hides the plume completely (and silences audio when set to Auto) | No | No |

- **Engine Clustering & Multi-Engine Turbulence**: Nearby thrusters pointing the same direction (even across Sable sublevels) merge smoothly over ~0.2 s into a single wider, longer plume. On all styles except Plasma and Ion, flutter runs at **1.5×** strength across the final **5/8ths** of smaller plumes (starting at 3/8 from the nozzle) and expands smoothly to **7/8ths** of the plume length on 20+ engine clusters (starting at 1/8 from the nozzle, with damped lateral whip and sparser, softer shock diamonds).
- **Altitude Expansion**: Plumes widen smoothly into a 45° bell cone as world altitude climbs (`expansionMinY` → `expansionMaxY`), dissolving shock diamonds in thin atmosphere.
- **Aerodynamic Bend & Surface Collision**: Plumes bend away from lateral motion (`8`–`45 m/s`); on non-Plasma/non-Ion plumes in atmosphere, curvature also blooms the exhaust cone outward from the bend point to the tip (0–5° half-angle / 10° full cone) and intensifies tip turbulence up to **2×** (tapering off at high altitude as air drag fades). Plumes clip against terrain and other Sable ships and spread into animated flame-tongue or cloudy surface splashes.
- **Crowd & Size-Aware LOD**: Detail scales cleanly by distance, full-power plume size (with hysteresis), and active cluster count.

### Custom Engine Audio & Sound Physics
With `overrideCpsThrusterAudio` enabled (on by default), CPS thruster audio is replaced with custom mono 3D startup, firing-loop, and shutdown clips matched to each engine category (Plasma, Methalox, Traditional, Solid, RCS, Ion, Vent, plus silent `None`):
- **Extended Audible Range & Soft Falloff**: Main engines carry **144×** CPS's 100-block range (`14,400`–`21,600` blocks / 14.4 km+), RCS and Vent carry **12×** (`1,200`–`1,800` blocks), and Ion keeps CPS's range, with a smooth `1 - smoothstep` attenuation curve.
- **Speed-of-Sound Travel Delay** (`343 blocks/s`): Distant ignitions and cutoffs arrive after the sound's travel time — you see the flame first and hear the roar later.
- **Doppler Pitch Shift**: Continuous EMA-smoothed pitch shift across startup, loop, and shutdown based on radial velocity.
- **OpenAL EFX Distance Low-Pass Filter**: High frequencies roll off with distance on main engines (`Plasma`, `Methalox`, `Traditional`, `Solid`), turning distant launches into a deep rumble (auto-disables cleanly if EFX is unavailable).
- **Golden-Ratio Loop Start Offsets**: Neighbouring engines start their loops at evenly spread clip offsets so multi-engine clusters never phase-comb.

### Tools & Picker HUD
Two creative-tab tools share a Create-inspired animated picker HUD:
- **Thruster Plume Tweaker** (`rocketify_plume:rocketify_plume`): Hold the expand key (**Left Alt** by default, rebindable in Controls under *Rocketify Plume*) and scroll to select a plume style; right-click any CPS thruster (or multiblock) to apply.
- **Thruster Sound Tuner** (`rocketify_plume:rocketify_thruster`): Same HUD and workflow to manually override a thruster's sound variant (`Plasma 1`–`Vent 1`, `None`, or `Auto` to follow the plume style).

### Integrated NewtonThree Exhaust Physics
Exhaust plume impingement forces on other Sable sublevels are built directly into Rocketify Plume (no separate NewtonThree installation required):
- **Direct Exhaust Cone + Radial Collision Disk/Cylinder**: Other sublevels directly in the exhaust cone are pushed along the exhaust axis; when exhaust strikes terrain or another ship, it also deflects outward into a radial collision cylinder/donut matching the visual splash, pushing nearby sublevels radially outward with slight upward billow lift.
- **Zero-Cost Broadphase**: Lone rockets with no other Sable sublevels inside the exhaust/splash reach box cast zero server raycasts.
- **Iris-Safe Debug Gizmos**: Enabling `debugCone` renders nozzle anchor cubes, exhaust cones, and radial collision cylinder/donut wireframes (with force spokes) cleanly in both vanilla and Iris shaderpacks.
- If the standalone `newtonthree` mod is still installed, Rocketify Plume automatically yields to it so forces are never doubled.

---

## Configuration

### Server Config (`rocketify_plume-server.toml`)
Synced automatically to clients on login and live on file reload.

| Key | Default | Range | Description |
| --- | --- | --- | --- |
| `overrideCpsPlumes` | `true` | | Master switch for Rocketify plume rendering. |
| `minPlumeLength` | `4.0` | `1.0` – `200.0` | Plume length (blocks) at redstone level 1. |
| `singleEngineMaxLength` | `20.0` | `1.0` – `200.0` | Max length at redstone level 15 for a single 1×1 thruster. |
| `multiblockMaxLength` | `40.0` | `1.0` – `200.0` | Max length at redstone level 15 for a single multiblock thruster. |
| `clusterMaxLength` | `200.0` | `1.0` – `200.0` | Logarithmic cluster length cap (reached at 33 engine-equivalents). |

### Client Config (`rocketify_plume-client.toml`)

| Key | Default | Range | Description |
| --- | --- | --- | --- |
| `renderMode` | `BEACON` | `BEACON`, `EYES`, `LIGHTNING` | Vanilla render type used for plume geometry. |
| `maxRenderDistance` | `16384` | `16` – `65536` | Max thruster render distance in blocks (bounded by loaded chunks/sublevels). |
| `lodNear` / `lodFar` | `48` / `128` | `8`–`4096` / `16`–`16384` | Distance thresholds for mesh LOD transitions. |
| `maxDiamonds` | `8` | `0` – `32` | Maximum shock diamonds drawn per plume. |
| `brightness` | `1.0` | `0.0` – `4.0` | Global plume brightness/alpha multiplier. |
| `clusterRadius` | `1.4` | `0.25` – `8.0` | Merge radius multiplier on thruster width. |
| `clusterMaxAngleDeg` | `10.0` | `0.0` – `90.0` | Max angle between thrusters to merge into a cluster. |
| `clusterWidthScale` | `1.0` | `0.1` – `4.0` | Width multiplier for merged cluster plumes. |
| `clusterRebuildTicks` | `10` | `1` – `100` | Cluster rebuild interval in ticks. |
| `collisionRaysPerSecond` | `10` | `0` – `20` | Per-plume collision raycast rate (`0` disables collision). |
| `maxRaysPerTick` | `256` | `5` – `4096` | Global per-tick collision raycast budget across all plumes. |
| `splashSpread` / `splashMaxRadius` | `0.35` / `24` | `0.0`–`2.0` / `0`–`64` | Surface splash spread factor and radius cap (`0` disables splash). |
| `depthPass` | `true` | | Write outer plume hull to depth late in the frame under Iris shaderpacks. |
| `fadeTicks` | `10` | `0` – `40` | Shutdown fade-out duration in ticks (RCS fades 3× faster). |
| `plumeBend` / `bendMaxAngleDeg` | `true` / `60.0` | `0.0` – `85.0` | Bend plume tail away from lateral velocity. |
| `plumeExpansion` | `true` | | Expand plume diameter with altitude (`0°` → `45°`). |
| `expansionMinY` / `expansionMaxY` | `5000.0` / `85000.0` | `-2048` – `1000000` | Altitude bounds for atmospheric plume expansion. |
| `overrideCpsThrusterAudio` | `true` | | Replace CPS thruster audio with Rocketify custom engine SFX. |
| `dopplerEffect` | `true` | | Doppler pitch shift from relative motion. |
| `distanceLowPass` | `true` | | OpenAL EFX distance treble roll-off on main engines. |
| `soundTravelDelay` | `true` | | `343 blocks/s` propagation delay for ignition and cutoff. |

### Integrated NewtonThree Config (`rocketify_plume-newton.toml`)

| Key | Default | Range | Description |
| --- | --- | --- | --- |
| `enabled` | `true` | | Master switch for exhaust plume push on other Sable sublevels. |
| `plumeLength` / `plumeHalfAngleDeg` | `16.0` / `10.0` | `1`–`64` / `0`–`45` | Fixed push cone dimensions when `scaleConeWithPlume` is off. |
| `scaleConeWithPlume` | `true` | | Match push cone size to Rocketify Plume dimensions. |
| `splashPushEnabled` | `true` | | Push nearby Sable sublevels caught inside the radial collision disk/cylinder on surface impact. |
| `splashRays` | `8` | `4` – `32` | Radial rays cast around the collision cylinder when another sublevel is nearby. |
| `splashSpread` / `splashMaxRadius` | `0.35` / `24.0` | `0`–`2` / `1`–`64` | Collision push disk spread per block of remaining plume and outer radius cap. |
| `splashForceMultiplier` | `0.75` | `0.0` – `5.0` | Multiplier applied to radial collision-disk push relative to direct cone push. |
| `sampleRays` / `sampleIntervalTicks` | `9` / `2` | `1`–`32` / `1`–`20` | Rays per thruster sample and sampling cadence. |
| `falloffExponent` / `plumeForceMultiplier` | `2.0` / `1.0` | `0.1`–`8.0` / `0.0`–`10.0` | Distance falloff curve `(1 - d/L)^k` and force multiplier. |
| `maxRaysPerTick` | `512` | `0` – `8192` | Global per-tick server raycast budget. |
| `debugCone` | `false` | | Render Iris-compatible wireframe gizmos for active exhaust cones and collision disks. |

---

## Requirements

- **Minecraft**: `1.21.1`
- **NeoForge**: `21.1.234+`
- **Create Propulsion: Simulated**: `1.1.5+`
- **Sable**: `2.0.6+`
- **Create**: `6.0.6+`
- **Optional**: Iris, Sodium, SSRD, Distant Horizons (none are required; compatibility hooks activate automatically when present).

## AI Usage Disclosure

This mod was created with the assistance of AI tools (for code generation, debugging, documentation, and testing infrastructure). Every feature, visual tweak, audio pass, and release build was reviewed and tested in-game by the author (**itsRobby8158**).

## Building from Source

Requires **Java 21**:

```bash
./gradlew test build
```

Output jar: `build/libs/rocketify-plume-1.0.1.jar`.

## Developer Notes

The mod's client/audio/picker state machines are documented in [docs/state-machines.md](docs/state-machines.md).

## License

Licensed under the **MIT License** — see [LICENSE](LICENSE).
Copyright (c) 2026 itsRobby8158.

Rocketify Plume is an independent mod built for Create Propulsion: Simulated, Sable, and Create, and is not affiliated with their authors.
