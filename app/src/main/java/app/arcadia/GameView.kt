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

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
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
