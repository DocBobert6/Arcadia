package app.arcadia

import kotlin.math.roundToInt

/**
 * The overlay editor model (Phase 3, v0.3.1): free drag of every
 * control on the game page, plus resize (scale) and opacity, per
 * console — with a per-game override (see
 * AppSettings.effectiveOverlayLayout). The D-pad moves as one
 * cluster; each action button drags on its own.
 *
 * v0.3.3 (parity D-5): buttons can go ANYWHERE, even over the
 * game picture — the old "never cover the centre" clamps are
 * gone. The ranges below now bound only the SCREEN: at the
 * audit geometry (2424x1080, density 2.625) the worst corner
 * of every range still keeps every button fully on screen —
 * [OverlayLayoutTest] proves the four corners — whatever the
 * user drags, at either scale extreme. The ranges were derived
 * from that geometry: the D-pad's left edge sits at 12dp, so
 * it may move -12dp left; its right edge at scale 1.15 sits
 * 770dp from the right edge; the action clusters sit 12dp
 * from the right edge, so they may move +12dp right and
 * -730dp left (the widest cluster at the largest scale still
 * clears the left edge by 29px); the tallest top control
 * (Game Gear Start at scale 1.15) sits 216dp from the top,
 * so -200dp up still clears it; the bottom row sits 12dp
 * from the bottom edge, so +12dp down. The pad-aware ranges
 * are gone with the picture clamps — one range for every pad.
 * v0.3.3 (parity D-9): opacity is ONE whole-layout value,
 * 0–100 in steps of 5 (the editor's stepper); the per-control
 * opacity overrides are gone. At 0 the overlay is invisible
 * AND untouchable (Atomic's rule) — play skips the pad
 * entirely. Old stored layouts with "op:" entries still
 * parse: the entries are ignored, never a crash.
 * v0.3.1: per-control offsets are clamped so the TOTAL offset
 * (cluster + control) never exceeds those ranges — the same
 * proof covers free drag. Proof scope: the audit geometry.
 */
/**
 * Per-control free offsets (v0.3.1): the editor drags each
 * control on the game page, so every control id
 * ("dpad", "a", "b", "c", "x", "y", "z", "mode", "start", "1",
 * "2") carries its own dp offset on top of its cluster offset.
 * The D-pad moves as one cluster — it is one physical control.
 *
 * The TOTAL offset (cluster + control) is what the clamps
 * bound: a control offset may never push its control past
 * the range the worst-corner proof covers, so the proof in
 * [OverlayLayoutTest] still holds with per-control drag.
 */
data class ControlOffset(val dxDp: Int = 0, val dyDp: Int = 0)

/**
 * Per-control size (v0.3.2): the editor edits one control, a
 * pair, or a whole group (e.g. all the action buttons) — and
 * a selection's resize must apply to that selection only, not
 * to the whole overlay. So each control id may carry its own
 * size multiplier (1.0 = the layout's global scale). A stored
 * 1.0 size is dropped, so an untouched control stores
 * nothing. (Per-control opacity was removed in v0.3.3, D-9:
 * opacity is whole-layout only now.)
 *
 * The clamp keeps the COMBINED size (global scale × the
 * control's own multiplier) inside [SCALE_MIN, SCALE_MAX] —
 * the range the worst-corner proof covers — so a per-control
 * resize can never push a button off the screen, whatever
 * the global scale is. Staying ON SCREEN is the renderer's
 * job, not this clamp's: centre growth at the screen edge
 * needs the view bounds ([editedOverlayRects] caps the
 * factor at what fits), which this model does not know.
 */
