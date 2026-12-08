# Arcadia 0.3.4 — Settings, reorganised + compacted

Robert's word (2026-12-08): build all twelve recommendations from the
UI compactness + Settings organisation audit. Settings gets
reorganised — Haptics, CRT shader and Box art each get their own
page, Cores and Help fold into About — and compacted: denser switch
rows, smaller block headlines, a Back blade at the top of every
sub-page. The editor's two measured squeezes are fixed, the game
page's action row is aligned, and onboarding Step 2 collapses to
one summary line. Nothing about how games play changes.

## What is new

- **Haptics gets its own Settings page.** The master switch, the
  strength slider, all 13 per-control preview rows ("Feel it") and
  the 5 per-console overrides move out of Controls into a Haptics
  page on the hub — moved whole, not deleted; the preview still
  bypasses the master switch so the motor itself can be tested.
  Controls keeps input selection, overlay editing, snap and the
  speed controls, and links to Haptics.
- **CRT shader gets its own sub-page.** The five per-system rows
  move off Appearance into Settings → Appearance → CRT shader —
  one compact row per console, Off vs its era preset (Ember,
  Beacon, Matinee, Frost), the long descriptions dropped because
  the preset names carry the identity now. Appearance is theme,
  integer scaling and the link.
- **Box art gets its own hub page.** Library had two headings on
  one page, the only page that did. Box art — source choices,
  covers folder, art cache — is its own page now; Library keeps
  the games folder and links to it.
- **Cores and Help fold into About.** Two info blocks and one
  action were spending two hub rows; they live in About now, and
  the hub drops the two thinnest pages.
- **Back blade at the top of every Settings sub-page.** Exiting a
  page no longer needs a scroll to the bottom — Controls was ~33
  blocks deep. The bottom Back blade stays too.
- **Denser rows, smaller block headlines.** Switch-only and
  slider-only rows use an 8dp dense row (the labels stay 20sp /
  13sp — only the air goes); block headlines trim 20sp → 18sp,
  page headings stay 26sp. Same Velocity Blue UI throughout:
  blades, 45° cuts, Barlow Condensed, left rail, checker strip.
- **Editor bars fixed.** The top bar's Back / Reset /
  Factory-default and the bottom bar's blades are the compact
  34dp form now — the measured 1dp over-constraint in the bottom
  row and the squeeze in the top bar are gone. The pause blade is
  untouched.
- **Game page action row aligned.** "Back to shelf" is the same
  44dp height as PLAY, and the body line restating the spec strip
  ("Plays with …") is cut.
- **Onboarding Step 2, one summary line.** The per-system count
  lines collapse to one line ("12 games · 3 systems" style), and
  the Display step's integer-scaling row uses the dense row. Every
  step still fits with no scroll.

## What is unchanged

Same core pins (Genesis Plus GX, BlastEm nightly 2026-12-01), same
audio, same per-control haptics engine (only moved), same 5-step
onboarding, same box-art fetch, same diagnostics capture, same
Velocity Blue app UI. The gamepad build is still next and still
plan-only — no gamepad code ships yet.

## Device check for Robert

- Uninstall v0.3.3 first (fresh debug cert), then install 0.3.4.
- Settings hub: Appearance, Library, Box art, BIOS, Controls,
  Haptics, Audio, Backup, About, Diagnostics — no Cores, no Help.
- Haptics page: master switch, strength, all 13 "Feel it" rows,
  5 per-console overrides; a preview row still feels the control.
- Top Back blade on every sub-page; switch rows denser with no
  legibility loss; CRT on its own sub-page; Library one heading,
  Box art its own page; Cores and Help in About.
- Editor bars fit with no squeeze; game-page action row aligned;
  block headlines smaller than page headings; onboarding still
  fits every step with no scroll.
- Sonic 2 still plays.

# Arcadia 0.3.3 — Overlay parity alignment + speed controls

