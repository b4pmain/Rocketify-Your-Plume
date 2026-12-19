# State machines in Rocketify Plume

This mod has several pieces of state that change over time. This page lists each one: its states, what moves it between them, where the code lives, and which tests pin it.

Read this before changing any of them. Most bugs here come from a transition nobody knew existed.

## 1. Picker: which value is shown

[`PickerSession`](../src/main/java/dev/rocketify/plume/client/picker/PickerSession.java), tested by `PickerSessionTest`

```
SYNCED --pick--> AWAITING_ECHO --stack echoes the pick, or 1 s passes--> SYNCED
                 AWAITING_ECHO --another pick--> AWAITING_ECHO (timer restarts)
```

The tool's stack is the truth, but the server echoes a pick a few ticks later. While `AWAITING_ECHO`, the HUD shows the pick and keeps cycling from it. The 1 s timeout stops a dropped packet from freezing the display. The HUD shows this state as a half-bright accent bar.

## 2. Picker: what is drawn

[`PickerMotion`](../src/main/java/dev/rocketify/plume/client/picker/PickerMotion.java), tested by `PickerMotionTest`

```
HIDDEN  (tool not in main hand / screen open / F1 / spectator)
COMPACT (tool held)  --expand key down-->  EXPANDED (carousel panel)
EXPANDED             --expand key up---->  COMPACT
```

- The expand key is a real key binding ([`PickerKeys`](../src/main/java/dev/rocketify/plume/client/picker/PickerKeys.java)), Left Alt by default. It is read straight from GLFW so another mod on the same key can't swallow it.
- COMPACT and EXPANDED cross-fade with an exponential ease-out over about 1 s (`1 - 2^(-10t)`). It is an exponential approach toward the target, so letting go half-way reverses smoothly from where it is.
- Each pick slides the carousel in from the side it came from, and slides are clamped to 2 slots.
- HIDDEN snaps everything shut.

Both pickers share one generic [`PickerOverlay`](../src/main/java/dev/rocketify/plume/client/picker/PickerOverlay.java), defined in [`Pickers`](../src/main/java/dev/rocketify/plume/client/picker/Pickers.java). To add a third picker, add one `Spec` there.

**Order rule:** the sound picker follows `ThrusterSoundVariant.pickerOrder()`, whose first eight slots line up with `PlumeStyle.pickerOrder()`: Plasma, Methalox, Traditional, Solid, RCS, Ion, Vent, None. Auto is a ninth slot. Enum ordinals are saved in worlds and sent in packets, so never reorder the enums. Change the picker arrays instead. `ThrusterSoundVariantTest.persistedOrdinalsNeverMove` guards this.

## 3. Tracked plume source lifecycle

[`PlumeRegistry.Lifecycle`](../src/main/java/dev/rocketify/plume/client/cluster/PlumeRegistry.java), tested by `PlumeRegistryTest.lifecycle*`

```
WAITING --active--> ACTIVE --inactive--> FADING --hold runs out--> (dropped)
WAITING --inactive--> (dropped, no fade for a plume never shown)
FADING  --active again--> ACTIVE (power resumes, no jump)
any     --source dead, or style NONE--> (dropped)
```

- The hold is `fadeTicks`, a third of that for RCS.
- While `FADING`, power falls linearly from the last active power.
- `PlumeRegistry.lifecycleOf(source)` exposes the state for debugging.

## 4. Cluster drawn and collision state across regrouping

[`PlumeRegistry.rebuild` / `inheritDrawnState`](../src/main/java/dev/rocketify/plume/client/cluster/PlumeRegistry.java) and [`PlumeCluster`](../src/main/java/dev/rocketify/plume/client/cluster/PlumeCluster.java), tested by `PlumeRegistryTest` and `PlumeClusterCollisionTest`

Clusters are pooled and regrouped every `clusterRebuildTicks`, or at once when membership changes. Each new cluster inherits its drawn length, brightness, bend, merge offset and LOD from the previous cluster of its leader, or else of its first previously clustered member. A cluster made only of new sources grows in from zero.

Collision state for each cluster:
```
no result --cast--> hasResult (cutTarget set; cutRendered eases toward it, first result applied without easing)
cast due but ray budget empty --> rayPending (retried next tick)
leader changed --> syncCollisionLeader(): reset + rayPending
```

I left this one as flags on purpose. The inheritance arrays copy each flag one-for-one, so folding them into an enum would touch every copy for no change in behaviour.

## 5. Engine sound clip phases (CPS, extended by us)

What CPS is told about "firing" is ours ([`ThrusterSoundTiming`](../src/main/java/dev/rocketify/plume/client/audio/ThrusterSoundTiming.java)): the real firing state, forced off when the thruster resolves to the silent `NONE` sound (explicitly, or Auto on a None plume), then delayed by sound travel time (section 9). CPS runs its phases on that signal, so the whole clip sequence shifts in time intact.