data class OverlayLayout(
    val dpadDxDp: Int = 0,
    val dpadDyDp: Int = 0,
    val actionDxDp: Int = 0,
    val actionDyDp: Int = 0,
    val scale: Float = 1.0f,
    val opacity: Float = 1.0f,
    val controls: Map<String, ControlOffset> = emptyMap(),
    val sizes: Map<String, Float> = emptyMap(),
) {
    companion object {
        const val DPAD_DX_MIN = -12
        const val DPAD_DX_MAX = 770
        const val ACTION_DX_MIN = -730
        const val ACTION_DX_MAX = 12
        const val DY_MIN = -200
        const val DY_MAX = 12
        const val SCALE_MIN = 0.75f
        const val SCALE_MAX = 1.15f
        /** v0.3.3 (D-9): 0 — invisible AND untouchable at 0. */
        const val OPACITY_MIN = 0.0f
        const val OPACITY_MAX = 1.0f
        /**
         * The largest a single control's own size multiplier
         * may be. The combined-size clamp alone is not
         * enough: at a small global scale it would allow a
         * multiplier up to 1.53x, and two neighbouring buttons
         * grown that far eat their 8dp gap and overlap each
         * other (the v0.3.1 Y-over-B lesson — a row overlap
         * is a real bug, not a corner case). At 1.2x the
         * neighbours keep at least ~1px of gap at every
         * scale, in both axes, on every pad.
         */
        const val SIZE_FACTOR_MAX = 1.2f

        val DEFAULT = OverlayLayout()

        /** Defensive parse of the stored layout string. The
         *  v0.3.0 form is "dx,dy,ax,ay,scale,opacity"; v0.3.1
         *  appends per-control offsets as ";id=dx,dy" entries;
         *  v0.3.2 appends per-control sizes as ";sz:id=f".
         *  v0.3.3 drops per-control opacities (";op:id=f"
         *  entries are ignored when read, never written).
         *  Anything malformed is the default layout, never a
         *  crash and never a wild value; a malformed entry is
         *  dropped and the rest still parse. */
        fun parse(raw: String?): OverlayLayout {
            if (raw.isNullOrBlank()) return DEFAULT
            return try {
                val segments = raw.split(";")
                val parts = segments[0].split(",")
                if (parts.size != 6) return DEFAULT
                val controls = LinkedHashMap<String, ControlOffset>()
                val sizes = LinkedHashMap<String, Float>()
                for (seg in segments.drop(1)) {
                    val kv = seg.split("=")
                    if (kv.size != 2) continue
                    val key = kv[0].trim()
                    val value = kv[1].trim()
                    when {
                        key.startsWith("sz:") -> {
                            val id = key.removePrefix("sz:").trim()
                            val f = value.toFloatOrNull() ?: continue
                            if (id.isNotEmpty()) sizes[id] = f
                        }
                        key.startsWith("op:") -> {
                            // v0.3.3: per-control opacity is
                            // gone — an old stored entry is
                            // ignored, never a crash.
                            continue
                        }
                        else -> {
                            val id = key
                            val xy = value.split(",")
                            if (id.isEmpty() || xy.size != 2) continue
                            val dx = xy[0].trim().toIntOrNull() ?: continue
                            val dy = xy[1].trim().toIntOrNull() ?: continue
                            controls[id] = ControlOffset(dx, dy)
                        }
                    }
                }
                OverlayLayout(
                    dpadDxDp = parts[0].trim().toInt(),
                    dpadDyDp = parts[1].trim().toInt(),
                    actionDxDp = parts[2].trim().toInt(),
                    actionDyDp = parts[3].trim().toInt(),
                    scale = parts[4].trim().toFloat(),
                    opacity = parts[5].trim().toFloat(),
                    controls = controls,
                    sizes = sizes,
                ).clamped()
            } catch (_: Exception) {
                DEFAULT
            }
        }
    }

    /** The stored offset for one control id (0,0 when unmoved). */
    fun controlOffset(id: String): ControlOffset = controls[id] ?: ControlOffset()

    /**
     * The TOTAL offset a control is drawn at: its cluster
     * offset plus its own free offset, each axis clamped to
     * the range the worst-corner proof covers — the D-pad
     * range for "dpad", the action range for every button.
     * v0.3.3 (D-5): one range for every pad — the old
     * Genesis narrowing is gone with the picture clamps.
     * [pad] is kept so call sites need no change; it no
     * longer narrows anything.
     */
    fun totalOffset(id: String, pad: ControllerPad? = null): ControlOffset {
        // [pad] is kept so call sites need no change; it no
        // longer narrows anything.
        val own = controlOffset(id)
        return if (id == "dpad") {
            ControlOffset(
                (dpadDxDp + own.dxDp).coerceIn(DPAD_DX_MIN, DPAD_DX_MAX),
                (dpadDyDp + own.dyDp).coerceIn(DY_MIN, DY_MAX),
            )
        } else {
            ControlOffset(
                (actionDxDp + own.dxDp).coerceIn(ACTION_DX_MIN, ACTION_DX_MAX),
                (actionDyDp + own.dyDp).coerceIn(DY_MIN, DY_MAX),
            )
        }
    }

    /** A copy with one control moved by [dxDp]/[dyDp] dp
     *  (absolute, not a delta), clamped so the total offset
     *  stays inside the proved ranges. */
    fun withControlOffset(
        id: String, dxDp: Int, dyDp: Int, pad: ControllerPad? = null,
    ): OverlayLayout {
        val next = controls.toMutableMap()
        if (dxDp == 0 && dyDp == 0) next.remove(id) else next[id] = ControlOffset(dxDp, dyDp)
        return copy(controls = next).clamped(pad)
    }

    /**
     * A copy with several controls moved at once (absolute
     * offsets), for a group / pair drag: every selected
     * control shifts by the same drag, each clamped on its
     * own so the totals stay inside the proved ranges.
     */
    fun withControlOffsets(
        offsets: Map<String, ControlOffset>, pad: ControllerPad? = null,
    ): OverlayLayout {
        val next = controls.toMutableMap()
        for ((id, o) in offsets) {
            if (o.dxDp == 0 && o.dyDp == 0) next.remove(id)
            else next[id] = o
        }
        return copy(controls = next).clamped(pad)
    }

    /** One control's own size multiplier (1.0 = no override). */
    fun controlSizeFactor(id: String): Float = sizes[id] ?: 1.0f

    /**
     * A copy with one control resized (absolute multiplier),
     * clamped so the COMBINED size (global scale × this
     * multiplier) stays inside the proved scale range.
     */
    fun withControlSize(
        id: String, factor: Float, pad: ControllerPad? = null,
    ): OverlayLayout = withControlSizes(mapOf(id to factor), pad)

    /** Several controls resized at once (absolute
     *  multipliers), for a group / pair resize: every
     *  selected control scales by its own stored factor —
     *  the editor passes start × drag, so the pair scales
     *  together and keeps its relative layout. */
    fun withControlSizes(
        factors: Map<String, Float>, pad: ControllerPad? = null,
    ): OverlayLayout {
        val next = sizes.toMutableMap()
        for ((id, f) in factors) {
            if (f == 1.0f) next.remove(id) else next[id] = f
        }
        return copy(sizes = next).clamped(pad)
    }

    fun clamped(pad: ControllerPad? = null): OverlayLayout {
        // [pad] is kept so call sites need no change; it no
        // longer narrows anything (D-5).
        val base = copy(
            dpadDxDp = dpadDxDp.coerceIn(DPAD_DX_MIN, DPAD_DX_MAX),
            dpadDyDp = dpadDyDp.coerceIn(DY_MIN, DY_MAX),
            actionDxDp = actionDxDp.coerceIn(ACTION_DX_MIN, ACTION_DX_MAX),
            actionDyDp = actionDyDp.coerceIn(DY_MIN, DY_MAX),
            scale = scale.coerceIn(SCALE_MIN, SCALE_MAX),
            opacity = opacity.coerceIn(OPACITY_MIN, OPACITY_MAX),
        )
        // Each control's own offset is clamped against its
        // cluster offset, so the TOTAL stays in range (see
        // totalOffset) — a wild per-control value can never
        // push a button past the proved corners.
        val fixed = LinkedHashMap<String, ControlOffset>()
        for ((id, own) in base.controls) {
            val total = base.totalOffset(id, pad)
            val clusterDx = if (id == "dpad") base.dpadDxDp else base.actionDxDp
            val clusterDy = if (id == "dpad") base.dpadDyDp else base.actionDyDp
            val dx = total.dxDp - clusterDx
            val dy = total.dyDp - clusterDy
            if (dx != 0 || dy != 0) fixed[id] = ControlOffset(dx, dy)
        }
        // Per-control sizes: the COMBINED size (global scale
        // × the control's own multiplier) stays inside the
        // proved scale range, so a wild per-control resize
        // can never push a button off the screen either —
        // and the multiplier itself never exceeds
        // SIZE_FACTOR_MAX, so two neighbouring buttons grown
        // to the extreme keep their gap (see the constant).
        // A 1.0 multiplier stores nothing.
        val fixedSizes = LinkedHashMap<String, Float>()
        for ((id, f) in base.sizes) {
            val combined = (base.scale * f).coerceIn(SCALE_MIN, SCALE_MAX)
            val kept = (combined / base.scale).coerceAtMost(SIZE_FACTOR_MAX)
            if (kept != 1.0f) fixedSizes[id] = kept
        }
        return base.copy(controls = fixed, sizes = fixedSizes)
    }

    fun serialize(): String {
        val base = "$dpadDxDp,$dpadDyDp,$actionDxDp,$actionDyDp,$scale,$opacity"
        val parts = ArrayList<String>()
        parts += base
        parts += controls.entries
            .sortedBy { it.key }
            .map { (id, o) -> "$id=${o.dxDp},${o.dyDp}" }
        parts += sizes.entries
            .sortedBy { it.key }
            .map { (id, f) -> "sz:$id=$f" }
        return parts.joinToString(";")
    }

    /** The on-screen button size for this layout (56dp base). */
    fun buttonSizeDp(): Float = 56f * scale
}

