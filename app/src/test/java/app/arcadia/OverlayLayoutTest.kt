package app.arcadia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Overlay editor model (Phase 3, v0.3.1): free drag of every
 * control, resize / opacity, per console (with a per-game
 * override). The clamps exist so no position can push a button
 * onto the game picture or off the screen at the audit geometry
 * (2424x1080, density 2.625) — the worst corners are proved
 * here, against the same frame math GameView.onDraw uses. The
 * TOTAL offset (cluster + a control's own free drag) is what
 * the clamps bound, so free drag cannot escape the proof.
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
    fun parseRoundTripWithPerControlOffsets() {
        val layout = OverlayLayout(0, 0, 0, 0, 1.0f, 1.0f)
            .withControlOffset("b", 12, -8)
            .withControlOffset("dpad", -4, 0)
        assertEquals(layout, OverlayLayout.parse(layout.serialize()))
        assertEquals(ControlOffset(12, -8), layout.controlOffset("b"))
        assertEquals(ControlOffset(-4, 0), layout.controlOffset("dpad"))
        assertEquals(ControlOffset(), layout.controlOffset("a"))
    }

    @Test
    fun oldSixFieldFormStillParses() {
        // v0.3.0 stored layouts have no per-control section.
        val layout = OverlayLayout.parse("16,-24,-40,8,1.1,0.8")
        assertEquals(OverlayLayout(16, -24, -40, 8, 1.1f, 0.8f), layout)
        assertTrue(layout.controls.isEmpty())
    }

    @Test
    fun malformedInputIsTheDefaultNeverACrash() {
        for (raw in listOf(null, "", "nonsense", "1,2,3", "1,2,3,4,5,6,7", "a,b,c,d,e,f")) {
            assertEquals(OverlayLayout.DEFAULT, OverlayLayout.parse(raw))
        }
    }

    @Test
    fun malformedControlEntriesAreDroppedNotFatal() {
        val layout = OverlayLayout.parse("0,0,0,0,1.0,1.0;b=12,-8;broken;a=1,2,3;x=notanum,4")
        assertEquals(ControlOffset(12, -8), layout.controlOffset("b"))
        assertEquals(ControlOffset(), layout.controlOffset("a"))
        assertEquals(ControlOffset(), layout.controlOffset("x"))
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
    fun totalOffsetNeverExceedsTheProvedRanges() {
        // Cluster at its max AND the control dragged to its max:
        // the total is still the max, never beyond it.
        val layout = OverlayLayout(
            dpadDxDp = OverlayLayout.DPAD_DX_MAX,
            actionDxDp = OverlayLayout.ACTION_DX_MIN,
            dpadDyDp = OverlayLayout.DY_MAX,
            actionDyDp = OverlayLayout.DY_MIN,
        )
            .withControlOffset("dpad", 500, 500)
            .withControlOffset("b", -500, -500)
        assertEquals(
            ControlOffset(OverlayLayout.DPAD_DX_MAX, OverlayLayout.DY_MAX),
            layout.totalOffset("dpad"),
        )
        assertEquals(
            ControlOffset(OverlayLayout.ACTION_DX_MIN, OverlayLayout.DY_MIN),
            layout.totalOffset("b"),
        )
        // A control dragged back to zero disappears from the map.
        val cleared = layout.withControlOffset("b", 0, 0)
        assertFalse("b" in cleared.controls)
    }

    @Test
    fun genesisPadNarrowsTheLeftwardRange() {
        // The 3-wide Genesis rows drag -20dp left, not -60dp.
        val pad = ControllerPad.GENESIS_SIX
        val layout = OverlayLayout(actionDxDp = -500).clamped(pad)
        assertEquals(-20, layout.actionDxDp)
        assertEquals(
            ControlOffset(-20, 0),
            OverlayLayout(actionDxDp = -60)
                .withControlOffset("b", -60, 0, pad)
                .totalOffset("b", pad),
        )
        // The 2-button consoles keep the full range.
        val sms = OverlayLayout(actionDxDp = -500).clamped(ControllerPad.MASTER_SYSTEM)
        assertEquals(OverlayLayout.ACTION_DX_MIN, sms.actionDxDp)
    }

    @Test
    fun defaultLayoutMatchesUneditedRects() {
        for (pad in listOf(
            ControllerPad.GENESIS_SIX,
            ControllerPad.GENESIS_THREE,
            ControllerPad.MASTER_SYSTEM,
            ControllerPad.GAME_GEAR,
            ControllerPad.SG1000,
        )) {
            val base = controllerButtonRects(viewW, viewH, pad, 147, 32, 21)
            val edited = editedOverlayRects(viewW, viewH, OverlayLayout.DEFAULT, pad, density)
            assertEquals(base, edited)
        }
    }

    private fun assertWorstCornersClear(pad: ControllerPad, frameW: Int, frameH: Int) {
        // The Sonic 2 frame at integer scale 4: x 572–1851.
        // Proof scope is the integer-scaled reference image
        // (see OverlayLayout): with integer scaling off the
        // picture draws wider and the extreme editor corners
        // can touch its edge, though the buttons stay on screen.
        val frame = gameFrameRect(viewW, viewH, frameW, frameH, true)
        val corners = listOf(
            // D-pad hard right + down, buttons hard left + down,
            // largest scale — the tightest corner in each axis.
            OverlayLayout(
                dpadDxDp = OverlayLayout.DPAD_DX_MAX,
                dpadDyDp = OverlayLayout.DY_MAX,
                actionDxDp = pad.actionDxMinDp,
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
                actionDxDp = pad.actionDxMinDp,
                actionDyDp = OverlayLayout.DY_MIN,
                scale = OverlayLayout.SCALE_MIN,
                opacity = 1f,
            ),
        )
        for (layout in corners) {
            // Free drag on top of the cluster extremes: every
            // control pushed to its own extreme too. The totals
            // clamp to the cluster ranges, so these rects must
            // still clear — the proof covers free drag, not just
            // the old cluster move.
            var dragged = layout
            for (id in pad.controlIds()) {
                dragged = dragged.withControlOffset(id, 500, 500, pad)
            }
            val rects = editedOverlayRects(viewW, viewH, dragged, pad, density)
            for (p in rects) {
                val b = p.rect
                assertFalse("control ${p.id} $b overlaps game frame $frame (layout $dragged)", b.overlaps(frame))
                assertTrue("control ${p.id} $b off screen (layout $dragged)", b.left >= 0 && b.top >= 0 && b.right <= viewW && b.bottom <= viewH)
            }
        }
    }

    @Test
    fun worstCornersClearThePicture() {
        assertWorstCornersClear(ControllerPad.GENESIS_SIX, 320, 224)
        assertWorstCornersClear(ControllerPad.GENESIS_THREE, 320, 224)
        assertWorstCornersClear(ControllerPad.MASTER_SYSTEM, 256, 224)
        assertWorstCornersClear(ControllerPad.GAME_GEAR, 160, 144)
        assertWorstCornersClear(ControllerPad.SG1000, 256, 192)
    }
}
