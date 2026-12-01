package app.arcadia

/**
 * Genesis Plus GX core options Arcadia sets. Keys verified against the
 * upstream libretro.c (v1.7.4). Unknown keys are ignored by the core,
 * so this list stays deliberately small — only options whose keys and
 * values were confirmed in the upstream source.
 *
 * SMS FM (YM2413) is preserved: genesis_plus_gx_ym2413 = enabled.
 *
 * Audio (v0.2.1): the three research steps, each behind its own
 * toggle in Settings → Audio. The value strings were confirmed
 * against the SHIPPED core binary (core/.so strings), not just the
 * upstream source: "low-pass" / "disabled" for the filter,
 * "mame (ym2612)" / "nuked (ym2612)" / "nuked (ym3438)" /
 * "mame (enhanced ym3438)" for the FM chip. The EQ is NOT wired
 * up: the shipped binary carries no bare "EQ" filter value and
 * HAVE_EQ is defined nowhere — do not add it without a runtime
 * check proving it live.
 */
object CoreOptions {

    val DEFAULTS: Map<String, String> = linkedMapOf(
        "genesis_plus_gx_system_hw" to "auto",
        "genesis_plus_gx_region_detect" to "auto",
        "genesis_plus_gx_vdp_mode" to "auto",
        "genesis_plus_gx_bios" to "enabled",
        "genesis_plus_gx_add_on" to "auto",
        "genesis_plus_gx_ym2413" to "enabled",
    )

    /** The pinned core this build ships, for the About screen. */
    const val CORE_NAME = "Genesis Plus GX"
    const val CORE_VERSION = "v1.7.4"
    const val CORE_PIN = "libretro buildbot nightly android arm64-v8a, 2026-11-30"
    const val CORE_SO_SHA256 = "20723c106d23177dc38f69b1415021ed7acec0ac54927dca3cbb0e20937692e1"

    // ------------------------------------------------------------ audio

    const val AUDIO_FILTER_KEY = "genesis_plus_gx_audio_filter"
    const val AUDIO_FILTER_LOW_PASS = "low-pass"
    const val AUDIO_FILTER_DISABLED = "disabled"
    const val LOWPASS_RANGE_KEY = "genesis_plus_gx_lowpass_range"
    const val YM2612_KEY = "genesis_plus_gx_ym2612"
    /** MAME YM2612 — the core's own default, set explicitly so the
     *  wire-up is visible in the options map, not left implicit. */
    const val YM2612_MAME = "mame (ym2612)"
    /** Nuked YM3438 — cycle-accurate FM, in the shipped binary
     *  (HAVE_YM3438_CORE unconditional); a wire-up, not a new core. */
    const val YM2612_NUKED = "nuked (ym3438)"

    /** Shared strength slider range (5..95) for the low-pass and
     *  the Butterworth cutoff. Default 40. */
    const val FILTER_STRENGTH_MIN = 5
    const val FILTER_STRENGTH_MAX = 95
    const val FILTER_STRENGTH_DEFAULT = 40

    /**
     * Slider % -> Butterworth cutoff in Hz. 40% is 10 kHz; the
     * mapping is linear (1000 + 225 * strength), clamped to
     * 2–20 kHz (the top of the range would otherwise pass
     * Nyquist at 44.1 kHz).
     */
    fun butterworthCutoffHz(strength: Int): Int {
        val s = strength.coerceIn(FILTER_STRENGTH_MIN, FILTER_STRENGTH_MAX)
        return (1000 + s * 225).coerceIn(2000, 20000)
    }

    /**
     * Approximate one-pole cutoff of the core low-pass at
     * 44.1 kHz, from the measured Model 1 table (30% ≈ 9.7 kHz,
     * 40% ≈ 6.9 kHz, 50% ≈ 5.1 kHz, 60% ≈ 3.7 kHz, 70% ≈ 2.5
     * kHz); linear between those anchors, clamped to the
     * nearest measured value outside 30–70. Display only —
     * always shown with "≈".
     */
    fun lowpassApproxCutoffHz(strength: Int): Int {
        val anchors = listOf(
            30 to 9700, 40 to 6900, 50 to 5100, 60 to 3700, 70 to 2500,
        )
        val s = strength.coerceIn(FILTER_STRENGTH_MIN, FILTER_STRENGTH_MAX)
        if (s <= anchors.first().first) return anchors.first().second
        if (s >= anchors.last().first) return anchors.last().second
        for (i in 0 until anchors.size - 1) {
            val (x0, y0) = anchors[i]
            val (x1, y1) = anchors[i + 1]
            if (s in x0..x1) {
                val f = (s - x0).toDouble() / (x1 - x0)
                return (y0 + f * (y1 - y0)).toInt()
            }
        }
        return anchors.last().second
    }

    /**
     * Is the bridge-side Butterworth active for this system?
     * Sega CD is never filtered: CD-DA is mastered recorded
     * audio, and any low-pass — core or bridge — would dull
     * real music. The setting still stands for cartridge
     * systems; the Sega CD exclusion is by system, not by
     * toggle.
     */
    fun butterworthActive(system: GameSystem, butterworthEnabled: Boolean): Boolean =
        butterworthEnabled && system != GameSystem.SEGA_CD

    /**
     * Core option overrides for a game's audio settings.
     * Exactly one filter, ever (Atomic's rule):
     *  - Sega CD: filter "disabled" — CD-DA is mastered audio.
     *  - Butterworth on: filter "disabled" — the bridge filters
     *    instead; the core one-pole must not stack on top.
     *  - Low-pass on: filter "low-pass" + lowpass_range.
     *  - Both off: filter "disabled".
     * The FM chip is independent of the filter (different
     * stages — Nuked is the emulation, the filter shapes the
     * mixed output), so it combines freely with either.
     */
    fun audioOptions(
        system: GameSystem,
        lowpassEnabled: Boolean,
        strength: Int,
        nukedEnabled: Boolean,
        butterworthEnabled: Boolean,
    ): Map<String, String> {
        val out = linkedMapOf<String, String>()
        val filterOn = lowpassEnabled && !butterworthEnabled &&
            system != GameSystem.SEGA_CD
        out[AUDIO_FILTER_KEY] =
            if (filterOn) AUDIO_FILTER_LOW_PASS else AUDIO_FILTER_DISABLED
        if (filterOn) {
            out[LOWPASS_RANGE_KEY] = strength
                .coerceIn(FILTER_STRENGTH_MIN, FILTER_STRENGTH_MAX).toString()
        }
        out[YM2612_KEY] = if (nukedEnabled) YM2612_NUKED else YM2612_MAME
        return out
    }
}
