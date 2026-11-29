# Rocketify Plume

A NeoForge 1.21.1 mod that replaces the thruster plumes of Create Propulsion: Simulated with a mesh rocket-engine plume built to work with shaderpacks (Iris/Sodium). Requires Create Propulsion: Simulated, Sable and Create.

Build: `./gradlew build` (jar in `build/libs/rocketify-plume-0.1.0.jar`).

Dev client note: `libs/runtime` is intentionally empty. Running Iris and Sodium in the dev client crashes (Sodium classes are not found at runtime), so shader testing happens in the modpack instead. The Iris and Sodium jars in `libs/compile` are used for compilation only.

## Known limitations

- Plume collision uses client raycasts (`level.clip`) against the world. Whether these rays also hit blocks on other Sable sublevels (a ship flying through a plume) is unverified — check in game.
- Collision results refresh a few times per second per plume (`collisionRaysPerSecond`, shared `maxRaysPerTick` budget), so a fast-moving plume can lag its surface by a few ticks. A budget below 5 rays per tick disables collision, since each refresh casts 5 rays.
