# Rocketify Plume v0.3.0: plume bend and style picker

Status: approved by the user on 2026-11-30.
Branch: `feat/plume-v0.3.0`, cut from `agy-0.3.0`. Another agent fixed the shader sky bug and the shock-diamond count/fall-off on `agy-0.3.0`; those are taken as given.

## 1. Why

- **Plume bend.** A real exhaust plume's slow tail is pushed back by the air when the vehicle moves sideways or tumbles. The user's reference is Starship footage: the tail curves away from the direction of travel. The user wants that on single engines first, with a weaker effect on merged plumes. It must be predictable, not hyper-sensitive.
- **Style picker.** The style tool should pick a style the way Create's schematic tool picks a mode: hold Alt, scroll, and see a coloured strip above the hotbar. Right-click then paints that style onto thrusters.
- **Item icon.** The user supplied `rocketify.png` (16×16) to replace the placeholder stick texture.

## 2. Goals, non-goals and anti-goals

- **Goals**
  - The tail bends from sideways speed only.
  - Bending starts at 30 m/s and is capped at 100 m/s.
  - Merged plumes bend less.
  - Picker: Alt+scroll on the tool, a coloured strip, and right-click applies the selection.
- **Non-goals**
  - Head-on speed does not shorten or lengthen the plume.
  - There is no wind or weather.
  - Collision rays are not bent.
- **Anti-goals**
  - The plume twitches or snaps on speed jolts.
  - A plume flying straight along its axis bends at all.
  - The shock diamonds bend.
  - The splash floats away from where the plume was cut.
  - Alt+scroll also moves the hotbar.

## 3. Approaches

The user chose these:

- **Bend input.** The user chose A: only the velocity component perpendicular to the plume axis bends it. Rejected:
  - B: also shorten on head-on motion. The length would pump up and down in normal flight.
  - C: any motion bends. A fast vertical climb would look bent.
- **Right-click.** The user chose A: right-click applies the selected style. Rejected:
  - B: keep cycling. The picker would then mean little.
  - C: A plus a Shift eyedropper. More to build than needed now.
- **Bend method.** Offset each mesh ring sideways while the mesh is built. Rejected:
  - a vertex shader, which would fight Iris;
  - a second mesh, which would double the cost.
- **Picker plumbing.**
  - The selected style is stored in an item data component.
  - A client-to-server payload sets it.
  - A client GUI layer draws the overlay.
  - Rejected: client-only state. The server's right-click would not know the selection.

## 4. Design

### 4.1 Bend maths (pure, `PlumeMath`)

- **Speed factor.** `bendStrength(speedPerp)` is 0 at ≤ 30 m/s and 1 at ≥ 100 m/s, with smoothstep in between.
- **Cluster scale.** Multiply by `1/√n` for a cluster of n engine-equivalents. A single engine gets 1.
- **Tip angle.** The maximum tip deflection is 60° off the thrust axis at strength 1.
- **Bend start.** `bendStartT = max(0.7, end of the last emitted diamond cell)`, as a fraction of length.
- **Profile.** The lateral offset at fraction t is `L · tan(θ) · w(t)`, where θ is the strength times 60°. The weight `w` is 0 at the start, rises smoothly toward the tip, and is tip-weighted (quadratic in the normalised tail fraction). `w` and the offset are pure, tested functions. The exact curve is the builder's call, as long as:
  - it is 0 with zero slope at `bendStartT`;
  - it is monotonic;
  - the tip direction is within ±5° of θ.

### 4.2 Speed and direction (client cluster state)

- **Velocity.** Velocity = (current world centroid − previous world centroid) × 20 per tick. These already exist on `PlumeCluster` as `cx..cz` and `prevCx..prevCz`. This includes tumbling, because the nozzle moves.
- **Sideways part.** Remove the component along the world plume axis `(ax, ay, az)`. The bend direction is opposite the remaining sideways velocity: the tail trails away from travel.
- **Easing.** The bend vector (direction × strength) is eased per frame with τ = 0.25 s, the same `PlumeMath.ease` pattern as drawn length. A cluster re-formed on rebuild inherits it like `drawnLength`.
- **First tick.** A fresh cluster with no previous position gets zero velocity.
- **Teleport guard.** Velocity above 1000 m/s (≈ 50 blocks per tick) counts as a teleport and contributes 0.

### 4.3 Mesh (`PlumeMeshBuilder`)

