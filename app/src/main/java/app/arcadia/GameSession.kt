package app.arcadia

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import java.io.File
import java.security.MessageDigest

/**
 * Playback speed (v0.3.3). NORMAL is full speed; FAST_FORWARD
 * runs extra frames per tick; HALF_SPEED runs every other
 * frame; REWIND steps backwards through saved states while
 * held. No haptics on any of them (utility controls — the
 * plan's rule, matching Poing). The UI owns the mode: overlay
 * chips hold it while pressed, the pause menu latches it.
 */
enum class SpeedMode {
    NORMAL, FAST_FORWARD, HALF_SPEED, REWIND,
}

/**
 * One game session: owns the native core lifetime, the render loop
 * and the audio loop. The UI (GameScreen) owns the input mask and
 * the pause menu; this class owns everything that must stop and
 * restart cleanly.
 *
 * Save flow: on load, any stored SRAM / backup-RAM / RTC is written
 * back into the core; on pause and on stop, the core's current
 * memory is written out to the per-game save folder.
 *
 * Phase 3: [coreFile] is the core to load ([Cores.GPGX_FILE] or
 * [Cores.BLASTEM_FILE]). Genesis Plus GX options (CoreOptions)
 * are GPGX-only and are NOT sent to BlastEm — its own option keys
 * are different, and an unknown key is ignored by the core
 * anyway, so sending them would be noise, not a setting. The
 * bridge-side Butterworth is core-agnostic (it shapes the audio
 * batch, whichever core produced it) and still applies.
 */
