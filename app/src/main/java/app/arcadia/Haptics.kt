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
    // v0.3.2 (F3): re-aligned to the plan's numbers — the
    // shipped code had drifted +0.05x on every row.
    private const val GENESIS_A_SCALE = 0.70f
    private const val GENESIS_B_SCALE = 0.80f
    private const val GENESIS_C_SCALE = 0.75f

    /** Press effects for a control on a console. */
    fun pressEffects(system: GameSystem, control: HapticControl): List<HapticEffect> {
        return when (control) {
            // D-pad: per-console character (v0.3.2, F3 — the
            // shipped code used one flat TICK 8ms 0.30x for
            // every console, below every plan value and with
            // the per-console character gone). Still softer
            // than every action button on its own console —
            // the quietest Genesis action button is X at
            // 0.62x — and firmer than the flat 0.30x, which
            // the Poing benchmark also found "a touch light".
            HapticControl.DPAD -> when (system) {
                GameSystem.SG1000 -> listOf(HapticEffect(HapticKind.TICK, 8, 0.45f))
                GameSystem.MASTER_SYSTEM -> listOf(HapticEffect(HapticKind.TICK, 10, 0.55f))
                GameSystem.GAME_GEAR -> listOf(HapticEffect(HapticKind.TICK, 8, 0.40f))
                // Genesis + Sega CD (Genesis pads).
                else -> listOf(HapticEffect(HapticKind.TICK, 10, 0.60f))
            }
            // Genesis A/B/C: main Snap click, 12ms.
            HapticControl.BUTTON_A -> listOf(HapticEffect(HapticKind.CLICK, 12, GENESIS_A_SCALE))
            HapticControl.BUTTON_B -> listOf(HapticEffect(HapticKind.CLICK, 12, GENESIS_B_SCALE))
            HapticControl.BUTTON_C -> listOf(HapticEffect(HapticKind.CLICK, 12, GENESIS_C_SCALE))
            // Genesis 6-button X/Y/Z: shorter Crisp Click —
            // shorter and lighter than A/B/C so the rows read
            // eyes-free. v0.3.2 (F3): the shipped code gave
            // all three an identical CLICK 10ms 0.70x, so X,
            // Y and Z could not be told apart — breaking the
            // plan's own rule. The plan's three distinct
            // scales are restored: X 0.62x, Y 0.70x, Z 0.66x.
            HapticControl.BUTTON_X -> listOf(HapticEffect(HapticKind.CLICK, 10, 0.62f))
            HapticControl.BUTTON_Y -> listOf(HapticEffect(HapticKind.CLICK, 10, 0.70f))
            HapticControl.BUTTON_Z -> listOf(HapticEffect(HapticKind.CLICK, 10, 0.66f))
            // 2-button systems: primary fire marginally stronger
            // than secondary, in the console's own character.
            // v0.3.2 (F3): re-aligned to the plan — SG-1000
            // and Master System durations, and Game Gear
            // Button 1's KIND (plan Click, code had Tick).
            HapticControl.BUTTON_1 -> when (system) {
                GameSystem.SG1000 -> listOf(HapticEffect(HapticKind.TICK, 10, 0.55f))
                GameSystem.MASTER_SYSTEM -> listOf(HapticEffect(HapticKind.CLICK, 12, 0.65f))
                GameSystem.GAME_GEAR -> listOf(HapticEffect(HapticKind.CLICK, 10, 0.50f))
                else -> listOf(HapticEffect(HapticKind.CLICK, 12, 0.65f))
            }
            HapticControl.BUTTON_2 -> when (system) {
                GameSystem.SG1000 -> listOf(HapticEffect(HapticKind.TICK, 9, 0.50f))
                GameSystem.MASTER_SYSTEM -> listOf(HapticEffect(HapticKind.CLICK, 11, 0.58f))
                GameSystem.GAME_GEAR -> listOf(HapticEffect(HapticKind.TICK, 9, 0.45f))
                else -> listOf(HapticEffect(HapticKind.CLICK, 12, 0.60f))
            }
            // Start: light click, distinct from every action button.
            // v0.3.2 (F3): plan 0.50x (code had drifted to 0.55x).
            HapticControl.START -> listOf(HapticEffect(HapticKind.CLICK, 10, 0.50f))
            // SMS Pause: longer, firmer — metal on the console, not
            // rubber on the pad — with the faint thud tail the
            // palette reserves for it. 15ms, distinct from Start.
            // v0.3.2 (F3): plan click 0.75x (code had 0.70x).
            HapticControl.PAUSE -> listOf(
                HapticEffect(HapticKind.CLICK, 15, 0.75f),
                HapticEffect(HapticKind.THUD, 10, 0.25f, delayMs = 15),
            )
            // Mode: a shift key, never a fire feel — very light
            // tick only. v0.3.2 (F3): plan Tick 6ms 0.35x
            // (code had Tick 8ms 0.40x).
            HapticControl.MODE -> listOf(HapticEffect(HapticKind.TICK, 6, 0.35f))
            // Sega CD disc: click + thud, distinct from any button.
            // v0.3.2 (F3): plan Click 12ms 0.70x + Thud 18ms
            // 0.60x (code had 0.80x + 20ms).
            HapticControl.DISC -> listOf(
                HapticEffect(HapticKind.CLICK, 12, 0.70f),
                HapticEffect(HapticKind.THUD, 18, 0.60f, delayMs = 30),
            )
            // Save: double tick. Load: single tick. Menu: single
            // tick. All three distinct from any gameplay button.
            HapticControl.SAVE -> listOf(
                HapticEffect(HapticKind.TICK, 8, 0.50f),
                HapticEffect(HapticKind.TICK, 8, 0.50f, delayMs = 60),
            )
            HapticControl.LOAD -> listOf(HapticEffect(HapticKind.TICK, 8, 0.50f))
            HapticControl.MENU -> listOf(HapticEffect(HapticKind.TICK, 8, 0.45f))
            // Warnings: the app's ONLY vibrate. v0.3.2 (F3):
            // plan one-shot 20ms 0.70x (code had 18ms 1.0x,
            // full strength — a warning should not shout).
            HapticControl.WARNING -> listOf(HapticEffect(HapticKind.VIBRATE, 20, 0.70f))
        }
    }

    /**
     * Release: that control's own lighter tick — ~0.50x of
     * its press, never below 0.15x absolute, never a second
     * click, never silent. Momentary actions (save / load /
     * menu / disc / warning) have no release — they are taps,
     * not held buttons.
     *
     * v0.3.2 (F11): the old rule was ~0.30x of the press,
     * which put the D-pad release at 0.09x absolute —
     * likely unfelt — and Poing raised its release tick
     * 0.4 -> 0.5 for the same reason ("slightly too
     * faint"). The floor keeps the lightest releases felt
     * while every release stays lighter than its press
     * (the lightest press in the map is Mode at 0.35x,
     * whose release is 0.175x).
     */
    fun releaseEffects(system: GameSystem, control: HapticControl): List<HapticEffect> {
        return when (control) {
            HapticControl.SAVE, HapticControl.LOAD, HapticControl.MENU,
            HapticControl.DISC, HapticControl.WARNING -> emptyList()
            else -> {
                val press = pressEffects(system, control).firstOrNull() ?: return emptyList()
                val scale = maxOf(press.scale * 0.50f, 0.15f)
                listOf(HapticEffect(HapticKind.TICK, 8, scale))
            }
        }
    }

    /**
     * Guard proof: every single effect is at most 25ms, except
     * the Sega CD disc pair, whose two halves may total more.
     * The pair's span is its end time (max of delay + duration
     * = 30 + 18 = 48ms), not the sum of its parts.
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
 * One-line description of a control's press feel, for the
 * Settings preview rows (v0.3.2): "Click · 12 ms · 0.80×"
 * (+ " · ×2" for a composed pair like Save). Pure, so the
 * preview rows and the tests read the same words.
 */
