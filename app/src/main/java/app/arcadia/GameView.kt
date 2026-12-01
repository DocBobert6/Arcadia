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

    /**
     * CRT / LCD preset (Phase 3, per console, OFF by default).
     * Applied as an AGSL RenderEffect on API 33+; anything
     * older, or any shader failure, falls back to sharp pixels
     * — a cosmetic layer must never break play. The effect is
     * (re)applied when the view is laid out, because the shader
     * needs the view size and the integer scale factor
     * (uLinePx) to keep the mask and scanlines at native scale.
     */
    var crtPreset: CrtPreset = CrtPreset.OFF
        set(value) {
            field = value
            applyCrtEffect()
        }

    private fun applyCrtEffect() {
        if (android.os.Build.VERSION.SDK_INT < 33) return
        try {
            if (crtPreset == CrtPreset.OFF) {
                setRenderEffect(null)
                return
            }
            if (width == 0 || height == 0 || frameW == 0 || frameH == 0) return
            val params = CrtPresets.params(crtPreset)
            val shader = android.graphics.RuntimeShader(CrtShaderSource.SOURCE)
            // One emulated line in screen pixels: the scale
            // factor (integer when integer scaling is on,
            // fractional fit otherwise) — the mask and the
            // scanlines are calculated at native scale so they
            // cannot shimmer when the window resizes.
            val linePx = if (integerScaling) {
                minOf(width / frameW, height / frameH).coerceAtLeast(1).toFloat()
            } else {
                minOf(width.toFloat() / frameW, height.toFloat() / frameH)
            }
            shader.setFloatUniform("uSize", width.toFloat(), height.toFloat())
            shader.setFloatUniform("uLinePx", linePx)
            shader.setFloatUniform("uMask", params.mask.toFloat())
            shader.setFloatUniform("uScanline", params.scanline)
            shader.setFloatUniform("uBleed", params.bleed)
            shader.setFloatUniform("uCurve", params.curve)
            shader.setFloatUniform("uVignette", params.vignette)
            shader.setFloatUniform("uTint", params.tintR, params.tintG, params.tintB)
            shader.setFloatUniform("uContrast", params.contrast)
            shader.setFloatUniform("uNoise", params.noise)
            shader.setFloatUniform("uBanding", params.banding)
            setRenderEffect(
                android.graphics.RenderEffect.createRuntimeShaderEffect(
                    shader, "compositor",
                ),
            )
        } catch (_: Exception) {
            // Cosmetic only: a shader that will not compile must
            // never take the game down with it.
            try { setRenderEffect(null) } catch (_: Exception) { }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyCrtEffect()
    }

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

    /** Frame size the CRT effect was last built for: the
     *  shader needs the frame size (uLinePx), which is only
     *  known once the first frame lands — so onDraw (UI
     *  thread) applies the effect when the frame size changes,
     *  never the render thread that delivers frames. */
    private var crtAppliedFrame: Pair<Int, Int>? = null

    override fun onDraw(canvas: Canvas) {        super.onDraw(canvas)
        // v0.1.7: draw proof for the diagnostics capture — the
        // count and size land in the report header, and the first
        // draw logs once. Volatile writes only; no work per draw
        // beyond the counter.
        draws++
        DiagnosticsCapture.noteDraw(width, height, draws)
        // The CRT effect needs the frame size; the first frame
        // lands after composition, so (re)apply it here on the
        // UI thread when the frame size has changed.
        if (crtPreset != CrtPreset.OFF && crtAppliedFrame != (frameW to frameH)) {
            crtAppliedFrame = frameW to frameH
            applyCrtEffect()
        }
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
 *
 * Phase 3: [sixButton] adds the Genesis 6-button pad's second
 * column (X, Y, Z, Mode) immediately left of the main column,
 * on the same four rows — the right pillar is 572px wide at
 * the audit geometry, so the second column still clears the
 * game picture (proved in OverlayGeometryTest).
 */
fun overlayButtonRects(
    viewW: Int, viewH: Int,
    buttonPx: Int, padPx: Int, gapPx: Int, actionCount: Int,
    sixButton: Boolean = false,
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
    if (sixButton) {
        // Second column (X, Y, Z, Mode) on the same rows, one
        // button + gap left of the main column.
        val col2Left = colLeft - buttonPx - gapPx
        for (i in 0 until actionCount) {
            val top = colTop + i * (buttonPx + gapPx)
            out += OverlayRect(col2Left, top, col2Left + buttonPx, top + buttonPx)
        }
    }
    return out
}
