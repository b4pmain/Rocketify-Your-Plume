# Changes from 0.7.0 to 0.9.5

What changed between the end of the 0.7.0 branch (`d466109`) and `main` at 0.9.5 (`ca5db7f`), in 14 commits. Written from the git history and the code, not from an in-game run.

## Engine sound effects (0.8.0, 0.9.0 to 0.9.5)

- **Custom SFX for every plume style.** Each style now has its own start, firing loop and shutdown clip: Methalox, RCS, Traditional, Plasma, Solid, Ion and Vent. That is 21 `.ogg` files under `assets/rocketify_plume/sounds/<style>/`, registered in `ModSoundEvents` and `sounds.json`.
  - Methalox came first (0.9.0, with updated clips in 0.9.0-2 and 0.9.1).
  - RCS and Traditional arrived in 0.9.1 and 0.9.2.
  - Vent, Ion, Plasma and Solid completed the set in 0.9.5.
- **Intercepting CPS's sound choice.** `ThrusterLoopSoundControllerMixin` wraps CPS's `ThrusterSoundProfile.forStyle` lookup on every thruster tick. When Rocketify has a variant for the thruster, it substitutes that profile. Everything else still runs through CPS's own controller: distance, multiblock handling and fades.
- **Intercepting CPS's fixed cutoffs.** CPS hardcodes three timings that cut custom clips short or let them run on. `ThrusterSoundStateMixin` replaces each with the variant's clip-matched value:
  - the startup lifetime (10 ticks);
  - the startup-to-loop transition (tick 8);
  - the shutdown lifetime (11 ticks).

  Each variant carries its own values in `ThrusterSoundVariant`:

  | Variant | Start | Loop transition | Shutdown clip | Shutdown lifetime |
  | --- | --- | --- | --- | --- |
  | Methalox 1 | 10 ticks (0.500 s) | tick 8 | 1.285 s | 27 ticks |
  | Traditional 1 | 10 ticks | tick 8 | 1.285 s | 27 ticks |
  | RCS 1 | 10 ticks | tick 8 | 1.418 s | 30 ticks |
  | Vent 1 | 10 ticks | tick 8 | 1.418 s | 30 ticks |
  | Plasma 1 | 10 ticks | tick 8 | 1.685 s | 35 ticks |
  | Solid 1 | 10 ticks | tick 8 | 1.685 s | 35 ticks |
  | Ion 1 | 10 ticks | tick 8 | 1.051 s | 23 ticks |

  The same mixin also lets a profile have no startup sound. The thruster then goes straight into its firing loop.
- **Volume.**
  - 0.9.2 raised every style by 3 dB (`volume` 1.41).
  - 0.9.5 added another 3 dB to the main engines only: Methalox, Traditional, Plasma and Solid are now at `volume` 2.0.
  - RCS, Ion and Vent stay at 1.41.
- **Choosing a sound per thruster.**
  - New item, the **Thruster Sound Tuner** (`rocketify_thruster`). Alt+scroll picks a variant through an overlay (`AudioPickerOverlay`), and right-clicking a CPS thruster applies it.
  - **Auto (Match Plume)** follows the thruster's plume style. It falls back to CPS audio when a style has no variant.
  - The choice is stored on the thruster as NBT key `RocketifyAudio`, by variant ordinal. Variants must only ever be added at the end.
  - It reaches the server through the new `SelectAudioPayload` network packet.
- **Renamed items.** The style tool is now called **Thruster Plume Tweaker** (0.9.1).
- **New client config:** `overrideCpsThrusterAudio`, default `true`. Turning it off restores CPS's own thruster sounds.

## Integrated NewtonThree exhaust push (0.9.0)