Robert's ten parity decisions (2026-12-01, one at a time) bring
Arcadia's overlay in line with the other apps — plus the controls
build that was already queued: fast-forward / rewind / half-speed,
the per-game Genesis 3/6 pad switch, BlastEm as the Genesis core,
and the CRT rename. The editor's simulated stand-in frame is gone:
it now sits over the real paused game.

## What is new

- **Speed controls: fast-forward, rewind, half-speed.** Settings
  → Controls holds three toggles, all OFF by default. When
  enabled, the chips appear in the pause menu and on the overlay.
  On the overlay they are hold-to-run (press = the mode, release
  = normal speed); in the pause menu they latch and resume the
  game. No haptics on fast-forward or rewind. Rewind is 8/16-bit
  only — never Sega CD.
- **Per-game Genesis 3/6-button pad switch.** The plan promised
  it and it was never built — Genesis always forced the 6-button
  pad. Now the pause menu has a Pad switch (with a switch haptic):
  Genesis defaults to the 6-button pad, a game can be set to
  3-button, and the choice is remembered per game.
- **Manual overlay on/off, in Settings and in the pause menu.**
  Default ON. This replaces the three-way visibility setting,
  which is out.
- **Editor over the real paused game.** The simulated stand-in
  frame goes. Buttons drag anywhere on screen — even over the
  game picture. Resize gets both the corner handle and the
  stepper — no pinch. Size reads in dp inside the selected
  control. Opacity is a whole-layout stepper, 0–100 in steps of
  5 — per-control opacity and the 0.30 floor go, and at 0 a
  control is invisible AND untouchable. Snap-to-grid is 8dp, on
  by default, with a persisted toggle in Settings. Together
  groups by default each time the editor opens and is
  session-only, never persisted. "Save" is now "Done". Saving a
  per-game layout identical to the console default clears the
  override instead of storing it, and "Factory default" clears a
  customised console default. The status bar hides while the
  editor is open. Drags respect the safe area around cutouts.
  Speed chips enabled in Settings appear at the top of the
  editor; hidden ones are hidden with a note, not shown as
  samples.
- **BlastEm is the Genesis core.** Device-proven on Robert's
  Pixel 10a (Sonic 2, full speed), BlastEm is now the Genesis
  core for every Genesis game — no toggle, no per-game core
  choice. Genesis Plus GX remains the engine for SG-1000, Master
  System, Game Gear and Sega CD.
- **CRT presets renamed.** Ember (SG-1000 / Master System),
  Beacon (Genesis), Matinee (Sega CD), Frost (Game Gear LCD) —
  labels and Settings descriptions only, no shader changes.

## What is unchanged

Same core pins (Genesis Plus GX, BlastEm nightly 2026-12-01),
same audio, same per-control haptics, same 5-step onboarding,
same box-art fetch, same diagnostics capture, same Velocity Blue
app UI. MainMenu is abandoned as an app and is no longer a
reference for anything. The gamepad merge (input merges with
touch, overlay stays) is plan-only in this build — no gamepad
code ships yet; whether "gamepad connected = overlay haptics
off" still holds is an open question for the gamepad build.

## Device check for Robert

- Settings → Controls: turn the three speed toggles on — RW /
  FF / ½× chips appear in the pause menu and on the overlay,
  and fast-forward / rewind / half-speed work in play.
- Genesis game pause menu: Pad 6-button / 3-button switch —
  the choice sticks per game.
- Overlay toggle in Settings and in the pause menu; default ON.
- Snap on, with its toggle; Together grouped by default each
  time the editor opens.
- Editor opens over the real paused game; buttons drag over the
  picture; corner handle + stepper resize, no pinch; dp readout
  inside the selected control; opacity stepper 0–100.
- Sonic 2 on BlastEm (the default core) at full speed.
- CRT names Ember / Beacon / Matinee / Frost in Settings.
- Haptics preview in Settings still works.

