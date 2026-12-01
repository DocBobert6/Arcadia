package app.arcadia

import kotlin.math.roundToInt

/**
 * The overlay editor (Phase 3, Settings → Controls → Overlay):
 * move / resize / opacity per console, like HowlingDog. One
 * layout per console, remembered separately.
 *
 * The clamps are not arbitrary: at the audit geometry
 * (2424x1080, density 2.625) the worst corner of every range
 * still keeps every button clear of the game picture and on
 * screen — [OverlayGeometryTest] proves the four corners, so
 * the editor cannot push a button onto the picture or off the
 * edge, whatever the user drags. The ranges were derived from
 * that geometry: the D-pad's right edge sits 225px left of the
 * frame at 56dp, and the 6-button pad's second column sits
 * 181px right of it at the largest scale (1.15x), so the D-pad
 * may move +64dp right and the columns -60dp left and still
 * clear. Proof scope: the integer-scaled reference image (the
 * default). With integer scaling off the picture draws wider
 * and the pillars shrink, so the extreme editor corners can
 * touch the picture's edge there — the buttons still stay
 * on screen, and the default layout clears in both modes.
 */
data class OverlayLayout(
    val dpadDxDp: Int = 0,
    val dpadDyDp: Int = 0,
    val actionDxDp: Int = 0,
    val actionDyDp: Int = 0,
    val scale: Float = 1.0f,
    val opacity: Float = 1.0f,
) {
    companion object {
        const val DPAD_DX_MIN = -12
        const val DPAD_DX_MAX = 64
        const val ACTION_DX_MIN = -60
        const val ACTION_DX_MAX = 12
        const val DY_MIN = -96
        const val DY_MAX = 8
        const val SCALE_MIN = 0.75f
        const val SCALE_MAX = 1.15f
        const val OPACITY_MIN = 0.30f
        const val OPACITY_MAX = 1.0f

        val DEFAULT = OverlayLayout()

        /** Defensive parse of the stored "dx,dy,ax,ay,scale,opacity"
         *  string: anything malformed is the default layout, never
         *  a crash and never a wild value. */
        fun parse(raw: String?): OverlayLayout {
            if (raw.isNullOrBlank()) return DEFAULT
            return try {
                val parts = raw.split(",")
                if (parts.size != 6) return DEFAULT
                OverlayLayout(
                    dpadDxDp = parts[0].trim().toInt(),
                    dpadDyDp = parts[1].trim().toInt(),
                    actionDxDp = parts[2].trim().toInt(),
                    actionDyDp = parts[3].trim().toInt(),
                    scale = parts[4].trim().toFloat(),
                    opacity = parts[5].trim().toFloat(),
                ).clamped()
            } catch (_: Exception) {
                DEFAULT
            }
        }
    }

    fun clamped(): OverlayLayout = copy(
        dpadDxDp = dpadDxDp.coerceIn(DPAD_DX_MIN, DPAD_DX_MAX),
        dpadDyDp = dpadDyDp.coerceIn(DY_MIN, DY_MAX),
        actionDxDp = actionDxDp.coerceIn(ACTION_DX_MIN, ACTION_DX_MAX),
        actionDyDp = actionDyDp.coerceIn(DY_MIN, DY_MAX),
        scale = scale.coerceIn(SCALE_MIN, SCALE_MAX),
        opacity = opacity.coerceIn(OPACITY_MIN, OPACITY_MAX),
    )

    fun serialize(): String =
        "$dpadDxDp,$dpadDyDp,$actionDxDp,$actionDyDp,$scale,$opacity"

    /** The on-screen button size for this layout (56dp base). */
    fun buttonSizeDp(): Float = 56f * scale
}

/**
 * Every overlay button's rect with a layout applied: the same
 * math as [overlayButtonRects], with the button size scaled and
 * the D-pad / action-column offsets applied. The first four
 * rects are always the D-pad (up, left, right, down); the rest
 * are the action column(s). [density] is the device density
 * (2.625 on the Pixel 10a).
 */
fun editedOverlayRects(
    viewW: Int, viewH: Int,
    layout: OverlayLayout,
    actionCount: Int,
    sixButton: Boolean,
    density: Float,
): List<OverlayRect> {
    val l = layout.clamped()
    val buttonPx = (l.buttonSizeDp() * density).roundToInt()
    val padPx = (12f * density).roundToInt()
    val gapPx = (8f * density).roundToInt()
    val base = overlayButtonRects(viewW, viewH, buttonPx, padPx, gapPx, actionCount, sixButton)
    val dxDpad = (l.dpadDxDp * density).roundToInt()
    val dyDpad = (l.dpadDyDp * density).roundToInt()
    val dxAction = (l.actionDxDp * density).roundToInt()
    val dyAction = (l.actionDyDp * density).roundToInt()
    return base.mapIndexed { i, r ->
        if (i < 4) {
            r.copy(
                left = r.left + dxDpad, right = r.right + dxDpad,
                top = r.top + dyDpad, bottom = r.bottom + dyDpad,
            )
        } else {
            r.copy(
                left = r.left + dxAction, right = r.right + dxAction,
                top = r.top + dyAction, bottom = r.bottom + dyAction,
            )
        }
    }
}
