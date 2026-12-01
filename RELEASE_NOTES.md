# Arcadia 0.1.7 — Content-probe diagnostics

The v0.1.6 diagnostics report proved the core produces 99 new
320x224 frames at ~60 fps and drains 145,716 audio samples while
the screen stays black and nothing is heard — but it logged
frame SIZE, not frame CONTENT. This build adds the probes that
separate the two remaining branches:

- **Branch A (more likely):** the pixels and the audio samples
  are all ZERO — the emulated machine never boots (VDP display
  never enabled, sound chips never programmed), while retro_run
  returns normally.
- **Branch B:** the pixels/audio are NON-zero — the core is fine
  and the fault is downstream (GameView not drawing and/or
  AudioTrack not actually playing).

This is a DIAGNOSTIC build, not a fix build. Nothing about
gameplay, the core, or the audio/display paths changed — only
what the capture records.

## New — content probes (v0.1.7)

- **Per-frame pixel stats.** Frame 1 and every 30th frame: mean
  and max brightness (0–255) of the frame buffer, logged and
  carried in the report header. All-zero on every probed frame
  is Branch A; non-zero is Branch B.
- **Per-batch audio stats.** Max |sample| and non-zero count of
  each audio batch, plus the AudioTrack.write() return value and
  playState at write time — both were ignored/assumed in v0.1.6.
  Logged on the 1st batch and every 30th (~1.4 s apart); the
  latest batch is always in the report header.
- **GameView draw proof.** An onDraw call counter and the view's
  measured width/height — logged once at the first draw and
  carried in the report header. draws=0 with frames produced
  means the view never drew; draws>0 with a black screen means
  it drew black.
- **Pause/resume events.** The v0.1.6 report had no pause event,
  so its 15 s gap after frame 99 needed Robert's word to explain
  (he had paused). The gap now explains itself in the log.

The capture stays cheap and default-off: the probes run only
while a capture is armed/capturing, the pixel pass runs on ~1 in
30 frames, the audio stats on ~1 in 30 batches, and the draw
counter is volatile writes only. Same plain-text report to
Downloads (`arcadia-diagnostics-YYYYMMDD-HHMMSS.txt`) with the
share sheet, same use: Start diagnostics capture before Play,
play until the black screen shows, pause, Stop & export report.

## Fixed

Nothing about gameplay changed in this build: same Genesis Plus
GX core, same staging, same Velocity Blue UI, same v0.1.2 fold-in
fixes (single shared GameView, status-bar insets, quit-crash
leak-instead-of-dlclose, retro_run instrumentation), same v0.1.6
diagnostics capture. The audio write itself is unchanged — only
its return value is now recorded.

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
beyond this feature. Saturn, Dreamcast and 32X are out. No fix
for the black screen itself — that waits on what this build's
capture shows.

## Notes

- Free and open source (GPL-3.0 frontend; Genesis Plus GX under its
  own non-commercial licence; Barlow under OFL-1.1). Unofficial —
  not affiliated with or endorsed by Sega.
- How to use it: start the capture, play the game, pause,
  "Stop & export report", and share the file from Downloads. The
  report header now carries the verdict at a glance: pixel stats,
  audio batch stats, and GameView draws.
