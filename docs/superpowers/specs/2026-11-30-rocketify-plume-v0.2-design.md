# Rocketify Plume v0.2: Design

- Status: draft, awaiting approval
- Date: 2026-11-30
- Builds on: `2026-11-30-rocketify-plume-design.md` (v0.1.0). Everything in v0.1.0 stays unless this document changes it.
- Branch: `feat/plume-v0.2.0`, from `feat/plume-v0.1.0` at `5f25107`. NewtonThree changes go on `feat/rocketify-cone`.

## 1. Intent

The user tested v0.1.0 in game, under Iris with the Solas shaderpack, with up to 33 engines lit. Performance felt fine, though there is no spark profile yet.

The core works, but the testing showed:
- two visible bugs: the plume vanishes against the sky, and it passes through other ships;
- a blink when a plume shuts down;
- a list of look and feel changes so the plume reads like a real methalox engine (Raptor 3).

v0.2 fixes the bugs, applies the look changes, replaces the length model with the one the user asked for, and adds clustering across sublevels (ships).

## 2. Goals

1. **Sky bug.** Plumes stay visible against the sky under shaders, in every `renderMode`.
2. **Ship collision.** A plume hitting another ship is cut at that ship's surface, and its splash lies on that surface at the correct angle.
3. **No blink.** A plume never disappears for a frame or tick when power changes: powered → fading → off, startup, or throttle changes.
4. **Collision rate.** Collision refreshes at 8 Hz by default, and any rate from 1 to 20 Hz works.
5. **None style.** A new `None` style draws nothing. CPS's plume is also suppressed, and no collision runs.
6. **Streaks.** Fast, thin, colour-shifted streak lines: Plasma, Traditional and Vent get them; Ion does not.
7. **Look changes.**
   - Plasma moves to blue-purple.
   - The inner bright cylinder is removed.
   - Texture flow is at least 32× faster.
   - The tail is chaotic and fast.
   - The diamond-waist widening peaks at 1.4× instead of 2×.
   - Shock diamonds follow the real cell structure (§6.6).
8. **Length model.** The user confirmed this model: a hard 200 m internal cap, with separate maxima for a single engine, a multiblock engine and a cluster (§6.7).
9. **Render distance.** The 256-block cap is lifted, up to 16384 (§6.8).
10. **Cross-sublevel clustering.** Thrusters on different ships that point within the cluster angle of each other merge into one plume.
11. **NewtonThree debug cone.** A client-side debug option draws each active thruster's push cone.

## 3. Non-goals

- Spark profiling. The user runs it.
- New thruster types, or dyeing. Dyeing stays out; it is broken in CPS.
- Changing NewtonThree's physics (force model, sampling) beyond reading the new length model and widening through the existing API.
- Shader-specific code paths per pack. The fix must stay pack-agnostic.

## 4. Anti-goals (failure even if it technically works)

- A noticeable FPS cost at 30+ engines compared with v0.1.0.
- The sky fix makes the plume hide water, glass, particles or terrain behind it, or changes anything when no shaderpack is active. Solas sky clouds directly behind a plume are the one accepted exception (§6.1).
- Plume layers cut each other off, or the plume flickers with draw order.
- CPS's own plume or particles showing at the same time as Rocketify's.
- A cross-ship cluster that lags behind, or detaches from, the ship that draws it while ships move.
- Streaks that read as green, or Ion getting streaks.

## 5. Approaches (chosen by the user)

