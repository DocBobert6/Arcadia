package app.arcadia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Overlay geometry tests (v0.2.2): no touch-overlay button may
 * overlap the game picture. Pure Kotlin, no Android — the rects
 * come from the same math GameView.onDraw uses.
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

    private fun assertClearOfPicture(
        frameW: Int, frameH: Int, integerScaling: Boolean, actionCount: Int,
    ) {
        val frame = gameFrameRect(viewW, viewH, frameW, frameH, integerScaling)
        val buttons = overlayButtonRects(viewW, viewH, buttonPx, padPx, gapPx, actionCount)
        for (b in buttons) {
            assertFalse("button $b overlaps game frame $frame", b.overlaps(frame))
            // Every button is also fully on screen.
            assertTrue(b.left >= 0 && b.top >= 0 && b.right <= viewW && b.bottom <= viewH)
        }
    }

    @Test
    fun auditFrameSonic2IntegerScale4() {
        // The audit's measured frame: x 572–1851, y 92–987.
        val frame = gameFrameRect(viewW, viewH, 320, 224, true)
        assertEquals(OverlayRect(572, 92, 1852, 988), frame)
        assertClearOfPicture(320, 224, true, 4)
    }

    @Test
    fun sixButtonPadClearsThePicture() {
        // Phase 3: the Genesis / Sega CD 6-button pad adds a
        // second column (X, Y, Z, Mode) left of the main column,
        // on the same four rows. The right pillar is 572px wide,
        // so the second column still clears the frame — in
        // integer and fractional fit alike.
        val frame = gameFrameRect(viewW, viewH, 320, 224, true)
        val buttons = overlayButtonRects(viewW, viewH, buttonPx, padPx, gapPx, 4, true)
        assertEquals(12, buttons.size)
        for (b in buttons) {
            assertFalse("button $b overlaps game frame $frame", b.overlaps(frame))
            assertTrue(b.left >= 0 && b.top >= 0 && b.right <= viewW && b.bottom <= viewH)
        }
        val frameFrac = gameFrameRect(viewW, viewH, 320, 224, false)
        for (b in buttons) {
            assertFalse("button $b overlaps fractional frame $frameFrac", b.overlaps(frameFrac))
        }
    }

    @Test
    fun sixButtonSecondColumnSitsOnTheSameRows() {
        val main = overlayButtonRects(viewW, viewH, buttonPx, padPx, gapPx, 4, false)
        val six = overlayButtonRects(viewW, viewH, buttonPx, padPx, gapPx, 4, true)
        // First 8 rects identical (D-pad + main column); the
        // second column is the last 4, same tops, one button +
        // gap left of the main column.
        assertEquals(main, six.subList(0, 8))
        for (i in 0 until 4) {
            assertEquals(main[4 + i].top, six[8 + i].top)
            assertEquals(main[4 + i].bottom, six[8 + i].bottom)
            assertEquals(main[4 + i].left - buttonPx - gapPx, six[8 + i].left)
        }
    }

    @Test
    fun masterSystemAndGameGearFrames() {
        assertClearOfPicture(256, 224, true, 3) // SMS 256x224, 2-button
        assertClearOfPicture(160, 144, true, 3) // Game Gear 160x144
        assertClearOfPicture(256, 192, true, 3) // SG-1000 256x192
    }

    @Test
    fun integerScalingOffFractionalFit() {
        // Fractional fit draws wider (1542 px for Sonic 2), so the
        // pillars shrink — the buttons must still clear the frame.
        val frame = gameFrameRect(viewW, viewH, 320, 224, false)
        assertEquals(1542, frame.right - frame.left)
        assertClearOfPicture(320, 224, false, 4)
        assertClearOfPicture(256, 224, false, 3)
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
