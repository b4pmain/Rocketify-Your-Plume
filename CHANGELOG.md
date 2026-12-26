# Changelog

All notable changes for **Rocketify Plume** are documented here.

## 1.0.1

### Fixes
- **Vertical vector thrusters**: the nozzle of an up- or down-facing vector thruster now always tilts the same way as its exhaust and plume. CPS 2.x draws the nozzle of up-facing ones mirrored; CPS 1.1.5 was already correct and is unchanged.

### Configuration
- Raised the `maxRenderDistance` cap from `16384` to `65536` blocks.
- Raised the `lodNear` cap from `512` to `4096` blocks.
- Raised the `lodFar` cap from `1024` to `16384` blocks.

## 1.0.0 — Initial Release

### Procedural Shader-Compatible Plumes
- **8 plume styles**: `Plasma`, `Methalox` (Raptor-inspired indigo → purple → orange with orange ground-burn splash), `Traditional` (kerolox orange with blue/purple streaks), `Solid` (SRB golden fire), `RCS` (cold-gas 3° sea-level jet with faint shock diamonds and cloudy splash), `Ion` (cyan-blue beam), `Vent` (cryogenic white gas vent with 4× stretched cloud flow), and `None`.
- **Vanilla-render-type geometry**: Works with Iris and Sodium shaderpacks with deferred sky-pass ordering, optional `depthPass`, and depth-bias compatibility for SSRD and Distant Horizons (neither required).
- **Nozzle throat glow**: Persistent bright white glowing cylinder at the nozzle exit across all LODs on main engine styles (disabled on `RCS`, `Ion`, and `Vent`).
- **Daylight shader tuning**: Balanced visibility (-35% on `Plasma`, `Methalox`, and `Traditional`) so plumes stay crisp and readable in bright daylight shaders.
- **Clustering & turbulence**: Nearby same-direction thrusters (including across Sable sublevels) merge smoothly over ~0.2 s. On all styles except `Plasma` and `Ion`, flutter runs at 1.5× strength across the final 5/8ths of smaller plumes (from 3/8) and expands smoothly to 7/8ths on 20+ engine clusters (from 1/8) with damped lateral whip and sparser, softer shock diamonds.
- **Altitude expansion**: Plume diameter flares into a 45° bell cone as world altitude climbs (`expansionMinY` → `expansionMaxY`), dissolving shock diamonds in thin atmosphere.
- **Aerodynamic bend & bloom**: Plumes bend away from sideways motion (`8`–`45 m/s`); on non-`Plasma`/non-`Ion` plumes in atmosphere, curvature blooms the cone outward from the bend point to the tip (`0°–5°` half-angle / `10°` full cone) and boosts tip turbulence up to **2×** (tapering off at high altitude as drag fades).
- **Surface collision & splashes**: Terrain and Sable sublevel raycast clipping with animated flame-tongue and cloudy ground splashes.
- **Crowd & size-aware LOD**: Scales mesh detail smoothly by distance, full-power size (with hysteresis), and active cluster count.

### Custom Engine Audio & Sound Physics
- **Full SFX lineup**: Bundled mono 44.1 kHz OGG startup, firing-loop, and shutdown clips for `Plasma`, `Methalox`, `Traditional`, `Solid`, `RCS`, `Ion`, and `Vent`, plus silent `None`.
- **Per-variant CPS sound durations**: Overrides CPS's hardcoded startup/shutdown tick cutoffs so every custom clip plays its full length.
- **Extended audible reach**: Main engines (`Plasma`, `Methalox`, `Traditional`, `Solid`) carry **144×** CPS range (`14.4 km`–`21.6 km`); `RCS` and `Vent` carry **12×** (`1.2 km`–`1.8 km`); `Ion` keeps CPS range.
- **Speed-of-sound delay (`343 blocks/s`)**, **Doppler pitch shift**, **OpenAL EFX distance low-pass filter** on main engines, and **golden-ratio loop start offsets** to prevent phase combing in multi-engine clusters.

### Tools & Picker HUD
- **Thruster Plume Tweaker** (`rocketify_plume:rocketify_plume`) and **Thruster Sound Tuner** (`rocketify_plume:rocketify_thruster`) sharing a Create-inspired animated radial/bar picker HUD (`Left Alt` by default, rebindable in Controls).

### Integrated NewtonThree Exhaust Physics
- Built-in exhaust impingement forces on nearby Sable sublevels (automatically yields if standalone `newtonthree` is installed).
- Direct exhaust cone push + radial collision-disk/cylinder force transfer on surface impact, with zero-cost broadphase gating and Iris/Sable-compatible wireframe debug gizmos (`debugCone`).

### AI Usage Notice
Created with AI assistance; all features and builds were tested in-game by the author (**itsRobby8158**).
