package app.arcadia

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri

/**
 * Arcadia's own settings (Phase 2). One SharedPreferences file,
 * plain values, no account, no network. Everything here is set
 * either in onboarding or in Settings, and re-running onboarding
 * never wipes anything else.
 *
 * Defaults are the plan's: theme follows the system, integer
 * scaling on, haptics on, primary input touch (v0.2.2 — the
 * onboarding Controls step is gone, touch is the default), box
 * art from a covers folder first, then online fetch, then
 * generated covers (v0.2.2).
 */
object AppSettings {
    private const val PREFS = "arcadia-settings"
    private const val KEY_THEME = "theme" // light | dark | system
    private const val KEY_INTEGER_SCALING = "integer-scaling"
    private const val KEY_HAPTICS = "haptics-enabled"
    private const val KEY_PRIMARY_INPUT = "primary-input" // gamepad | touch | both
    private const val KEY_ART_SOURCE = "art-source" // covers | generated | both | online
    private const val KEY_COVERS_FOLDER = "covers-folder-uri"
    // v0.2.2: onboarding is 5 steps (the Controls step is gone —
    // touch is the default, gamepad setup lives in Settings →
    // Controls). KEY_ONBOARDING_STEP is the next unfinished step,
    // 0..4; 5 = done.
    private const val KEY_ONBOARDING_STEP = "onboarding-step" // next unfinished step, 0..4; 5 = done
    private const val KEY_ONBOARDING_DONE = "onboarding-done"
    // Audio (v0.2.1): the three research steps, each its own
    // toggle in Settings → Audio. The low-pass and the
    // Butterworth are mutually exclusive (exactly one filter —
    // Atomic's rule); the setters enforce it, so no caller can
    // leave both on.
    private const val KEY_AUDIO_LOWPASS_ENABLED = "audio-lowpass-enabled"
    private const val KEY_AUDIO_LOWPASS_STRENGTH = "audio-lowpass-strength"
    private const val KEY_AUDIO_NUKED_ENABLED = "audio-nuked-enabled"
    private const val KEY_AUDIO_BUTTERWORTH_ENABLED = "audio-butterworth-enabled"
    // CRT presets (v0.3.0): one stored value per console,
    // "crt-<system>" -> preset name; absent = OFF.
    private const val KEY_CRT_PREFIX = "crt-"
    // BlastEm (v0.3.0–v0.3.2): master toggle + per-game core
    // choice. REMOVED in v0.3.3 — BlastEm is the Genesis
    // default, no toggle, no per-game choice (see Cores).
    // The stored keys are left unread; a stale value from an
    // older build is inert.
    // Overlay visibility (v0.3.3, D-4): one global on/off
    // toggle, in Settings AND the pause menu. Default ON.
    private const val KEY_OVERLAY_ENABLED = "overlay-enabled"
    // Snap-to-grid (v0.3.3, D-8): 8dp snap in the editor, ON
    // by default, persisted (Atomic model).
    private const val KEY_SNAP_ENABLED = "snap-enabled"
    // Speed controls (v0.3.3): FF / RW / half-speed chips,
    // each its own Settings toggle, all OFF by default.
    private const val KEY_FF_ENABLED = "speed-ff-enabled"
    private const val KEY_RW_ENABLED = "speed-rw-enabled"
    private const val KEY_HALF_ENABLED = "speed-half-enabled"
    // Per-game Genesis pad (v0.3.3): "pad6-<game id>" ->
    // six-button or three-button. Absent = six-button (the
    // default); a game can be set to the 3-button pad from
    // its pause menu, and the choice sticks per game.
    private const val KEY_PAD6_PREFIX = "pad6-"
    // Haptics strength (v0.3.0): global 0..100, default Light
    // 50; per-console override switch + per-console strength.
    private const val KEY_HAPTICS_STRENGTH = "haptics-strength"
    private const val KEY_HAPTICS_OVERRIDE_PREFIX = "haptics-override-"
    private const val KEY_HAPTICS_STRENGTH_PREFIX = "haptics-strength-"
    // Overlay editor (v0.3.0): per-console layout string,
    // "overlay-<system>" -> "dx,dy,ax,ay,scale,opacity".
    private const val KEY_OVERLAY_PREFIX = "overlay-"
    // Overlay editor (v0.3.1): per-game override, set from the
    // pause menu — "overlay-game-<game id>" -> the same layout
    // string. Absent = the game uses its console's default.
    private const val KEY_GAME_OVERLAY_PREFIX = "overlay-game-"

    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"
    const val THEME_SYSTEM = "system"

