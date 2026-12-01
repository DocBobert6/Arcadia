package app.arcadia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Per-control haptics (Phase 3, corrected model): EACH CONTROL
 * gets its own distinct haptic — not one per console. These
 * tests prove the distinctions in the map, so a control that
 * cannot be told from its neighbours fails here before it
 * fails at the device feel gate.
 */
class HapticsTest {

    private fun press(system: GameSystem, control: HapticControl) =
        HapticMap.pressEffects(system, control)

    private fun signature(effects: List<HapticEffect>): String =
        effects.joinToString(";") { "${it.kind}:${it.durationMs}:${it.scale}" }

    @Test
    fun genesisABCRowIsDistinctPerButton() {
        val a = press(GameSystem.GENESIS, HapticControl.BUTTON_A)
        val b = press(GameSystem.GENESIS, HapticControl.BUTTON_B)
        val c = press(GameSystem.GENESIS, HapticControl.BUTTON_C)
        assertTrue(signature(a) != signature(b))
        assertTrue(signature(b) != signature(c))
        assertTrue(signature(a) != signature(c))
        // Plan (F3): A 0.70x, B 0.80x, C 0.75x — B is the
        // strongest of the row, the primary fire button.
        assertEquals(0.70f, a.first().scale, 0f)
        assertEquals(0.80f, b.first().scale, 0f)
        assertEquals(0.75f, c.first().scale, 0f)
        // All three are the Snap click: 12ms CLICK.
        for (e in listOf(a, b, c)) {
            assertEquals(HapticKind.CLICK, e.first().kind)
            assertEquals(12, e.first().durationMs)
        }
    }

    @Test
    fun xyzRowIsThreeDistinctShorterClicks() {
        // Plan (F3): X 0.62x, Y 0.70x, Z 0.66x — three
        // distinct scales, not the shipped identical 0.70x.
        val x = press(GameSystem.GENESIS, HapticControl.BUTTON_X).first()
        val y = press(GameSystem.GENESIS, HapticControl.BUTTON_Y).first()
        val z = press(GameSystem.GENESIS, HapticControl.BUTTON_Z).first()
        assertEquals(HapticKind.CLICK, x.kind)
        assertEquals(HapticKind.CLICK, y.kind)
        assertEquals(HapticKind.CLICK, z.kind)
        assertEquals(0.62f, x.scale, 0f)
        assertEquals(0.70f, y.scale, 0f)
        assertEquals(0.66f, z.scale, 0f)
        // All three are shorter than A/B/C's 12ms Snap, so
        // the rows read eyes-free by duration as well as
        // scale (Y equals A in scale, but is 2ms shorter).
        for (e in listOf(x, y, z)) {
            assertEquals(10, e.durationMs)
        }
        assertTrue(x.scale < press(GameSystem.GENESIS, HapticControl.BUTTON_A).first().scale)
        assertTrue(z.scale < press(GameSystem.GENESIS, HapticControl.BUTTON_A).first().scale)
    }

    @Test
    fun twoButtonSystemsPrimaryStrongerThanSecondary() {
        // Plan (F3), exact per system — kinds and durations
        // differ per console, so only the ordering is shared.
        val expected = mapOf(
            GameSystem.SG1000 to (
                HapticEffect(HapticKind.TICK, 10, 0.55f) to
                    HapticEffect(HapticKind.TICK, 9, 0.50f)
                ),
            GameSystem.MASTER_SYSTEM to (
                HapticEffect(HapticKind.CLICK, 12, 0.65f) to
                    HapticEffect(HapticKind.CLICK, 11, 0.58f)
                ),
            GameSystem.GAME_GEAR to (
                HapticEffect(HapticKind.CLICK, 10, 0.50f) to
                    HapticEffect(HapticKind.TICK, 9, 0.45f)
                ),
        )
        for ((system, pair) in expected) {
            val (one, two) = pair
            assertEquals(one, press(system, HapticControl.BUTTON_1).first())
            assertEquals(two, press(system, HapticControl.BUTTON_2).first())
            assertTrue("$system button 1 must be stronger than button 2", one.scale > two.scale)
        }
    }

    @Test
    fun eachConsoleHasItsOwnCharacter() {
        // SG-1000 soft tap, Master System firm click, Game Gear
        // quiet tap — different kinds or strengths per console.
        // Plan (F3): SG Tick 10ms 0.55x, MS Click 12ms 0.65x,
        // GG Click 10ms 0.50x (Button 1 is a Click on Game
        // Gear — the shipped Tick was drift).
        val sg = press(GameSystem.SG1000, HapticControl.BUTTON_1).first()
        val sms = press(GameSystem.MASTER_SYSTEM, HapticControl.BUTTON_1).first()
        val gg = press(GameSystem.GAME_GEAR, HapticControl.BUTTON_1).first()
        assertEquals(HapticKind.TICK, sg.kind)
        assertEquals(HapticKind.CLICK, sms.kind)
        assertEquals(HapticKind.CLICK, gg.kind)
        assertEquals(10, sg.durationMs)
        assertEquals(12, sms.durationMs)
        assertEquals(10, gg.durationMs)
        assertTrue(sg.scale < sms.scale)
        assertTrue(gg.scale < sms.scale)
    }

