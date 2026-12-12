# Rocketify Plume

A NeoForge 1.21.1 mod that replaces the thruster plumes of Create Propulsion: Simulated (CPS) with a mesh rocket-engine plume built to work with shaderpacks (Iris/Sodium).

## What it does

CPS draws thruster exhaust as a particle trail and as a 3D mesh with its own shader. The mesh does not render under Iris shaderpacks. Rocketify Plume replaces both paths. While the override is on, every CPS thruster shows a Rocketify plume, whatever CPS's own plume type is set to.

- The plume is plain mesh geometry drawn through vanilla render types, which Iris redirects to the shaderpack. There are no particles and no custom shader.
- Plume length follows the thruster's thrust. With the defaults, redstone level 1 gives 4 blocks and level 15 gives 20 blocks for a single engine, 40 for a multiblock engine, and up to 200 for a large cluster (see Merged plume length).
- Thrusters that point the same way and sit close together merge into one wider, longer plume (engine clustering). This also works between different ships (sublevels).
- A plume stops where it hits a block, or another ship, and spreads into a flat splash on that surface (collision and splash).
- Plumes fade out when a thruster shuts down, and length and brightness ease to new values instead of blinking.
- Shock cells (a dark cell, then a bright diamond) are drawn on the Plasma, Methalox, Traditional, Solid and RCS styles.
- Plasma, Methalox, Traditional and Solid plumes carry random flowing streaks just outside the body, moving at the same speed as the plume texture. Ion, Vent and RCS have none. There is no inner core.
- Styles with shock diamonds have a bright white glow at the nozzle throat, drawn at every level of detail.
- Methalox, Traditional and Solid have a raging tail: from 5/8 of the length the tip flutters sideways, harder at higher thrust. The flutter, the splash tongues and the diamond flicker change smoothly from frame to frame (see Smooth flutter).
- Where a plume hits a surface, the splash has animated flame tongues around its edge and billows up off the surface.
- The plume bends away from sideways motion (see Plume bend).
- At high altitude the plume widens like an engine in thin air, and the shock diamonds fade out (see Altitude expansion).
- Under a shaderpack, plumes are drawn after the deferred sky pass, and an optional depth pass stops deferred packs (for example Solas) from painting the sky over the plume.
- Optionally, NewtonThree's push cone can follow the plume size (see NewtonThree integration).

## Plume styles and the item

There are eight choices, listed in picker order:

| Style | Look | Diamonds |
| --- | --- | --- |
| Plasma | Blue-purple, with subtle orange, blue and purple streaks | Yes |
| Methalox | Raptor-like: deep blue at the nozzle, purple in the middle, orange and purple toward the tip. Strong tail streaks and a raging, fluttering tail | Yes |
| Traditional | Orange fire with intense blue/purple oxidiser streaks and a raging, fluttering tail | Yes |
| Solid | Solid-rocket booster: diamonds only in the first 3/8, then a chaotic, fiery, fluttering tail | Yes |
| RCS | White, crisp, small (half width and length). Fades evenly to about two thirds of its opacity at the tip, and reacts 3x faster than main engines | Yes |
| Ion | Bluish-white, faint, fans outward, no streaks | No |
| Vent | Cloudy white, billows and expands, no streaks | No |
| None | Hides the plume entirely | No |

Plumes expand about 1.4x over their length, the texture flows much faster than in 0.1.0, and the tail is chaotic rather than a smooth cone.

Shock cells: each diamond is preceded by a dark cell, and is three quarters of the local plume diameter wide. Cells grow about 8% each and get fainter, and the plume edge pinches by 12% at each diamond. The `maxDiamonds` key limits how many are drawn.

None is also useful on a thruster you do not want a plume on. A thruster that has never been set gets a default by type: ion and ion vector thrusters use Ion, solid fuel thrusters use Solid, and everything else uses Plasma.

When thrusters with different styles merge into one cluster plume, the style highest in this list wins: Plasma, Solid, Methalox, Traditional, Vent, RCS, Ion, None. Before 0.5.0 the most common style won.

Styles are saved on the thruster by their position in an internal list, and new styles are added at the end of it, so thrusters set in older versions keep their style.

To change the style, use the "Rocketify Plume" item (`rocketify_plume:rocketify_plume`). It has its own icon.