    const val INPUT_GAMEPAD = "gamepad"
    const val INPUT_TOUCH = "touch"
    const val INPUT_BOTH = "both"

    const val ART_COVERS = "covers"
    const val ART_GENERATED = "generated"
    /**
     * ART_BOTH is the pre-0.2.2 default (covers folder +
     * generated covers, no network — there was none). It is kept
     * as a stored value only: [artSource] maps it to [ART_ONLINE],
     * because "both" never meant "no network", it just meant the
     * only two sources that existed. New choices never store it.
     */
    const val ART_BOTH = "both"

    /**
     * v0.2.2: covers folder first, then online fetch from the
     * libretro-thumbnails collection, then generated title
     * covers. The default for new installs.
     */
    const val ART_ONLINE = "online"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun theme(context: Context): String =
        prefs(context).getString(KEY_THEME, THEME_SYSTEM) ?: THEME_SYSTEM

    fun setTheme(context: Context, value: String) {
        prefs(context).edit().putString(KEY_THEME, value).apply()
    }

    /** True OLED dark: true #000000 blacks, never a grey wash. */
    fun isDark(context: Context): Boolean = isDarkForTheme(theme(context), context)

    /** The dark check for an explicit theme value — the
     *  onboarding live preview drives the whole screen from this
     *  before the choice is even confirmed. */
    fun isDarkForTheme(themeValue: String, context: Context): Boolean {
        return when (themeValue) {
            THEME_DARK -> true
            THEME_LIGHT -> false
            else -> {
                val night = context.resources.configuration.uiMode and
                    Configuration.UI_MODE_NIGHT_MASK
                night == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    fun integerScaling(context: Context): Boolean =
        prefs(context).getBoolean(KEY_INTEGER_SCALING, true)

    fun setIntegerScaling(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_INTEGER_SCALING, value).apply()
    }

    fun hapticsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HAPTICS, true)

    fun setHapticsEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_HAPTICS, value).apply()
    }

    // ------------------------------------------------------------ CRT (v0.3.0)

    /** The CRT/LCD preset for a console. Default OFF everywhere —
     *  sharp integer-scaled pixels are the reference image, on
     *  first launch and after every fresh install. */
    fun crtPreset(context: Context, system: GameSystem): CrtPreset {
        val raw = prefs(context).getString(KEY_CRT_PREFIX + system.name, null)
            ?: return CrtPreset.OFF
        return try {
            CrtPreset.valueOf(raw)
        } catch (_: Exception) {
            CrtPreset.OFF
        }
    }

    fun setCrtPreset(context: Context, system: GameSystem, preset: CrtPreset) {
        prefs(context).edit()
            .putString(KEY_CRT_PREFIX + system.name, preset.name).apply()
    }

    // ------------------------------------------------------------ cores (v0.3.3)

    /** The core a game actually launches with. v0.3.3:
     *  BlastEm IS the Genesis engine (device-proven on
     *  Robert's Pixel 10a); GPGX covers SG-1000, Master
     *  System, Game Gear and Sega CD. No toggle, no
     *  per-game choice any more — see [Cores.effectiveCoreId]. */
    fun effectiveCoreId(context: Context, entry: GameEntry): String =
        Cores.effectiveCoreId(entry.system)

    // ------------------------------------------------------------ overlay visibility (v0.3.3, D-4)

    /** The touch overlay on/off. Default ON. One global
     *  value, toggled from Settings AND the pause menu. */
    fun overlayEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_OVERLAY_ENABLED, true)

    fun setOverlayEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_OVERLAY_ENABLED, value).apply()
    }

    // ------------------------------------------------------------ snap-to-grid (v0.3.3, D-8)

    /** Snap-to-grid in the editor: drags round to 8dp.
     *  Default ON, persisted (Atomic model). */
    fun snapEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SNAP_ENABLED, true)

    fun setSnapEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_SNAP_ENABLED, value).apply()
    }

    // ------------------------------------------------------------ speed controls (v0.3.3)

    /** Fast-forward chip enabled (Settings toggle). Default OFF. */
    fun ffEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FF_ENABLED, false)

    fun setFfEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_FF_ENABLED, value).apply()
    }

    /** Rewind chip enabled (Settings toggle). Default OFF. */
    fun rwEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_RW_ENABLED, false)

    fun setRwEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_RW_ENABLED, value).apply()
    }

    /** Half-speed chip enabled (Settings toggle). Default OFF. */
    fun halfEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HALF_ENABLED, false)

    fun setHalfEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_HALF_ENABLED, value).apply()
    }

    // ------------------------------------------------------------ per-game Genesis pad (v0.3.3)

    /** True = the 6-button pad for this game (the default);
     *  false = the 3-button pad. Genesis / Sega CD only —
     *  every other system ignores it. */
    fun genesisSixButton(context: Context, gameId: String): Boolean =
        prefs(context).getBoolean(KEY_PAD6_PREFIX + gameId, true)

    fun setGenesisSixButton(context: Context, gameId: String, sixButton: Boolean) {
        prefs(context).edit().putBoolean(KEY_PAD6_PREFIX + gameId, sixButton).apply()
    }

    // ------------------------------------------------------------ overlay layout (v0.3.0)

    /** Clear a console's customised default layout — back to
     *  the factory default, with nothing stored (v0.3.3,
     *  the editor's "Factory default" button, Atomic model). */
    fun clearOverlayLayout(context: Context, system: GameSystem) {
        prefs(context).edit().remove(KEY_OVERLAY_PREFIX + system.name).apply()
    }

    // ------------------------------------------------------------ haptics strength (v0.3.0)

    /** Global haptics strength 0..100. Default Light 50. */
    fun hapticsStrength(context: Context): Int =
        prefs(context).getInt(KEY_HAPTICS_STRENGTH, 50).coerceIn(0, 100)

    fun setHapticsStrength(context: Context, value: Int) {
        prefs(context).edit().putInt(
            KEY_HAPTICS_STRENGTH, value.coerceIn(0, 100),
        ).apply()
    }

    /** Per-console override switch for a console's strength. */
    fun hapticsOverrideEnabled(context: Context, system: GameSystem): Boolean =
        prefs(context).getBoolean(KEY_HAPTICS_OVERRIDE_PREFIX + system.name, false)

    fun setHapticsOverrideEnabled(context: Context, system: GameSystem, value: Boolean) {
        prefs(context).edit().putBoolean(
            KEY_HAPTICS_OVERRIDE_PREFIX + system.name, value,
        ).apply()
    }

    /** Per-console strength 0..100 (used only when its override
     *  is on). Default Light 50, like the global. */
    fun hapticsStrengthFor(context: Context, system: GameSystem): Int =
        prefs(context).getInt(KEY_HAPTICS_STRENGTH_PREFIX + system.name, 50)
            .coerceIn(0, 100)

    fun setHapticsStrengthFor(context: Context, system: GameSystem, value: Int) {
        prefs(context).edit().putInt(
            KEY_HAPTICS_STRENGTH_PREFIX + system.name, value.coerceIn(0, 100),
        ).apply()
    }

    // ------------------------------------------------------------ overlay editor (v0.3.0)

    /** The stored overlay layout for a console. Absent or
     *  malformed = the default layout. */
    fun overlayLayout(context: Context, system: GameSystem): OverlayLayout =
        OverlayLayout.parse(
            prefs(context).getString(KEY_OVERLAY_PREFIX + system.name, null),
        )

    fun setOverlayLayout(context: Context, system: GameSystem, layout: OverlayLayout) {
        prefs(context).edit().putString(
            KEY_OVERLAY_PREFIX + system.name, layout.clamped().serialize(),
        ).apply()
    }

    /** The stored per-game overlay override, or null when the
     *  game uses its console's default. Malformed = null, never
     *  a crash — the default applies instead. */
    fun gameOverlayLayout(context: Context, gameId: String): OverlayLayout? {
        val raw = prefs(context).getString(KEY_GAME_OVERLAY_PREFIX + gameId, null)
            ?: return null
        val parsed = OverlayLayout.parse(raw)
        return if (parsed == OverlayLayout.DEFAULT && raw != OverlayLayout.DEFAULT.serialize()) {
            // parse() returns DEFAULT for malformed input too;
            // a stored default serializes exactly, so anything
            // else that parses to DEFAULT was malformed.
            null
        } else {
            parsed
        }
    }

    /** v0.3.3 (parity D-1 follow-up — done-on-default
     *  clears the override): a per-game layout identical
     *  to the console default is NOT stored — the override
     *  is dropped instead, so no stale copy survives. The
     *  caller passes the console default it compared
     *  against; without one the layout stores as before. */
    fun setGameOverlayLayout(
        context: Context,
        gameId: String,
        layout: OverlayLayout,
        consoleDefault: OverlayLayout? = null,
    ) {
        if (consoleDefault != null &&
            layout.clamped() == consoleDefault.clamped()
        ) {
            clearGameOverlayLayout(context, gameId)
            return
        }
        prefs(context).edit().putString(
            KEY_GAME_OVERLAY_PREFIX + gameId, layout.clamped().serialize(),
        ).apply()
    }

    /** Forget a game's override — it goes back to its console's
     *  default. Used by the editor's Reset in per-game mode. */
    fun clearGameOverlayLayout(context: Context, gameId: String) {
        prefs(context).edit().remove(KEY_GAME_OVERLAY_PREFIX + gameId).apply()
    }

    /** The layout a game actually plays with: its per-game
     *  override when one exists, else its console's default. */
    fun effectiveOverlayLayout(context: Context, entry: GameEntry): OverlayLayout =
        gameOverlayLayout(context, entry.id) ?: overlayLayout(context, entry.system)

    // ------------------------------------------------------------ audio

    /** Core low-pass on Genesis / Master System / Game Gear.
     *  Default ON at 40% (≈ 6.9 kHz, the Model 1 match). */
    fun lowpassEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUDIO_LOWPASS_ENABLED, true)

    /**
     * Turning the low-pass ON turns the Butterworth OFF —
     * exactly one filter at a time. Turning it off leaves the
     * Butterworth as it was.
     */
    fun setLowpassEnabled(context: Context, value: Boolean) {
        val edit = prefs(context).edit()
            .putBoolean(KEY_AUDIO_LOWPASS_ENABLED, value)
        if (value) edit.putBoolean(KEY_AUDIO_BUTTERWORTH_ENABLED, false)
        edit.apply()
    }

    /** Shared strength slider, 5..95. Default 40. */
    fun lowpassStrength(context: Context): Int =
        prefs(context).getInt(KEY_AUDIO_LOWPASS_STRENGTH, CoreOptions.FILTER_STRENGTH_DEFAULT)
            .coerceIn(CoreOptions.FILTER_STRENGTH_MIN, CoreOptions.FILTER_STRENGTH_MAX)

    fun setLowpassStrength(context: Context, value: Int) {
        prefs(context).edit().putInt(
            KEY_AUDIO_LOWPASS_STRENGTH,
            value.coerceIn(CoreOptions.FILTER_STRENGTH_MIN, CoreOptions.FILTER_STRENGTH_MAX),
        ).apply()
    }

    /** Nuked YM3438 FM. Default OFF until proven at full speed
     *  on the Pixel 10a — the device gate is Robert's ear. */
    fun nukedEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUDIO_NUKED_ENABLED, false)

    fun setNukedEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUDIO_NUKED_ENABLED, value).apply()
    }

    /** Bridge-side Butterworth low-pass. Default OFF. */
    fun butterworthEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUDIO_BUTTERWORTH_ENABLED, false)

    /**
     * Turning the Butterworth ON turns the core low-pass OFF —
     * the Butterworth REPLACES it, never stacks on it.
     */
    fun setButterworthEnabled(context: Context, value: Boolean) {
        val edit = prefs(context).edit()
            .putBoolean(KEY_AUDIO_BUTTERWORTH_ENABLED, value)
        if (value) edit.putBoolean(KEY_AUDIO_LOWPASS_ENABLED, false)
        edit.apply()
    }

    /** v0.2.2: touch is the default — the onboarding Controls
     *  step is gone, and the overlay is what a fresh install
     *  gets. Gamepad setup lives in Settings → Controls. */
    fun primaryInput(context: Context): String =
        prefs(context).getString(KEY_PRIMARY_INPUT, INPUT_TOUCH) ?: INPUT_TOUCH

    fun setPrimaryInput(context: Context, value: String) {
        prefs(context).edit().putString(KEY_PRIMARY_INPUT, value).apply()
    }

    /**
     * Box-art source. The stored default is [ART_ONLINE]
     * (v0.2.2: covers folder → online fetch → generated). A
     * stored [ART_BOTH] from before 0.2.2 reads as [ART_ONLINE]:
     * "both" never meant "no network", it was just the only two
     * sources that existed before the fetch was built.
     */
    fun artSource(context: Context): String {
        val stored = prefs(context).getString(KEY_ART_SOURCE, ART_ONLINE) ?: ART_ONLINE
        return if (stored == ART_BOTH) ART_ONLINE else stored
    }

    fun setArtSource(context: Context, value: String) {
        prefs(context).edit().putString(KEY_ART_SOURCE, value).apply()
    }

    fun coversFolderUri(context: Context): Uri? {
        val raw = prefs(context).getString(KEY_COVERS_FOLDER, null) ?: return null
        return try { Uri.parse(raw) } catch (_: Exception) { null }
    }

    fun saveCoversFolderUri(context: Context, uri: Uri) {
        context.contentResolver.takePersistableUriPermission(
            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
        prefs(context).edit().putString(KEY_COVERS_FOLDER, uri.toString()).apply()
    }

    fun clearCoversFolderUri(context: Context) {
        prefs(context).edit().remove(KEY_COVERS_FOLDER).apply()
    }

    /** Next unfinished onboarding step (0..4), or 5 when finished. */
    fun onboardingStep(context: Context): Int =
        prefs(context).getInt(KEY_ONBOARDING_STEP, 0).coerceIn(0, 5)

    fun setOnboardingStep(context: Context, step: Int) {
        prefs(context).edit().putInt(KEY_ONBOARDING_STEP, step.coerceIn(0, 5)).apply()
    }

    fun onboardingDone(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ONBOARDING_DONE, false)

    fun setOnboardingDone(context: Context, done: Boolean) {
        prefs(context).edit().putBoolean(KEY_ONBOARDING_DONE, done).apply()
        if (done) setOnboardingStep(context, 5)
    }

    /** Re-run the whole flow without wiping library, BIOS, saves
     *  or settings — Settings → Help → Run setup again. */
    fun resetOnboarding(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_ONBOARDING_DONE, false)
            .putInt(KEY_ONBOARDING_STEP, 0)
            .apply()
    }

    /** Mark one step finished and advance the resume point. */
    fun completeStep(context: Context, step: Int) {
        val next = (step + 1).coerceIn(0, 5)
        setOnboardingStep(context, next)
        if (next >= 5) setOnboardingDone(context, true)
    }
}
