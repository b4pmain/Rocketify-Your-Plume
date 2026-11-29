# Rocketify Plume

A NeoForge 1.21.1 mod that replaces the thruster plumes of Create Propulsion: Simulated (CPS) with a mesh rocket-engine plume built to work with shaderpacks (Iris/Sodium).

## What it does

CPS draws thruster exhaust as a particle trail and as a 3D mesh with its own shader. The mesh does not render under Iris shaderpacks. Rocketify Plume replaces both paths. While the override is on, every CPS thruster shows a Rocketify plume, whatever CPS's own plume type is set to.

- The plume is plain mesh geometry drawn through vanilla render types, which Iris redirects to the shaderpack. There are no particles and no custom shader.
- Plume length follows the thruster's thrust. With the defaults, redstone level 1 gives 4 blocks and level 15 gives 20 blocks.
- Thrusters on the same sublevel that point the same way and sit close together merge into one wider, longer plume (engine clustering).
- A plume stops where it hits a block and spreads into a flat splash on that surface (collision and splash).
- Mach diamonds are drawn on the Plasma, Traditional and RCS styles.
- Optionally, NewtonThree's push cone can follow the plume size (see NewtonThree integration).

## Plume styles and the item

There are five styles:

| Style | Look | Diamonds |
| --- | --- | --- |
| Plasma | Blue core and sheath, white-blue diamonds with an orange fringe | Yes |
| Traditional | Orange-dominated, white-yellow diamonds | Yes |
| RCS | White, crisp, small (half width and length) | Yes |
| Ion | Bluish-white, faint, fans outward | No |
| Vent | Cloudy white, billows and expands | No |

A thruster that has never been set gets a default by type: ion and ion vector thrusters use Ion, solid fuel thrusters use Traditional, and everything else uses Plasma.

To change the style, use the "Rocketify Plume" item (`rocketify_plume:rocketify_plume`). Right-click a CPS thruster to cycle forward through Plasma, Traditional, RCS, Ion, Vent. Shift-right-click cycles backward. On a multiblock thruster the click applies to its controller. The new style appears in the action bar. The item only works while `overrideCpsPlumes` is on. The style is saved with the thruster and synced to clients.

## Configuration

Server config: `rocketify_plume-server.toml` (synced to clients).

| Key | Default | Range | Meaning |
| --- | --- | --- | --- |
| `overrideCpsPlumes` | true | | Master switch. Off means stock Create Propulsion plumes. |
| `minPlumeLength` | 4.0 | 1.0 - 200.0 | Plume length in blocks at redstone level 1. |
| `maxPlumeLength` | 20.0 | 1.0 - 200.0 | Plume length in blocks at redstone level 15. If min > max, they are swapped when read. |
| `clusterLengthGain` | 0.15 | 0.0 - 2.0 | Extra plume length per additional thruster merged into a cluster (0.15 = +15%). |

Client config: `rocketify_plume-client.toml`.

| Key | Default | Range | Meaning |
| --- | --- | --- | --- |
| `renderMode` | BEACON | BEACON, EYES, LIGHTNING | Render type used for plume geometry. |
| `maxRenderDistance` | 256 | 16 - 1024 | Maximum distance, in blocks, at which plumes are rendered. |
| `lodNear` | 48 | 8 - 512 | Level-of-detail near threshold, in blocks. Closer than this uses full detail. |
| `lodFar` | 128 | 16 - 1024 | Level-of-detail far threshold, in blocks. Beyond this uses the lowest detail. |
| `maxDiamonds` | 8 | 0 - 32 | Maximum number of shock diamonds drawn per plume. |
| `brightness` | 1.0 | 0.0 - 4.0 | Global alpha/colour multiplier for plumes. |
| `clusterRadius` | 1.0 | 0.25 - 8.0 | Thrusters whose nozzles are within this many blocks can merge into one cluster plume. |
| `clusterMaxAngleDeg` | 10.0 | 0.0 - 90.0 | Maximum angle, in degrees, between thruster directions for them to cluster. |
| `clusterWidthScale` | 1.0 | 0.1 - 4.0 | Scale applied to the width of a clustered plume. |
| `clusterRebuildTicks` | 10 | 1 - 100 | How often, in ticks, clusters are rebuilt. |
| `collisionRaysPerSecond` | 5 | 0 - 20 | Collision ray casts per second for each plume. 0 disables plume collision. |
| `maxRaysPerTick` | 256 | 0 - 4096 | Global budget of collision rays cast per tick across all plumes. |
| `splashSpread` | 0.35 | 0.0 - 2.0 | How strongly a plume spreads out when it hits a surface. |
| `splashMaxRadius` | 12 | 0 - 64 | Maximum radius, in blocks, of the splash where a plume hits a surface. |

If shaders show the plume wrongly, try another `renderMode`. Which one looks best under a given shaderpack has to be checked in game.

## NewtonThree integration

NewtonThree has a config option `scaleConeWithPlume` (default `false`). When it is on, Rocketify is installed and `overrideCpsPlumes` is on, NewtonThree's push cone takes its length and width from Rocketify instead of its own `plumeLength` and half-angle. NewtonThree gets the values through the public API `dev.rocketify.plume.api.RocketifyPlumeApi` (`isOverrideActive`, `plumeLength`, `plumeMaxRadius`).

- The cone includes the style size and a lone multiblock thruster's size, but ignores clustering and collision.
- The scaled length can exceed NewtonThree's own 64-block `plumeLength` cap.
- This needs a NewtonThree build that has the `scaleConeWithPlume` option. That build is not released yet.

## Requirements

- NeoForge 21.1.234 or newer, Minecraft 1.21.1
- Create Propulsion: Simulated (CPS) 1.1.5 or newer
- Sable 2.0.6 or newer
- Create 6.0.6 or newer
- Optional: Iris, Sodium (for shaderpacks), NewtonThree

## Building

```
./gradlew build
```

The jar is `build/libs/rocketify-plume-0.1.0.jar`. Java 21 is required.

Dev client note: `libs/runtime` is intentionally empty. Running Iris and Sodium in the dev client crashes (Sodium classes are not found at runtime), so shader testing happens in the modpack instead. The Iris and Sodium jars in `libs/compile` are used for compilation only.

## Known limitations

- Clustering across different Sable sublevels is not supported yet. Only thrusters on the same sublevel (or all static thrusters) merge.
- Plume collision uses client raycasts (`level.clip`) against the world. Whether these rays also hit blocks on other Sable sublevels (a ship flying through a plume) is unverified; it still has to be checked in game.
- Collision results refresh a few times per second per plume (`collisionRaysPerSecond`, shared `maxRaysPerTick` budget), so a fast-moving plume can lag its surface by a few ticks. A budget below 5 rays per tick disables collision, since each refresh casts 5 rays.
- The NewtonThree cone ignores clustering and collision. It follows the single thruster only.
- Thruster dyes, fluid tints and CPS particle types are ignored. Only the Rocketify style sets the colour.
- The in-game checks under Iris with Solas and the frame-rate check with about 30 engines had not been done when this README was written. See `docs/superpowers/release-checklist-0.1.0.md`.

## Licence and credits

MIT licence. Author: itsRobby8158.

Rocketify Plume builds on Create Propulsion: Simulated, Sable and Create, and is designed for use with Iris and Sodium. It is an independent mod and is not affiliated with them.
