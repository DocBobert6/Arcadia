package app.arcadia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Overlay geometry tests (v0.3.1): no touch-overlay control may
 * overlap the game picture. Pure Kotlin, no Android — the rects
 * come from the same math GameView.onDraw uses, and from each
 * console's authentic pad ([ControllerPad]).
 *
 * The audit geometry is the Pixel 10a landscape frame, 2424x1080
 * at density 2.625: 56 dp buttons = 147 px, 12 dp padding = 32 px
 * (31.5 rounds to 32), 8 dp gaps = 21 px.
 */
class OverlayGeometryTest {

    private val viewW = 2424
    private val viewH = 1080
    private val buttonPx = 147 // 56 dp @ 2.625
    private val padPx = 32 // 12 dp @ 2.625
    private val gapPx = 21 // 8 dp @ 2.625

    private fun rectsFor(pad: ControllerPad) =
        controllerButtonRects(viewW, viewH, pad, buttonPx, padPx, gapPx)

    private fun byId(pad: ControllerPad): Map<String, OverlayRect> =
        rectsFor(pad).associate { it.id to it.rect }

    private fun assertClearOfPicture(pad: ControllerPad, frameW: Int, frameH: Int, integerScaling: Boolean) {
        val frame = gameFrameRect(viewW, viewH, frameW, frameH, integerScaling)
        for (p in rectsFor(pad)) {
            assertFalse("control ${p.id} ${p.rect} overlaps game frame $frame", p.rect.overlaps(frame))
            // Every control is also fully on screen.
            assertTrue(
                "control ${p.id} ${p.rect} off screen",
                p.rect.left >= 0 && p.rect.top >= 0 &&
                    p.rect.right <= viewW && p.rect.bottom <= viewH,
            )
        }
    }

    @Test
    fun auditFrameSonic2IntegerScale4() {
        // The audit's measured frame: x 572–1851, y 92–987.
        val frame = gameFrameRect(viewW, viewH, 320, 224, true)
        assertEquals(OverlayRect(572, 92, 1852, 988), frame)
        assertClearOfPicture(ControllerPad.GENESIS_SIX, 320, 224, true)
        assertClearOfPicture(ControllerPad.GENESIS_THREE, 320, 224, true)
    }

    @Test
    fun everyConsoleClearsItsOwnFrame() {
        assertClearOfPicture(ControllerPad.GENESIS_SIX, 320, 224, true)
        assertClearOfPicture(ControllerPad.GENESIS_THREE, 320, 224, true)
        assertClearOfPicture(ControllerPad.MASTER_SYSTEM, 256, 224, true)
        assertClearOfPicture(ControllerPad.GAME_GEAR, 160, 144, true)
        assertClearOfPicture(ControllerPad.SG1000, 256, 192, true)
        // Sega CD plays on the Genesis pad over a Genesis frame.
        assertClearOfPicture(ControllerPad.forSystem(GameSystem.SEGA_CD), 320, 224, true)
    }

    @Test
    fun everyConsoleClearsTheFractionalFrame() {
        // Fractional fit draws wider, so the pillars shrink —
        // the controls must still clear the frame.
        for ((pad, frame) in listOf(
            ControllerPad.GENESIS_SIX to (320 to 224),
            ControllerPad.MASTER_SYSTEM to (256 to 224),
            ControllerPad.GAME_GEAR to (160 to 144),
            ControllerPad.SG1000 to (256 to 192),
        )) {
            assertClearOfPicture(pad, frame.first, frame.second, false)
        }
    }

    @Test
    fun dpadIsOneSquareClusterBottomLeft() {
        for (pad in listOf(
            ControllerPad.GENESIS_SIX,
            ControllerPad.MASTER_SYSTEM,
            ControllerPad.GAME_GEAR,
            ControllerPad.SG1000,
        )) {
            val dpad = byId(pad)["dpad"]!!
            // Square (the dish is a circle) and bottom-left.
            assertEquals(dpad.right - dpad.left, dpad.bottom - dpad.top)
            assertEquals(padPx, dpad.left)
            assertEquals(viewH - padPx, dpad.bottom)
        }
    }