- Hold the item in your main hand. Above the hotbar, in the style of Create's schematic tool, it shows "Hold [LEFT ALT] to Expand" and, below that, the selected style.
- Hold the expand key (Left Alt by default; rebind it in Controls under Rocketify Plume) to open the panel. It eases in over about a second, fast at first. It shows "[SCROLL] to Cycle Plume Style" with a position counter, a carousel centred on the selection (Plasma, Methalox, Traditional, Solid, RCS, Ion, Vent, None), and a strip with the style's description and "Right-click a thruster to apply." Scroll to pick; the hotbar does not move. The selection's frame stays dim until the server confirms the pick.
- The "Rocket-tify your Thruster" sound tool uses the same HUD, with sounds in the same order, slot for slot: Plasma 1 through Vent 1, None (silent), then Auto. Auto picks the sound that matches the plume, and a None plume is silent.
- Each scroll step plays a soft click whose pitch rises along the list.
- Right-click a CPS thruster to apply the selected style. Right-click no longer cycles. On a multiblock thruster the click applies to its controller.
- Applying plays a chime at the thruster, and the action bar shows "Applied: <style>". The item only works while `overrideCpsPlumes` is on. The style is saved with the thruster and synced to clients.

Limits:
- The selection cannot be changed with the tool in the off hand. Right-click from the off hand applies the style stored on that off-hand stack, which is usually Plasma.
- On a server older than 0.3.0, the picker does not change the selection, and right-click keeps the server's old cycling behaviour.
- 0.3.0 added a synced data component, so a 0.2 client probably cannot join a newer server. Update clients with the server.
- Methalox and Solid were added in 0.5.0. Use the same version on the server and on every client.

## Merged plume length

A merged plume grows with the number of engines in it, from the engine's own maximum toward `clusterMaxLength`, reaching it at 33 engine-equivalents (a 2x2 counts as 4, a 3x3 as 9). The growth is logarithmic.

Since 0.7.0, a cluster made only of 1x1 engines grows more slowly at first: its progress along that curve is cubed. So a small group of single engines stays shorter than a multiblock engine, and a 2x2 of singles is shorter than one 2x2x2 multiblock. With the defaults (single engine 20, multiblock 40, cluster maximum 200), at redstone level 15:

| Merged 1x1 engines | 2 | 4 | 9 | 16 | 33 |
| --- | --- | --- | --- | --- | --- |
| Length in blocks, 0.7.0 | 21 | 31 | 65 | 110 | 200 |
| Length in blocks, 0.6.6 | 56 | 91 | 133 | 163 | 200 |

A cluster that contains any multiblock engine keeps the old curve, so four 2x2 multiblocks still reach 145 blocks, more than 16 single engines (110). No plume is longer than 200 blocks.

## Smooth flutter

The raging tail, the tip whip, the splash flame tongues and the shock-diamond flicker pick new random values at a fixed rate. Before 0.7.0 each value jumped to the next one, which looked like stop-motion next to the smooth texture flow, length and bend.

- Now each value is blended between the current step and the next one with a smoothstep, using a blend that keeps the amount of variation constant, so the flutter does not weaken in between.
- The rate is 24 steps a second on the raging styles (it was 18) and 12 on the others (it was 10). The diamond flicker runs at 20.
- The collision cut now eases by time, not by a fixed amount per frame, so it no longer depends on frame rate. RCS plumes still snap to the cut.

## Plume bend

When a thruster moves sideways, its plume bends away from the motion, like exhaust in a crosswind. Tumbling bends it too.

- Bending starts at 8 m/s of sideways speed and is full at 45 m/s (smoothstep). This band is fixed and not configurable.
- Merged plumes bend less: their strength is divided by n^0.75, where n is the number of engine-equivalents (a 2x2 counts as 4, a 3x3 as 9).
- The first quarter of the plume stays straight and the remaining three quarters curve. Shock diamonds in the curved part follow the bent centreline.
- At full strength the tip points up to `bendMaxAngleDeg` off the thrust axis.
- The bend eases in and out over about 0.25 s (RCS: 3x faster).
- A plume that is hitting something stays straight, so the splash stays where the collision ray hit.
- Flying straight along the thrust axis never bends the plume.
- Set `plumeBend` to false to turn it off.

## Altitude expansion

As a plume climbs, the air thins and the exhaust spreads out, as on a real launch.

- The plume's outward angle grows with world height: 0 degrees at `expansionMinY` (default 5000) and 45 degrees at `expansionMaxY` (default 85000). In between it grows linearly with height.
- Along the plume the widening is slightly bell-shaped: it flares right from the nozzle and eases toward the tip.
- Shock diamonds fade out as the plume expands, and are gone by about 70% of the way to full expansion.
- The height used is the plume's world Y, so ships parked at normal build heights are unaffected with the defaults.
- Set `plumeExpansion` to false to turn it off.

## Configuration

