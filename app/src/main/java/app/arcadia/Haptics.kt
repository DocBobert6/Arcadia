package app.arcadia

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator

/**
 * Per-control haptics (Phase 3, corrected model — see
 * docs/HAPTICS-PLAN.md and HAPTICS-PLAN-CORRECTED.md).
 *
 * The correction from Robert (2026-11-30 17:39): EACH CONTROL
 * gets its own distinct haptic — not one per console. Two
 * consoles may share a primitive type, but no two controls the
 * thumb must tell apart may feel identical.
 *
 * All ms / scale values are PROPOSAL — the device feel gate
 * (Robert, Pixel 10a, per console AND per control, Light /
 * Medium / Strong) is what passes them. A profile/control
 * that cannot be told apart gets retuned (waveform first,
 * amplitude second); failing twice, it is merged and the table
 * updated.
 *
 * The palette, assigned per control: envelope tick, envelope
 * click, Snap / Crisp click, thud (disc pair + faint SMS Pause
 * tail only), short one-shot vibrate (warnings only, and the
 * fallback on motors with no primitives).
 */
enum class HapticControl {
    DPAD,
    BUTTON_A, BUTTON_B, BUTTON_C,
    BUTTON_X, BUTTON_Y, BUTTON_Z,
    BUTTON_1, BUTTON_2,
    START, PAUSE, MODE,
    SAVE, LOAD, MENU, DISC, WARNING,
}

enum class HapticKind { TICK, CLICK, THUD, VIBRATE }

/** One palette effect. [delayMs] sequences composed pairs
 *  (save double-tick, disc click+thud) inside one Composition. */
data class HapticEffect(
    val kind: HapticKind,
    val durationMs: Int,
    val scale: Float,
    val delayMs: Int = 0,
)

/**
 * The per-control map. Pure Kotlin — the device feel gate
 * judges it, the unit tests prove the distinctions (no two
 * neighbouring controls share a kind+duration+scale).
 */
object HapticMap {
    // B is the strongest of the Genesis A/B/C row, so the
    // primary fire button reads eyes-free (task brief).
    private const val GENESIS_A_SCALE = 0.75f
    private const val GENESIS_B_SCALE = 0.85f
    private const val GENESIS_C_SCALE = 0.80f