CPS's `ThrusterLoopSoundController.ThrusterSoundState` already has an explicit `Phase`: `STARTING -> LOOPING -> STOPPING`, and a style or sound change restarts `STARTING`.

- [`ThrusterSoundStateMixin`](../src/main/java/dev/rocketify/plume/mixin/client/ThrusterSoundStateMixin.java) lets a profile skip `STARTING`, and swaps CPS's hard-coded 10/8/11-tick timings for clip-matched ones from `ThrusterSoundVariant`.
- [`ThrusterLoopSoundControllerMixin`](../src/main/java/dev/rocketify/plume/mixin/client/ThrusterLoopSoundControllerMixin.java) chooses which profile plays.

## 6. What happens to one playing sound

[`ThrusterSoundTraits`](../src/main/java/dev/rocketify/plume/audio/ThrusterSoundTraits.java), resolved once per sound instance in [`MovingThrusterSoundMixin`](../src/main/java/dev/rocketify/plume/mixin/client/MovingThrusterSoundMixin.java), tested by `ThrusterSoundTraitsTest`

```
unresolved --first tick--> NOT_OURS (CPS sound: untouched)
                       \-> ours(style): reach x36 main / x12 RCS+Vent / x1 Ion, soft falloff when extended,
                           Doppler pitch, low-pass on main engines only,
                           and, for firing loops, a golden-ratio start point chosen before play
```

The loop start point is picked on the client thread when CPS builds the sound: `frac(k / phi)` for the k-th loop start. It is applied on the sound thread straight after `alSourcePlay`, in NeoForge's `PlaySoundSourceEvent` ([`LoopStartOffsets`](../src/main/java/dev/rocketify/plume/client/audio/LoopStartOffsets.java)). The clip length is read from the OpenAL buffer.

The low-pass filter on that sound has two states: not sent yet, or sent at a given gain. An update is sent only when the gain moves by more than 0.01. When the setting is switched off, the filter is opened back to 1.0.

## 7. Doppler per thruster

[`ThrusterDoppler.State`](../src/main/java/dev/rocketify/plume/client/audio/ThrusterDoppler.java), tested by `ThrusterDopplerTest`

```
first sample        --> velocity 0, pitch 1
consecutive tick    --> velocity eased toward Δdistance x 20 (teleport > 40 blocks resets to 0)
same tick again     --> cached pitch (a crossfading second clip does not double-count)
gap of >1 tick      --> velocity reset to 0
```

The state is shared by all of one thruster's clips, so clip changes don't make the pitch jump.

## 8. Distance low-pass support

[`DistanceLowPass.Support`](../src/main/java/dev/rocketify/plume/client/audio/DistanceLowPass.java)

```
UNKNOWN --first filter created--> READY
UNKNOWN / READY --no EFX, or any OpenAL failure--> UNSUPPORTED (for the session; sounds play unfiltered)
READY --sound engine reload (new AL context)--> filter re-created on next use
```

## 9. Sound travel delay per thruster

[`SoundTravelDelay`](../src/main/java/dev/rocketify/plume/audio/SoundTravelDelay.java), stored on the thruster by `AbstractThrusterBlockEntityMixin`, tested by `SoundTravelDelayTest`

```
first sight          --> output = input, no delay (a burn already running when it loads is already arriving)
input flips          --> measure listener distance once, queue (now + round(d / 343 x 20), state);
                         each event is at least 1 tick after the previous, so cutoff never overtakes ignition
event's time arrives --> output = that state
soundTravelDelay off --> reset: queue dropped, output = input
```

- Ticks are counted by `update` calls (once per client tick from CPS), so pauses and time-sync packets don't skew it.
- More than 256 events in flight fold into the newest one.

## 10. Per-thruster choices (persisted)

[`AbstractThrusterBlockEntityMixin`](../src/main/java/dev/rocketify/plume/mixin/AbstractThrusterBlockEntityMixin.java)

- **Style:** unset (`-1`) follows CPS and our defaults; otherwise it is set to a `PlumeStyle` ordinal.
- **Sound:** unset (`-1`) means Auto and follows the plume style; otherwise it is set to a `ThrusterSoundVariant` ordinal. `NONE` (ordinal 8, appended) is stored explicitly and means silence.

Both are saved in NBT and the client sync packet as bytes. Picking Auto on the tool writes unset, so a thruster never stores `AUTO`.

## 11. Server config mirror

[`SyncedServerValues`](../src/main/java/dev/rocketify/plume/config/SyncedServerValues.java)

`no mirror` (singleplayer, or before the login packet) → `mirror` (the server's values, read by the client). It is cleared on disconnect, and a change listener fires on each update.