# Arcadia 0.3.2 — Haptics that fire, the overlay perfected, group/pair editing

Robert's verdict on v0.3.1 (2026-12-01): "Still no haptics." — and the
overlay controls to be refined and perfected, same pads, still just
outlines. Plus the editor follow-up the same morning: controls editable
together as a group AND separately, resize as one simple gesture, and
pairs resized together. This release is all three, and the overlay audit
(2026-12-01) pinned the haptics fault while it was in flight.

## What is new

- **Haptics actually fire (the fault).** The manifest never declared
  `android.permission.VIBRATE`, so every `Vibrator.vibrate()` call
  threw `SecurityException` — and the player swallowed it silently.
  That is the whole fault: the wiring, the defaults (haptics on,
  Light 50) and the Composition engine were all correct, and
  v0.3.0/v0.3.1 felt nothing on any control because of one missing
  manifest line. The permission is now declared (a normal permission
  — declaring it is enough, no prompt), a failed play is logged
  instead of vanishing, and two gates guard the declaration: the CI
  manifest gate now requires VIBRATE, and unit tests fail on a
  manifest without it (plus a runtime granted-check).
- **Per-control haptic preview.** Settings → Controls → Haptics now
  has a "Try each control" section: D-pad, A, B, C, X, Y, Z, Start,
  Mode, Save, Load, Menu, Pause — tap a row to feel that control's
  exact press haptic, without launching a game. The preview bypasses
  the master toggle (it tests the motor and the engine, not the
  toggle); gameplay still honours it. If a row is felt here and the
  same control is silent in play, the fault is in the gameplay
  wiring; if it is silent here too, the fault is in the engine.
- **Haptics map re-aligned to the plan (audit F3).** The shipped map
  had drifted from the plan on 10+ rows; the code now matches the
  plan's numbers: per-console D-pad (SG Tick 8ms 0.45x, MS Tick 10ms
  0.55x, GG Tick 8ms 0.40x, Genesis Tick 10ms 0.60x — no more one
  flat 0.30x); Genesis A/B/C Snap 12ms at 0.70x / 0.80x / 0.75x;
  X/Y/Z Crisp 10ms at three distinct scales, X 0.62x, Y 0.70x, Z
  0.66x (they were three identical 0.70x effects, untellable apart);
  SG/MS/GG 1/2 durations and kinds restored (Game Gear Button 1 is
  a Click again); Start 0.50x, Pause Click 15ms 0.75x, Mode Tick 6ms
  0.35x, Disc Click 12ms 0.70x + Thud 18ms 0.60x, warning one-shot
  20ms 0.70x. Release is now ~0.50x of the press, never below 0.15x
  absolute (audit F11 — the old 0.30x rule put the D-pad release at
  0.09x, likely unfelt; Poing raised its release the same way).