- NewtonThree's plume push is now built into Rocketify Plume, under `dev.rocketify.plume.newton`. Exhaust pushes other Sable sublevels it hits.
  - On every server tick, `PlumeSampler` samples a cone in front of each thruster into a per-thruster `PlumeCache`.
  - `SimulatedThrustAdapterMixin` hooks the point where CPS applies the thruster's own impulse during `sable$physicsTick`, and `PlumeForceApplier` adds the push there. It supports both the CPS 1.1.5 (3-argument) and 1.1.6+ (4-argument) `applyImpulseAtPoint` overloads. The thruster's own thrust is still applied unchanged.
- New common config file `rocketify_plume-newton.toml`:

  | Key | Default | Range |
  | --- | --- | --- |
  | `enabled` | `true` | |
  | `plumeLength` | 16 | 1–64 |
  | `plumeHalfAngleDeg` | 10 | 0–45 |
  | `sampleRays` | 9 | 1–32 |
  | `falloffExponent` | 2.0 | 0.1–8 |
  | `plumeForceMultiplier` | 1.0 | 0–10 |
  | `sampleIntervalTicks` | 2 | 1–20 |
  | `maxRaysPerTick` | 512 | 0–8192 |
  | `scaleConeWithPlume` | `true` | |
  | `debugCone` | `false` | |

  With `scaleConeWithPlume` on, the push cone takes its length and width from the Rocketify plume. `debugCone` draws each active cone (`DebugConeRenderer`).

## Plume look and rendering

- **Smoother merges (0.7.5-1).** When clusters merge or split, the drawn radius and centroid now ease over about 0.2 s instead of jumping. Jumps longer than a set distance still snap, to guard against teleports.
- **Depth bias (0.8.0, fixed in 0.8.1).** Plumes get a small polygon offset toward the camera (−2 slope, −8 units). This keeps them from losing depth ties against their own ship's hull when SSRD pushes the far plane out to 200,000. 0.8.1 fixed the initialization order of that offset.
- **RCS overhaul (0.8.0 to 0.8.4).** RCS is now a cold-gas look:
  - no throat glow;
  - a tight 3° spread (1.5° half-angle) that widens toward 45° in vacuum, using the new `PlumeMath.expansionTan(factor, baseDeg)`;
  - 2–3 faint shock diamonds at half opacity;
  - a translucent nozzle that thickens into a misty white cloud flowing outward, with a cloudy splash.
- **Vent scroll fix (0.9.0).** Vent's texture scroll speed dropped from 0.4 to 0.18. That stops the texture from appearing to flow backwards.
- **Style table.** `StyleParams` gained two fields, `baseExpansionDeg` and `nozzleGlow`. The `PlumeStyle` ordinals are unchanged.

## Tests

- New test classes: `ThrusterSoundVariantTest` and `NewtonPlumeTest`.
- Extended: `PlumeRegistryTest` (merge easing), `StyleTest`, `PlumeMathTest` and `ConfigRangeTest`.
- `PlumeMeshGoldenTest` hashes were re-pinned for the new RCS and Vent looks: `rcsNear`, `ventNear` and `ventMidLowPower`. The other 12 are unchanged.

## Not verified here

- Nothing in this note was checked in game.
- The 0.7.0 release checklist was not re-run against 0.9.5.

## 0.9.6: Vent plume retune

The Vent plume now looks like a fire extinguisher: a white, cold, gassy cloud instead of a stack of smooth cylinders.

- **Opening:** a 3° full cone (1.5° per side), the same convention RCS uses. It still widens toward 45° in vacuum. This replaces the old 2.5× widening, so the Vent's reported max radius is now 1.0× width instead of 2.5×.
- **Cloudy, not tube-like:** turbulence and patchy alpha now start at 6% of the length instead of 70%, so the plume billows along its whole length.
- **Colors:** the grey sheath outline is now a faint white haze. The plume is translucent at the nozzle and thickens into a dense white cloud.
- **Flow:** a new per-style `flowStretch` (Vent = 4, all others 1) makes the texture lumps 4× longer. That lets the cloud flow outward at about 16 blocks/s without strobing into a backward-turning vortex at 20–60 FPS.
- **Tests:** the two Vent golden hashes were re-pinned, the other 13 are unchanged, and the Vent peak-radius assertion is now 1.0.

