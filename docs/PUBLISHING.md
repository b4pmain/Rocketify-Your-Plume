# Publishing Kit — Rocketify Plume v1.0.0

Ready-to-paste copy and checklist for **Modrinth**, **CurseForge**, and **GitHub Releases**.

---

## Listing Metadata

- **Name**: `Rocketify Plume`
- **Slug**: `rocketify-plume`
- **Version**: `1.0.0`
- **Mod ID**: `rocketify_plume`
- **Author**: `itsRobby8158`
- **License**: `MIT`
- **Minecraft**: `1.21.1`
- **Loader**: `NeoForge` (`21.1.234+`)
- **Side**: Both (Client & Server — required on both for synced config, tool selection, and integrated NewtonThree exhaust physics)
- **Summary / Tagline** *(≤ 120 chars)*:
  `Shader-compatible procedural rocket plumes, 3D audio physics, and exhaust impingement for Create Propulsion: Simulated.`

### Dependencies
| Mod | Relation | Version |
| --- | --- | --- |
| Create Propulsion: Simulated (`createpropulsion`) | Required | `1.1.5+` |
| Sable (`sable`) | Required | `2.0.6+` |
| Create (`create`) | Required | `6.0.6+` |
| Iris Shaders (`iris`) | Optional | Any |
| Sodium (`sodium`) | Optional | Any |
| SSRD | Optional | Any |
| Distant Horizons | Optional | Any |

### Suggested Categories / Tags
- **Modrinth**: `Decoration`, `Technology`, `Atmosphere`, `Create` (add-on)
- **CurseForge**: `Create`, `Technology`, `Cosmetic`, `Addons`

---

## Store Page Description (Markdown)

```markdown
**Rocketify Plume** replaces Create Propulsion: Simulated (CPS) thruster exhaust with **shader-compatible procedural rocket plumes**, **custom 3D engine audio physics**, and **integrated exhaust-impingement physics (NewtonThree)**.

Built cleanly on vanilla render types so it works out of the box with **Iris** and **Sodium** shaderpacks — plus optional compatibility hooks for **SSRD** and **Distant Horizons**.

### Highlights
- **8 distinct plume styles**: *Plasma*, *Methalox* (Raptor-inspired indigo → purple → orange with orange ground burn), *Traditional* (kerolox orange w/ blue-purple streaks), *Solid* (SRB golden fire), *RCS* (cold-gas jet), *Ion*, *Vent* (cryogenic white gas), and *None*.
- **Engine clustering**: Nearby same-direction thrusters (even across Sable sublevels) smoothly merge into a single wider, longer plume with dynamic turbulence scaling and sparser shock diamonds.
- **Altitude expansion & aerodynamic bend**: Plumes flare into a 45° bell cone as altitude rises and bend away from sideways motion (blooming and gaining turbulence in atmosphere).
- **Surface collision & splashes**: Terrain and Sable ship raycasts clip plumes cleanly into animated flame-tongue or cloudy surface splashes.
- **Custom engine SFX & audio physics**: Startup, loop, and shutdown sounds for every category, **14.4 km+** audible reach on main engines, **343 blocks/s** speed-of-sound delay, **Doppler pitch shift**, **OpenAL EFX distance low-pass rumble**, and anti-phase loop offsets.
- **In-game customization tools**: **Thruster Plume Tweaker** and **Thruster Sound Tuner** with an animated picker HUD (hold **Left Alt** and scroll; rebindable).
- **Integrated NewtonThree physics**: Direct exhaust cone push and radial collision-disk force transfer on nearby Sable sublevels (automatically yields if standalone NewtonThree is installed).

### Requirements
- Minecraft **1.21.1** · NeoForge **21.1.234+**
- Create Propulsion: Simulated **1.1.5+**
- Sable **2.0.6+**
- Create **6.0.6+**

### AI Usage Disclosure
This mod was created with the assistance of AI tools (code, documentation, debugging, and tests). Every feature, visual tweak, audio pass, and release build was reviewed and tested in-game by the author (**itsRobby8158**).

### License
MIT License — Copyright (c) 2026 itsRobby8158.
Independent add-on; not affiliated with the authors of Create Propulsion: Simulated, Sable, or Create.
```

---

## Suggested Gallery Screenshots (Capture In-Game)

1. **Hero Shot**: Multi-engine Methalox booster liftoff at dusk/night with shaders on (orange ground-burn splash + purple/indigo plumes).
2. **Style Lineup**: Side-by-side firing wall showing `Plasma`, `Methalox`, `Traditional`, `Solid`, `RCS`, `Ion`, and `Vent`.
3. **High-Altitude Expansion**: Same rocket ascending past `expansionMinY` showing the 45° bell flare and fading shock diamonds.
4. **Aerodynamic Bend**: Fast-moving craft showing curved exhaust cone bloom and tip turbulence.
5. **Picker HUD**: Holding `Left Alt` with the **Thruster Plume Tweaker** or **Thruster Sound Tuner** open.
6. **Debug Gizmos (Optional)**: `debugCone = true` showing the nozzle anchor, cone, and radial collision cylinder on a launchpad.

---

## Pre-Release Checklist

- [ ] Merge `feat/plume-v0.7.5-1` into `main` (when ready) and tag `v1.0.0`.
- [ ] Add a GitHub remote and push `main` + `v1.0.0` tag.
- [ ] Review generated icon & hero banner; wire `logoFile="logo.png"` in `neoforge.mods.toml` if desired.
- [ ] Upload `build/libs/rocketify-plume-1.0.0.jar` to Modrinth, CurseForge, and GitHub Releases.
- [ ] Attach the changelog, AI disclosure, and required dependency links (`Create`, `Sable`, `Create Propulsion: Simulated`).