| Area | Chosen | Rejected, and why |
|---|---|---|
| Sky bug | **A: invisible depth pass.** After the colour pass, draw the outer shell again with colour writes off and depth writes on. | **B: let the whole plume write depth.** The inner layers and diamonds would hide each other by draw order, and translucents behind the plume would be cut off. |
| Cross-ship clustering | **A: one grouping pass in world space.** Every source is converted to world space each tick; the leader's ship draws the plume, converted back into its local space every frame. | **B: group per ship, then merge groups across ships.** Two code paths and two sets of rules for no gain. |
| Streaks | **A: one extra thin shell with a fast-scrolling line texture,** tinted per style with two alternating colours. | **B: separate moving line quads.** Per-line bookkeeping and many more vertices; risky at 33 engines. |
| Ship collision | Re-cast each ray in the local space of every other ship it crosses. | No real alternative. Sable's `clip` does not see other sublevels. |
| Blink | A client-side fade-out hold per plume, plus per-frame easing of length and brightness. | No real alternative. |

## 6. Design

### 6.1 Sky bug: depth pass

**Cause.** The cause is confirmed by testing all three render modes.
- Every plume render type uses `COLOR_WRITE` only.
- In a deferred shaderpack (Solas), pixels whose depth is still the far plane are treated as sky, and the composite passes paint sky or fog over them.
- Against terrain, the depth buffer already holds the terrain's depth, so the plume survives.

**Fix.**
- Add one depth-only render type per mode: same shader shard and vertex format as the mode, `DEPTH_WRITE` write mask, no blending, `NO_CULL`, `TRANSLUCENT_TARGET`.
- After the colour geometry of a plume is submitted, submit the **outer shell only** again through this type.
  - That is the sheath. If the sheath is removed or skipped at some LOD, use the outermost shell drawn.
  - Also include the splash disc when it is drawn.
- Because it is drawn after the colour geometry in the same buffer batch, it never hides the plume's own layers.
- The shell still fails the depth test where terrain is in front, so nothing changes there.

**Side effect, and how it is contained.** The user decided this. Any depth write makes things drawn later fail the depth test behind the plume. To contain that:
- **Shaders only.** The depth pass runs only when `IrisApi.isShaderPackInUse()` is true. Vanilla has no sky bug, so without shaders nothing changes from v0.1.x.
- **Last in the frame.** Plumes record their outer-shell geometry during the BE render, without allocating per frame. The depth pass for all queued plumes is then drawn at the **latest world render stage** (`RenderLevelStageEvent` `AFTER_LEVEL`, or `AFTER_WEATHER` if `AFTER_LEVEL` is unavailable or unsuitable under Iris).
  - That is after translucent terrain, particles, clouds and weather, so nothing in the world draws after it and nothing is hidden.
  - It is still before Iris's composite passes, where Solas paints sky and fog.
- The depth pass is skipped during the shadow pass (`IrisApi.isRenderingShadowPass()`).
- **Priority if a clash remains.** Visibility against the sky wins: it is the mod's core objective. If Solas draws its own sky clouds in composite, clouds directly behind a plume may not show through it, and that is accepted. The plume must never hide water, glass, particles or terrain.
- **Builder check.** Verify in the dev client that the depth written at the chosen stage lands in the depth texture Iris passes to composite (depthtex0). If it does not, record why and fall back to the closest stage that does.

**Config.** `ClientConfig.depthPass` (boolean, default `true`) turns the depth pass off if a pack misbehaves with it.

**Verification.** In game under Solas:
- against the sky, the plume is visible in all three modes;
- water, glass and particles behind the plume are still visible through it;
- without shaders, rendering is unchanged.

### 6.2 Collision with other sublevels

v0.1.0 casts 5 rays per cluster with `level.clip`. These hit the world, and in practice the cluster's own ship, but not other ships.

**Change.** For each ray:
1. Cast `level.clip` as today, giving world distance `dWorld`, or none.
2. Query `Sable.HELPER.getAllIntersecting(level, rayBox)`, where `rayBox` is the AABB of the ray segment from the start to the current best hit, or to the full length if there is no hit. Skip the cluster's own sublevel(s) and removed sublevels.
3. For each candidate sublevel `S`:
   - transform the ray start and direction into `S`'s plot space with the inverse of `S.logicalPose()`;
   - `clip` in the same level using plot coordinates;
   - if it hits, convert the hit point back to world space and the face normal with `transformNormal`, and keep it if it is closer than the best so far.
