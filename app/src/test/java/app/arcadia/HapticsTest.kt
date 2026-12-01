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
        // B is the strongest of the row — the primary fire
        // button reads eyes-free.
        assertTrue(b.first().scale > a.first().scale)
        assertTrue(b.first().scale > c.first().scale)
        // All three are the Snap click: 12ms CLICK.
        for (e in listOf(a, b, c)) {
            assertEquals(HapticKind.CLICK, e.first().kind)
            assertEquals(12, e.first().durationMs)
        }
    }

    @Test
    fun xyzRowIsShorterAndLighterThanABCRow() {
        val abc = press(GameSystem.GENESIS, HapticControl.BUTTON_A).first()
        for (control in listOf(
            HapticControl.BUTTON_X, HapticControl.BUTTON_Y, HapticControl.BUTTON_Z,
        )) {
            val e = press(GameSystem.GENESIS, control).first()
            assertEquals(HapticKind.CLICK, e.kind)
            assertTrue("X/Y/Z must be shorter than A/B/C", e.durationMs < abc.durationMs)
            assertTrue("X/Y/Z must be lighter than A/B/C", e.scale < abc.scale)
        }
    }

    @Test
    fun twoButtonSystemsPrimaryStrongerThanSecondary() {
        for (system in listOf(
            GameSystem.SG1000, GameSystem.MASTER_SYSTEM, GameSystem.GAME_GEAR,
        )) {
            val one = press(system, HapticControl.BUTTON_1).first()
            val two = press(system, HapticControl.BUTTON_2).first()
            assertEquals(one.kind, two.kind)
            assertEquals(one.durationMs, two.durationMs)
            assertTrue("$system button 1 must be stronger than button 2", one.scale > two.scale)
        }
    }

    @Test
    fun eachConsoleHasItsOwnCharacter() {
        // SG-1000 soft tap, Master System firm click, Game Gear
        // quiet tap — different kinds or strengths per console.
        val sg = press(GameSystem.SG1000, HapticControl.BUTTON_1).first()
        val sms = press(GameSystem.MASTER_SYSTEM, HapticControl.BUTTON_1).first()
        val gg = press(GameSystem.GAME_GEAR, HapticControl.BUTTON_1).first()
        assertEquals(HapticKind.TICK, sg.kind)
        assertEquals(HapticKind.CLICK, sms.kind)
        assertEquals(HapticKind.TICK, gg.kind)
        assertTrue(sg.scale < sms.scale)
        assertTrue(gg.scale < sms.scale)
    }

    @Test
    fun dpadIsSofterThanAnyButton() {
        val dpad = press(GameSystem.GENESIS, HapticControl.DPAD).first()
        assertEquals(HapticKind.TICK, dpad.kind)
        for (system in GameSystem.entries) {
            for (control in listOf(
                HapticControl.BUTTON_A, HapticControl.BUTTON_B,
                HapticControl.BUTTON_C, HapticControl.BUTTON_1,
                HapticControl.BUTTON_2, HapticControl.START,
            )) {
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
        // light tick only, never a fire feel.
        assertTrue(pause.first().durationMs > start.first().durationMs)
        assertEquals(HapticKind.TICK, mode.first().kind)
        assertEquals(0.40f, mode.first().scale, 0f)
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
        val disc = press(GameSystem.SEGA_CD, HapticControl.DISC)
        assertEquals(2, disc.size)
        assertEquals(HapticKind.CLICK, disc[0].kind)
        assertEquals(HapticKind.THUD, disc[1].kind)
        assertTrue(disc[1].delayMs > 0)
    }

    @Test
    fun releaseIsALighterTickAtThirtyPercent() {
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
                assertEquals(pressScale * 0.30f, r.scale, 0.001f)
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
}