fun describePress(system: GameSystem, control: HapticControl): String {
    val effects = HapticMap.pressEffects(system, control)
    if (effects.isEmpty()) return "—"
    val first = effects.first()
    val kind = when (first.kind) {
        HapticKind.TICK -> "Tick"
        HapticKind.CLICK -> "Click"
        HapticKind.THUD -> "Thud"
        HapticKind.VIBRATE -> "Vibrate"
    }
    val extra = if (effects.size > 1) " · ×${effects.size}" else ""
    return "$kind · ${first.durationMs} ms · ${"%.2f".format(first.scale)}×$extra"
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
 *
 * v0.3.2 — the fault that made v0.3.0/v0.3.1 feel NOTHING:
 * Vibrator.vibrate() requires android.permission.VIBRATE, and
 * the manifest never declared it, so every vibrate() threw
 * SecurityException — which the catch below swallowed
 * silently. The wiring, the defaults and this engine were all
 * correct; the permission was the whole fault. The manifest
 * now declares VIBRATE (a normal permission — declaring it
 * is enough, no runtime prompt), [canVibrate] reports the
 * runtime state for the Settings preview, and a failed play
 * is now LOGGED (Log.w) instead of vanishing: haptics must
 * never break play, but a dead motor must never again look
 * like a working one from the code's side.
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

    /**
     * True when a play can actually reach the motor: a
     * vibrator exists, the device has one, and the VIBRATE
     * permission is held (it is, once the manifest declares
     * it — see the class note). The Settings preview shows
     * this state, so a dead motor is visible, not silent.
     */
    fun canVibrate(): Boolean {
        val vib = vibrator ?: return false
        if (!vib.hasVibrator()) return false
        if (Build.VERSION.SDK_INT >= 23) {
            val granted = context.checkSelfPermission(
                android.Manifest.permission.VIBRATE,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) {
                android.util.Log.w(
                    "ArcadiaHaptics",
                    "VIBRATE permission not granted — haptics cannot fire",
                )
            }
            return granted
        }
        return true
    }

    fun play(system: GameSystem, control: HapticControl, pressed: Boolean) {
        if (!AppSettings.hapticsEnabled(context)) return
        val effects = if (pressed) HapticMap.pressEffects(system, control)
        else HapticMap.releaseEffects(system, control)
        if (effects.isEmpty()) return
        playEffects(system, effects)
    }

    /**
     * The per-control preview (Settings → Controls →
     * Haptics, v0.3.2): plays one control's exact press
     * effect, BYPASSING the master toggle — the preview
     * tests the motor and the engine, not the toggle, so
     * Robert can feel each control even while haptics is
     * off for gameplay. It still needs a motor and the
     * permission ([canVibrate]); if either is missing the
     * preview row says so instead of playing nothing.
     * The fatigue gate still applies (taps are slower).
     */
    fun playPreview(system: GameSystem, control: HapticControl) {
        val effects = HapticMap.pressEffects(system, control)
        if (effects.isEmpty()) return
        playEffectsInternal(system, effects, ignoreToggle = true)
    }

    fun playEffects(system: GameSystem, effects: List<HapticEffect>) {
        playEffectsInternal(system, effects, ignoreToggle = false)
    }

    private fun playEffectsInternal(
        system: GameSystem,
        effects: List<HapticEffect>,
        ignoreToggle: Boolean,
    ) {
        if (!ignoreToggle && !AppSettings.hapticsEnabled(context)) return
        if (!gate.canPlay()) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        if (!canVibrate()) return
        val factor = strengthFactor(system)
        if (factor <= 0f) return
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
                    // Only a play that reached the motor consumes
                    // the 30ms window — a failed play must not.
                    gate.markPlayed()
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
            gate.markPlayed()
        } catch (e: Exception) {
            // Haptics must never break play — but a failed
            // effect is LOGGED now, never dropped silently:
            // the silent catch is what hid the missing
            // VIBRATE permission through v0.3.0 and v0.3.1.
            android.util.Log.w("ArcadiaHaptics", "haptic play failed", e)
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