4. The closest hit over the world and all candidates wins. Its world normal feeds the existing chain (world → frame-local → plume-local).

**Cost.**
- Candidate queries run only on rays already being cast, which are budgeted by `maxRaysPerTick`.
- A clip inside a candidate counts as one extra ray against the budget. When the budget refuses, keep the previous result, as today.
- With no ship in the path the cost is one AABB query per ray. The builder may cache the candidate list per cluster per cast rather than per ray.

**Splash.** The splash disc already orients to the stored plume-local normal, so it lies on the other ship's surface. Between casts the stored normal is reused; per-frame easing of the cut stays.

**Verify early.** The builder must check that `Sable.HELPER.getAllIntersecting` works on the client level (`ClientLevel` / client sublevels). If it does not, find the client equivalent in Sable before building on it.

### 6.3 No blink on state changes

**Cause.** When power drops, the client sees a tick or two where `getPower() ≈ 0` but `isFadingOut()` is not yet true. The CPS sync is async. `PlumeActivity.isActive` returns false, the source is untracked, and the plume disappears, then comes back for the fade. Startup and cluster leader changes cause similar one-frame gaps.

**Fix.**
- **Hold.** A tracked source that goes inactive is not dropped at once. It enters a client-side fade:
  - visual power decays from its last value to 0 over `fadeTicks` (config, default 10 ticks = 0.5 s);
  - it is dropped when the fade completes, when the BE is removed, or when the style becomes None.
  - If the thruster becomes active again during the fade, it resumes from the current faded value, with no jump.
- **Ease.** Each cluster keeps a drawn length and a drawn brightness, eased toward their targets every frame with a frame-rate-independent exponential: `k = 1 − exp(−dt / τ)`, τ ≈ 0.08 s. This covers power changes, startup, cluster merges and splits, and leader changes.
  - A new cluster starts at length 0 and grows.
  - A cluster that inherits members from a previous cluster starts from that cluster's drawn values, so there is no pop on leader change.
- **Regroup without a gap.** When a rebuild changes a cluster's leader, the new leader draws in the same frame the old leader stops. There is never a frame where neither draws.

### 6.4 Collision rate

- `collisionRaysPerSecond` default changes from 5 to **8**.
- Due logic becomes fractional, so any rate in 1..20 is exact on average: a cast is due on tick `t` when `floor((t + phase)·rate/20) ≠ floor((t − 1 + phase)·rate/20)`.
- At 8 Hz this alternates intervals of 2 and 3 ticks. `phase` stays a per-cluster hash in [0,20).
- `0` still disables collision.

### 6.5 None style

- `PlumeStyle` gains `NONE`. It is the last value, after VENT; existing saved ids keep their meaning, and ids out of range fall back to the default.
- The item cycles through it.
- With NONE:
  - the CPS plume and particles stay suppressed (override on);
  - no Rocketify plume is drawn;
  - the thruster is not tracked, so it costs nothing and never joins a cluster;
  - no collision runs.
- The NewtonThree API reports length 0 for NONE, so NewtonThree falls back to its own config. **Builder note:** check this matches intent. A thruster with a None plume should still push with NewtonThree's default cone.
- Item tooltip and name show "None".

### 6.6 Look changes

All starting values below are to be tuned in game.

**Plasma palette.** Shift to blue-purple:
- core near-white lilac, e.g. 0xFFEDE6FF;
- body blue-violet, e.g. 0xFF7A7CFF;
- sheath deep violet, e.g. 0xFF5A3CC8;
- diamonds white-lilac with a pink-orange fringe.

No green anywhere.

**Inner cylinder removed.** The core shell is no longer drawn for any style.
- Brightness moves to the body shell: its alpha rises so the overall brightness stays similar.
- The bright centre comes from the diamonds and the streak shell instead.
- The vertex budget drops by one shell.

