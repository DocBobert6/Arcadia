package app.arcadia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The authentic controller model (v0.3.1): one definition per
 * console, true to its real hardware per the researched spec.
 * The tests pin the facts the spec states — shapes, labels,
 * arrangements, model numbers — and the facts the spec says
 * are NOT there (no Start on the Master System / SG-1000 pad).
 * Colours are deliberately absent from the model: the overlay
 * renders outline-only (Robert, 2026-12-01 10:08), and the
 * researched colours are superseded.
 */
class ControllerPadTest {

    @Test
    fun genesisThreeButtonPad() {
        val pad = ControllerPad.GENESIS_THREE
        assertEquals(GameSystem.GENESIS, pad.system)
        assertEquals("SJ-3500 / MK-1650", pad.model)
        assertEquals(PadControlShape.CROSS_DISH, pad.dpadShape)
        assertEquals(PadLayout.GENESIS_THREE, pad.layout)
        assertEquals(listOf("a", "b", "c"), pad.actions.map { it.id })
        assertEquals(listOf("A", "B", "C"), pad.actions.map { it.label })
        assertTrue(pad.hasStart())
        assertEquals("START", pad.start?.label)
        assertEquals(null, pad.mode)
    }

    @Test
    fun genesisSixButtonPadModelIsMk1653() {
        val pad = ControllerPad.GENESIS_SIX
        assertEquals("SJ-6000 / MK-1653", pad.model)
        assertEquals(PadControlShape.CROSS_DISH, pad.dpadShape)
        assertEquals(PadLayout.GENESIS_SIX, pad.layout)
        // Two rows of three: X/Y/Z above A/B/C.
        assertEquals(listOf("x", "y", "z", "a", "b", "c"), pad.actions.map { it.id })
        // X/Y/Z slightly smaller than A/B/C.
        for (spec in pad.actions) {
            if (spec.id in listOf("x", "y", "z")) {
                assertEquals(ControllerPad.XYZ_SIZE_FACTOR, spec.sizeFactor, 0f)
            } else {
                assertEquals(1.0f, spec.sizeFactor, 0f)
            }
        }
        // B and Y carry the tactile dot; nothing else does.
        assertTrue(pad.specFor("b")?.tactileDot == true)
        assertTrue(pad.specFor("y")?.tactileDot == true)
        assertFalse(pad.specFor("a")?.tactileDot == true)
        assertFalse(pad.specFor("x")?.tactileDot == true)
        assertFalse(pad.specFor("z")?.tactileDot == true)
        assertFalse(pad.specFor("c")?.tactileDot == true)
        assertTrue(pad.hasStart())
        assertTrue(pad.mode != null)
        assertEquals("MODE", pad.mode?.label)
        assertEquals(
            listOf("dpad", "x", "y", "z", "a", "b", "c", "start", "mode"),
            pad.controlIds(),
        )
    }

    @Test
    fun masterSystemPadHasSquircleAndNoStart() {
        val pad = ControllerPad.MASTER_SYSTEM
        assertEquals("No. 3020", pad.model)
        // The distinctive feature: a rounded-square plate, NOT
        // a cross (Nintendo had patented the cross).
        assertEquals(PadControlShape.SQUIRCLE, pad.dpadShape)
        assertEquals(PadLayout.TWO_HORIZONTAL, pad.layout)
        assertEquals(listOf("1", "2"), pad.actions.map { it.id })
        // NO Pause/Start button on the pad at all — Button 1
        // doubles as Start, Pause lives on the console.
        assertFalse(pad.hasStart())
        assertEquals(null, pad.mode)
        assertEquals(listOf("dpad", "1", "2"), pad.controlIds())
    }

    @Test
    fun gameGearPadHasDiagonalButtonsAndStart() {
        val pad = ControllerPad.GAME_GEAR
        assertEquals(PadControlShape.CROSS_DISH, pad.dpadShape)
        assertEquals(PadLayout.TWO_DIAGONAL, pad.layout)
        assertEquals(listOf("1", "2"), pad.actions.map { it.id })
        assertTrue(pad.hasStart())
        assertEquals("START", pad.start?.label)
        assertEquals(null, pad.mode)
        assertEquals(listOf("dpad", "1", "2", "start"), pad.controlIds())
    }

