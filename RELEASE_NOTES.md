# Arcadia 0.1.5 — Phase 1.5 UI rebuild: Arcadia's own modern Sega look

The Atomic-ported UI is gone. Library, game page, pause and
settings are rebuilt in Arcadia's own design system (ArcadiaUI):
Sega blue #0060D0 → #003A8C, ink navy, Genesis red for
live/selected only, OLED black, Barlow Condensed bold italic
headlines, 45° blade cuts, left blade rail, cartridge shelf.
No purple, no Material 3, no rounded cards, no pill buttons,
no centred dialogs anywhere.

## New

- **Library as a cartridge shelf.** A horizontal rail of five
  large angled system blades (SG-1000 → Sega CD) across the top;
  below it, the selected system's shelf as a full-bleed strip of
  oversized cartridge tiles — label stripe, grip ridges, spine
  label, generated title cover until box art lands in Phase 2.
  Zipped games carry a ZIP tag on the tile.
- **Game page.** Full-bleed: box art on a slanted blue panel,
  huge italic title, striped spec strip (system / core / file /
  size), one dominant slanted PLAY blade, secondary actions as
  text blades.
- **Pause as a blade.** Back now slides a blue blade in from the
  left over the dimmed game — Resume / Save state / Load state /
  Quit to library — never a centred dialog.
- **Settings as striped rows.** Full-width striped rows under
  huge condensed headings (About / BIOS / Diagnostics), blade
  switches, left blade rail. Same content, new identity.
- **Left blade rail everywhere.** Library / Search / Settings as
  stacked italic labels on a deep-blue vertical blade. Search
  filters the shelf by title.
- **Barlow Condensed, bundled.** Headlines are Barlow Condensed
  bold italic, body is Barlow — OFL files bundled in res/font
  from the Google Fonts source, with the licence in
  docs/fonts/OFL.txt and THIRD_PARTY_NOTICES.md.
- **Stripe-wipe motion.** Screen changes wipe diagonally in
  180 ms; reduced motion (animator scale off) becomes an instant
  cut.

## Fixed — folded in from the v0.1.2 device diagnosis

Robert's v0.1.2 device findings, all pinned from his video +
bug report, fixed in this build instead of a separate v0.1.3
(his word, 2026-11-30 19:37 EST):

- **Black game picture.** GameScreen created one GameView for
  the session while AndroidView displayed a different one, so
  frames went to a detached view and the shown view painted
  black forever. One GameView is now created exactly once and
  shared by the session and AndroidView.
- **Settings / Library text under the status bar.** No
  WindowInsets anywhere (targetSdk 36 enforces edge-to-edge).
  Status-bar padding is now on the Library, Game page,
  Settings and pause blade, and on the left blade rail.
- **Crash on quit.** stop() joined the render thread with a
  500 ms timeout, timed out on the wedged retro_run(), then
  dlclosed the core while the thread was still inside it
  (SIGSEGV 13 ms later). The join is now 2 s, and on timeout
  Arcadia leaks the core rather than crashing — no
  persist/unload/deinit while the render thread is alive.
  nativeDeinit() also nulls all twenty stale core function
  pointers, not just g_core (same for the symbol-load failure
  path in the bridge).
- **Wedge / audio instrumentation.** Only ~0.5 s of audio
  reached the mixer, then the core wedges inside retro_run()
  ~30 frames in (suspect, not pinned) — audio needs no separate
  fix, it follows the wedge. The session now logs each
  retro_run() return with frame count + wall time, slow frames,
  and the staged ROM's size + SHA-256 at load (logcat tag
  `ArcadiaSession`), so the wedge can be pinned on device.

## Unchanged behaviour

- Library scan: recursive to depth 16 from one main folder,
  .zip games found and played in place, same as v0.1.2.
- Game launch via Genesis Plus GX (lib-prefixed core,
  extractNativeLibs=true, absolute-path dlopen), saves and save
  states, BIOS store, overlays, pause. No haptics, no CRT
  shaders, no onboarding — those are later phases.

## Not in this release

Onboarding, full BIOS importer, box art, themes, per-console
overlays, haptics, CRT shaders, BlastEm toggle, UI polish
beyond this rebuild. Saturn, Dreamcast and 32X are out.

## Notes

- Free and open source (GPL-3.0 frontend; Genesis Plus GX under its
  own non-commercial licence; Barlow under OFL-1.1). Unofficial —
  not affiliated with or endorsed by Sega.
- The blind-screenshot comparison for this rebuild is recorded in
  docs/UI-AUDIT.md: Robolectric cannot render faithful device
  screenshots in CI, so the comparison is an honest code + mockup
  audit, not fabricated screenshots. Robert's on-device look gate
  is the real verdict.