**Texture flow.** UV scroll speed is multiplied by **32** relative to v0.1.0 for every style; the style's `scrollSpeed` stays a relative factor. If 32× aliases visibly at 20 fps or more (strobing), the builder may use two offset layers of the same texture at different speeds instead of a single faster scroll, but the perceived speed must be at least 32×.

**Chaotic tail.** Over the last 30% of length (t ∈ [0.7, 1]):
- radius jitter rises to ±20% (was ±12%);
- jitter changes every 2 game ticks (was slower), using two summed noise frequencies;
- vertex alpha at the tail is broken up with noise so the end looks ragged rather than a clean fade.

All of this is deterministic from (seed, time), with no per-frame allocation.

**Widening.**
- The diamond-waist profile peaks at **1.4×** at t = 1/3 (was 2.0×): `diamondProfile` = 1 → 1.4 → 1.
- `StyleTable.peakRadiusFactor` returns 1.4 for DIAMOND_WAIST.
- The NewtonThree cone via `plumeMaxRadius` narrows to match automatically.
- WIDENING styles (Ion 2.0, Vent 2.5) keep their end scales.

**Shock diamonds (cell structure).** The user confirmed this structure, from their annotated photo:
- Starting at the nozzle: a **dark expansion cell**, then an **X** where the shocks cross the axis, then a **bright diamond**, then the next dark cell, the next X, the next diamond, and so on.
- The bright diamond is a bicone (a rhombus in section) with its tips on the axis. Its widest point is **¾ of the local plume diameter** at that position.
- Bright diamonds are separated by dark gaps. The first diamond starts after the first dark cell, not at the nozzle.
- Each successive cell, dark plus bright, is about 8% longer than the previous one and fainter. Diamond alpha falls off along the plume.
- The plume's outer edge narrows toward each bright diamond's widest point and widens after it. The existing pinch follows the diamond positions: minimum radius at each diamond's widest point, maximum in the middle of each dark cell.
- Cell length scales with the local plume radius: cell ≈ 2 × local diameter, and dark length ≈ bright length. Diamonds are placed only where the whole diamond fits before the cut.
- `maxDiamonds` still caps the count.

### 6.7 Length model

The user confirmed this model.
- **Hard cap:** a constant 200 m (`PlumeMath.HARD_MAX_LENGTH`). No combination of config, style or clustering exceeds it.
- **Config (server):**

| Key | Default | Range | Meaning |
|---|---|---|---|
| `minPlumeLength` | 4 | 1–200 | Length at redstone level 1, for any engine. |
| `singleEngineMaxLength` | 20 | 1–200 | Full-power length of one 1×1 engine. |
| `multiblockMaxLength` | 40 | 1–200 | Full-power length of one multiblock engine (2×2 or 3×3) alone. |
| `clusterMaxLength` | 100 | 1–200 | Full-power length a merged cluster can grow to. |

- `maxPlumeLength` and `clusterLengthGain` are **removed**. If old keys are present in an existing config, NeoForge drops them; the README notes the change.
- **Engine base maximum `Mbase`:** `singleEngineMaxLength` for a 1×1 engine, `multiblockMaxLength` for a multiblock.
- **Cluster growth:** `N` = engine-equivalents in the cluster (1×1 = 1, 2×2 = 4, 3×3 = 9, summed).
  - With `N1` = the equivalent of the cluster's largest single member and `Nfull` = 33, a fixed constant matching the user's 33-engine test pad:
    `Mcluster = Mbase + (clusterMaxLength − Mbase) · clamp(log2(N/N1) / log2(Nfull/N1), 0, 1)`
  - A lone engine (N = N1) gets `Mbase`. Growth is logarithmic and reaches `clusterMaxLength` at 33 engine-equivalents.
  - If `clusterMaxLength < Mbase`, use `Mbase` (clusters never shrink plumes).
- **Power scaling:**
  - `length = lengthFor(n, min(minPlumeLength, M), M) · style.lengthMul`, with `M = Mcluster`;
  - then `min(length, 200)`;
  - `n` = cluster visual power (as v0.1.0).