    @Test
    fun dpadHasPerConsoleCharacter() {
        // Plan (F3): no flat D-pad — SG Tick 8ms 0.45x, MS
        // Tick 10ms 0.55x, GG Tick 8ms 0.40x, Genesis Tick
        // 10ms 0.60x (Sega CD rides the Genesis pad).
        assertEquals(
            "TICK:8:0.45",
            signature(press(GameSystem.SG1000, HapticControl.DPAD)),
        )
        assertEquals(
            "TICK:10:0.55",
            signature(press(GameSystem.MASTER_SYSTEM, HapticControl.DPAD)),
        )
        assertEquals(
            "TICK:8:0.4",
            signature(press(GameSystem.GAME_GEAR, HapticControl.DPAD)),
        )
        assertEquals(
            "TICK:10:0.6",
            signature(press(GameSystem.GENESIS, HapticControl.DPAD)),
        )
        assertEquals(
            "TICK:10:0.6",
            signature(press(GameSystem.SEGA_CD, HapticControl.DPAD)),
        )
    }

    @Test
    fun dpadIsSofterThanAnyActionButton() {
        // The D-pad stays softer than every ACTION button on
        // its own console. Start is NOT in this list: the
        // plan has the Genesis D-pad (0.60x) firmer than
        // Start (0.50x) — Start is a small system key, not a
        // face button the thumb must tell from the pad.
        val actions = mapOf(
            GameSystem.GENESIS to listOf(
                HapticControl.BUTTON_A, HapticControl.BUTTON_B,
                HapticControl.BUTTON_C, HapticControl.BUTTON_X,
                HapticControl.BUTTON_Y, HapticControl.BUTTON_Z,
            ),
            GameSystem.SEGA_CD to listOf(
                HapticControl.BUTTON_A, HapticControl.BUTTON_B,
                HapticControl.BUTTON_C, HapticControl.BUTTON_X,
                HapticControl.BUTTON_Y, HapticControl.BUTTON_Z,
            ),
            GameSystem.SG1000 to listOf(
                HapticControl.BUTTON_1, HapticControl.BUTTON_2,
            ),
            GameSystem.MASTER_SYSTEM to listOf(
                HapticControl.BUTTON_1, HapticControl.BUTTON_2,
            ),
            GameSystem.GAME_GEAR to listOf(
                HapticControl.BUTTON_1, HapticControl.BUTTON_2,
            ),
        )
        for ((system, controls) in actions) {
            val dpad = press(system, HapticControl.DPAD).first()
            assertEquals(HapticKind.TICK, dpad.kind)
            for (control in controls) {
                val button = press(system, control).first()
                assertTrue(
                    "D-pad ($dpad) must be softer than $system $control ($button)",
                    dpad.scale < button.scale,
                )
            }
        }
    }

    @Test
    fun startPauseModeAreThreeDifferentFeels() {
        val start = press(GameSystem.MASTER_SYSTEM, HapticControl.START)
        val pause = press(GameSystem.MASTER_SYSTEM, HapticControl.PAUSE)
        val mode = press(GameSystem.GENESIS, HapticControl.MODE)
        assertTrue(signature(start) != signature(pause))
        assertTrue(signature(start) != signature(mode))
        assertTrue(signature(pause) != signature(mode))
        // Pause is longer and firmer than Start; Mode is a very
        // light tick only, never a fire feel. Plan (F3): Start
        // Click 10ms 0.50x, Pause Click 15ms 0.75x + thud tail,
        // Mode Tick 6ms 0.35x.
        assertEquals(0.50f, start.first().scale, 0f)
        assertEquals(0.75f, pause.first().scale, 0f)
        assertTrue(pause.first().durationMs > start.first().durationMs)
        assertEquals(HapticKind.TICK, mode.first().kind)
        assertEquals(6, mode.first().durationMs)
        assertEquals(0.35f, mode.first().scale, 0f)
    }

    @Test
    fun saveLoadMenuAreDistinct() {
        val save = press(GameSystem.GENESIS, HapticControl.SAVE)
        val load = press(GameSystem.GENESIS, HapticControl.LOAD)
        val menu = press(GameSystem.GENESIS, HapticControl.MENU)
        // Save is a double tick; load and menu are single ticks
        // at different strengths.
        assertEquals(2, save.size)
        assertEquals(1, load.size)
        assertEquals(1, menu.size)
        assertTrue(signature(load) != signature(menu))
        assertTrue(signature(save) != signature(load))
    }

