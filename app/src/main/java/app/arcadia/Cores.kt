package app.arcadia

/**
 * The cores Arcadia ships (Phase 3). Genesis Plus GX covers
 * SG-1000, Master System, Game Gear and Sega CD; BlastEm is
 * THE Genesis engine since v0.3.3 — device-proven on
 * Robert's Pixel 10a (loads, full speed, accurate), so the
 * old Settings → Cores toggle and the per-game GPGX-vs-
 * BlastEm choice are gone. There is nothing to choose any
 * more: Genesis resolves to BlastEm, always.
 *
 * BlastEm is Genesis-ONLY in v1 — never Sega CD. Its libretro
 * CD/32X coverage is partial with substantially broken audio
 * (maintainer's note, see docs/BLASTEM.md); Genesis Plus GX
 * stays the Sega CD engine.
 *
 * The file names carry the "lib" prefix, which is load-bearing:
 * AOSP's NativeLibrariesIterator only extracts an APK .so entry
 * whose filename starts with "lib" (the v0.1.2 root cause).
 */
object Cores {
    const val GPGX_ID = "gpgx"
    const val BLASTEM_ID = "blastem"

    const val GPGX_FILE = "libgenesis_plus_gx_libretro_android.so"
    const val BLASTEM_FILE = "libblastem_libretro_android.so"

    const val GPGX_NAME = "Genesis Plus GX"
    const val GPGX_VERSION = "v1.7.4"
    const val BLASTEM_NAME = "BlastEm"
    /** No version string is visible in the stripped nightly
     *  binary, so the build date is the version that is shown —
     *  never a guessed number. */
    const val BLASTEM_VERSION = "nightly 2026-12-01"

    /** BlastEm pin: libretro buildbot nightly, android arm64-v8a,
     *  downloaded 2026-12-01. See core/CORE-PIN.md. */
    const val BLASTEM_SO_SHA256 = "185e60334544f17096a2489042521e1d08907277887288a2428177277295bb4d"
    const val BLASTEM_SO_SIZE = 31034672L
    const val BLASTEM_ZIP_SHA256 = "fbcb7ddf3519c653e55b5a050209694de4c78241b7690ba6b60b022f857c3513"
    const val BLASTEM_ZIP_SIZE = 2536092L

    fun fileFor(coreId: String): String =
        if (coreId == BLASTEM_ID) BLASTEM_FILE else GPGX_FILE

    fun displayName(coreId: String): String =
        if (coreId == BLASTEM_ID) "$BLASTEM_NAME $BLASTEM_VERSION" else "$GPGX_NAME $GPGX_VERSION"

    /**
     * The core a game actually launches with. v0.3.3: Genesis
     * is BlastEm, always — Robert, 2026-12-01, after the
     * device test proved it (loads, full speed, accurate).
     * Every other system is Genesis Plus GX. This function
     * is the single flip point; nothing else in the app
     * hard-wires a core per system.
     */
    fun effectiveCoreId(system: GameSystem): String =
        if (system == GameSystem.GENESIS) BLASTEM_ID else GPGX_ID
}
