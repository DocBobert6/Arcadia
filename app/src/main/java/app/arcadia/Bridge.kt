package app.arcadia

/**
 * JNI bridge to the vendored Genesis Plus GX libretro core.
 * Fresh code against the libretro API; the native side dlopens
 * libgenesis_plus_gx_libretro_android.so (its SONAME is the generic
 * "libretro.so", so link-time binding would look for the wrong file
 * name at runtime — dlopen by the real file name is deliberate).
 * The "lib" prefix on the file name is load-bearing, not cosmetic:
 * AOSP's NativeLibrariesIterator only extracts an APK .so entry
 * whose filename starts with "lib" — v0.1.1 shipped the core as
 * genesis_plus_gx_libretro_android.so, the installer skipped it,
 * and the launch failed on device even with extractNativeLibs=true
 * (v0.1.2 renamed it; never rename it back).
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

    /**
     * Load the bridge .so and initialise the core.
     *
     * [nativeLibDir] is context.applicationInfo.nativeLibraryDir —
     * the directory the installer extracts native libraries into
     * (see android:extractNativeLibs="true" in the manifest). The
     * bridge dlopens the core by absolute path under it, with the
     * bare file name only as a fallback. Never pass a bare name
     * alone: on a device the Android linker does not search inside
     * the APK, so a bare-name dlopen fails when the .so was never
     * extracted — exactly the v0.1.0-phase1 failure on Robert's
     * phone (dlopen failed: library
     * "libgenesis_plus_gx_libretro_android.so" not found).
     *
     * [coreFile] is the core to load ([Cores.GPGX_FILE] or
     * [Cores.BLASTEM_FILE], Phase 3). The native side selects
     * the file by name and keeps a separate absolute-path
     * literal per core, so CI can still grep the binary for the
     * GPGX literal exactly as before.
     */
    external fun nativeInit(systemDir: String, nativeLibDir: String, coreFile: String): Boolean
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
    /**
     * Bridge-side Butterworth low-pass (v0.2.1): the alternative
     * to the core's one-pole filter, never stacked with it. The
     * core filter is set to "disabled" whenever this is on (see
     * CoreOptions.audioOptions). [cutoffHz] is the slider-mapped
     * cutoff (CoreOptions.butterworthCutoffHz); [sampleRateHz]
     * is the session's rate from AV info.
     */
    external fun nativeSetButterworth(enabled: Boolean, cutoffHz: Int, sampleRateHz: Int)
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
