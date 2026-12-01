package app.arcadia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Overlay editor model (Phase 3): move / resize / opacity per
 * console. The clamps exist so no position can push a button
 * onto the game picture or off the screen at the audit geometry
 * (2424x1080, density 2.625) — the worst corners are proved
 * here, against the same frame math GameView.onDraw uses.
 */
class OverlayLayoutTest {

    private val viewW = 2424
    private val viewH = 1080
    private val density = 2.625f

    @Test
    fun parseRoundTrip() {
        val layout = OverlayLayout(16, -24, -40, 8, 1.1f, 0.8f)
        assertEquals(layout, OverlayLayout.parse(layout.serialize()))
    }

    @Test
    fun malformedInputIsTheDefaultNeverACrash() {
        for (raw in listOf(null, "", "nonsense", "1,2,3", "1,2,3,4,5,6,7", "a,b,c,d,e,f")) {
            assertEquals(OverlayLayout.DEFAULT, OverlayLayout.parse(raw))
        }
    }

    @Test
    fun clampingHoldsEveryRange() {
        val wild = OverlayLayout(500, -500, -500, 500, 3f, 5f).clamped()
        assertEquals(OverlayLayout.DPAD_DX_MAX, wild.dpadDxDp)
        assertEquals(OverlayLayout.DY_MIN, wild.dpadDyDp)
        assertEquals(OverlayLayout.ACTION_DX_MIN, wild.actionDxDp)
        assertEquals(OverlayLayout.DY_MAX, wild.actionDyDp)
        assertEquals(OverlayLayout.SCALE_MAX, wild.scale, 0f)
        assertEquals(OverlayLayout.OPACITY_MAX, wild.opacity, 0f)
        val low = OverlayLayout(-500, 500, 500, -500, 0f, 0f).clamped()
        assertEquals(OverlayLayout.DPAD_DX_MIN, low.dpadDxDp)
        assertEquals(OverlayLayout.DY_MAX, low.dpadDyDp)
        assertEquals(OverlayLayout.ACTION_DX_MAX, low.actionDxDp)
        assertEquals(OverlayLayout.DY_MIN, low.actionDyDp)
        assertEquals(OverlayLayout.SCALE_MIN, low.scale, 0f)
        assertEquals(OverlayLayout.OPACITY_MIN, low.opacity, 0f)
    }

    @Test
    fun defaultLayoutMatchesUneditedRects() {
        val base = overlayButtonRects(viewW, viewH, 147, 32, 21, 4, false)
        val edited = editedOverlayRects(viewW, viewH, OverlayLayout.DEFAULT, 4, false, density)
        assertEquals(base, edited)
    }

    private fun assertWorstCornersClear(actionCount: Int, sixButton: Boolean) {
        // The Sonic 2 frame at integer scale 4: x 572–1851.
        // Proof scope is the integer-scaled reference image
        // (see OverlayLayout): with integer scaling off the
        // picture draws wider and the extreme editor corners
        // can touch its edge, though the buttons stay on screen.
        val frame = gameFrameRect(viewW, viewH, 320, 224, true)
        val corners = listOf(
            // D-pad hard right + down, buttons hard left + down,
            // largest scale — the tightest corner in each axis.
            OverlayLayout(
                dpadDxDp = OverlayLayout.DPAD_DX_MAX,
                dpadDyDp = OverlayLayout.DY_MAX,
                actionDxDp = OverlayLayout.ACTION_DX_MIN,
                actionDyDp = OverlayLayout.DY_MAX,
                scale = OverlayLayout.SCALE_MAX,
                opacity = 1f,
            ),
            OverlayLayout(
                dpadDxDp = OverlayLayout.DPAD_DX_MIN,
                dpadDyDp = OverlayLayout.DY_MIN,
                actionDxDp = OverlayLayout.ACTION_DX_MAX,
                actionDyDp = OverlayLayout.DY_MIN,
                scale = OverlayLayout.SCALE_MAX,
                opacity = 1f,
            ),
            OverlayLayout(
                dpadDxDp = OverlayLayout.DPAD_DX_MAX,
                dpadDyDp = OverlayLayout.DY_MIN,
                actionDxDp = OverlayLayout.ACTION_DX_MIN,
                actionDyDp = OverlayLayout.DY_MIN,
                scale = OverlayLayout.SCALE_MIN,
                opacity = 1f,
            ),
        )
        for (layout in corners) {
            val rects = editedOverlayRects(viewW, viewH, layout, actionCount, sixButton, density)
            for (b in rects) {
                assertFalse("button $b overlaps game frame $frame (layout $layout)", b.overlaps(frame))
                assertTrue("button $b off screen (layout $layout)", b.left >= 0 && b.top >= 0 && b.right <= viewW && b.bottom <= viewH)
            }
        }
    }

    @Test
    fun worstCornersClearThePicture() {
        assertWorstCornersClear(4, false)
        assertWorstCornersClear(3, false)
    }

    @Test
    fun worstCornersClearThePictureSixButton() {
        assertWorstCornersClear(4, true)
    }
}