    /** Press effects for a control on a console. */
    fun pressEffects(system: GameSystem, control: HapticControl): List<HapticEffect> {
        return when (control) {
            // D-pad: light envelope tick on direction change only,
            // softer than any button on any console (quietest
            // button is Game Gear 2 at 0.35x; the pad is 0.30x).
            HapticControl.DPAD -> listOf(HapticEffect(HapticKind.TICK, 8, 0.30f))
            // Genesis A/B/C: main Snap click, 12ms.
            HapticControl.BUTTON_A -> listOf(HapticEffect(HapticKind.CLICK, 12, GENESIS_A_SCALE))
            HapticControl.BUTTON_B -> listOf(HapticEffect(HapticKind.CLICK, 12, GENESIS_B_SCALE))
            HapticControl.BUTTON_C -> listOf(HapticEffect(HapticKind.CLICK, 12, GENESIS_C_SCALE))
            // Genesis 6-button X/Y/Z: shorter Crisp Click — shorter
            // and lighter than A/B/C so the rows read eyes-free.
            HapticControl.BUTTON_X,
            HapticControl.BUTTON_Y,
            HapticControl.BUTTON_Z -> listOf(HapticEffect(HapticKind.CLICK, 10, 0.70f))
            // 2-button systems: primary fire marginally stronger
            // than secondary, in the console's own character.
            HapticControl.BUTTON_1 -> when (system) {
                GameSystem.SG1000 -> listOf(HapticEffect(HapticKind.TICK, 8, 0.45f))
                GameSystem.MASTER_SYSTEM -> listOf(HapticEffect(HapticKind.CLICK, 12, 0.65f))
                GameSystem.GAME_GEAR -> listOf(HapticEffect(HapticKind.TICK, 8, 0.40f))
                else -> listOf(HapticEffect(HapticKind.CLICK, 12, 0.65f))
            }
            HapticControl.BUTTON_2 -> when (system) {
                GameSystem.SG1000 -> listOf(HapticEffect(HapticKind.TICK, 8, 0.40f))
                GameSystem.MASTER_SYSTEM -> listOf(HapticEffect(HapticKind.CLICK, 12, 0.60f))
                GameSystem.GAME_GEAR -> listOf(HapticEffect(HapticKind.TICK, 8, 0.35f))
                else -> listOf(HapticEffect(HapticKind.CLICK, 12, 0.60f))
            }
            // Start: light click, distinct from every action button.
            HapticControl.START -> listOf(HapticEffect(HapticKind.CLICK, 10, 0.55f))
            // SMS Pause: longer, firmer — metal on the console, not
            // rubber on the pad — with the faint thud tail the
            // palette reserves for it. 15ms, distinct from Start.
            HapticControl.PAUSE -> listOf(
                HapticEffect(HapticKind.CLICK, 15, 0.70f),
                HapticEffect(HapticKind.THUD, 10, 0.25f, delayMs = 15),
            )
            // Mode: a shift key, never a fire feel — very light
            // tick only, 0.40x.
            HapticControl.MODE -> listOf(HapticEffect(HapticKind.TICK, 8, 0.40f))
            // Sega CD disc: click + thud, distinct from any button.
            HapticControl.DISC -> listOf(
                HapticEffect(HapticKind.CLICK, 12, 0.80f),
                HapticEffect(HapticKind.THUD, 20, 0.60f, delayMs = 30),
            )
            // Save: double tick. Load: single tick. Menu: single
            // tick. All three distinct from any gameplay button.
            HapticControl.SAVE -> listOf(
                HapticEffect(HapticKind.TICK, 8, 0.50f),
                HapticEffect(HapticKind.TICK, 8, 0.50f, delayMs = 60),
            )
            HapticControl.LOAD -> listOf(HapticEffect(HapticKind.TICK, 8, 0.50f))
            HapticControl.MENU -> listOf(HapticEffect(HapticKind.TICK, 8, 0.45f))
            // Warnings: the app's ONLY vibrate.
            HapticControl.WARNING -> listOf(HapticEffect(HapticKind.VIBRATE, 18, 1.0f))
        }
    }

    /**
     * Release: that control's own lighter tick at ~0.30x its
     * press, never a second click, never silent. Momentary
     * actions (save / load / menu / disc / warning) have no
     * release — they are taps, not held buttons.
     */
    fun releaseEffects(system: GameSystem, control: HapticControl): List<HapticEffect> {
        return when (control) {
            HapticControl.SAVE, HapticControl.LOAD, HapticControl.MENU,
            HapticControl.DISC, HapticControl.WARNING -> emptyList()
            else -> {
                val press = pressEffects(system, control).firstOrNull() ?: return emptyList()
                listOf(HapticEffect(HapticKind.TICK, 8, press.scale * 0.30f))
            }
        }
    }

    /**
     * Guard proof: every single effect is at most 25ms, except
     * the Sega CD disc pair, whose two halves may total more.
     * The pair's span is its end time (max of delay + duration
     * = 30 + 20 = 50ms), not the sum of its parts.
     */
    fun violatesMaxDuration(system: GameSystem, control: HapticControl): Boolean {
        val effects = pressEffects(system, control)
        if (control == HapticControl.DISC) {
            val span = effects.maxOf { it.delayMs + it.durationMs }
            return span > 60
        }
        return effects.any { it.durationMs > 25 }
    }
}

/**
 * The fatigue guard (pure, injectable clock so tests can prove
 * it): at most one haptic per 30ms — a held button or a fast
 * D-pad slide never rattles.
 */
class HapticGate(private val nowMs: () -> Long = { System.currentTimeMillis() }) {
    private var lastPlayMs: Long = Long.MIN_VALUE / 2

    fun canPlay(): Boolean = nowMs() - lastPlayMs >= 30

    fun markPlayed() {
        lastPlayMs = nowMs()
    }
}