- **API:** `plumeLength(be)` uses the same model for a lone thruster (no clustering), so NewtonThree's cone matches a lone plume.
- **Builder-left:** `Nfull` may become a config key if tuning shows the need. It starts as a constant.

### 6.8 Render distance

- `maxRenderDistance` range becomes 16–16384, default 256.
- A client mixin on each of the five CPS thruster renderers makes `getViewDistance()` return `maxRenderDistance` while the override is on, and CPS's own value otherwise. LiquidVector keeps its v0.1.x `shouldRenderOffScreen` fix.
- The render-bounding-box inflation stays as is.
- **Limit.** A plume can only draw while Minecraft (or Sable, for ships) still renders that thruster's block entity: in practice the client's chunk render distance, plus whatever range Sable renders sublevels at. The README states this, so users know 16384 is a ceiling, not a promise.
- Distance culling and LOD use the cluster centroid, as in v0.1.x.

### 6.9 Streak shell

- **Geometry.** A thin extra shell between body and sheath, at radius 0.85 × body radius, same segments and LOD rules as the body, same render type as the plume.
- **Texture.** A new `streaks_fast.png`, generated by `tools/gen_textures.py`, with sparse, thin, bright lines along the flow direction and transparent elsewhere.
- **Motion.** The shell scrolls 1.5× faster than the body. Each segment column gets a slight per-column speed variation from a hash, so lines don't move in lockstep.
- **Colour.** Two tints alternate around the circumference: even columns get tint A, odd columns tint B, blended across the column.

| Style | Tint A | Tint B |
|---|---|---|
| Plasma | orange 0xFFFF9A3C | purple 0xFFB070FF |
| Traditional | orange 0xFFFF8A2A | blue-purple 0xFF8A7CFF |
| Vent | white 0xFFF4F4F4 | white 0xFFE0E0E0 |
| RCS | white 0xFFFFFFFF | pale blue 0xFFDDE4FF (subtle; builder may disable) |
| Ion | no streak shell | — |

- **Alpha.** `bodyAlpha × 0.6`, fading with the same t-fade as the body, and broken up with the chaotic tail noise near the end.
- **New style fields.** `StyleParams` gains `streakArgbA`, `streakArgbB` and `streaks` (a boolean).

### 6.10 Cross-sublevel clustering