## 0.9.7: Engine sound reach and Doppler

- **Reach:** Rocketify engine sounds carry much further. CPS's base is 100 blocks (×1.25 for 2-wide, ×1.5 for 3-wide engines):
  - Plasma, Methalox, Traditional and Solid: 12× (1,200 blocks for a single engine).
  - RCS and Vent: 6× (600 blocks).
  - Ion: unchanged.

  The reach is keyed to the sound actually playing, so it follows a manually picked sound, and CPS's own sounds are untouched.
- **Falloff:** the extended styles swap CPS's linear fade for a soft smoothstep fade over the whole range. It stays near full volume close to the engine, is at half volume halfway out, and tails off gently into silence at the edge. Both groups use the same curve, just stretched over a different range.
- **Doppler:** the pitch follows c / (c + v), with c = 343 blocks/s and v = how fast the distance to you is changing. It is averaged over a few ticks so ship jitter doesn't make it warble, and it ignores teleports and gaps. The state is shared per thruster, so startup, loop and shutdown don't reset the pitch, and it is updated once per tick. It applies to all Rocketify sounds, Ion included. New client config `dopplerEffect` (default on).
- **Limits:** Minecraft adds no distance cap of its own here (CPS turns off its attenuation), and volume is capped at 1.0. A thruster can only make sound while its chunk or sublevel is loaded and ticking on your client, so in practice the reach stops at your client's loaded range.
- **Implementation:** new `MovingThrusterSoundMixin` on CPS's sound instance, plus `ThrusterSoundReach` and `ThrusterDoppler`. 12 new tests.

## 0.9.8: Detune, longer reach, distance low-pass

- **Anti-comb-filter detune:** each thruster gets a fixed pitch offset of up to ±0.6% (about 10 cents), drawn from a hash of its position. That is too small to hear as a pitch change, but it keeps identical loops on neighbouring engines out of phase so they don't sum into a hollow, phasey sound. It applies to all Rocketify sounds, stays put across startup, loop and shutdown, and stacks with Doppler.
- **Reach:** main engines (Plasma, Methalox, Traditional, Solid) go from 12× to 36× (3,600 blocks for a single engine). RCS and Vent go from 6× to 12× (1,200 blocks). Ion is unchanged. Same soft fade as before.
- **Distance low-pass (main engines only):**
  - An OpenAL EFX low-pass filter goes on the sound's source, and its treble gain follows air absorption, exp(−d / 700): about 87% at 100 blocks, 24% at 1,000, with a floor of 5%. Far engines become a bassy rumble.
  - Ion, RCS and Vent stay full-range but still get the Doppler and detune pitch changes.
  - It runs on Minecraft's sound thread through the channel's executor, sends an update only when the gain moves by more than 0.01, and uses one shared filter object.
  - If the audio device has no EFX support, or anything fails, it switches itself off for the session and logs one line.
  - New client config `distanceLowPass` (default on). Switching it off mid-sound opens the filter back up.
- **Implementation:** accessors for `SoundManager.soundEngine`, `SoundEngine.instanceToChannel` and `Channel.source`, plus a new `DistanceLowPass` class. 3 new tests.

## 0.9.9: Picker HUD, matching sound order, explicit state

- **New Alt+scroll HUD.** Both pickers now share one design.
  - **Holding the tool:** a small pill above the hotbar shows a colour swatch, the current pick, and a faint "Alt + Scroll" reminder.
  - **Holding Alt:** the pill cross-fades into a panel with a title, a "3/8" counter, a carousel, and a usage hint. The carousel is centred on the selection, slides each pick in from the side it came from, and fades the entries around it.
  - **Waiting for the server:** the selection's accent bar shows at half brightness until the server confirms the pick.
  - **Unsupported servers:** if the server can't take picks, the hint says so in red instead of the scroll silently doing nothing.
  - **Narrow screens:** the carousel shows only as many entries as fit (up to 7). The old sound strip put eight long "Audio: …" labels in one row and ran off narrow screens.
