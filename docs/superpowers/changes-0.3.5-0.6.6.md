# Rocketify Plume 0.3.5 to 0.6.6: what changed

Versions 0.3.5 to 0.6.6 were built on `main` without a design doc or plan. This file records what they do, taken from the code at 5c94339 and the commit messages, so that later work has a written baseline. The README describes the resulting behaviour; this file adds the version history, where the 0.3.0 spec was overridden, and what is still open.

## By version

### 0.3.5: stronger bend (118415e)
- The bend band is now 8 to 45 m/s, down from 30 to 100 (`PlumeMath.BEND_SPEED_MIN/MAX`).
- The bend starts at 25% of the length, down from max(70%, last diamond) (`BEND_TAIL_START = 0.25`). `bendStartT` now ignores its argument.
- Cluster scaling is now `n^-0.75`, down from `n^-0.5`.
- Diamonds past the bend start follow the bent centreline.
- `bendMaxAngleDeg` range goes up to 85 (was 80).

### 0.4.0: random flowing streaks (8716a95)
- On Plasma and Traditional, streak colours are picked at random per column and per flow cell, from three tints (`streakArgbA/B/C`). Before, the columns alternated between two.
- Streaks move at the same speed as the texture flow.
- The streak shell sits at 1.03x the body radius.
- Vent lost its streaks.

### 0.5.0: Methalox, Solid, splash, flutter, sounds, merge priority (21e6611)
- **New styles** `METHALOX` and `SOLID`, appended to the enum because ordinals are persisted in NBT.
  - The picker order is separate (`PlumeStyle.pickerOrder()`): Plasma, Methalox, Traditional, Solid, RCS, Ion, Vent, None.
- **Solid fuel thrusters** now default to Solid (was Traditional).
- **Merge priority** (`PlumeStyle.mergePriority()`) replaces "most common style" in `PlumeRegistry`. The order is Plasma, Solid, Methalox, Traditional, Vent, RCS, Ion, None.
- **New `StyleParams` fields:**
  - streak tint C and streak alpha;
  - `diamondZoneEnd` (Solid: 0.375);
  - `tailChaos`, `powerFlutter`, `tailStreakBoost`;
  - axial gradient colours (nozzle, mid, tail);
  - `tipAlphaScale`.
- **Raging tail:** with `powerFlutter`, the tail jitter starts at 5/8 of the length and runs at 18 frames/s, plus a lateral whip scaled by power².
- **Fiery splash:** flame-tongue radial jitter (0.35) and billow lift off the surface (0.45 × base radius).
- **Sounds:**
  - the picker plays a UI click whose pitch follows the picker index;
  - right-click apply plays an experience-orb chime;
  - the action bar now reads "Applied: %s".
- **Server config:** `clusterMaxLength` default 100 → 200.

### 0.5.5 (db9c67e)
- Flutter start set to 5/8.
- Methalox gradient stops are deeper:
  - deep indigo-blue at 0–1/8;
  - purple at 2/8–4/8;
  - orange and purple at 5/8–8/8.
- RCS opacity fades linearly to 2/3 at the tip (`tipAlphaScale`).

### 0.6.0 (3e29eeb)
- **RCS speed:** RCS fade-out, length/brightness easing, bend easing and collision-cut easing are 3x faster.
- **Altitude expansion:**
  - controlled by `plumeExpansion`, `expansionMinY` = 5000 and `expansionMaxY` = 85000;
  - the half-angle grows linearly in world Y from 0 to 45°;
  - shock diamonds fade by `1 - smoothstep(0, 0.7, factor)`.
- **New client defaults:**
  - `maxRenderDistance` 16384;
  - `clusterRadius` 1.4;
  - `collisionRaysPerSecond` 10;
  - `splashMaxRadius` 24.

### 0.6.5 and 0.6.6 (4a883b6, 5c94339)
- **Bell profile:** expansion along the plume follows `t·(1 + 0.25·(1 − t))`, so it flares from the nozzle and eases to the tip.
- **Nozzle throat glow:** three stacked white cylinders plus discs at the nozzle exit, on every style with diamonds. 0.6.6 draws it at every LOD.

## Where the 0.3.0 spec was overridden

The 0.3.0 design (`specs/2026-11-30-rocketify-plume-v0.3-design.md`) is no longer accurate on these points. Read the code over the spec for them:

| 0.3.0 spec said | 0.6.6 does |
| --- | --- |
| Bend from 30 to 100 m/s | 8 to 45 m/s |
| Clusters bend by 1/√n | 1/n^0.75 |
| Bend starts at max(0.7, last diamond), at most 0.95 | Fixed at 0.25 |
| Anti-goal: "the shock diamonds bend" | Diamonds in the bent part follow the centreline on purpose |
| `bendMaxAngleDeg` 0–80 | 0–85 |
| Picker lists six styles in enum order | Eight styles in `pickerOrder()` |

## Open items

- **No release checklist** covers 0.3.5–0.6.6. The 0.3.0 checklist is the latest, and its bend numbers are out of date.
- **Per-frame allocation:** `PlumeMeshBuilder.nozzleGlow` allocates two `float[3]` arrays on every call. That runs every frame for every plume, which breaks the "no allocation per frame" rule from the earlier specs. Make them static final constants.
- **Persisted ordinals:** `PlumeStyle` ordinals are stored, so new styles must keep being appended at the end. `StyleTest` pins the order.
- **Old config files** keep their old defaults. NeoForge does not rewrite existing values. The README says so.