    @Test
    fun sg1000PadIsTheSj150DiscWithNoStart() {
        // The SJ-150 joypad, NOT the SJ-200 tabletop joystick.
        val pad = ControllerPad.SG1000
        assertEquals("SJ-150", pad.model)
        assertEquals(PadControlShape.DISC, pad.dpadShape)
        assertEquals(PadLayout.TWO_HORIZONTAL, pad.layout)
        assertEquals(listOf("1", "2"), pad.actions.map { it.id })
        assertFalse(pad.hasStart())
        assertEquals(null, pad.mode)
    }

    @Test
    fun segaCdUsesTheGenesisPads() {
        // Sega CD has no own controller.
        val six = ControllerPad.forSystem(GameSystem.SEGA_CD, true)
        assertEquals(GameSystem.SEGA_CD, six.system)
        assertEquals(PadLayout.GENESIS_SIX, six.layout)
        assertEquals("SJ-6000 / MK-1653", six.model)
        val three = ControllerPad.forSystem(GameSystem.SEGA_CD, false)
        assertEquals(PadLayout.GENESIS_THREE, three.layout)
        val genesis = ControllerPad.forSystem(GameSystem.GENESIS, false)
        assertEquals(PadLayout.GENESIS_THREE, genesis.layout)
        assertEquals(GameSystem.GENESIS, genesis.system)
    }

    @Test
    fun genesisRowsAreSmaller() {
        // Three-wide rows cannot hold full-size buttons at the
        // largest scale in the 572px pillar. v0.3.3 (D-5): the
        // old -20dp leftward narrowing is gone with the picture
        // clamps — every pad drags the same full range now.
        for (pad in listOf(ControllerPad.GENESIS_THREE, ControllerPad.GENESIS_SIX)) {
            assertEquals(0.8f, pad.buttonSizeFactor, 0f)
        }
        for (pad in listOf(
            ControllerPad.MASTER_SYSTEM,
            ControllerPad.GAME_GEAR,
            ControllerPad.SG1000,
        )) {
            assertEquals(1.0f, pad.buttonSizeFactor, 0f)
        }
        // ...and the model proves it: a Genesis button dragged
        // hard left reaches the shared ACTION_DX_MIN.
        assertEquals(
            ControlOffset(OverlayLayout.ACTION_DX_MIN, 0),
            OverlayLayout().withControlOffset("b", -900, 0, ControllerPad.GENESIS_SIX)
                .totalOffset("b", ControllerPad.GENESIS_SIX),
        )
    }

    @Test
    fun arcRiseIsAQuarterOfTheDpadDiameter() {
        // D-pad diameter 2*147+21 = 315px at the audit geometry;
        // C rises a quarter of it above A (estimate — the spec
        // says verify against a photo).
        assertEquals(315, ControllerPad.dpadDiameterPx(147, 21))
        assertEquals(79, ControllerPad.arcRisePx(147, 21))
    }

    @Test
    fun frameSizesPerSystem() {
        assertEquals(320 to 224, frameSizeFor(GameSystem.GENESIS))
        assertEquals(320 to 224, frameSizeFor(GameSystem.SEGA_CD))
        assertEquals(256 to 224, frameSizeFor(GameSystem.MASTER_SYSTEM))
        assertEquals(160 to 144, frameSizeFor(GameSystem.GAME_GEAR))
        assertEquals(256 to 192, frameSizeFor(GameSystem.SG1000))
    }

    @Test
    fun dpadMaskFromPosition() {
        val size = 300f
        val up = InputMap.bit(InputMap.UP)
        val down = InputMap.bit(InputMap.DOWN)
        val left = InputMap.bit(InputMap.LEFT)
        val right = InputMap.bit(InputMap.RIGHT)
        // Centre dead zone is neutral.
        assertEquals(0, dpadMaskFromPosition(150f, 150f, size))
        assertEquals(0, dpadMaskFromPosition(160f, 160f, size))
        // Cardinal directions.
        assertEquals(up, dpadMaskFromPosition(150f, 20f, size))
        assertEquals(down, dpadMaskFromPosition(150f, 280f, size))
        assertEquals(left, dpadMaskFromPosition(20f, 150f, size))
        assertEquals(right, dpadMaskFromPosition(280f, 150f, size))
        // Diagonals count both directions.
        assertEquals(up or right, dpadMaskFromPosition(280f, 20f, size))
        assertEquals(down or left, dpadMaskFromPosition(20f, 280f, size))
        // A mostly-horizontal touch is one direction only.
        assertEquals(right, dpadMaskFromPosition(280f, 130f, size))
        assertEquals(0, dpadMaskFromPosition(150f, 150f, 0f))
    }
}