/**
 * One placed overlay control: its id ("dpad", "a", "b", "c",
 * "x", "y", "z", "mode", "start", "1", "2") and its pixel rect.
 * The in-game pad and the editor both place controls from this
 * one list, so what the editor shows is what play shows.
 */
data class PlacedControl(val id: String, val rect: OverlayRect)

/**
 * Every overlay control's rect with a layout applied: the pad's
 * default rects from [controllerButtonRects], with each control
 * shifted by its TOTAL offset (cluster + its own free drag) and
 * the button size scaled. [density] is the device density
 * (2.625 on the Pixel 10a).
 *
 * v0.3.2: each control also scales about its own centre by
 * its per-control size multiplier ([OverlayLayout.sizes]) —
 * a group / pair resize grows the selection together while
 * every centre stays where the pad puts it, so the relative
 * layout never moves. The combined size is clamped in
 * [OverlayLayout.clamped], so this can never push a button
 * off the screen — and the growth itself is capped at what
 * fits on screen: centre growth at the screen edge would
 * draw off-screen (the D-pad's bottom edge sits 11px from
 * the screen at DY_MAX, and 1.2x growth adds 24px below
 * it), so the factor binds at the edge and the stored size
 * is honoured wherever it fits. [OverlayLayoutTest] proves
 * the worst corners stay on screen with wild sizes applied.
 */
