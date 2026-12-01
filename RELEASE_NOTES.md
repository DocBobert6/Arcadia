# Arcadia 0.1.6 — In-app diagnostics capture

The black-screen / no-audio wedge needs the ArcadiaSession frame
log from t=0, but Android bug reports miss it (the log buffer
holds only ~10 s and the report is taken minutes later), and
Robert does not want to use bug reports or adb at all. So the
app now captures its own diagnostics, on demand, before launch.

## New — diagnostics capture (v0.1.6)

- **Start before you play.** Settings → Diagnostics → "Start
  diagnostics capture", or "Start diagnostics capture" on the
  game page, right next to Play. It arms the capture; the next
  game launch records from t=0. Default off — nothing is
  recorded unless it is started deliberately.
- **The app's own log sink, not a logcat read.** Android does
  not grant READ_LOGS to third-party apps, so reading logcat
  would not work. The same events that go to logcat are written
  as they happen to an in-memory ring buffer and a live file
  under the app's cache, flushed on every line — so the capture
  survives even if the game wedges or the app is killed.
- **What it records.** The load line (staged ROM size + SHA-256,
  core version), every retro_run() return (frame count + wall
  time + new-frame flag), slow-frame warnings, the AudioTrack
  state (created / started, sample rate, channels, samples
  written), and the quit / shutdown lines — including the
  LEAKING-the-core line if it fires.
- **Capturing indicator.** While a capture runs, a small
  "● Capturing diagnostics" blade sits at the top edge during
  play. Nothing else changes in play: no extra work per frame
  beyond the logging already present.
- **Stop & export.** Pause menu → "Stop & export report", or
  Settings → Diagnostics → "Export report to Downloads". One
  plain-text file, `arcadia-diagnostics-YYYYMMDD-HHMMSS.txt`,
  in Downloads: app version, core version + SHA pin, device
  model + Android version, game, staged ROM size + SHA,
  AudioTrack state, frame count / last frame, and the captured
  event log with timestamps. "Share report" opens the Android
  share sheet. Readable without adb and without a bug report.

## Fixed

- Nothing about gameplay changed in this build: same Genesis
  Plus GX core, same staging, same Velocity Blue UI, same
  v0.1.2 fold-in fixes (single shared GameView, status-bar
  insets, quit-crash leak-instead-of-dlclose, retro_run
  instrumentation). The session's log calls now go through the
  diagnostics sink so logcat and the capture carry the same
  lines — there is no second logging path.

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
beyond this feature. Saturn, Dreamcast and 32X are out.

## Notes

- Free and open source (GPL-3.0 frontend; Genesis Plus GX under its
  own non-commercial licence; Barlow under OFL-1.1). Unofficial —
  not affiliated with or endorsed by Sega.
- How to use it next time the screen goes black: start the
  capture, play the game, pause, "Stop & export report", and
  share the file from Downloads. The report shows exactly where
  the frames stopped.
