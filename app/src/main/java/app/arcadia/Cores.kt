package app.arcadia

/**
 * The cores Arcadia ships (Phase 3). Genesis Plus GX is the
 * default for every system; BlastEm is the Genesis-only accuracy
 * option, behind the Settings → Cores toggle (default OFF).
 *
 * BlastEm is Genesis-ONLY in v1 — never Sega CD. Its libretro
 * CD/32X coverage is partial with substantially broken audio
 * (maintainer's note, see docs/BLASTEM.md); Genesis Plus GX
 * stays the Sega CD engine. Keep-both vs choose-one is
 * Robert's call after his device test — no code here assumes
 * either outcome.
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
     * The core a game actually launches with. BlastEm only ever
     * wins for a Genesis game, with the toggle on, and a stored
     * per-game BlastEm choice. Every other combination — toggle
     * off, a stored BlastEm choice on a non-Genesis game, no
     * stored choice — is Genesis Plus GX. A game set to BlastEm
     * therefore falls back to GPGX while the toggle is off and
     * picks its choice back up if the toggle returns.
     *
     * Robert, 2026-12-01 08:43: the goal is ACCURACY, and he is
     * open to BlastEm becoming THE Genesis engine — not just an
     * option — if it proves more accurate on the Pixel 10a
     * (loads, full speed, accurate; the device gate decides
     * everything). This function is the single flip point for
     * that decision: making BlastEm the Genesis default is a
     * change here (and in the toggle's default), not a rewire —
     * nothing else in the app hard-wires GPGX as the only
     * Genesis path. The keep-both vs choose-one call is still
     * his, after his device test.
     */
    fun effectiveCoreId(
        system: GameSystem,
        blastemEnabled: Boolean,
        storedCoreId: String,
    ): String {
        if (system != GameSystem.GENESIS) return GPGX_ID
        if (!blastemEnabled) return GPGX_ID
        return if (storedCoreId == BLASTEM_ID) BLASTEM_ID else GPGX_ID
    }
}