Server config: `rocketify_plume-server.toml`. Clients get these values at login, and again whenever the server config reloads. NeoForge reloads server configs when the file changes on disk (not on `/reload`), so edit the file while the server runs and the change reaches connected clients without relogging.

| Key | Default | Range | Meaning |
| --- | --- | --- | --- |
| `overrideCpsPlumes` | true | | Master switch. Off means stock Create Propulsion plumes. |
| `minPlumeLength` | 4.0 | 1.0 - 200.0 | Plume length in blocks at redstone level 1. |
| `singleEngineMaxLength` | 20.0 | 1.0 - 200.0 | Plume length in blocks at redstone level 15 for one 1x1 engine. |
| `multiblockMaxLength` | 40.0 | 1.0 - 200.0 | Plume length in blocks at redstone level 15 for one multiblock engine (2x2 or 3x3) on its own. |
| `clusterMaxLength` | 200.0 | 1.0 - 200.0 | Plume length in blocks at redstone level 15 that a merged cluster grows toward, logarithmically, reaching it at 33 engine-equivalents (a 2x2 counts as 4, a 3x3 as 9). A cluster of only 1x1 engines grows more slowly at first (see Merged plume length). A value below the engine's own maximum is ignored. |

No plume is ever longer than 200 blocks, whatever the config, style or cluster size. `maxPlumeLength` and `clusterLengthGain` were removed in 0.2.0; NeoForge drops old keys from existing config files when they are loaded, so set the new keys instead.

Client config: `rocketify_plume-client.toml`.

NeoForge does not rewrite values already in a config file, so a file made by an older version keeps its old defaults (for example `maxRenderDistance = 256`, `clusterRadius = 1.0`, `collisionRaysPerSecond = 5` or `8`, `splashMaxRadius = 12`). Delete the file, or edit the values by hand, to get the 0.6.6 defaults. The same applies to `clusterMaxLength` in the server file.

| Key | Default | Range | Meaning |
| --- | --- | --- | --- |
| `renderMode` | BEACON | BEACON, EYES, LIGHTNING | Render type used for plume geometry. |
| `maxRenderDistance` | 16384 | 16 - 16384 | Maximum distance, in blocks, at which plumes are rendered. Applies only to CPS thruster renderers. Plumes still only exist where their chunk or sublevel is loaded, so the real limit is the server and client render range. |
| `lodNear` | 48 | 8 - 512 | Level-of-detail near threshold, in blocks. Closer than this uses full detail. Small plumes count as farther away (see Level of detail by size). |
| `lodFar` | 128 | 16 - 1024 | Level-of-detail far threshold, in blocks. Beyond this uses the lowest detail. |
| `maxDiamonds` | 8 | 0 - 32 | Maximum number of shock diamonds drawn per plume. |
| `brightness` | 1.0 | 0.0 - 4.0 | Global alpha/colour multiplier for plumes. |
| `clusterRadius` | 1.4 | 0.25 - 8.0 | Merge radius as a multiplier on thruster width: nozzles within clusterRadius x width blocks of each other can merge into one cluster plume. |
| `clusterMaxAngleDeg` | 10.0 | 0.0 - 90.0 | Maximum angle, in degrees, between thruster directions for them to cluster. Applies across ships too. |
| `clusterWidthScale` | 1.0 | 0.1 - 4.0 | Scale applied to the width of a clustered plume. |
| `clusterRebuildTicks` | 10 | 1 - 100 | How often, in ticks, clusters are rebuilt. |
| `collisionRaysPerSecond` | 10 | 0 - 20 | Collision ray casts per second for each plume. Any whole rate works (10 casts at 2-tick gaps; other rates are not rounded to a divisor of 20). 0 disables plume collision. |
| `maxRaysPerTick` | 256 | 5 - 4096 | Global budget of collision rays cast per tick across all plumes. Each collision refresh casts 5 rays, hence the minimum. Use `collisionRaysPerSecond = 0` to turn collision off. Collision against other ships needs at least 10; below that ship collision is effectively off. |
| `splashSpread` | 0.35 | 0.0 - 2.0 | How strongly a plume spreads out when it hits a surface. |
| `splashMaxRadius` | 24 | 0 - 64 | Maximum radius, in blocks, of the splash where a plume hits a surface. 0 draws no splash. |
| `depthPass` | true | | Under an Iris shaderpack only, write the plume's outer shell to the depth buffer so deferred packs (for example Solas) stop drawing sky over the plume. Has no effect without a shaderpack. |
| `fadeTicks` | 10 | 0 - 40 | Ticks a plume takes to fade out after its thruster shuts down. 0 removes it at once. |
| `plumeBend` | true | | Bend a plume away from sideways motion. |
| `bendMaxAngleDeg` | 60.0 | 0.0 - 85.0 | Largest angle, in degrees, the tip of a plume can bend away from its axis. |
| `plumeExpansion` | true | | Widen plumes with altitude and fade their shock diamonds (see Altitude expansion). |
| `expansionMinY` | 5000.0 | -2048.0 - 1000000.0 | World Y where altitude expansion starts (0 degrees). |
| `expansionMaxY` | 85000.0 | -2048.0 - 1000000.0 | World Y where altitude expansion is full (45 degrees). |