    @Test
    fun controlCountsMatchTheHardware() {
        assertEquals(9, rectsFor(ControllerPad.GENESIS_SIX).size)
        assertEquals(5, rectsFor(ControllerPad.GENESIS_THREE).size)
        assertEquals(3, rectsFor(ControllerPad.MASTER_SYSTEM).size)
        assertEquals(4, rectsFor(ControllerPad.GAME_GEAR).size)
        assertEquals(3, rectsFor(ControllerPad.SG1000).size)
        // No Start on the Master System / SG-1000 pad at all.
        assertFalse("start" in byId(ControllerPad.MASTER_SYSTEM))
        assertFalse("start" in byId(ControllerPad.SG1000))
        assertFalse("mode" in byId(ControllerPad.MASTER_SYSTEM))
    }

    @Test
    fun genesisArcRisesFromAToC() {
        // A leftmost and lowest, B centre and higher, C
        // rightmost and highest — the rising crescent arc, not
        // a straight row.
        for (pad in listOf(ControllerPad.GENESIS_THREE, ControllerPad.GENESIS_SIX)) {
            val r = byId(pad)
            val a = r["a"]!!
            val b = r["b"]!!
            val c = r["c"]!!
            assertTrue("A is not the lowest: $a $b $c", a.top > b.top && b.top > c.top)
            assertTrue("A is not leftmost", a.left < b.left && b.left < c.left)
            assertEquals(a.top - ControllerPad.arcRisePx(buttonPx, gapPx), c.top)
            assertEquals(a.top - ControllerPad.arcRisePx(buttonPx, gapPx) / 2, b.top)
        }
    }

    @Test
    fun sixButtonRowsSitAboveTheArc() {
        // X/Y/Z directly above A/B/C, smaller, on the same
        // columns; Start centre and Mode top-right above them.
        val r = byId(ControllerPad.GENESIS_SIX)
        val a = r["a"]!!
        val x = r["x"]!!
        val y = r["y"]!!
        val z = r["z"]!!
        val start = r["start"]!!
        val mode = r["mode"]!!
        assertTrue("X is not above A", x.bottom <= a.top - gapPx)
        assertTrue("Y is not above B", y.bottom <= r["b"]!!.top - gapPx)
        assertTrue("Z is not above C", z.bottom <= r["c"]!!.top - gapPx)
        assertTrue("X/Y/Z are not smaller than A/B/C", x.bottom - x.top < a.bottom - a.top)
        // X over A, Y over B, Z over C (same columns).
        assertEquals(a.left + (a.right - a.left - (x.right - x.left)) / 2, x.left)
        assertEquals(r["b"]!!.left + (r["b"]!!.right - r["b"]!!.left - (y.right - y.left)) / 2, y.left)
        assertEquals(r["c"]!!.left + (r["c"]!!.right - r["c"]!!.left - (z.right - z.left)) / 2, z.left)
        // Start centred over the grid, Mode at the top-right.
        assertTrue("Start is not above X/Y/Z", start.bottom <= x.top - gapPx)
        assertTrue("Mode is not above X/Y/Z", mode.bottom <= x.top - gapPx)
        assertTrue("Mode is not top-right", mode.left > start.left && mode.right <= viewW - padPx)
    }

    @Test
    fun gameGearButtonsAreDiagonal() {
        // 1 lower-left, 2 upper-right — never a horizontal row
        // (that is the Master System layout).
        val r = byId(ControllerPad.GAME_GEAR)
        val one = r["1"]!!
        val two = r["2"]!!
        assertTrue("1 is not lower than 2", one.top > two.top)
        assertTrue("2 is not right of 1", two.left > one.left)
        // Start sits above Button 2.
        val start = r["start"]!!
        assertTrue("Start is not above 2", start.bottom <= two.top - gapPx)
        // Master System, for contrast: 1/2 on one horizontal row.
        val sms = byId(ControllerPad.MASTER_SYSTEM)
        assertEquals(sms["1"]!!.top, sms["2"]!!.top)
        assertTrue(sms["2"]!!.left > sms["1"]!!.left)
    }

