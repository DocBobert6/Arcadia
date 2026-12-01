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
