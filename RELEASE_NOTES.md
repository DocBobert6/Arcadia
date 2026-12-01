# Arcadia 0.3.0 — Phase 3: CRT presets, BlastEm, per-control haptics, overlay editor

v0.2.3 passed Robert's device check ("It passed"), closing the fit
thread. Phase 3 is the four items authorised on his word: CRT
presets per console, the BlastEm toggle, per-control haptics, and
the overlay editor. All four are OFF / default-unchanged on a
fresh install unless he turns them on — a new install still boots
to sharp integer-scaled pixels with Genesis Plus GX and the same
touch overlay as v0.2.3.

## What is new

- **CRT presets — one per console, OFF by default.**
  Settings → Appearance → Display — CRT shader. Each console
  offers Off and its own era preset only: SG-1000 / Master System
  — Consumer TV ’86 (mid-80s set, slot / dot-trio shadow mask,
  strong colour bleed, warm white point); Genesis — Trinitron ’91
  (aperture grille, composite dither-blending, brightness-dependent
  scanlines); Sega CD — Composite ’93 (the same TV as the Genesis,
  plus a softer-chroma FMV sub-preset); Game Gear — LCD, not a CRT
  (pixel grid, lower contrast, vertical banding, cooler backlight
  tint). One AGSL shader, per-preset parameters: signal before
  cosmetics (luma sharp, chroma blurred), mask at native scale, no
  generic “retro” filter. Rendered on API 33+; anything older, or
  any shader failure, falls back to sharp pixels silently — a
  cosmetic layer never breaks play.
- **BlastEm — Genesis-only accuracy core, behind a toggle.**
  Settings → Cores → BlastEm, default Off. On, each Genesis game
  offers a per-game core choice on its game page (Genesis Plus GX
  / BlastEm — accuracy), remembered per game. Off, BlastEm hides
  and every Genesis game uses Genesis Plus GX; a game set to
  BlastEm falls back and picks its choice back up if the toggle
  returns. Never Sega CD in v1 (partial CD/32X coverage, broken
  audio — Genesis Plus GX stays the Sega CD engine). Keep-both vs
  choose-one is Robert's call after his device test; this build
  only adds the toggle. The core is the libretro buildbot nightly
  2026-12-01 (arm64, 31,034,672 bytes, SHA-256 pinned in
  core/CORE-PIN.md), loaded through the same lib-prefixed .so
  path rules as Genesis Plus GX — CI verifies both cores' SHA,
  ARM64 ELF, retro_* exports and absolute-path dlopen literals.
- **Per-control haptics.** Settings → Controls → Haptics: master
  toggle (still on by default), global strength 0–100 (default
  Light 50), and a per-console override with its own strength per
  console. Every control now feels different, per the corrected
  plan (docs/HAPTICS-PLAN.md): D-pad light tick on direction
  change only, softer than any button; Genesis A/B/C Snap clicks
  (B strongest), X/Y/Z shorter Crisp clicks; SG-1000 soft tap,
  Master System firm click, Game Gear quiet tap, each with
  primary fire marginally stronger than secondary; Start light
  click; SMS Pause longer and firmer with a faint thud tail
  (Start is the SMS Pause in Genesis Plus GX); Mode a very light
  tick only; Sega CD disc click + thud; save double tick, load
  and menu single ticks; warnings the only vibrate. Release is
  each control's own lighter tick (~0.30× its press), never
  silent, never a second click. Silence only for D-pad hold,
  scrolling, fast-forward and non-control events. Fatigue guard
  30 ms; max 25 ms per effect except the disc pair. All values
  are proposals — the device feel gate (per console AND per
  control, at Light) is what passes them. Genesis and Sega CD
  now use the 6-button pad (X / Y / Z + Mode in a second column).
- **Overlay editor.** Settings → Controls → Overlay editor:
  move, resize and change the opacity of the touch overlay, per
  console, remembered separately. The sliders are clamped so no
  position can push a button onto the game picture or off the
  screen at the Pixel 10a geometry (proved in tests against the
  integer-scaled reference image; with integer scaling off the
  picture draws wider, so the extreme corners can touch its
  edge there).

## Proof (new in this release)

- **CoresTest** — BlastEm only ever wins for a Genesis game with
  the toggle on and a stored BlastEm choice; Sega CD and every
  other system never resolve to it; both core filenames are
  lib-prefixed; the BlastEm pin matches the vendored .so.
- **CrtPresetTest** — one preset per console; Trinitron is the
  aperture grille and the consumer set the slot mask; Sega CD
  shares the Genesis TV with softer chroma; the LCD has no
  scanlines, lower contrast and a cool tint; the shader binds
  the view's own rendering and honours every uniform.
- **HapticsTest** — A/B/C distinct per button with B strongest,
  X/Y/Z shorter and lighter than A/B/C, 1 stronger than 2 on
  every 2-button console, D-pad softer than any button, Start /
  Pause / Mode three different feels, save double tick vs load
  and menu single ticks, disc click + thud, release at 0.30×,
  warnings the only vibrate, the 25 ms guard for every control,
  and the 30 ms fatigue guard.
- **OverlayLayoutTest + OverlayGeometryTest** — the editor's
  worst corners still clear the game picture and stay on screen;
  the 6-button second column sits on the same rows and clears
  the frame in integer and fractional fit.
- **LayoutFitTest** — the game page with the BlastEm core-choice
  row still fits with PLAY visible on arrival.
- **CoreLoadTest** (instrumented, arm64 device only) now loads
  both cores in sequence, each followed by a deinit.

## Unchanged behaviour

Same Genesis Plus GX v1.7.4 core (same pin and SHA-256), same
v0.2.1 audio (core low-pass, Nuked FM, Butterworth — all three
toggles in Settings → Audio; the GPGX core options are not sent
to BlastEm, the bridge-side Butterworth still applies to it),
same zip/recursive scan, same online box-art fetch (covers
folder → online → generated), same 5-step onboarding (the CRT
note now points at Settings → Appearance), same DiagnosticsCapture,
same Velocity Blue UI, same pause Resume/Back behaviour. No new
permissions. No keystore change (still the CI debug key — a
fresh install is needed over v0.2.3 only if the cert differs).

## Not in this release

- Sega CD disc-swap UI: the disc click + thud haptic is defined
  and tested, but no disc-swap control exists yet to trigger it.
- Per-game CRT override (Display → This Game) and the advanced
  CRT sliders (mask TVL, beam width, bloom, curvature,
  convergence, white point) — the presets are the researched
  defaults; sliders are for a later pass.
- The keep-both vs choose-one BlastEm decision — Robert's call
  after his device test. He leans accuracy: if BlastEm proves
  more accurate on the Pixel 10a (loads, full speed, accurate),
  it can become the Genesis engine. The toggle + per-game
  architecture allows that flip on his word — the decision point
  is the single Cores.effectiveCoreId function, and nothing else
  hard-wires Genesis Plus GX as the only Genesis path.
- On-device proof: the feel gate (haptics per control at Light),
  the CRT dither / grille checks, and BlastEm speed on the
  Pixel 10a are all Robert's device checks, not CI's.