/**
 * Plays the map through the system vibrator. Primitives
 * (PRIMITIVE_CLICK / TICK / THUD) on motors that support them;
 * a short one-shot on motors that do not — never a gameplay
 * press as a raw vibrate on a capable motor. Silence is ONLY
 * for D-pad hold, scrolling, fast-forward and non-control
 * gameplay events: this class is never called for those, and
 * the caller (OverlayPad) only calls it on discrete press /
 * release / direction-change events.
 *
 * Strength: global 0-100, default Light 50 = 1.0x baseline;
 * per-console override replaces it for that console when on.
 * Strength 0 is silent (the master toggle is the on/off; the
 * slider is the weight).
 */
class HapticsPlayer(private val context: Context) {
    private val gate = HapticGate()
    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(Vibrator::class.java)
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    fun play(system: GameSystem, control: HapticControl, pressed: Boolean) {
        if (!AppSettings.hapticsEnabled(context)) return
        val effects = if (pressed) HapticMap.pressEffects(system, control)
        else HapticMap.releaseEffects(system, control)
        if (effects.isEmpty()) return
        playEffects(system, effects)
    }

    fun playEffects(system: GameSystem, effects: List<HapticEffect>) {
        if (!AppSettings.hapticsEnabled(context)) return
        if (!gate.canPlay()) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val factor = strengthFactor(system)
        if (factor <= 0f) return
        gate.markPlayed()
        try {
            if (Build.VERSION.SDK_INT >= 29 && primitivesSupported(vib, effects)) {
                // The Composition constructor is package-private;
                // startComposition() is the public factory.
                val composition = VibrationEffect.startComposition()
                for (e in effects) {
                    val primitive = when (e.kind) {
                        HapticKind.TICK -> VibrationEffect.Composition.PRIMITIVE_TICK
                        HapticKind.CLICK -> VibrationEffect.Composition.PRIMITIVE_CLICK
                        HapticKind.THUD -> VibrationEffect.Composition.PRIMITIVE_THUD
                        HapticKind.VIBRATE -> continue
                    }
                    val amplitude = (e.scale * factor).coerceIn(0.01f, 1.0f)
                    composition.addPrimitive(primitive, amplitude, e.delayMs)
                }
                // A warnings-only vibrate has no primitive: fall
                // through to the one-shot below instead of
                // composing an empty effect.
                if (effects.any { it.kind != HapticKind.VIBRATE }) {
                    vib.vibrate(composition.compose())
                    return
                }
            }
            // Fallback: one short one-shot from the first effect
            // (warnings, or a motor with no primitives).
            val first = effects.first()
            val duration = first.durationMs.coerceIn(1, 25)
            val amplitude = (first.scale * factor * 255).toInt().coerceIn(1, 255)
            if (Build.VERSION.SDK_INT >= 26) {
                vib.vibrate(VibrationEffect.createOneShot(duration.toLong(), amplitude))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(duration.toLong())
            }
        } catch (_: Exception) {
            // Haptics must never break play: a failed effect is
            // dropped silently.
        }
    }

    private fun strengthFactor(system: GameSystem): Float {
        val strength = if (AppSettings.hapticsOverrideEnabled(context, system)) {
            AppSettings.hapticsStrengthFor(context, system)
        } else {
            AppSettings.hapticsStrength(context)
        }
        return (strength / 50f).coerceIn(0f, 2f)
    }

    private fun primitivesSupported(vib: Vibrator, effects: List<HapticEffect>): Boolean {
        if (Build.VERSION.SDK_INT < 30) return false
        val wanted = effects.filter { it.kind != HapticKind.VIBRATE }.map {
            when (it.kind) {
                HapticKind.TICK -> VibrationEffect.Composition.PRIMITIVE_TICK
                HapticKind.CLICK -> VibrationEffect.Composition.PRIMITIVE_CLICK
                HapticKind.THUD -> VibrationEffect.Composition.PRIMITIVE_THUD
                HapticKind.VIBRATE -> -1
            }
        }.filter { it >= 0 }.toIntArray()
        if (wanted.isEmpty()) return false
        // arePrimitivesSupported returns a boolean[] (one flag
        // per primitive); areAllPrimitivesSupported is the
        // Boolean "every one of these is supported" check.
        return try {
            vib.areAllPrimitivesSupported(*wanted)
        } catch (_: Exception) {
            false
        }
    }
}