fun editedOverlayRects(
    viewW: Int, viewH: Int,
    layout: OverlayLayout,
    pad: ControllerPad,
    density: Float,
): List<PlacedControl> {
    val l = layout.clamped(pad)
    val buttonPx = (l.buttonSizeDp() * density).roundToInt()
    val padPx = (12f * density).roundToInt()
    val gapPx = (8f * density).roundToInt()
    val base = controllerButtonRects(viewW, viewH, pad, buttonPx, padPx, gapPx)
    return base.map { placed ->
        val total = l.totalOffset(placed.id, pad)
        val dx = (total.dxDp * density).roundToInt()
        val dy = (total.dyDp * density).roundToInt()
        val moved = placed.rect.copy(
            left = placed.rect.left + dx, right = placed.rect.right + dx,
            top = placed.rect.top + dy, bottom = placed.rect.bottom + dy,
        )
        val factor = l.controlSizeFactor(placed.id)
        if (factor == 1.0f) {
            placed.copy(rect = moved)
        } else {
            // Scale about the rect's own centre: the control
            // grows in place, its centre never moves. The
            // combined-size clamp alone cannot keep a grown
            // control on screen: at the outward extremes the
            // rect already sits on the screen edge (the D-pad
            // bottom 11px from it at DY_MAX, Mode's right edge
            // exactly on it at +12dp), so any centre growth
            // pushes past it. Cap the factor at what fits in
            // the view — the stored factor is untouched, so
            // the control grows to it wherever it fits and
            // only binds at the edge.
            val cx = (moved.left + moved.right) / 2f
            val cy = (moved.top + moved.bottom) / 2f
            val halfW = (moved.right - moved.left) / 2f
            val halfH = (moved.bottom - moved.top) / 2f
            val fit = minOf(
                factor,
                cx / halfW,
                (viewW - cx) / halfW,
                cy / halfH,
                (viewH - cy) / halfH,
            ).coerceAtLeast(1f)
            val hw = halfW * fit
            val hh = halfH * fit
            placed.copy(
                rect = moved.copy(
                    left = (cx - hw).roundToInt(),
                    right = (cx + hw).roundToInt(),
                    top = (cy - hh).roundToInt(),
                    bottom = (cy + hh).roundToInt(),
                ),
            )
        }
    }
}