| `overrideCpsThrusterAudio` | true | | Use Rocketify engine sounds instead of CPS's. Off means stock CPS sounds, with none of the sound features below. |
| `dopplerEffect` | true | | Raise the pitch of engines closing in and lower it for engines moving away. |
| `distanceLowPass` | true | | Muffle the treble of Plasma, Methalox, Traditional and Solid engines with distance, so far engines rumble. |
| `soundTravelDelay` | true | | Delay ignition and cutoff sounds by the time sound takes to reach you, 343 blocks per second. |

If shaders show the plume wrongly, try another `renderMode`. Which one looks best under a given shaderpack has to be checked in game.

### Level of detail by size

The level of detail still depends on distance (`lodNear`, `lodFar`), but since 0.7.0 it also depends on the plume's size on screen. The renderer divides the distance by the plume's size, so a small plume counts as farther away.

- Size is the plume's length at full throttle, or four times its base radius if that is larger. The reference size is 20 blocks; sizes below 2 count as 2. An RCS plume 4 blocks long at full throttle, 40 blocks away, is treated as being 200 blocks away.
- Throttle never changes the detail. The size is the full-throttle length even when the plume is throttled down, igniting or fading, so a low-throttle plume keeps its sheath and diamonds.
- The size rule only lowers detail. A plume is never drawn in finer detail than 0.6.6 would draw it at that distance, so long plumes keep the old distance choice.
- RCS plumes drop detail sooner because they are small.
- The thresholds have 10% hysteresis, so a plume near a boundary does not flip back and forth.

### Collision, clustering and ships

Collision with many engines: the search for other ships around a plume is limited to the plume's rim radius (1.6 × its base radius) plus one block, not at least `splashMaxRadius` as before. When the per-tick ray budget (`maxRaysPerTick`) runs short, a plume still casts against the world and as many ships as fit, instead of waiting for the whole cast to fit. Plumes take turns spending the budget, so the same ones do not always win. A plume keeps its collision cut when clusters are rebuilt. Where a short cast would flicker, it keeps the previous cut: it checks the ship it hit last first, and it keeps the previous result if it skipped that ship and found nothing closer.

To see what the collision is doing, start the game with the JVM flag `-Drocketify.debugCollision=true`. The log then prints once a second: casts made and refused (a refused count includes retries), the mean and maximum number of ship candidates per cast, and the clusters still waiting.

Thrusters on different sublevels merge into one cluster when their nozzles are close and their axes are within `clusterMaxAngleDeg` (default 10 degrees).

Plumes also stop at blocks on other ships. This uses a Sable internal flag; if a future Sable version lacks it, the mod logs one warning and falls back to collision with the world only.

### Depth pass

`depthPass` is written late in the frame (AFTER_WEATHER), so it reaches Iris's `depthtex0` but not `depthtex1`. A pack that detects sky from `depthtex1` may still show sky over the plume. A faint halo or outline around the plume is possible.

## Performance notes

0.7.0 is built to cost less per plume than 0.6.6 and to look the same or better. It has not been measured in game yet; the release checklist (`docs/superpowers/release-checklist-0.7.0.md`) is where the frame rate gets measured.

- Each point of the mesh is computed once, not up to four times. The vertices are identical to 0.6.6, and a test pins this.
- Under a shaderpack, the depth pass reuses the outer shell from the colour pass instead of building it again.
- Parts that would draw at zero alpha are skipped: a faded shell, or the diamonds as a group when none would be visible. If anything draws, the depth shell is still written.
- The level of detail is lowered for small plumes (see Level of detail by size).

For reference, the 0.6.6 baseline from one test machine (frames per second, vanilla CPS plumes against Rocketify, unmerged engines on one ship): no engines 141 and 141; 6 engines 134 and 98; 21 engines 116 and 47; 42 engines 105 and 27.

Not in 0.7.0: calmer-ring detail inside one plume, skipping frames on far plumes (rejected, it costs quality), a lower default view distance, and an always-visible engine glow beyond `maxRenderDistance`. They are listed as open in `docs/superpowers/optimization-plan.md`.

## NewtonThree integration

