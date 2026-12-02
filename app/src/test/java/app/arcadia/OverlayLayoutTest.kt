package app.arcadia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Overlay editor model (Phase 3, v0.3.1): free drag of every
 * control, resize / opacity, per console (with a per-game
 * override). v0.3.3 (D-5): buttons may go anywhere, even over
 * the game picture — the clamps exist only so no position can
 * push a button off the screen at the audit geometry
 * (2424x1080, density 2.625). The worst corners are proved
 * here, against the same frame math GameView.onDraw uses. The
 * TOTAL offset (cluster + a control's own free drag) is what
 * the clamps bound, so free drag cannot escape the proof.
 * v0.3.3 (D-9): opacity is whole-layout only — the
 * per-control opacity overrides are gone.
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
    fun parseRoundTripWithPerControlSizes() {
        val layout = OverlayLayout(0, 0, 0, 0, 1.0f, 1.0f)
            .withControlOffset("b", 12, -8)
            .withControlSize("b", 1.1f)
            .withControlSize("a", 0.9f)
        assertEquals(layout, OverlayLayout.parse(layout.serialize()))
        assertEquals(1.1f, layout.controlSizeFactor("b"), 0f)
        assertEquals(0.9f, layout.controlSizeFactor("a"), 0f)
        assertEquals(1.0f, layout.controlSizeFactor("c"), 0f)
    }

    @Test
    fun oldPerControlOpacityEntriesAreIgnoredNotFatal() {
        // v0.3.3 (D-9): a layout stored with "op:" entries
        // parses fine — the entries are dropped, and a
        // re-serialise never writes them back.
        val layout = OverlayLayout.parse(
            "0,0,0,0,1.0,0.8;b=12,-8;op:c=0.6;op:a=0.4",
        )
        assertEquals(ControlOffset(12, -8), layout.controlOffset("b"))
        assertEquals(0.8f, layout.opacity, 0f)
        assertFalse(layout.serialize().contains("op:"))
    }

    @Test
    fun perControlSizeCombinedStaysInTheProvedRange() {
        // The COMBINED size (global scale × the control's own
        // multiplier) never leaves [SCALE_MIN, SCALE_MAX], so a
        // per-control resize can never push a button onto the
        // picture or off the screen.
        val big = OverlayLayout(scale = 1.15f).withControlSize("b", 1.15f)
        assertEquals(1.0f, big.controlSizeFactor("b"), 0f)
        val small = OverlayLayout(scale = 0.75f).withControlSize("b", 0.5f)
        assertEquals(1.0f, small.controlSizeFactor("b"), 0f)
        val mid = OverlayLayout(scale = 1.0f).withControlSize("b", 1.15f)
        assertEquals(1.15f, mid.controlSizeFactor("b"), 0f)
        // The multiplier itself never exceeds SIZE_FACTOR_MAX,
        // even where the combined range would allow more —
        // neighbours keep their gap at the extremes.
        val capped = OverlayLayout(scale = 0.75f).withControlSize("b", 3f)
        assertEquals(OverlayLayout.SIZE_FACTOR_MAX, capped.controlSizeFactor("b"), 0f)
        // A 1.0 multiplier stores nothing.
        val cleared = mid.withControlSize("b", 1.0f)
        assertFalse("b" in cleared.sizes)
    }

    @Test
    fun opacityClampsToZeroAtTheFloor() {
        // v0.3.3 (D-9): the floor is 0 — invisible AND
        // untouchable at 0 (Atomic's rule).
        assertEquals(0.0f, OverlayLayout.OPACITY_MIN, 0f)
        val low = OverlayLayout(opacity = -1f).clamped()
        assertEquals(OverlayLayout.OPACITY_MIN, low.opacity, 0f)
        val wild = OverlayLayout(opacity = 5f).clamped()
        assertEquals(OverlayLayout.OPACITY_MAX, wild.opacity, 0f)
    }

    @Test
    fun malformedSizeEntriesAreDroppedNotFatal() {
        val layout = OverlayLayout.parse(
            "0,0,0,0,1.0,1.0;b=12,-8;sz:b=1.1;sz:x=notanum;sz:=2.0",
        )
        assertEquals(ControlOffset(12, -8), layout.controlOffset("b"))
        assertEquals(1.1f, layout.controlSizeFactor("b"), 0f)
        assertEquals(1.0f, layout.controlSizeFactor("x"), 0f)
    }

    @Test
    fun withControlOffsetsMovesSeveralAtOnce() {
        // A group / pair drag: every selected control shifts
        // by the same drag, each clamped on its own.
        val layout = OverlayLayout()
            .withControlOffsets(
                mapOf("a" to ControlOffset(10, -10), "b" to ControlOffset(10, -10)),
            )
        assertEquals(ControlOffset(10, -10), layout.controlOffset("a"))
        assertEquals(ControlOffset(10, -10), layout.controlOffset("b"))
        assertEquals(ControlOffset(), layout.controlOffset("c"))
        // Moving the group back to zero drops both entries.
        val cleared = layout.withControlOffsets(
            mapOf("a" to ControlOffset(), "b" to ControlOffset()),
        )
        assertTrue(cleared.controls.isEmpty())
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
        val wild = OverlayLayout(900, -500, -900, 500, 3f, 5f).clamped()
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
    fun genesisRowsShareTheFullLeftwardRange() {
        // v0.3.3 (D-5): the old Genesis -20dp narrowing is
        // gone with the picture clamps — every pad drags the
        // same full range, left to the screen edge.
        val pad = ControllerPad.GENESIS_SIX
        val layout = OverlayLayout(actionDxDp = -900).clamped(pad)
        assertEquals(OverlayLayout.ACTION_DX_MIN, layout.actionDxDp)
        assertEquals(
            ControlOffset(OverlayLayout.ACTION_DX_MIN, 0),
            OverlayLayout(actionDxDp = -60)
                .withControlOffset("b", -900, 0, pad)
                .totalOffset("b", pad),
        )
        val sms = OverlayLayout(actionDxDp = -900).clamped(ControllerPad.MASTER_SYSTEM)
        assertEquals(OverlayLayout.ACTION_DX_MIN, sms.actionDxDp)
    }

    @Test
    fun snap8dpRoundsToTheGrid() {
        assertEquals(0, snap8dp(0))
        assertEquals(8, snap8dp(7))
        assertEquals(8, snap8dp(9))
        assertEquals(-8, snap8dp(-7))
        assertEquals(16, snap8dp(12))
        assertEquals(-16, snap8dp(-12))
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

    private fun assertWorstCornersStayOnScreen(pad: ControllerPad) {
        // v0.3.3 (D-5): buttons may sit over the picture, so
        // the proof is on-screen only — every control fully
        // inside the view at every corner, at both scale
        // extremes, with wild per-control drags and sizes.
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
            // Free drag on top of the cluster extremes: every
            // control pushed to its own extreme too. The totals
            // clamp to the cluster ranges, so these rects must
            // still stay on screen — the proof covers free drag,
            // not just the old cluster move.
            var dragged = layout
            for (id in pad.controlIds()) {
                dragged = dragged.withControlOffset(id, 500, 500, pad)
                // Wild per-control sizes too: the combined size
                // clamps to the proved range, and the renderer
                // caps growth at what fits, so a group / pair
                // resize at the extremes still stays on screen.
                dragged = dragged.withControlSize(id, 3f, pad)
            }
            val rects = editedOverlayRects(viewW, viewH, dragged, pad, density)
            for (p in rects) {
                val b = p.rect
                assertTrue("control ${p.id} $b off screen (layout $dragged)", b.left >= 0 && b.top >= 0 && b.right <= viewW && b.bottom <= viewH)
            }
        }
    }

    @Test
    fun worstCornersStayOnScreen() {
        assertWorstCornersStayOnScreen(ControllerPad.GENESIS_SIX)
        assertWorstCornersStayOnScreen(ControllerPad.GENESIS_THREE)
        assertWorstCornersStayOnScreen(ControllerPad.MASTER_SYSTEM)
        assertWorstCornersStayOnScreen(ControllerPad.GAME_GEAR)
        assertWorstCornersStayOnScreen(ControllerPad.SG1000)
    }

    @Test
    fun aButtonMaySitOverThePicture() {
        // D-5, proved directly: dragging B onto the Sonic 2
        // frame is allowed now — the rect overlaps the frame
        // and still stays on screen.
        val frame = gameFrameRect(viewW, viewH, 320, 224, true)
        val layout = OverlayLayout().withControlOffset("b", -500, 0, ControllerPad.GENESIS_SIX)
        val rects = editedOverlayRects(
            viewW, viewH, layout, ControllerPad.GENESIS_SIX, density,
        )
        val b = rects.first { it.id == "b" }.rect
        assertTrue("B $b should overlap the frame $frame now", b.overlaps(frame))
        assertTrue("B $b off screen", b.left >= 0 && b.top >= 0 && b.right <= viewW && b.bottom <= viewH)
    }
}
