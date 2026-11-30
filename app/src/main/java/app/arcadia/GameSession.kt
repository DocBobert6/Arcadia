package app.arcadia

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.io.File

/**
 * One game session: owns the native core lifetime, the render loop
 * and the audio loop. The UI (GameScreen) owns the input mask and
 * the pause menu; this class owns everything that must stop and
 * restart cleanly.
 *
 * Save flow: on load, any stored SRAM / backup-RAM / RTC is written
 * back into the core; on pause and on stop, the core's current
 * memory is written out to the per-game save folder.
 */
class GameSession(
    private val context: Context,
    private val entry: GameEntry,
    private val stagedFile: File,
    private val view: GameView,
    private val onError: (String) -> Unit,
) {
    @Volatile var running = false
        private set
    @Volatile var paused = false
    @Volatile var inputMask = 0

    private var renderThread: Thread? = null
    private var audioThread: Thread? = null
    private var audioTrack: AudioTrack? = null
    private val pixels = IntArray(720 * 576)
    private val audioBuf = ShortArray(4096)
    private var fpsMilli = 60000
    private var sampleRate = 44100

    private fun savesRoot(): File = File(context.filesDir, "saves")

    fun start(): Boolean {
        if (!Bridge.ensureLoaded()) {
            onError("Could not load the native bridge: ${Bridge.loadError()}")
            return false
        }
        val biosDir = File(context.filesDir, "bios")
        if (!biosDir.exists()) biosDir.mkdirs()
        if (!Bridge.nativeInit(biosDir.absolutePath, context.applicationInfo.nativeLibraryDir)) {
            onError("Core failed to start: ${Bridge.nativeLastError()}")
            return false
        }
        for ((key, value) in CoreOptions.DEFAULTS) Bridge.nativeSetOption(key, value)
        if (!Bridge.nativeLoadGame(stagedFile.absolutePath)) {
            onError("Could not load ${entry.fileName}: ${Bridge.nativeLastError()}")
            Bridge.nativeDeinit()
            return false
        }
        val av = Bridge.nativeGetAvInfo()
        if (av.size >= 6) {
            fpsMilli = av[4].takeIf { it > 0 } ?: 60000
            sampleRate = av[5].takeIf { it > 0 } ?: 44100
        }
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
                Bridge.nativeSetInput(inputMask)
                Bridge.nativeRunFrame()
                val packed = Bridge.nativeGetFrame(pixels)
                if (packed != 0) {
                    val w = packed ushr 16
                    val h = packed and 0xFFFF
                    view.setFrame(pixels, w, h)
                }
            }
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            val sleepMs = (frameMs - elapsedMs).toLong()
            if (sleepMs > 0) {
                try {
                    Thread.sleep(sleepMs)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
    }

    private fun startAudio() {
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
            audioTrack?.play()
        } catch (_: Exception) {
            audioTrack = null
        }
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
                if (n > 0) {
                    try { track.write(audioBuf, 0, n) } catch (_: Exception) { /* audio is best-effort */ }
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
        running = false
        try { renderThread?.join(500) } catch (_: Exception) { }
        try { audioThread?.join(500) } catch (_: Exception) { }
        try { audioTrack?.stop() } catch (_: Exception) { }
        try { audioTrack?.release() } catch (_: Exception) { }
        audioTrack = null
        try {
            persistMemory()
            Bridge.nativeUnloadGame()
            Bridge.nativeDeinit()
        } catch (_: Throwable) {
            /* ignore on shutdown */
        }
    }
}