- **Shape fields.** `PlumeShape` gains a plume-local bend vector `bendX, bendZ` (lateral, in the ring plane) and `bendStartT`.
- **Ring offset.** Every ring of every shell (body, streak, sheath, tail jitter included) is offset by `offset(t)·(bendX, bendZ)`. The depth hull uses the same builder, so it matches automatically.
- **Diamonds** lie before `bendStartT`, so they never move. A diamond centred past `bendStartT` is offset by the same rule, so it stays inside the plume.
- **Hit.** When the plume is hit, the bend weight is scaled so the offset at `cut` is 0. The simplest form: the bend is zeroed for hit plumes, then eased back in when the hit clears. The splash stays at the straight-ray hit point.
- **No allocation** on the mesh path.

### 4.4 Renderer

- **Frame conversion.** Convert the eased world bend vector into the plume-local frame, with the same rotation used for the axis today, and fill `PlumeShape`.
- **Render bounds.** The bounding-box `reach` already covers the full length. The lateral offset is at most `L·tan 60° ≈ 1.73 L` at the tip. Inflate by that only when the bend is non-zero; otherwise keep the existing bound.

### 4.5 Style picker and tool

- **Data component.** Register a `rocketify_plume:selected_style` component (codec and stream codec of `PlumeStyle`, default PLASMA) on the tool.
- **Payload.** A client-to-server `SelectStylePayload(PlumeStyle)` with a new ID.
  - The server sets the component on the stack in the player's main hand, only if it is the tool.
  - The client sends it only if `connection.hasChannel(...)` is true. On a server without 0.3.0, the picker still shows but right-click uses the server's stored stack value (default PLASMA), and nothing errors.
- **Input.** In `InputEvent.MouseScrollingEvent`, when the main hand holds the tool and Alt (left or right) is down:
  - cycle the selection by scroll sign over all six styles in enum order (Plasma, Traditional, RCS, Ion, Vent, None);
  - send the payload;
  - cancel the event so the hotbar does not move.
- **Overlay.** A GUI layer registered above the hotbar:
  - **Tool held:** a small label with the selected style name in its colour, centred above the hotbar.
  - **Alt held:** a strip of all six names, with the selected one highlighted and the others dimmed. It is inspired by Create's tool selection.
  - **Colours:** each style's body colour from `StyleTable`, made readable on dark backgrounds. None is grey.
  - **Text:** names come from the existing lang keys.
- **Right-click** (`RocketifyPlumeItem.useOn`) applies the stack's selected style to the controller BE, replacing the cycling. Keep:
  - the controller redirect;
  - the override-off message;
  - the action-bar confirmation.
- **Icon.** Move `rocketify.png` to `assets/rocketify_plume/textures/item/rocketify_plume.png`, and set the item model's layer0 to `rocketify_plume:item/rocketify_plume`.
- **Lang.** Add en_us lines for the tooltip ("Alt + scroll to choose a style; right-click a thruster to apply"). Update the README tool section.

### 4.6 Config

Client config: `plumeBend` (boolean, default true) and `bendMaxAngleDeg` (default 60, range 0–80). The speed band of 30–100 m/s is fixed, as the user specified.

## 5. Constraints

These carry over from v0.2:
- **Server safety:** common code never references client classes or `ClientConfig`.
- **Allocation:** none per frame or per tick in steady state.
- **Pure maths:** pure helpers with JUnit tests.
- **Builds:** JAVA_HOME and `--no-configuration-cache`.
- **Git:** never push or merge without asking.
- **Commits:** end with the Co-Authored-By trailer.
- **Servers:** never run runServer.
- **Network compatibility:** the new payload's ID is new. The ServerValues payload is unchanged. A 0.3.0 client on an older server must not disconnect.

## 6. Left to the builder

- The exact weight curve within the §4.1 rules.
- Overlay pixel layout and styling.
- Whether the hit handling zeroes the bend, or tapers it to the cut.

## 7. Release checks (user, in game)

- **Sideways flight:** the tail bends away from travel between 30 and 100 m/s, and the diamonds stay straight.
- **Straight climb:** a fast climb along the axis shows no bend.
- **Tumbling** bends the tail.
- **Clusters** bend less.
- **Picker:** Alt+scroll changes the selection without moving the hotbar, the colours are readable, and right-click applies the style.
- **Icon:** the new item icon shows.
