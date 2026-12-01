# v0.1.2 diagnosis fixes — folded into Phase 1.5 (0.1.5)

Robert's decision, 2026-11-30 19:37 EST: "Fold the fixes into
Phase 1.5" — no separate v0.1.3. All four fixes below were pinned
from his v0.1.2 video + bug report (diagnosis 19:28 EST). The
v0.1.2 core fix (lib-prefixed core, extractNativeLibs=true,
absolute-path dlopen) is untouched.

## 1. Black picture — one shared GameView

- **Cause (pinned):** `GameScreen` created GameView B in the
  effect for the session, while `AndroidView`'s factory created
  a different GameView A when `gameView` was still null (no
  update block). Frames went to detached B; displayed A painted
  black forever.
- **Fix (`GameScreen.kt`):** one `GameView`, created exactly
  once in `remember`, given to both the session and
  `AndroidView(factory = { gameView }, update = {})`. There is
  no second view anywhere in the app (verified by grep).
- **Device check:** launch Sonic 2 — the game picture must
  appear, not just the overlay.

## 2. Settings / Library text under the status bar — insets

- **Cause (pinned):** no `WindowInsets` / `statusBarsPadding` /
  `enableEdgeToEdge` anywhere; targetSdk 36 enforces
  edge-to-edge, so content slid under the status bar (the
  recorder's red timer pill also covered the disclaimer line —
  that part is the recorder's overlay, not the app).
- **Fix:** `statusBarsPadding()` on the Library content column,
  the Game page right column, the Settings content column, the
  pause blade, and the left blade rail (which covers every
  screen at once). No layout restructure. The boot screen
  (centred wordmark) and the full-screen game view are
  intentionally edge-to-edge and need no padding.
- **Device check:** Settings heading and Library header sit
  below the status bar; nothing is covered at the top.

## 3. Crash on quit — never dlclose under a live render thread

- **Cause (pinned):** `GameSession.stop()` joined the render
  thread with a 500 ms timeout; it timed out because
  `retro_run()` was wedged, then `nativeDeinit()` dlclosed the
  core while the render thread was still executing inside it —
  SIGSEGV 13 ms later, both sessions.
- **Fix (`GameSession.kt`):** the render join is now 2 s (a
  frame is ~16 ms, so 2 s is far past any legitimate frame). If
  the thread is still alive after the join, `stop()` logs an
  error and returns WITHOUT persist/unload/deinit — it leaks
  the core rather than crashing. Joining with no timeout at all
  was considered and rejected: the wedge is unpinned, and a
  permanently wedged core would hang the UI thread forever on
  quit instead of crashing. Once the wedge is pinned and fixed,
  this timeout never fires.
- **Fix (`bridge/jni/bridge.cpp`):** `nativeDeinit()` now nulls
  all twenty stale core function pointers (`p_run` etc.), not
  just `g_core`, via a shared `clear_core_pointers()` helper —
  also called on the symbol-load failure path, which dlclosed
  without nulling them either.
- **Device check:** quit a game to the library — no crash, no
  freeze. (If the wedge is still live, quit returns to the
  library and the log carries the leak line instead.)

## 4. Wedge / audio — instrumentation, no audio fix

- **Status:** suspect, NOT pinned. Only ~0.5 s of audio reached
  the mixer, then the core wedges inside `retro_run()` ~30
  frames into Sonic 2. The AudioTrack plumbing is correct
  (created, started, speaker, unmuted, max volume, 44.1 kHz
  stereo) — audio needs no separate fix; it follows the wedge.
- **Fix (`GameSession.kt`, logcat tag `ArcadiaSession`):**
  - one `Log.d` line per `retro_run()` return: frame count,
    wall time (`elapsedRealtime`), and whether the video
    callback delivered a new frame (`WxH` or `no-new-frame`);
  - a `Log.w` for any frame slower than 100 ms;
  - at load, the staged ROM's size + SHA-256
    (`load <title> [<system>] staged=<path> size=<n>
    sha256=<hex>`);
  - `stop()` logs the shutdown and the final frame count, and
    the leak line on render-thread timeout.
- **Device check:** play Sonic 2 with `adb logcat -s
  ArcadiaSession` running — the log must show frame lines
  advancing; the last frame number before it stops is the
  wedge point, and the SHA-256 ties it to the exact staged ROM.

## What this build does NOT do

- No wedge root-cause fix — the instrumentation exists to pin
  it on device first.
- No audio-path change of any kind.
- No change to the v0.1.2 core packaging / loading, the scan
  (recursive + zip), saves, or the Phase 1.5 UI itself.