NewtonThree has a config option `scaleConeWithPlume` (default `false`). When it is on, Rocketify is installed and `overrideCpsPlumes` is on, NewtonThree's push cone takes its length and width from Rocketify instead of its own `plumeLength` and half-angle. NewtonThree gets the values through the public API `dev.rocketify.plume.api.RocketifyPlumeApi` (`isOverrideActive`, `plumeLength`, `plumeMaxRadius`).

- The cone includes the style size and a lone multiblock thruster's size, but ignores clustering and collision.
- The scaled length can exceed NewtonThree's own 64-block `plumeLength` cap.
- This needs NewtonThree 0.2.0 (not released yet), which adds `scaleConeWithPlume`.

NewtonThree 0.2.0 (unreleased) also has a `debugCone` option (COMMON config, default `false`) that draws each active thruster's push cone, so you can compare it with the plume. It is exact in singleplayer and LAN. On a dedicated server it uses the client's local config values.

## Requirements

- NeoForge 21.1.234 or newer, Minecraft 1.21.1
- Create Propulsion: Simulated (CPS) 1.1.5 or newer
- Sable 2.0.6 or newer
- Create 6.0.6 or newer
- Optional, any version: Iris, Sodium (for shaderpacks), NewtonThree. Tested against Iris 1.8.14-beta.1 and Sodium 0.8.12; NewtonThree cone scaling needs a build with `scaleConeWithPlume`.

## Building

```
./gradlew build
```

The jar is `build/libs/rocketify-plume-0.7.0.jar`. Java 21 is required.

Iris and Sodium come from the Modrinth maven as compile-only dependencies; no third-party jars are kept in the repository. They are not on the dev-client runtime: running Iris and Sodium in the dev client crashes (Sodium classes are not found at runtime), so shader testing happens in the modpack instead.

## Known limitations

- Collision against other ships relies on a Sable internal flag and has not been verified in a world with two ships yet. It needs `maxRaysPerTick` of 10 or more.
- The depth pass does not reach `depthtex1`, and may leave a faint halo (see Depth pass).
- `maxRenderDistance` cannot show plumes beyond the loaded chunk or sublevel range.
- Collision results refresh a few times per second per plume (`collisionRaysPerSecond`, shared `maxRaysPerTick` budget), so a fast-moving plume can lag its surface by a few ticks.
- Existing config files keep the defaults of the version that created them (see Configuration).
- The 0.7.0 frame-rate gain, the smooth-flutter look and the collision fix with many engines have not been checked in game yet; see `docs/superpowers/release-checklist-0.7.0.md`. The altitude-expansion, glow and splash changes from 0.3.5 to 0.6.6 are on that list too.
- The NewtonThree cone ignores clustering and collision. It follows the single thruster only.
- Thruster dyes, fluid tints and CPS particle types are ignored. Only the Rocketify style sets the colour.
- The in-game checks under Iris with Solas are still open. See `docs/superpowers/release-checklist-0.7.0.md`, which carries over the open lines of the 0.3.0 checklist.

## Licence and credits

MIT licence. Author: itsRobby8158.

Version 0.3.0 also includes fixes from another contributor (branch `agy-0.3.0`): plumes now draw after the deferred sky pass under shaders, and shock diamonds fade before the tail. Versions 0.3.5 to 0.6.6 were developed on `main`; see `docs/superpowers/changes-0.3.5-0.6.6.md`. Version 0.7.0 is described in `docs/superpowers/changes-0.7.0.md`.

Rocketify Plume builds on Create Propulsion: Simulated, Sable and Create, and is designed for use with Iris and Sodium. It is an independent mod and is not affiliated with them.

## Engine sounds

With `overrideCpsThrusterAudio` on, each thruster plays the sound for its plume style, or the one picked with the sound tool.

- Main engines (Plasma, Methalox, Traditional, Solid) carry 36x CPS's 100-block range, and RCS and Vent 12x; Ion keeps CPS's range. Volume fades with a soft curve over that range, and main engines also lose treble with distance.
- Sound travels at 343 blocks per second. The distance is measured once at ignition and once at cutoff, so you see a far engine light up and hear it later: about 2.9 s at 1,000 blocks. Each player's game measures its own distance; the server does nothing extra.
- Pitch follows the Doppler effect as engines move toward or away from you.
- Each firing loop starts at a different point in its clip (a golden-ratio spread), so several identical engines don't phase into a hollow sound.
- A thruster only makes sound while it is loaded on your client, so in practice the reach stops at your loaded range.

## For developers

The mod's state machines (picker, plume lifecycle, sound handling) are mapped in [docs/state-machines.md](docs/state-machines.md). Read it before changing any of them.