- **Overlay look, refined and perfected.** Same authentic pads, still
  outline-only, no colour. One stroke family for every control (the
  dish read heavier than the buttons); the D-pad cross is drawn once
  (it was drawn twice, doubling its edge); the dish and the disc
  carry the same lit/shaded bevel arcs as the face buttons; letters
  are centred on their ink, not their line box, so they sit exactly
  centred in their rings; the X/Y/Z row now rides the same rising
  arc as A/B/C (it was flat, so each column's gap differed).
- **Group, pair and single editing — one simple resize gesture.**
  The editor's selection is now one control, any pair, or the whole
  action group (Actions blade). Tap to select, Pair mode adds a
  second control, dragging any selected control moves the whole
  selection. Resize is one square handle on the selection's bounding
  box (or pinch for the whole overlay) — no fiddly corner handles;
  the round handle fades the selection. Each control keeps its own
  size and opacity in the layout, so a group/pair resize or fade
  touches only its selection, in play exactly as in the editor, and
  a resize can never push a button onto the picture or into its
  neighbour. The bottom bar is now two rows (selection row +
  console row).

## What is unchanged

Simulated-page editor, per-game pause-menu editing, authentic pad
shapes, outline-only style, CRT presets, BlastEm toggle, v0.2.3 fit,
core load + picture + sound, box-art fetch, diagnostics capture.

## Device check for Robert

- Settings → Controls → Haptics → tap each "Feel it" row: every
  control should be felt, each distinct (B strongest of A/B/C; X/Y/Z
  three different weights; D-pad a light tick, firmer than before).
- Play Sonic 2: A/B/C, X/Y/Z, D-pad direction changes, Start — all
  felt in game, with a lighter tick on release.
- Overlay look: same pads, cleaner lines, letters centred, X/Y/Z on
  the arc with A/B/C.
- Editor: Actions blade selects all six buttons; Pair + two taps
  selects a pair; drag the square handle to resize the selection;
  drag any selected control to move them together.

# Arcadia 0.3.1 — Overlay editor redesign: simulated game page, per-game layouts, authentic pads, outline-only

v0.3.0 passed Robert's device check for Phase 3 except one thing: the
overlay editor. His verdict (2026-12-01, two screenshots): the
stepper/slider Settings page is rejected outright — the editor must
open a page simulating the actual game page, with controls moved
freely by dragging, and must be available per game from the pause
menu, with button shapes accurate to each real console's controller.
This release is that redesign, plus the style follow-up he added
the same morning (2026-12-01 10:08): the buttons look like physical
buttons with depth and a visible pressed state, drawn outline-only —
no colour, just strokes.

## What is new

- **Simulated game-page editor — free drag, no steppers.** Settings
  → Controls → Overlay editor now opens a full-screen page that
  simulates the actual game page: the game picture drawn where play
  draws it, the overlay controls on top exactly as they appear in
  play. Every control moves by dragging it on that page — the D-pad
  drags as one cluster, each face button drags on its own. Resize
  is direct manipulation too (pinch the canvas, or drag the square
  handle on the selected control); opacity is the round handle on
  the selected control, dragged up/down. The old stepper/slider
  page is gone entirely. The page fits the screen with no scrolling
  (64dp top bar, canvas, 44dp bottom bar — proved in LayoutFitTest
  at the device viewport).
- **Per-game layouts from the pause menu.** Pause → Edit overlay
  for this game opens the same editor for that game only; the layout
  it saves overrides the console default for that game alone.
  Reset in per-game mode forgets the override (back to the console
  default). Per-console defaults stay editable in Settings through
  the same simulated-page editor (console switchable in the bottom
  bar). A game's layout takes effect immediately on resume.
- **Authentic controller shapes per console.** The overlay is no
  longer one generic pad: Genesis 3-button (circular-dish cross
  D-pad, three large round A/B/C on a rising crescent arc — A
  lowest, C highest — small round Start top-centre), Genesis
  6-button (same dish cross, X/Y/Z row directly above A/B/C on
  the same arc, B and Y with a tactile dot, Start centre, Mode
  small and round on the top edge), Master System (flat
  rectangular pad, rounded-square D-pad plate with four printed
  arrows — not a cross — 1/2 side by side, no Start on the pad:
  Button 1 doubles as Start, Pause lives in the pause blade),
  Game Gear (dish cross, 1/2 DIAGONAL — 1 lower-left, 2
  upper-right — small Start above the cluster), SG-1000 SJ-150
  joypad (round-disc D-pad, 1/2 side by side, no Start). Sega CD
  uses the Genesis pads, as on the hardware. The shapes are driven
  by one per-console definition (ControllerPad), so the pad a game
  plays with and the pad the editor shows can never drift apart.
- **Outline-only rendering with depth and a depressed state.**
  No filled colours anywhere on the pad — the researched button
  colours (red A/B/C, blue Start, etc.) are superseded and unused.
  Every control is white strokes on the black game page: an outer
  ring, a dimmer inner ring, a lit arc on one edge and a shaded arc
  on the other, like a bevel. A touched button visibly sinks — the
  outline draws inward, the bevel inverts, the inner edge thickens
  — so a press reads as pushed in, not as a flat colour flash.
  The same drawing is used in-game and in the editor.
- **Theme fix.** The v0.3.0 editor rendered white/light while the
  rest of the app was dark. The new editor is a simulation of the
  game page, and the game page is black — so the editor is dark
  OLED always (black canvas, dark chrome, white text), whatever the
  light/dark setting says. App buttons keep ArcadiaUI / Velocity
  Blue; the outline-only style applies to the overlay controls
  only.

## Proof (new in this release)

- **ControllerPadTest** — one definition per console: shapes,
  labels, arrangements, model numbers (6-button is MK-1653), B/Y
  tactile dots, X/Y/Z at 0.8×, no Start on the Master System /
  SG-1000 pads, Sega CD uses the Genesis pads, D-pad direction
  mask from touch position (cardinals, diagonals, centre dead
  zone).
- **OverlayGeometryTest + OverlayLayoutTest** — every control
  clears the game picture and stays on screen, per console, in
  integer and fractional fit; the Genesis arc rises from A to C
  (C a quarter of the D-pad diameter above A); X/Y/Z sit directly
  above A/B/C; Game Gear 1/2 are diagonal while Master System 1/2
  share a row; the worst editor corners (largest scale, hardest
  drags, every control dragged to its extreme too) still clear;
  the editor's 303dp canvas holds the tallest pad.
- **LayoutFitTest** — the editor fits (Save / Reset / Back /
  simulated-picture label inside the 395dp budget, console blades
  present) and the pause blade still fits with the new Edit
  overlay entry (Quit visible and tappable).

## Unchanged behaviour

Same Genesis Plus GX v1.7.4 core (same pin and SHA-256) and BlastEm
nightly 2026-12-01 (same pin), same v0.2.1 audio (core low-pass,
Nuked FM, Butterworth), same CRT presets per console (off by
default), same per-control haptics, same zip/recursive scan, same
online box-art fetch (covers folder → online → generated), same
5-step onboarding, same DiagnosticsCapture, same Velocity Blue app
UI, same pause Resume/Back behaviour. v0.3.0 stored overlay layouts
(the six-field form) still parse; per-control drags are appended
to them. No new permissions. No keystore change (still the CI debug
key — a fresh install is needed over v0.3.0 only if the cert
differs).

## Not in this release / flagged approximations

- Exact mm dimensions of any pad and official hex/Pantone colours
  were not found — the spec's sizes are relative (D-pad diameter
  = 1.0) and its hex values approximate; the overlay maps them onto
  its proved 56dp grid (main buttons at base, X/Y/Z at 0.8×,
  Start/Mode small, Genesis face buttons at 0.8× because three
  full-size buttons do not fit the 572px right pillar at the
  largest scale). The Genesis arc rise (C a quarter of the D-pad
  diameter above A) is an estimate — verify against a photo.
- Master System button colour: black is drawn; one source says
  red. SJ-150 button colours/labels are assumed from the
  SG-1000 / Mark III standard, not text-verified. Game Gear
  diagonal 1/2 is photo-inspected, not text-verified.
- The SJ-200 tabletop joystick is not built (stick + side buttons
  cannot be a flat touch overlay without inventing a layout).
- The per-game 3-button / 6-button pad switch from the plan is
  not built: Genesis / Sega CD still always use the 6-button pad
  in play, as in v0.3.0; the 3-button definition exists in the
  model and its arc is the 6-button pad's bottom row.
- Sega CD disc-swap UI: the disc click + thud haptic is defined
  and tested, but no disc-swap control exists yet to trigger it.
- On-device proof: the editor drag feel, the per-game override,
  the pad shapes against hardware photos, and Sonic 2 still
  playing are Robert's device checks, not CI's.
