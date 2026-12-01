# Arcadia 0.2.3 — The no-scroll fix, fixed (device-verdict batch)

v0.2.2 claimed no-scroll onboarding and a fitting pause menu, and
Robert's phone proved it wrong: Continue was clipped at the bottom
edge on Steps 3 and 4, invisible entirely on Step 5, the pause
blade's LOAD STATE was clipped mid-text with Quit off-screen, and
the library tile was cut off at the bottom. This batch fixes the
real causes — content taller than the viewport, not a missing
scroll container — and proves the fit with a rendered measurement
at the Pixel 10a landscape viewport (2424x1080) instead of by
reasoning.

## What is fixed

- **Onboarding Steps 3, 4 and 5 fit, with Continue visible.**
  The real budget is ~371 dp of layout height (411 dp window
  minus ~24 dp status bar minus ~16 dp gesture navigation zone),
  not 411 dp — v0.2.2 sized against the taller number. Every
  step is shrunk to fit it: compact action blades, a shorter
  Welcome wordmark, tighter BIOS rows (40 dp, smaller type), and
  the same tightening on the games-folder, box-art and display
  steps. Measured on device screenshots, Step 3's Continue ended
  ~433 dp (22 dp off-screen) and Step 4's ~399 dp with zero
  margin under the gesture bar; both now end clear of the
  navigation zone.
- **Display & theme step: the integer-scaling panel is a compact
  row again.** Root cause found in code: `StripedRow`'s blue
  stripe is `fillMaxHeight`, and a Row measures a fillMaxHeight
  child against the Row's own max-height constraint — inside a
  full-height Column that is the whole remaining screen. The
  panel ballooned into a huge mostly-empty slab running off the
  bottom, pushing the CRT note and Continue off-screen. The Row
  is now pinned to its content height (`height(IntrinsicSize.Min)`)
  with compact padding, the CRT note is back, and Continue is
  visible.
- **Pause menu fits: every button including Quit is visible and
  tappable.** The blade's content was ~422 dp tall in a ~387 dp
  blade. It is now ~318 dp (compact blades, 8 dp spacing, 14 dp
  padding, smaller title). Resume and Back were confirmed working
  by Robert and are untouched — the fault was the fit only, so
  he can now reach Quit out to the library.
- **Library shelf tiles fit, art shows fully, no ZIP badge.**
  The tile was ~295 dp tall (210 dp cropped art box) in a ~190 dp
  shelf strip. The tile is now ~191 dp: a fixed 124 dp art box
  with `ContentScale.Fit`, so a portrait cover letterboxes fully
  inside the tile instead of cropping, and the shelf chrome above
  it is compacted to give the strip room. The ZIP badge is gone
  entirely — nothing on the tile names the file format.
- **Game page re-verified:** PLAY stays visible on arrival after
  the shared-layout changes.

## Proof (new in this release)

- **LayoutFitTest** composes all five onboarding steps, the game
  page, the pause blade and both tile forms (real art and
  generated cover) inside a fixed 923x371 dp box modelling the
  Pixel 10a usable area, and asserts the measured bottom edge of
  each primary action (Continue / PLAY / Quit / tile bottom) from
  the semantics tree — a node laid out past the viewport measures
  past the budget instead of vanishing. The test was pushed
  against the v0.2.2 layout first and CI went red on exactly the
  screens the device screenshots show failing (Steps 3, 4, 5,
  pause blade, cart tile); the same file goes green on this
  layout.

## Unchanged behaviour

Same Genesis Plus GX v1.7.4 core (same pin and SHA-256), same
v0.2.1 audio (core low-pass, Nuked FM, Butterworth — all three
toggles in Settings → Audio), same zip/recursive scan, same
online box-art fetch (covers folder → online → generated),
same Velocity Blue UI, same DiagnosticsCapture, same 5-step
onboarding, same Resume/Back pause behaviour. No new
permissions. No CRT presets, no BlastEm toggle, no haptics
changes, no keystore.

## Not in this release

Overlay editor (move/resize/opacity per console, like
HowlingDog) — Phase 3, alongside the per-control haptics feel
gate. CRT presets, BlastEm toggle, per-control haptics feel,
stable release keystore — all later phases.