- **World space.** Every tick, each tracked source's nozzle position and exhaust direction are converted to world space with its sublevel's `logicalPose()`, or used as-is for world thrusters.
- **One pass.** One grouping pass runs over all sources, regardless of sublevel. The rules are unchanged:
  - merge radius = `clusterRadius × width`;
  - join if the distance is ≤ max(rA, rB) + 0.05;
  - and the angle between exhaust directions is ≤ `clusterMaxAngleDeg` (default 10°, which matches the user's "90° vs 81° should merge" example).
- **Leader.**
  - The leader is the active member with the lowest stable sort key, as v0.1.x.
  - The leader's renderer draws the cluster. The cluster's world centroid and axis are converted into the leader's frame-local space **every frame**, using the leader sublevel's interpolated render pose for that frame.
  - So the plume stays attached to the leader's ship even when the other ships move.
- **Regrouping.**
  - Grouping runs every `clusterRebuildTicks` (default 10).
  - Positions and axes of existing clusters are refreshed every tick from the current member poses, so a cluster never shows stale geometry between rebuilds.
  - A cluster splits at the next rebuild after its ships separate.
- **Collision** uses the cluster's world-space origin and axis directly, with the own-sublevel skip from §6.2 extended to all sublevels that contain members.
- **Render bounding box.** The leader's bbox inflation must cover members on other ships: inflate by the distance from the leader to the cluster centroid plus the cluster's maximum reach.
- **Cost.** One pose transform per source per tick. The grouping algorithm is unchanged.

### 6.11 NewtonThree debug cone

- `NewtonConfig` client section, or a new CLIENT config spec if NewtonThree has none: `debugCone` (boolean, default false).
- When true, the client draws each active thruster's push cone with debug lines (`RenderType.lines()`), in world space:
  - the axis line;
  - four generatrix lines;
  - two rings: at the nozzle (radius 0) and at the end cap.
- The cone shape uses the same length and half-angle the server sampler would use: the NewtonThree config, or the Rocketify bridge when `scaleConeWithPlume` is on and Rocketify's override is active.
  - On the client, the bridge reads Rocketify's API, which in turn must read the **synced** server values (the v0.1.x `SyncedServerValues` mirror) when called on the client.
  - The builder adds a client-safe path in the API for this, and does not reach client classes from common code.
- Only thrusters within 64 blocks of the player are drawn.
- No server cost. NewtonThree stays independent: with Rocketify absent, the cone uses NewtonThree's own values.
- **Scope (user decision):** exact in singleplayer and LAN only.
  - NewtonThree's settings are a COMMON config, which is not synced. On a dedicated server, the drawn cone uses the client's own copies of `plumeLength`, `plumeHalfAngleDeg` and `scaleConeWithPlume`, so it can differ from the server's.
  - NewtonThree's README says so. No networking is added to NewtonThree.
- `debugCone` itself may live in the COMMON config (simplest, and harmless on a server) or in a new CLIENT spec. The builder follows NewtonThree's existing pattern.

## 7. Config changes summary

| Side | Added | Changed | Removed |
|---|---|---|---|
| Server (Rocketify) | `singleEngineMaxLength`, `multiblockMaxLength`, `clusterMaxLength` | — | `maxPlumeLength`, `clusterLengthGain` |
| Client (Rocketify) | `depthPass`, `fadeTicks` | `collisionRaysPerSecond` default 5 → 8; `maxRenderDistance` range to 16384 | — |
| Client (NewtonThree) | `debugCone` | — | — |

The synced server-values payload (v0.1.x) carries the new server keys instead of the removed ones.

## 8. Testing

- **Unit tests (pure maths, no Minecraft):**
  - the new length model: 1×1 at full power = 20; multiblock alone = 40; 33-equivalent cluster = 100; never above 200; power scaling between min and M; clusterMax < Mbase clamps;
  - fractional due-logic: exactly 8 casts per 20 ticks at 8 Hz, and exactly r casts per 20 ticks for every r in 1..20;
  - `diamondProfile` peak 1.4;
  - diamond cell placement: first diamond after a dark cell, widest = 0.75 × local diameter, cells growing ~8%, none past the cut;
  - fade-hold decay and resume;
  - easing convergence;
  - cross-frame grouping with poses (two frames, a 9° angle merges and 11° doesn't);
  - None style is never tracked;
  - mesh: no core shell; streak shell present for Plasma, absent for Ion; vertex counts.
- **Release checklist additions (user, in game, Solas):**
  - plume visible against the sky in all three modes;
  - water, glass and particles visible behind the plume; vanilla (no shaders) unchanged;
  - a plume hitting another ship cuts, and its splash lies on that ship;
  - no blink on shutdown, startup or throttle;
  - the None style;
  - streak colours;
  - the diamond structure looks right;
  - the length model at 1 / multiblock / 33 engines;
  - render distance beyond 256 (and its real limit);
  - a cross-ship cluster stays attached while both ships move;
  - the NewtonThree debug cone matches the push;
  - spark at 33 engines.

## 9. Left to the builder

- The exact mechanism that guarantees depth-pass ordering (§6.1), with the reason recorded.
- The exact colour values, streak texture design, noise functions and easing τ, starting from the values given here.
- Whether RCS gets streaks.
- Caching of sublevel candidates per cast.
- Whether `Nfull` becomes a config key (only if tuning needs it).
- NewtonThree client config wiring, following that repo's patterns.