class GameSession(
    private val context: Context,
    private val entry: GameEntry,
    private val stagedFile: File,
    private val view: GameView,
    private val onError: (String) -> Unit,
    private val coreFile: String = Cores.GPGX_FILE,
) {
    @Volatile var running = false
        private set
    @Volatile var paused = false
    @Volatile var inputMask = 0
    /** Playback speed (v0.3.3): the UI writes this, the
     *  render loop reads it. Volatile — written on the UI
     *  thread, read on the render thread. */
    @Volatile var speedMode = SpeedMode.NORMAL

    /** Rewind ring (v0.3.3): serialized states, one every
     *  30 frames (~0.5 s), newest last, capped at 120
     *  (~60 s of play). Only filled while playing at normal
     *  speed, and only on 8/16-bit systems — Sega CD state
     *  does not rewind (the CD keeps its own time), so its
     *  RW chip is never offered. A serialize is tens of KB
     *  on these cores; the ring stays small. */
    private val rewindSnapshots = ArrayDeque<ByteArray>()
    /** Half-speed alternator: run a frame on alternate ticks. */
    private var halfTick = false

    private var renderThread: Thread? = null
    private var audioThread: Thread? = null
    private var audioTrack: AudioTrack? = null
    private val pixels = IntArray(720 * 576)
    private val audioBuf = ShortArray(4096)
    private var fpsMilli = 60000
    private var sampleRate = 44100

    /** Frames whose retro_run() returned. Read by stop() after the
     *  render thread has been joined; written only by that thread. */
    @Volatile
    private var frameCount = 0

    companion object {
        /** Generous render-thread join budget on quit: a frame is
         *  ~16 ms, so 2 s is far past any legitimate frame. */
        private const val RENDER_JOIN_TIMEOUT_MS = 2000L
        private const val SLOW_FRAME_MS = 100.0
    }

    private fun savesRoot(): File = File(context.filesDir, "saves")

    fun start(): Boolean {
        if (!Bridge.ensureLoaded()) {
            DiagnosticsCapture.logE("load failed: bridge ${Bridge.loadError()}")
            DiagnosticsCapture.endSession(0, false)
            onError("Could not load the native bridge: ${Bridge.loadError()}")
            return false
        }
        val biosDir = File(context.filesDir, "bios")
        if (!biosDir.exists()) biosDir.mkdirs()
        val coreId = if (coreFile == Cores.BLASTEM_FILE) Cores.BLASTEM_ID else Cores.GPGX_ID
        DiagnosticsCapture.logI("core ${Cores.displayName(coreId)} file=$coreFile")
        if (!Bridge.nativeInit(biosDir.absolutePath, context.applicationInfo.nativeLibraryDir, coreFile)) {
            DiagnosticsCapture.logE("load failed: core init ${Bridge.nativeLastError()}")
            DiagnosticsCapture.endSession(0, false)
            onError("Core failed to start: ${Bridge.nativeLastError()}")
            return false
        }
        // Genesis Plus GX options only: BlastEm does not know
        // these keys (see the class header). DEFAULTS stay
        // GPGX-only too — BlastEm registers its own defaults
        // through SET_VARIABLES and runs them.
        if (coreId == Cores.GPGX_ID) {
            for ((key, value) in CoreOptions.DEFAULTS) Bridge.nativeSetOption(key, value)
        }
        // v0.2.1 audio: the three research steps, each behind its
        // own toggle in Settings → Audio. Applied at session
        // start — Settings is not reachable while a game is
        // running, so these take effect on the next launch.
        // The bridge already signals GET_VARIABLE_UPDATE on every
        // nativeSetOption, so a live re-apply would reach the
        // core on the next frame; there is simply no UI path for
        // it mid-game yet. The core filter is the GX one-pole
        // (low-pass + range); Nuked YM3438 is the FM chip
        // (independent of the filter — different stages); the
        // Butterworth is bridge-side and replaces the core
        // filter, never stacks. Sega CD is never filtered
        // (CD-DA is mastered audio) — see CoreOptions.
        // Phase 3: the core low-pass and Nuked are GPGX option
        // keys, so they are skipped for BlastEm entirely; the
        // bridge-side Butterworth below still applies to it.
        val strength = AppSettings.lowpassStrength(context)
        if (coreId == Cores.GPGX_ID) {
            for ((key, value) in CoreOptions.audioOptions(
                entry.system,
                AppSettings.lowpassEnabled(context),
                strength,
                AppSettings.nukedEnabled(context),
                AppSettings.butterworthEnabled(context),
            )) Bridge.nativeSetOption(key, value)
        }
        // Wedge instrumentation (v0.1.2 diagnosis): the staged
        // ROM's size + SHA-256 at load, so a wedge can be tied to
        // the exact file the core was running. v0.1.6: the same
        // line goes through DiagnosticsCapture, so an armed capture
        // records it from t=0 in the app's own sink (logcat and
        // capture carry the same lines — no second logging path).
        val stagedSha = sha256Hex(stagedFile)
        DiagnosticsCapture.beginSession(entry, stagedFile, stagedSha)
        DiagnosticsCapture.logI(
            "load ${entry.title} [${entry.system}] " +
                "staged=${stagedFile.absolutePath} " +
                "size=${stagedFile.length()} sha256=$stagedSha",
        )
        if (!Bridge.nativeLoadGame(stagedFile.absolutePath)) {
            DiagnosticsCapture.logE("load failed: ${entry.fileName} ${Bridge.nativeLastError()}")
            DiagnosticsCapture.endSession(0, false)
            onError("Could not load ${entry.fileName}: ${Bridge.nativeLastError()}")
            Bridge.nativeDeinit()
            return false
        }
        val av = Bridge.nativeGetAvInfo()
        if (av.size >= 6) {
            fpsMilli = av[4].takeIf { it > 0 } ?: 60000
            sampleRate = av[5].takeIf { it > 0 } ?: 44100
        }
        // v0.2.1: bridge-side Butterworth, set once the session
        // rate is known. Off for Sega CD (CoreOptions
        // .butterworthActive) and off whenever the core low-pass
        // is the active filter — the two never stack.
        Bridge.nativeSetButterworth(
            CoreOptions.butterworthActive(
                entry.system, AppSettings.butterworthEnabled(context),
            ),
            CoreOptions.butterworthCutoffHz(strength),
            sampleRate,
        )
        DiagnosticsCapture.logI(
            "audio core=$coreId lowpass=${AppSettings.lowpassEnabled(context)} " +
                "strength=$strength nuked=${AppSettings.nukedEnabled(context)} " +
                "butterworth=${AppSettings.butterworthEnabled(context)} " +
                "system=${entry.system} sampleRate=$sampleRate",
        )
        restoreMemory()
        running = true
        startAudio()
        renderThread = Thread(::renderLoop, "arcadia-render").apply { start() }
        return true
    }

    private fun renderLoop() {
        val frameMs = 1000.0 / (fpsMilli / 1000.0)
        while (running) {
            val t0 = System.nanoTime()
            if (!paused) {
                when (speedMode) {
                    SpeedMode.NORMAL -> runOneFrame()
                    SpeedMode.FAST_FORWARD -> {
                        // Three frames per tick, no pacing
                        // sleep: the core runs ahead as fast
                        // as it can. Audio is drained, not
                        // written, while this lasts.
                        repeat(3) { runOneFrame() }
                    }
                    SpeedMode.HALF_SPEED -> {
                        // Every other tick runs a frame; the
                        // in-between ticks just pace.
                        halfTick = !halfTick
                        if (halfTick) runOneFrame()
                    }
                    SpeedMode.REWIND -> rewindOneStep()
                }
                // Snapshot for rewind, at normal speed only,
                // and never on Sega CD (see the ring above).
                if (speedMode == SpeedMode.NORMAL &&
                    entry.system != GameSystem.SEGA_CD &&
                    frameCount % 30 == 0
                ) {
                    takeRewindSnapshot()
                }
            }
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            if (elapsedMs > SLOW_FRAME_MS) {
                DiagnosticsCapture.logW("frame=$frameCount slow: ${"%.1f".format(elapsedMs)}ms")
            }
            // No pacing sleep while fast-forwarding — the
            // point is to run ahead.
            val sleepMs = if (speedMode == SpeedMode.FAST_FORWARD) {
                0L
            } else {
                (frameMs - elapsedMs).toLong()
            }
            if (sleepMs > 0) {
                try {
                    Thread.sleep(sleepMs)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
        DiagnosticsCapture.logI("render loop exited after $frameCount frames")
    }

    /** One emulated frame: input in, core stepped, the new
     *  frame (when there is one) handed to the view. */
    private fun runOneFrame(mask: Int = inputMask) {
        Bridge.nativeSetInput(mask)
        Bridge.nativeRunFrame()
        // Wedge instrumentation (v0.1.2 diagnosis): one
        // line per retro_run() return — frame count, wall
        // time, and whether the video callback delivered a
        // new frame. A wedge shows up as the log simply
        // stopping at the frame where retro_run never
        // returned. The ~0.5 s of audio then silence is the
        // same wedge, not an audio bug — no separate audio
        // fix is needed.
        frameCount++
        DiagnosticsCapture.noteFrame(frameCount)
        val packed = Bridge.nativeGetFrame(pixels)
        if (packed != 0) {
            val w = packed ushr 16
            val h = packed and 0xFFFF
            view.setFrame(pixels, w, h)
            // v0.1.7 content probe: the v0.1.6 report
            // logged frame SIZE but not frame CONTENT, so
            // it could not tell a never-booted core
            // (all-zero pixels) from a downstream display
            // fault. Probe frame 1 and every 30th frame:
            // one pass over the buffer, mean/max
            // brightness (0-255, mean of R+G+B per pixel).
            // Capture-gated — zero cost when the capture
            // is off.
            if (DiagnosticsCapture.isCapturing &&
                (frameCount == 1 || frameCount % 30 == 0)
            ) {
                var sum = 0L
                var max = 0
                val count = w * h
                for (i in 0 until count) {
                    val p = pixels[i]
                    val b = (
                        ((p ushr 16) and 0xFF) +
                            ((p ushr 8) and 0xFF) +
                            (p and 0xFF)
                        ) / 3
                    sum += b
                    if (b > max) max = b
                }
                DiagnosticsCapture.notePixelStats(
                    frameCount, (sum / count).toInt(), max,
                )
            }
            DiagnosticsCapture.logD(
                "frame=$frameCount retro_run returned " +
                    "t=${SystemClock.elapsedRealtime()} new-frame ${w}x$h",
            )
        } else {
            DiagnosticsCapture.logD(
                "frame=$frameCount retro_run returned " +
                    "t=${SystemClock.elapsedRealtime()} no-new-frame",
            )
        }
    }

    /** One rewind step: pop the newest saved state and
     *  restore it, then run one frame with no input so the
     *  view shows the rewound state. An empty ring (or a
     *  bad snapshot) just holds the current frame. */
    private fun rewindOneStep() {
        val snapshot = rewindSnapshots.removeLastOrNull() ?: return
        try {
            if (Bridge.nativeUnserialize(snapshot)) {
                runOneFrame(0)
            }
        } catch (_: Throwable) {
            /* a bad snapshot skips a step, never a crash */
        }
    }

    /** Save the current state into the rewind ring, capped
     *  at 120 snapshots (~60 s of play). Best-effort: a
     *  failed serialize just skips that half-second. */
    private fun takeRewindSnapshot() {
        try {
            val data = Bridge.nativeSerialize() ?: return
            if (data.isEmpty()) return
            rewindSnapshots.addLast(data)
            while (rewindSnapshots.size > 120) rewindSnapshots.removeFirst()
        } catch (_: Throwable) {
            /* snapshots are best-effort */
        }
    }

    private fun startAudio() {
        var created = false
        var started = false
        try {
            audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(AudioTrack.getMinBufferSize(
                    sampleRate, AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT) * 4)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            created = audioTrack != null
            audioTrack?.play()
            started = created
        } catch (_: Exception) {
            audioTrack = null
        }
        // v0.1.6: AudioTrack state goes into the capture (and
        // logcat) so a silent session can be told apart from a
        // never-started track.
        DiagnosticsCapture.noteAudio(created, started, sampleRate, "stereo")
        audioThread = Thread({
            while (running) {
                val track = audioTrack
                if (track == null) {
                    try { Thread.sleep(20) } catch (_: InterruptedException) { break }
                    continue
                }
                if (paused) {
                    try { Thread.sleep(20) } catch (_: InterruptedException) { break }
                    continue
                }
                val n = try { Bridge.nativeReadAudio(audioBuf, audioBuf.size) } catch (_: Throwable) { 0 }
                if (speedMode != SpeedMode.NORMAL) {
                    // Fast-forward / half-speed / rewind: drain
                    // the core's audio without writing it — the
                    // track cannot keep up with FF, half-speed
                    // audio runs at the wrong rate, and rewind
                    // audio is nonsense. Silence, not a backlog.
                    if (n <= 0) {
                        try { Thread.sleep(5) } catch (_: InterruptedException) { break }
                    }
                    continue
                }
                if (n > 0) {
                    DiagnosticsCapture.noteAudioSamples(n)
                    // v0.1.7 content probe: max |sample| and
                    // non-zero count of this batch, the write()
                    // return, and playState at write time. The
                    // write itself is unchanged — its return was
                    // ignored in v0.1.6 and the track state was
                    // assumed; now both are recorded. Stats are
                    // computed only while capturing, so the audio
                    // path is untouched when the capture is off.
                    var maxAbs = 0
                    var nonZero = 0
                    if (DiagnosticsCapture.isCapturing) {
                        for (i in 0 until n) {
                            val s = audioBuf[i].toInt()
                            val a = if (s < 0) -s else s
                            if (a > maxAbs) maxAbs = a
                            if (s != 0) nonZero++
                        }
                    }
                    val written = try { track.write(audioBuf, 0, n) } catch (_: Exception) { -1 }
                    if (DiagnosticsCapture.isCapturing) {
                        val playState = when (track.playState) {
                            AudioTrack.PLAYSTATE_PLAYING -> "playing"
                            AudioTrack.PLAYSTATE_PAUSED -> "paused"
                            AudioTrack.PLAYSTATE_STOPPED -> "stopped"
                            else -> "unknown"
                        }
                        DiagnosticsCapture.noteAudioBatch(
                            maxAbs, nonZero, written, playState,
                        )
                    }
                } else {
                    try { Thread.sleep(5) } catch (_: InterruptedException) { break }
                }
            }
        }, "arcadia-audio").apply { start() }
    }

    /** Write the core's battery-backed memory out to the save folder. */
    fun persistMemory() {
        persistOne(Bridge.MEM_SAVE_RAM, SaveStore.SRAM_FILE)
        persistOne(Bridge.MEM_SYSTEM_RAM, SaveStore.BRAM_FILE)
        persistOne(Bridge.MEM_RTC, SaveStore.RTC_FILE)
    }

    private fun persistOne(kind: Int, fileName: String) {
        try {
            if (Bridge.nativeMemorySize(kind) <= 0) return
            val data = Bridge.nativeReadMemory(kind) ?: return
            if (data.isNotEmpty()) SaveStore.write(savesRoot(), entry.id, fileName, data)
        } catch (_: Throwable) {
            /* saves are best-effort; a failed write must not kill the game */
        }
    }

    private fun restoreMemory() {
        restoreOne(Bridge.MEM_SAVE_RAM, SaveStore.SRAM_FILE)
        restoreOne(Bridge.MEM_SYSTEM_RAM, SaveStore.BRAM_FILE)
        restoreOne(Bridge.MEM_RTC, SaveStore.RTC_FILE)
    }

    private fun restoreOne(kind: Int, fileName: String) {
        try {
            val data = SaveStore.read(savesRoot(), entry.id, fileName) ?: return
            if (data.isNotEmpty()) Bridge.nativeWriteMemory(kind, data)
        } catch (_: Throwable) {
            /* ignore */
        }
    }

    fun saveState(): Boolean {
        return try {
            val data = Bridge.nativeSerialize() ?: return false
            SaveStore.write(savesRoot(), entry.id, SaveStore.STATE_FILE, data)
        } catch (_: Throwable) {
            false
        }
    }

    fun loadState(): Boolean {
        return try {
            val data = SaveStore.read(savesRoot(), entry.id, SaveStore.STATE_FILE)
                ?: return false
            Bridge.nativeUnserialize(data)
        } catch (_: Throwable) {
            false
        }
    }

    fun hasState(): Boolean = SaveStore.exists(savesRoot(), entry.id, SaveStore.STATE_FILE)

    fun stop() {
        DiagnosticsCapture.logI("stop ${entry.title}: shutting down")
        running = false
        // v0.1.2 diagnosis: stop() joined the render thread with
        // a 500 ms timeout, timed out because retro_run() was
        // wedged, then nativeDeinit() dlclosed the core while the
        // render thread was still executing inside it — SIGSEGV
        // 13 ms later, both sessions. The join is now generous,
        // and on timeout Arcadia LEAKS the core rather than
        // crashing: persist/unload/deinit are skipped entirely
        // while the render thread is alive. (Joining with no
        // timeout at all was considered and rejected: the wedge is
        // unpinned, and a permanently wedged core would hang the
        // UI thread forever on quit instead of crashing. Once the
        // wedge is pinned and fixed, this timeout never fires.)
        try { renderThread?.join(RENDER_JOIN_TIMEOUT_MS) } catch (_: Exception) { }
        val renderAlive = renderThread?.isAlive == true
        try { audioThread?.join(500) } catch (_: Exception) { }
        try { audioTrack?.stop() } catch (_: Exception) { }
        try { audioTrack?.release() } catch (_: Exception) { }
        audioTrack = null
        if (renderAlive) {
            DiagnosticsCapture.logE(
                "stop ${entry.title}: render thread still alive after " +
                    "${RENDER_JOIN_TIMEOUT_MS}ms (retro_run wedged?) — " +
                    "LEAKING the core instead of dlclosing it; " +
                    "no persist/unload/deinit",
            )
            DiagnosticsCapture.endSession(frameCount, true)
            return
        }
        try {
            persistMemory()
            Bridge.nativeUnloadGame()
            Bridge.nativeDeinit()
        } catch (_: Throwable) {
            /* ignore on shutdown */
        }
        DiagnosticsCapture.logI("stop ${entry.title}: core deinitialised after $frameCount frames")
        DiagnosticsCapture.endSession(frameCount, false)
    }

    /** SHA-256 of a staged ROM file, for the wedge log. */
    private fun sha256Hex(file: File): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                var n: Int
                while (input.read(buf).also { n = it } >= 0) digest.update(buf, 0, n)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            "unavailable"
        }
    }
}
