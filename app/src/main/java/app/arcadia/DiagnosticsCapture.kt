package app.arcadia

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * In-app diagnostics capture (v0.1.6; content probes added in v0.1.7).
 *
 * The black-screen / no-audio wedge needs the ArcadiaSession frame
 * log from t=0, but Android bug reports miss it (the log buffer
 * holds only ~10 s and the report is taken minutes later) and
 * Robert does not want to use bug reports or adb at all. So the
 * app captures its own log:
 *
 *  - Robert taps "Start diagnostics capture" in Settings ->
 *    Diagnostics or on the game page BEFORE tapping Play. The
 *    capture is ARMED, waiting for the next launch.
 *  - When the session starts, the same events that go to logcat
 *    (load line, every retro_run return, slow-frame warnings,
 *    AudioTrack state, quit/shutdown lines) are also written to
 *    the app's own sink: an in-memory ring buffer AND a live file
 *    under cacheDir, flushed on every line — so the capture
 *    survives even if the game wedges or the app is killed.
 *    Android does not grant READ_LOGS to third-party apps, so
 *    this is NOT a logcat read; it is the app's own log sink.
 *  - "Stop & export report" (pause menu or Settings) writes one
 *    plain-text report to Downloads and offers Android share.
 *    The file is readable without adb and without a bug report.
 *
 * Default OFF: nothing is recorded unless Robert arms it, and
 * gameplay is unchanged — no extra work per frame beyond the
 * logging already present (one volatile read per log call, one
 * file append per line, only while capturing), no UI overlay
 * during play except a small "capturing" indicator.
 *
 * v0.1.7 content probes (the v0.1.6 report proved the core
 * produces 99 new 320x224 frames and drains 145,716 audio
 * samples while the screen stays black and nothing is heard —
 * but it logged frame SIZE, not frame CONTENT, so it could not
 * tell a never-booted core (all-zero pixels/samples) from a
 * downstream display/audio fault). The probes are cheap and
 * capture-gated, so they cost nothing when the capture is off:
 * pixel stats on frame 1 and every 30th frame, audio batch
 * stats (max |sample|, non-zero count, write() return,
 * playState) on the 1st and every 30th batch, a GameView
 * onDraw counter + measured size, and pause/resume events
 * (their absence is why the v0.1.6 report's 15 s gap needed
 * Robert's word to explain).
 */
object DiagnosticsCapture {

    /** Same tag as the session logs, so logcat and the capture agree. */
    const val TAG = "ArcadiaSession"

    /** Ring cap: ~5 minutes of 60 fps frame lines. Oldest lines
     *  drop first; the drop count is recorded in the report. */
    const val MAX_LINES = 20000

    private const val LIVE_DIR = "diagnostics"
    private const val LIVE_FILE = "live-capture.txt"
    private const val MIME_TEXT = "text/plain"

    /** Capture state, for the UI. */
    enum class State { OFF, ARMED, CAPTURING, READY }

    @Volatile var isArmed = false
        private set
    @Volatile var isCapturing = false
        private set
    /** A stopped capture whose report is still available. */
    @Volatile var isReady = false
        private set

    val state: State
        get() = when {
            isCapturing -> State.CAPTURING
            isArmed -> State.ARMED
            isReady -> State.READY
            else -> State.OFF
        }

    /** True while armed or capturing — the "capturing" indicator. */
    val isActive: Boolean
        get() = isArmed || isCapturing

    private val lock = Any()
    private val lines = ArrayDeque<String>()
    private var droppedLines = 0
    private var captureStartMs = 0L
    private var liveOut: FileOutputStream? = null

    /** Session facts, filled in by beginSession / noteAudio. */
    @Volatile var gameTitle: String? = null
        private set
    @Volatile var gameSystem: String? = null
        private set
    @Volatile var stagedPath: String? = null
        private set
    @Volatile var stagedSize: Long = -1
        private set
    @Volatile var stagedSha256: String? = null
        private set
    @Volatile var lastFrame = 0
        private set
    @Volatile var audioCreated = false
        private set
    @Volatile var audioStarted = false
        private set
    @Volatile var audioSampleRate = 0
        private set
    @Volatile var audioChannels = ""
        private set
    @Volatile var audioSamplesWritten: Long = 0
        private set

    /** v0.1.7 content probes — pixel stats. Mean/max brightness
     *  (0-255, mean of R+G+B per pixel) of the probed frames.
     *  All-zero on every probed frame means the emulated machine
     *  never booted (Branch A); non-zero means the core draws and
     *  the fault is downstream (Branch B). */
    @Volatile var firstPixelFrame = 0
        private set
    @Volatile var firstPixelMean = -1
        private set
    @Volatile var firstPixelMax = -1
        private set
    @Volatile var lastPixelFrame = 0
        private set
    @Volatile var lastPixelMean = -1
        private set
    @Volatile var lastPixelMax = -1
        private set

    /** v0.1.7 content probes — audio batch stats. */
    @Volatile var audioBatches: Long = 0
        private set
    @Volatile var audioMaxAbsSeen = 0
        private set
    @Volatile var lastAudioMaxAbs = -1
        private set
    @Volatile var lastAudioNonZero = -1
        private set
    /** AudioTrack.write() return of the last batch (-1 = the
     *  write threw; negative otherwise is AudioTrack's own
     *  error code). v0.1.6 ignored this return entirely. */
    @Volatile var lastAudioWrite = 0
        private set
    /** AudioTrack.playState at the last write ("playing" /
     *  "paused" / "stopped" / "unknown"). v0.1.6 assumed the
     *  track was playing without checking. */
    @Volatile var lastAudioPlayState = ""
        private set

    /** v0.1.7 content probes — GameView draw proof. onDraw call
     *  count and the view's measured size at the last draw.
     *  draws=0 with 99 frames produced means the view never
     *  drew; draws>0 with a black screen means it drew black. */
    @Volatile var viewDraws = 0
        private set
    @Volatile var viewWidth = 0
        private set
    @Volatile var viewHeight = 0
        private set

    /** The last exported report, for Share. */
    @Volatile var lastExportUri: Uri? = null
        private set
    @Volatile var lastExportName: String? = null
        private set

    val eventCount: Int
        get() = synchronized(lock) { lines.size }

    fun liveFile(context: Context): File =
        File(File(context.cacheDir, LIVE_DIR), LIVE_FILE)

    /** Arm the capture before launch. Clears any previous capture. */
    fun startCapture(context: Context) {
        synchronized(lock) {
            lines.clear()
            droppedLines = 0
            captureStartMs = System.currentTimeMillis()
            gameTitle = null
            gameSystem = null
            stagedPath = null
            stagedSize = -1
            stagedSha256 = null
            lastFrame = 0
            audioCreated = false
            audioStarted = false
            audioSampleRate = 0
            audioChannels = ""
            audioSamplesWritten = 0
            firstPixelFrame = 0
            firstPixelMean = -1
            firstPixelMax = -1
            lastPixelFrame = 0
            lastPixelMean = -1
            lastPixelMax = -1
            audioBatches = 0
            audioMaxAbsSeen = 0
            lastAudioMaxAbs = -1
            lastAudioNonZero = -1
            lastAudioWrite = 0
            lastAudioPlayState = ""
            viewDraws = 0
            viewWidth = 0
            viewHeight = 0
            lastExportUri = null
            lastExportName = null
            try {
                val dir = File(context.cacheDir, LIVE_DIR)
                if (!dir.exists()) dir.mkdirs()
                liveOut?.close()
                liveOut = FileOutputStream(liveFile(context), false)
            } catch (_: Exception) {
                liveOut = null
            }
            isReady = false
            isCapturing = false
            isArmed = true
        }
        appendHeader(context)
        Log.i(TAG, "diagnostics capture armed — start a game to record it")
    }

    private fun appendHeader(context: Context) {
        val version = appVersion(context)
        appendLine("capture armed ${wallNow()} app=$version")
        appendLine(
            "device ${Build.MANUFACTURER} ${Build.MODEL} " +
                "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
        )
        appendLine(
            "core ${CoreOptions.CORE_NAME} ${CoreOptions.CORE_VERSION} " +
                "(${CoreOptions.CORE_PIN}) sha256=${CoreOptions.CORE_SO_SHA256}",
        )
    }

    /** Called by the session at launch, after staging. If armed,
     *  the capture starts here — from t=0, before the first frame. */
    fun beginSession(entry: GameEntry, stagedFile: File, stagedSha: String) {
        if (!isArmed) return
        gameTitle = entry.title
        gameSystem = entry.system.label
        stagedPath = stagedFile.absolutePath
        stagedSize = stagedFile.length()
        stagedSha256 = stagedSha
        isCapturing = true
    }

    /** One log event: always to logcat, and to the capture sink
     *  while capturing. Callers use this instead of Log.* for
     *  session events, so logcat and the capture carry the same
     *  lines — there is no second logging path. */
    fun log(level: Int, message: String) {
        Log.println(level, TAG, message)
        if (!isCapturing) return
        appendLine(message)
    }

    fun logI(message: String) = log(Log.INFO, message)
    fun logD(message: String) = log(Log.DEBUG, message)
    fun logW(message: String) = log(Log.WARN, message)
    fun logE(message: String) = log(Log.ERROR, message)

    /** Latest frame number, for the report. One volatile write
     *  per frame, only while capturing. */
    fun noteFrame(frame: Int) {
        if (isCapturing) lastFrame = frame
    }

    /** AudioTrack state at creation/start. */
    fun noteAudio(created: Boolean, started: Boolean, sampleRate: Int, channels: String) {
        if (!isCapturing) return
        audioCreated = created
        audioStarted = started
        audioSampleRate = sampleRate
        audioChannels = channels
        appendLine(
            "audio track created=$created started=$started " +
                "sampleRate=$sampleRate channels=$channels",
        )
    }

    /** Samples handed to AudioTrack. Counted only while capturing. */
    fun noteAudioSamples(n: Int) {
        if (isCapturing) audioSamplesWritten += n
    }

    /** v0.1.7: per-frame pixel stats, probed by the session on
     *  frame 1 and every 30th frame (cheap: one pass over the
     *  320x224 buffer, ~30x a second at most — and only while
     *  capturing). Logs one line per probe and keeps the first
     *  and latest probe for the report header. */
    fun notePixelStats(frame: Int, mean: Int, max: Int) {
        if (!isCapturing) return
        if (firstPixelFrame == 0) {
            firstPixelFrame = frame
            firstPixelMean = mean
            firstPixelMax = max
        }
        lastPixelFrame = frame
        lastPixelMean = mean
        lastPixelMax = max
        appendLine("frame=$frame pixel mean=$mean max=$max")
    }

    /** v0.1.7: per-batch audio stats from the audio thread:
     *  max |sample| and non-zero count of the batch just read,
     *  the AudioTrack.write() return, and playState at write
     *  time. The session computes these only while capturing, so
     *  the audio path is untouched when the capture is off.
     *  Logged on the 1st batch and every 30th (~1.4 s apart) so
     *  the ring is not flooded; the latest batch is always kept
     *  for the report header. */
    fun noteAudioBatch(maxAbs: Int, nonZero: Int, writeResult: Int, playState: String) {
        if (!isCapturing) return
        audioBatches++
        if (maxAbs > audioMaxAbsSeen) audioMaxAbsSeen = maxAbs
        lastAudioMaxAbs = maxAbs
        lastAudioNonZero = nonZero
        lastAudioWrite = writeResult
        lastAudioPlayState = playState
        if (audioBatches == 1L || audioBatches % 30L == 0L) {
            appendLine(
                "audio batch=$audioBatches maxAbs=$maxAbs nonZero=$nonZero " +
                    "write=$writeResult playState=$playState",
            )
        }
    }

    /** v0.1.7: GameView draw proof, called from onDraw on every
     *  draw (volatile writes only — no log line per draw). The
     *  first draw logs once, so the report shows the view's size
     *  at load; the count and size are also in the report
     *  header at export time. */
    fun noteDraw(w: Int, h: Int, draws: Int) {
        viewWidth = w
        viewHeight = h
        viewDraws = draws
        if (draws == 1) logI("gameview first onDraw ${w}x$h")
    }

    /** v0.1.7: pause/resume events. The v0.1.6 report had no
     *  pause event at all, so its 15 s gap after frame 99 needed
     *  Robert's word to explain (he had paused). Now the gap
     *  explains itself in the log. */
    fun notePause() = logI("paused at frame=$lastFrame")

    fun noteResume() = logI("resumed at frame=$lastFrame")

    /** Session ended (quit or load failure): close the capture,
     *  keeping the buffer and live file for export. */
    fun endSession(frameCount: Int, leakedCore: Boolean) {
        if (!isCapturing && !isArmed) return
        lastFrame = frameCount
        if (isCapturing) {
            appendLine(
                "capture ended frames=$frameCount " +
                    "leakedCore=$leakedCore audioSamplesWritten=$audioSamplesWritten",
            )
        }
        closeLiveFile()
        isCapturing = false
        isArmed = false
        isReady = true
    }

    /** Stop from the UI (pause menu / Settings) while a session
     *  may still be running: freeze the buffer at this frame and
     *  keep it for export. The game itself keeps running; later
     *  frames go to logcat only. */
    fun freeze() {
        if (!isCapturing && !isArmed) return
        if (isCapturing) {
            appendLine("capture stopped by user at frame=$lastFrame")
        } else {
            appendLine("capture cancelled before launch")
        }
        closeLiveFile()
        isCapturing = false
        isArmed = false
        isReady = true
    }

    /** Cancel an armed capture before any launch. */
    fun cancel() = freeze()

    private fun closeLiveFile() {
        synchronized(lock) {
            try {
                liveOut?.flush()
                liveOut?.close()
            } catch (_: Exception) {
            }
            liveOut = null
        }
    }

    /** Test support: clear all state (buffer, live file handle,
     *  session facts, export record). Tests must be independent
     *  of run order — the singleton otherwise leaks state between
     *  them. Not used by the app. */
    fun reset() {
        synchronized(lock) {
            try {
                liveOut?.flush()
                liveOut?.close()
            } catch (_: Exception) {
            }
            liveOut = null
            lines.clear()
            droppedLines = 0
            captureStartMs = 0L
        }
        gameTitle = null
        gameSystem = null
        stagedPath = null
        stagedSize = -1
        stagedSha256 = null
        lastFrame = 0
        audioCreated = false
        audioStarted = false
        audioSampleRate = 0
        audioChannels = ""
        audioSamplesWritten = 0
        firstPixelFrame = 0
        firstPixelMean = -1
        firstPixelMax = -1
        lastPixelFrame = 0
        lastPixelMean = -1
        lastPixelMax = -1
        audioBatches = 0
        audioMaxAbsSeen = 0
        lastAudioMaxAbs = -1
        lastAudioNonZero = -1
        lastAudioWrite = 0
        lastAudioPlayState = ""
        viewDraws = 0
        viewWidth = 0
        viewHeight = 0
        lastExportUri = null
        lastExportName = null
        isCapturing = false
        isArmed = false
        isReady = false
    }

    /** True when a report can be exported: buffered lines, or a
     *  live file left behind by a killed app. */
    fun hasReport(context: Context): Boolean {
        if (eventCount > 0) return true
        return try {
            val f = liveFile(context)
            f.exists() && f.length() > 0
        } catch (_: Exception) {
            false
        }
    }

    /** The plain-text report: header facts + the captured lines.
     *  Reads the live file back when the in-memory buffer is
     *  empty (app was killed after the capture). */
    fun buildReport(context: Context): String {
        val sb = StringBuilder()
        sb.appendLine("ARCADIA DIAGNOSTICS REPORT")
        sb.appendLine("App: Arcadia ${appVersion(context)}")
        sb.appendLine(
            "Core: ${CoreOptions.CORE_NAME} ${CoreOptions.CORE_VERSION} " +
                "(${CoreOptions.CORE_PIN})",
        )
        sb.appendLine("Core .so SHA-256: ${CoreOptions.CORE_SO_SHA256}")
        sb.appendLine(
            "Device: ${Build.MANUFACTURER} ${Build.MODEL}, " +
                "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
        )
        sb.appendLine("Game: ${gameTitle ?: "none"} [${gameSystem ?: "none"}]")
        sb.appendLine(
            "Staged ROM: ${stagedPath ?: "none"} " +
                "size=$stagedSize sha256=${stagedSha256 ?: "none"}",
        )
        sb.appendLine(
            "AudioTrack: created=$audioCreated started=$audioStarted " +
                "sampleRate=$audioSampleRate channels=$audioChannels " +
                "samplesWritten=$audioSamplesWritten",
        )
        // v0.1.7 content probes: the header carries the verdict
        // at a glance, so Robert (and the next diagnosis) need
        // not grep the event log. All-zero pixels AND all-zero
        // samples = Branch A (core never booted); non-zero =
        // Branch B (downstream fault).
        sb.appendLine(
            if (lastPixelFrame > 0) {
                "Pixel stats: first frame=$firstPixelFrame mean=$firstPixelMean max=$firstPixelMax | " +
                    "last probed frame=$lastPixelFrame mean=$lastPixelMean max=$lastPixelMax"
            } else {
                "Pixel stats: no frames probed"
            },
        )
        sb.appendLine(
            "Audio batches: count=$audioBatches maxAbsSeen=$audioMaxAbsSeen " +
                "last maxAbs=$lastAudioMaxAbs nonZero=$lastAudioNonZero " +
                "write=$lastAudioWrite playState=$lastAudioPlayState",
        )
        sb.appendLine("GameView: draws=$viewDraws size=${viewWidth}x$viewHeight")
        sb.appendLine("Frames: lastFrame=$lastFrame")
        val buffered = synchronized(lock) { lines.toList() }
        val dropped = synchronized(lock) { droppedLines }
        if (buffered.isEmpty()) {
            // Buffer lost (app killed) — fall back to the live file.
            val fromFile = readLiveFile(context)
            sb.appendLine("Events: ${fromFile.size} (read back from the on-device capture file)")
            if (dropped > 0) sb.appendLine("Note: $dropped oldest lines dropped (ring cap)")
            sb.appendLine("--- captured events ---")
            for (line in fromFile) sb.appendLine(line)
        } else {
            sb.appendLine("Events: ${buffered.size} captured")
            if (dropped > 0) {
                sb.appendLine("Note: $dropped oldest lines dropped (ring cap $MAX_LINES)")
            }
            sb.appendLine("--- captured events ---")
            for (line in buffered) sb.appendLine(line)
        }
        sb.appendLine("--- end of report ---")
        return sb.toString()
    }

    private fun readLiveFile(context: Context): List<String> {
        return try {
            liveFile(context).takeIf { it.exists() }?.readLines() ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Write the report to Downloads (MediaStore, no permission
     * needed for the app's own file) and remember it for Share.
     * Returns the file name, or null on failure.
     */
    fun exportReport(context: Context): String? {
        if (!hasReport(context)) return null
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val name = "arcadia-diagnostics-$stamp.txt"
        // MediaStore.Downloads needs API 29; older devices get
        // the same file under the app's own Downloads folder
        // (no share URI there — the file is still readable in
        // Files, and the button only offers Share when a URI
        // exists).
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return try {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: return null
                if (!dir.exists()) dir.mkdirs()
                File(dir, name).writeText(buildReport(context))
                lastExportUri = null
                lastExportName = name
                name
            } catch (_: Exception) {
                null
            }
        }
        return try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, MIME_TEXT)
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS,
                )
            }
            val uri = context.contentResolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI, values,
            ) ?: return null
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(buildReport(context).toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return null
            lastExportUri = uri
            lastExportName = name
            name
        } catch (_: Exception) {
            null
        }
    }

    /** Android share sheet for the last exported report. */
    fun shareLastExport(context: Context) {
        val uri = lastExportUri ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = MIME_TEXT
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Arcadia diagnostics report")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, "Share diagnostics report"),
        )
    }

    fun statusText(): String = when (state) {
        State.OFF -> "Off."
        State.ARMED -> "Armed — will capture the next game you launch."
        State.CAPTURING -> "Capturing — $eventCount events, last frame $lastFrame."
        State.READY -> "Ready to export — $eventCount events, last frame $lastFrame."
    }

    private fun appendLine(message: String) {
        val elapsed = System.currentTimeMillis() - captureStartMs
        val stamped = "[${wallNow()} +${elapsed}ms] $message"
        synchronized(lock) {
            lines.addLast(stamped)
            if (lines.size > MAX_LINES) {
                lines.removeFirst()
                droppedLines++
            }
            try {
                liveOut?.write((stamped + "\n").toByteArray(Charsets.UTF_8))
                liveOut?.flush()
            } catch (_: Exception) {
            }
        }
    }

    private fun wallNow(): String =
        SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())

    /** App version from the generated BuildConfig — reliable on
     *  device and under Robolectric, where PackageManager's
     *  versionName can be null. */
    fun appVersion(context: Context): String =
        "${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})"
}
