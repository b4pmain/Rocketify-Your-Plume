# Rocketify Plume: optimization plan (after 0.6.6)

Status after 0.7.0: items 1–6 are done, and so are C-1, L-1 and V-1. Items 7, 8 and 9 and feature F-1 are open, with the reasons under each. The 0.7.0 frame rate has not been measured in game; `release-checklist-0.7.0.md` does that. The baseline is 0.6.6 (`5c94339`); see `changes-0.3.5-0.6.6.md` and `changes-0.7.0.md`.

## 1. What to measure

Particles and rings spend CPU in different places, so the same scene is measured both ways.

- **Test ship.** Use a fixed set of thrusters: 1, 10 and 30 engines.
  - Keep them apart so they do not cluster. A merged cluster is one plume, and it hides the per-plume cost.
- **Recording.**
  - Stand still and look at the plumes.
  - Run `/spark profiler start --thread Render thread --interval 1`, wait 60 s, then run `/spark profiler stop`.
- **Two runs per ship size.**
  - `overrideCpsPlumes = false`: CPS particles plus the CPS mesh.
  - `overrideCpsPlumes = true`: Rocketify.
- **Compare four things:**
  1. the share of `RocketifyPlumeRenderer.render`, especially `PlumeMeshBuilder.build`;
  2. CPS's particle tick and render time in the particle engine;
  3. frame time (`/spark tps` does not cover rendering, so use the frame-time graph or F3);
  4. the GC line in `/spark gc`, which shows allocation churn.

### What to expect

- **Particles:**
  - cost something every tick for each particle (movement, lifetime, often collision);
  - cost something every frame to draw;
  - create objects all the time, which feeds the garbage collector.
- **Rings:**
  - cost nothing per tick except the collision rays;
  - rebuild every vertex every frame;
  - a NEAR plume is about 6,000–7,000 vertices: 3 shells × 31 × 16 quads, plus diamonds, glow and splash.
- So Rocketify's cost grows with the number of visible near plumes, while the particles' cost grows with the number of particles alive.

## 2. Changes that alter nothing visible

These change no pixels. Each one can be checked against the existing mesh tests, which compare the vertex output exactly.

1. **Work out each grid vertex once, not four times.** *Done in 0.7.0; bit-exact with 0.6.6, pinned by a golden test.*
   - `ringVertex` (`PlumeMeshBuilder.java:310`) runs once for every quad corner (`:300-303`), so up to four neighbouring quads recompute each ring point.
   - Each computation includes 3–6 hash calls, the colour gradient and the flutter.
   - Fix: fill a small reusable grid of positions and colours per shell first, then emit the quads from it.
   - **This is the biggest win: the maths drops by about 4×.**
2. **Move per-shell constants out of the vertex loop.** *Done in 0.7.0.* `chaosStart`, `powerClamped` and `powerFlutterMul` (`:316-320`) are recomputed for every vertex but never change within a shell.
3. **Stop allocating in `nozzleGlow`.** *Done in 0.7.0.* It creates two small arrays for every plume on every frame. Make them fields. This is the only breach of the no-allocation-per-frame rule found so far.
4. **Reuse the sheath for the depth pass.** *Done in 0.7.0: the depth hull is teed from the colour build; `buildDepthHull` stays as the test reference.* Under a shaderpack, `buildDepthHull` (`:178`) builds the outer shell a second time. Keep the sheath positions from the colour pass and feed them to the depth queue.
5. **Skip what is not drawn.** *Done in 0.7.0: parts that would draw at zero alpha are skipped, and the depth hull is still written when anything draws.*
   - Skip any shell whose alpha has faded to near zero: a thruster fading out, or a dim RCS tip.
   - Skip diamonds whose altitude fade has reached 0.

## 3. Changes that save a lot and are tuned by eye

6. **Pick the level of detail by screen size, not distance.** *Done in 0.7.0, coarsen-only: a plume never gets more detail than 0.6.6 gave it. Size is max(length, 4 x base radius), reference 20, 10% hysteresis.*
   - A 100-block plume 128 blocks away still fills the screen. A 4-block RCS puff at 40 blocks is a few pixels.
   - Choose the level of detail from length ÷ distance. RCS clusters gain the most.
7. **Use fewer rings where the plume is calm.** *Open, not in 0.7.0. Reason: deferred (Ruling P-5). It is tuned by eye and 0.7.0 keeps the look unchanged.* The straight first quarter, before the bend and the flutter, can use about half as many rings as the curved, fluttering tail, which is where the eye looks.
8. **Update far plumes less often.** *Open, rejected for 0.7.0 for quality (Ruling P-5): redrawing cached vertices risks far plumes lagging.*
   - Beyond `lodFar`, rebuild a plume every 2nd or 3rd frame and redraw the cached vertices in between.
   - The flutter already changes only 9–18 times a second, so this barely shows.
9. **Tighten the default view distance.** *Open, deferred by the user (Ruling P-5). It pairs with F-1.*
   - `maxRenderDistance` defaults to 16384, so every loaded ship's plume renders.
   - Something like 512–1024 still covers watching a launch.
   - See feature F-1: the engine glow should stay visible past this.

## 4. Do not cut these

