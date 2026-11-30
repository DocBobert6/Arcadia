package app.arcadia

/**
 * JNI bridge to the vendored Genesis Plus GX libretro core.
 * Fresh code against the libretro API; the native side dlopens
 * libgenesis_plus_gx_libretro_android.so (its SONAME is the generic
 * "libretro.so", so link-time binding would look for the wrong file
 * name at runtime — dlopen by the real file name is deliberate).
 *
 * The native library is loaded lazily, only when a game starts.
 * Nothing on the boot/library path touches it, so the Robolectric
 * startup gate runs with no native code present.
 *
 * Memory kinds mirror libretro: 0 = SAVE_RAM (cartridge SRAM),
 * 1 = RTC, 2 = SYSTEM_RAM (Sega CD backup RAM).
 */
object Bridge {
    const val MEM_SAVE_RAM = 0
    const val MEM_RTC = 1
    const val MEM_SYSTEM_RAM = 2

    private var loaded = false
    private var loadError: String? = null

    @Synchronized
    fun ensureLoaded(): Boolean {
        if (loaded) return true
        if (loadError != null) return false
        return try {
            System.loadLibrary("arcadia-bridge")
            loaded = true
            true
        } catch (e: Throwable) {
            loadError = e.message
            false
        }
    }

    fun loadError(): String? = loadError

    external fun nativeInit(systemDir: String): Boolean
    external fun nativeLoadGame(path: String): Boolean
    /** Returns [baseW, baseH, maxW, maxH, fpsMilli, sampleRateHz]. */
    external fun nativeGetAvInfo(): IntArray
    external fun nativeRunFrame()
    /**
     * Copy the latest frame into [pixels] (sized 720*576). Returns
     * (width shl 16) | height when a new frame was copied, 0 when
     * there is no new frame since the last call.
     */
    external fun nativeGetFrame(pixels: IntArray): Int
    external fun nativeReadAudio(buf: ShortArray, length: Int): Int
    external fun nativeSetInput(mask: Int)
    external fun nativeSetOption(key: String, value: String)
    external fun nativeSerializeSize(): Long
    external fun nativeSerialize(): ByteArray?
    external fun nativeUnserialize(data: ByteArray): Boolean
    external fun nativeMemorySize(kind: Int): Long
    external fun nativeReadMemory(kind: Int): ByteArray?
    external fun nativeWriteMemory(kind: Int, data: ByteArray): Boolean
    external fun nativeReset()
    external fun nativeUnloadGame()
    external fun nativeDeinit()
    external fun nativeLastError(): String
}