    @Test
    fun discPairIsClickPlusThud() {
        // Plan (F3): Click 12ms 0.70x + Thud 18ms 0.60x @30ms.
        val disc = press(GameSystem.SEGA_CD, HapticControl.DISC)
        assertEquals(2, disc.size)
        assertEquals(HapticEffect(HapticKind.CLICK, 12, 0.70f, 0), disc[0])
        assertEquals(HapticEffect(HapticKind.THUD, 18, 0.60f, 30), disc[1])
    }

    @Test
    fun releaseIsHalfThePressFlooredAtPointFifteen() {
        // v0.3.2 (F11): the release is ~0.50x of its press,
        // never below 0.15x absolute — the old 0.30x rule put
        // the D-pad release at 0.09x, likely unfelt — and
        // always lighter than its own press.
        for (system in GameSystem.entries) {
            for (control in listOf(
                HapticControl.DPAD, HapticControl.BUTTON_A,
                HapticControl.BUTTON_B, HapticControl.BUTTON_1,
                HapticControl.START, HapticControl.MODE,
            )) {
                val release = HapticMap.releaseEffects(system, control)
                assertEquals(1, release.size)
                val r = release.first()
                assertEquals(HapticKind.TICK, r.kind)
                val pressScale = press(system, control).first().scale
                assertEquals(
                    maxOf(pressScale * 0.50f, 0.15f),
                    r.scale, 0.001f,
                )
                assertTrue("release must stay lighter than its press", r.scale < pressScale)
                assertTrue("release must never fall below the 0.15x floor", r.scale >= 0.15f)
            }
        }
    }

    @Test
    fun momentaryActionsHaveNoRelease() {
        for (control in listOf(
            HapticControl.SAVE, HapticControl.LOAD, HapticControl.MENU,
            HapticControl.DISC, HapticControl.WARNING,
        )) {
            assertTrue(
                HapticMap.releaseEffects(GameSystem.GENESIS, control).isEmpty(),
            )
        }
    }

    @Test
    fun warningsAreTheOnlyVibrate() {
        for (system in GameSystem.entries) {
            for (control in HapticControl.entries) {
                val kinds = press(system, control).map { it.kind }
                if (control == HapticControl.WARNING) {
                    assertTrue(kinds.contains(HapticKind.VIBRATE))
                } else {
                    assertFalse("$system $control must never vibrate", kinds.contains(HapticKind.VIBRATE))
                }
            }
        }
    }

    @Test
    fun maxDurationGuardHoldsForEveryControl() {
        // Max 25ms per effect, except the Sega CD disc pair.
        for (system in GameSystem.entries) {
            for (control in HapticControl.entries) {
                assertFalse(
                    "$system $control violates the 25ms guard",
                    HapticMap.violatesMaxDuration(system, control),
                )
            }
        }
    }

    @Test
    fun fatigueGuardEnforcesThirtyMilliseconds() {
        var now = 1000L
        val gate = HapticGate(nowMs = { now })
        assertTrue(gate.canPlay())
        gate.markPlayed()
        assertFalse(gate.canPlay())
        now += 29
        assertFalse("29ms after a play the guard must still hold", gate.canPlay())
        now += 1
        assertTrue("30ms after a play the guard must release", gate.canPlay())
    }

    @Test
    fun vibratePermissionIsDeclaredInTheManifest() {
        // v0.3.2 (F1): the missing-haptics fault was a missing
        // manifest permission — Vibrator.vibrate() throws
        // SecurityException without it, and the player swallowed
        // it silently, so v0.3.0 and v0.3.1 felt nothing. This
        // test fails on a manifest without VIBRATE and passes
        // with it, so the declaration can never be lost again.
        // Unit tests run with the module directory as the working
        // directory; the repo-root path is the fallback.
        val candidates = listOf(
            java.io.File("src/main/AndroidManifest.xml"),
            java.io.File("app/src/main/AndroidManifest.xml"),
        )
        val manifest = candidates.firstOrNull { it.exists() }
        assertTrue(
            "AndroidManifest.xml not found at ${candidates.map { it.path }}",
            manifest != null,
        )
        val text = manifest!!.readText()
        assertTrue(
            "AndroidManifest.xml must declare android.permission.VIBRATE " +
                "(F1: without it every haptic throws SecurityException)",
            text.contains("android.permission.VIBRATE"),
        )
    }

    @Test
    fun warningIsAShortOneShotNotFullStrength() {
        // Plan (F3): one-shot 20ms 0.70x — a warning, not a shout.
        val warning = press(GameSystem.GENESIS, HapticControl.WARNING)
        assertEquals(1, warning.size)
        assertEquals(HapticEffect(HapticKind.VIBRATE, 20, 0.70f, 0), warning.first())
    }
}