They make the look:
- the streak shell on near plumes;
- the tail flutter;
- the nozzle glow;
- the axial colour gradient.

All four are cheap once items 1 and 2 are done. The far level of detail already drops the sheath and the diamonds.

## 5. Profiler results

### First round (2026-12-05)

Engines were unmerged, on one ship. The FPS numbers below were reported by the user; frame time is 1000 / FPS.

| Engines | CPS only (FPS / ms) | Rocketify (FPS / ms) | Rocketify extra per engine |
| --- | --- | --- | --- |
| 0 (baseline) | 141 / 7.1 | 141 / 7.1 | – |
| 6 | 134 / 7.5 | 98 / 10.2 | 0.52 ms |
| 21 | 116 / 8.6 | 47 / 21.3 | 0.68 ms |
| 42 | 105 / 9.5 | 27 / 37.0 | 0.71 ms |

- **Rocketify costs about 0.7 ms of frame time per visible unmerged plume, and the cost grows linearly.** CPS costs about 0.06 ms per engine, so Rocketify is roughly 12× more expensive per engine.
- This fits the mesh being rebuilt every frame: each NEAR plume is about 7,000 vertices, and each vertex is worked out up to 4 times (item 1). The baseline profile shows Iris active, so the depth hull also builds the outer shell a second time (item 4).
- **The spark files cannot show where that time goes.** All six firing runs sampled the `Server thread`; only `BASE (NO FIRING)` sampled the `Render thread`. The plume is built and drawn on the render thread, so it is absent from the firing profiles.
- **Next measurement:** redo the 42-engine runs, with Rocketify and with CPS only, using the same thread choice as the baseline run (`Render thread`).

Rank items 1–9 by measured cost once the render-thread profiles are in.

## 6. Issues found from the 0.6.6 play test (2026-12-05)

- **C-1: collision gives out after 2–3 unmerged engines.** *Fixed in 0.7.0; whether the diagnosis was right is confirmed with the `-Drocketify.debugCollision=true` counters in game.*
  - This is an optimization cap behaving like a limit; nothing in the code is meant as a per-engine limit.
  - **The cap:** `maxRaysPerTick` (256) is a global per-tick allowance. One cast costs 5 rays × (1 + the number of other sublevels inside its search box). The candidate cap is 50, so a single cast can cost up to 255 rays.
  - **The box is large:** the plume length (up to 200) plus a radius of at least `splashMaxRadius` (24). With 30 or more other sublevels inside it, one cast eats most of a tick's budget. From 3 engines on, the casts no longer fit.
  - **Refused casts starve:** a refused cast retries next tick in fixed registry order, so the same clusters keep winning and the later ones never cast. Their plumes then pass through blocks.
  - **Fix:**
    - shrink the box to the rim radius, since the splash does not need ray coverage;
    - when the budget is short, cast against the world plus as many candidates as fit, instead of all-or-nothing;
    - retry refused casts least-recently-cast first.
- **L-1: merged single engines outgrow multiblocks.** *Fixed in 0.7.0 with the proposed table (21 / 31 / 65 / 110 / 200).*
  - Today a 2x2 of 1x1 engines reaches 91 blocks against a 2x2x2 multiblock's 40. Even 2 merged engines reach 56.
  - Cause: `clusterMax` grows on a log curve toward `clusterMaxLength` (200, raised from 100 in 0.5.0).
  - Proposal: when every member is 1x1, raise that curve's progress to the power 3.

    | Merged 1x1 engines | 2 | 4 | 9 | 16 | 33 |
    | --- | --- | --- | --- | --- | --- |
    | Length now | 56 | 91 | 133 | 163 | 200 |
    | Length proposed | 21 | 31 | 65 | 110 | 200 |

  - Clusters that contain a multiblock keep the current curve. Four 2x2 multiblocks still reach 145, more than 16 single engines (110).
- **V-1: the fiery tail and splash look stop-motion.** *Fixed in 0.7.0: variance-preserving value-noise blend, 24/s raging and 12/s others, diamond flicker 20/s, time-based collision cut ease.*
  - The tail flutter, the tip whip and the splash tongues pick a new random frame at fixed steps: 18/s on raging styles, 10/s otherwise. Everything else (the texture flow, the length and the bend) moves smoothly every frame, so the jumps stand out.
  - Cheap fix: blend each random value between the current step and the next with a smoothstep. That is value noise in time, which costs one extra hash per term. With item 1, the net cost is still lower than today.
  - Optionally raise the raging rate to about 24/s.
  - Related: the collision cut eases by a fixed 0.35 per frame, which depends on frame rate and steps with the 10/s casts. Switch it to the same time-based ease as the length.

## 7. Feature notes (not scheduled)

- **F-1: lit engines visible from the ground.** *Open, not in 0.7.0. It only matters once item 9 lowers the default view distance, so it waits with item 9.*
  - The bright nozzle throat and bell cylinder always renders out to the maximum plume range (16384), whatever `maxRenderDistance` the user sets.
  - This lets players on the ground still see lit engines, even if item 9 lowers the default.
  - It pairs with item 9: the full plume is culled by the user's distance, while the glow alone carries on to 16384.
  - Its cost is small: a few cylinders and discs per engine, and it could use the cheapest level of detail at long range.
