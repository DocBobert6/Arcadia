package app.arcadia

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View

/**
 * Draws the core's frame buffer with integer scaling, pillarboxed in
 * the landscape frame: scale = largest whole number that fits, never
 * below 1, centred on black. The game image is never tinted.
 */
class GameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private var bitmap: Bitmap? = null
    private var frameW = 0
    private var frameH = 0
    private val paint = Paint().apply { isFilterBitmap = false }
    private val src = Rect()
    private val dst = Rect()

    /** v0.1.7 draw proof: onDraw call count, reported to the
     *  diagnostics capture with the view's measured size. */
    private var draws = 0

    /**
     * Integer scaling (Phase 2 setting, on by default): scale =
     * the largest whole number that fits, pillarboxed. Off =
     * smooth fractional fit to the frame instead.
     */
    var integerScaling: Boolean = true

    @Synchronized
    fun setFrame(pixels: IntArray, w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        if (bitmap == null || frameW != w || frameH != h) {
            bitmap?.recycle()
            bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            frameW = w
            frameH = h
        }
        bitmap!!.setPixels(pixels, 0, w, 0, 0, w, h)
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {        super.onDraw(canvas)
        // v0.1.7: draw proof for the diagnostics capture — the
        // count and size land in the report header, and the first
        // draw logs once. Volatile writes only; no work per draw
        // beyond the counter.
        draws++
        DiagnosticsCapture.noteDraw(width, height, draws)
        canvas.drawColor(Color.BLACK)
        val bmp = bitmap ?: return
        if (frameW == 0 || frameH == 0) return
        val vw = width
        val vh = height
        if (vw == 0 || vh == 0) return
        var scale = minOf(vw / frameW, vh / frameH)
        if (scale < 1) scale = 1
        val dw: Int
        val dh: Int
        if (integerScaling) {
            dw = frameW * scale
            dh = frameH * scale
        } else {
            val fit = minOf(vw.toFloat() / frameW, vh.toFloat() / frameH)
            dw = (frameW * fit).toInt()
            dh = (frameH * fit).toInt()
        }
        val left = (vw - dw) / 2
        val top = (vh - dh) / 2
        src.set(0, 0, frameW, frameH)
        dst.set(left, top, left + dw, top + dh)
        canvas.drawBitmap(bmp, src, dst, paint)
    }
}

/**
 * Pure overlay geometry (v0.2.2) — the same frame math as
 * [GameView.onDraw], plus the touch-overlay button rects, so a
 * plain unit test can prove no button ever overlaps the game
 * picture. The audit measured the B button ~227 px onto the
 * picture's bottom-right corner (frame x 572–1851, y 92–987 at
 * 2424x1080, integer scale 4); the overlay now lives in the
 * black pillars only: the D-pad bottom-left, the action buttons
 * in a vertical column bottom-right. All sizes are pixels; the
 * caller converts from dp at the device density.
 */
data class OverlayRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    fun overlaps(other: OverlayRect): Boolean =
        left < other.right && other.left < right &&
            top < other.bottom && other.top < bottom
}

/** The game picture's rect inside a view, exactly as onDraw draws it. */
fun gameFrameRect(
    viewW: Int, viewH: Int, frameW: Int, frameH: Int, integerScaling: Boolean,
): OverlayRect {
    if (viewW <= 0 || viewH <= 0 || frameW <= 0 || frameH <= 0) {
        return OverlayRect(0, 0, 0, 0)
    }
    var scale = minOf(viewW / frameW, viewH / frameH)
    if (scale < 1) scale = 1
    val dw: Int
    val dh: Int
    if (integerScaling) {
        dw = frameW * scale
        dh = frameH * scale
    } else {
        val fit = minOf(viewW.toFloat() / frameW, viewH.toFloat() / frameH)
        dw = (frameW * fit).toInt()
        dh = (frameH * fit).toInt()
    }
    val left = (viewW - dw) / 2
    val top = (viewH - dh) / 2
    return OverlayRect(left, top, left + dw, top + dh)
}

/**
 * Every overlay button's rect for one frame: the D-pad (up,
 * left, right, down) bottom-left, then the action buttons in a
 * vertical column bottom-right. [actionCount] is 4 for Genesis /
 * Sega CD (B, C, A, Start) and 3 for the 2-button systems
 * (1, 2, Start). [buttonPx], [padPx] and [gapPx] are the
 * button size, edge padding and inter-button gap in pixels.
 */
fun overlayButtonRects(
    viewW: Int, viewH: Int,
    buttonPx: Int, padPx: Int, gapPx: Int, actionCount: Int,
): List<OverlayRect> {
    val out = ArrayList<OverlayRect>()
    // D-pad: three rows, bottom-left. Width is two buttons + gap.
    val dpadW = 2 * buttonPx + gapPx
    val dpadH = 3 * buttonPx + 2 * gapPx
    val dpadTop = viewH - padPx - dpadH
    val midX = padPx + (dpadW - buttonPx) / 2
    // Up (centred over the middle column), then left / right, then down.
    out += OverlayRect(midX, dpadTop, midX + buttonPx, dpadTop + buttonPx)
    out += OverlayRect(padPx, dpadTop + buttonPx + gapPx, padPx + buttonPx, dpadTop + 2 * buttonPx + gapPx)
    out += OverlayRect(
        padPx + buttonPx + gapPx, dpadTop + buttonPx + gapPx,
        padPx + 2 * buttonPx + gapPx, dpadTop + 2 * buttonPx + gapPx,
    )
    out += OverlayRect(midX, dpadTop + 2 * (buttonPx + gapPx), midX + buttonPx, dpadTop + 3 * buttonPx + 2 * gapPx)
    // Action buttons: a vertical column, bottom-right.
    val colH = actionCount * buttonPx + (actionCount - 1) * gapPx
    val colTop = viewH - padPx - colH
    val colLeft = viewW - padPx - buttonPx
    for (i in 0 until actionCount) {
        val top = colTop + i * (buttonPx + gapPx)
        out += OverlayRect(colLeft, top, colLeft + buttonPx, top + buttonPx)
    }
    return out
}