- **Sound order matches the plume order.** Plasma, Methalox, Traditional, Solid, RCS, Ion, Vent, then Auto, sitting in the slot None has in the plume picker, so each column is the same engine in both pickers. Saved ordinals are unchanged, so existing worlds and packets are unaffected. The sound picker shows short names ("Methalox 1", "Auto"); the "Applied …" messages are unchanged.
- **Explicit state machines:**
  - The plume fade lifecycle is now `PlumeRegistry.Lifecycle` (WAITING / ACTIVE / FADING), replacing the `everActive` and `fading` flags.
  - The sound mixin's 0 / −1 sentinel floats are now a `ThrusterSoundTraits` record.
  - The low-pass flag is now `DistanceLowPass.Support` (UNKNOWN / READY / UNSUPPORTED).
  - The two copy-pasted overlays are now one generic `PickerOverlay`, driven by the pure `PickerSession` (SYNCED / AWAITING_ECHO) and `PickerMotion` (HIDDEN / COMPACT / EXPANDED) classes.
  - Every state machine is mapped in `docs/state-machines.md`.
- **Tests (313 in total):**
  - Picker session and motion.
  - Sound traits.
  - Lifecycle transitions.
  - The sound and plume pickers lining up slot for slot.
  - Saved ordinals never moving.
  - Every user-facing language key existing.

## 1.0.0: Create-style picker, sound travel delay, loop start offsets

- **Picker HUD in the style of Create's schematic tool:**
  - **Compact:** "Hold [LEFT ALT] to Expand" with the selected mode on a small navy plate below it.
  - **Expanded:** "[SCROLL] to Cycle Plume Style" (or Engine Sound) with a "1/8" counter above a translucent navy panel with corner brackets, a carousel centred on a framed selection, and a darker strip with the description and "Right-click a thruster to apply."
  - **Animation:** 1 s exponential ease-out (`1 - 2^(-10t)`), so it is half open after 0.1 s and reverses smoothly when released.
  - **Key binding:** the expand key is now a real key binding (Controls → Rocketify Plume), Left Alt by default.
  - **Icons:** colour boxes stand in for icons until there are icon assets.
  - **Descriptions:** the plume descriptions are the author's. The sound descriptions are interim placeholders in `en_us.json`.
- **None sound slot:** a new silent `NONE` sound variant (ordinal 8, appended, so saved worlds are unaffected). It is picker slot 8, lined up with the None plume, and Auto is slot 9. Auto on a None plume is now silent instead of falling back to CPS's sound.
- **Sound travel delay:** ignition and cutoff reach each player after d / 343 m/s, measured once at each transition (two measurements per burn).
  - The delay is applied to the firing signal CPS's controller reads, so startup, loop and shutdown stay intact and are only shifted in time.
  - Each client computes its own delay, so the server and network cost nothing extra.
  - Cutoff never overtakes ignition, and a burn already running when a thruster loads is heard at once.
  - New client config `soundTravelDelay` (default on).
- **Loop start offsets replace the pitch detune:** the detune worked like a slow flanger and made phasing worse, so it is removed. Each firing loop now starts at `frac(k / phi)` of its clip; eight engines igniting together land at least ~100 ms apart even on Solid's 1.118 s loop. The clip length is read from the OpenAL buffer, and the seek is applied in NeoForge's `PlaySoundSourceEvent` right after play.
- **Volumes:** RCS, Ion and Vent are back to base volume (1.41 → 1.0, −3 dB).
- **Tests:** 326 in total. New tests cover the delay line (timing, ordering, only two measurements per burn, overload), the golden-ratio spread, clip length, the ease-out curve (frame-rate independent, smooth reversal), the None slot and ordinals, and language coverage of every description and key name.