    @Test
    fun sixButtonRowsFollowTheSameArc() {
        // v0.3.2: X/Y/Z ride the SAME rising arc as A/B/C —
        // the top row was flat while the bottom row arced, so
        // each column's gap differed by the rise. Now X sits
        // above A, Y above B, Z above C, each clearing its
        // column by exactly one gap, and the tops rise by the
        // same rise / rise / 2 steps as the bottom row.
        val r = byId(ControllerPad.GENESIS_SIX)
        val rise = ControllerPad.arcRisePx(buttonPx, gapPx)
        val x = r["x"]!!
        val y = r["y"]!!
        val z = r["z"]!!
        assertEquals(rise, x.top - z.top)
        assertEquals(rise / 2, y.top - z.top)
        assertEquals(r["a"]!!.top - gapPx, x.bottom)
        assertEquals(r["c"]!!.top - gapPx, z.bottom)
        // Y's bottom clears B by one gap, within the 1px the
        // integer rise / 2 rounding can cost.
        val bTop = r["b"]!!.top
        assertTrue("Y must clear B by a gap", y.bottom <= bTop - gapPx)
        assertTrue("Y must not clear B by more than a gap + 1px", y.bottom >= bTop - gapPx - 1)
    }

    @Test
    fun perControlSizeScalesAboutItsCentre() {
        // v0.3.2: a group / pair resize scales each control
        // about its own centre — the centre never moves, so
        // the relative layout is kept — and the rect stays
        // clear of the picture and on screen.
        val base = byId(ControllerPad.GENESIS_SIX)
        val frame = gameFrameRect(viewW, viewH, 320, 224, true)
        val layout = OverlayLayout.DEFAULT.withControlSize("b", 1.15f)
        val edited = editedOverlayRects(viewW, viewH, layout, ControllerPad.GENESIS_SIX, 2.625f)
            .associate { it.id to it.rect }
        val before = base["b"]!!
        val after = edited["b"]!!
        val beforeCx = (before.left + before.right) / 2
        val afterCx = (after.left + after.right) / 2
        val beforeCy = (before.top + before.bottom) / 2
        val afterCy = (after.top + after.bottom) / 2
        // Within the 1px the integer rounding of the scaled
        // rect can cost.
        assertTrue("resized B must keep its centre x", kotlin.math.abs(afterCx - beforeCx) <= 1)
        assertTrue("resized B must keep its centre y", kotlin.math.abs(afterCy - beforeCy) <= 1)
        assertTrue("resized B must be bigger", after.right - after.left > before.right - before.left)
        assertFalse("resized B overlaps the frame", after.overlaps(frame))
        assertTrue("resized B off screen", after.left >= 0 && after.top >= 0 && after.right <= viewW && after.bottom <= viewH)
    }

    @Test
    fun editorCanvasHoldsTheSixButtonPad() {
        // The editor's canvas at the device height: a 64dp top
        // bar + a 132dp bottom bar (v0.3.3: selection row +
        // steppers row + console row) leave a 215dp canvas
        // (density 1.0 here, the test environment). The tallest
        // pad (Genesis 6-button) must fit that canvas and clear
        // the game frame — the editor never scrolls, so its
        // content has nowhere to hide.
        val canvasW = 923
        val canvasH = 215
        val pad = ControllerPad.GENESIS_SIX
        val frame = gameFrameRect(canvasW, canvasH, 320, 224, true)
        for (p in controllerButtonRects(canvasW, canvasH, pad, 56, 12, 8)) {
            assertFalse("control ${p.id} ${p.rect} overlaps game frame $frame", p.rect.overlaps(frame))
            assertTrue(
                "control ${p.id} ${p.rect} off the editor canvas",
                p.rect.left >= 0 && p.rect.top >= 0 &&
                    p.rect.right <= canvasW && p.rect.bottom <= canvasH,
            )
        }
    }

    @Test
    fun frameRectMatchesOnDrawMath() {
        // Pillarboxed, centred: integer scale 4 on 320x224.
        val frame = gameFrameRect(viewW, viewH, 320, 224, true)
        assertEquals(1280, frame.right - frame.left)
        assertEquals(896, frame.bottom - frame.top)
        assertEquals((viewW - 1280) / 2, frame.left)
        assertEquals((viewH - 896) / 2, frame.top)
    }
}
