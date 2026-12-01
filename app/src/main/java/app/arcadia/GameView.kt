package app.arcadia

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import kotlin.math.roundToInt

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
 * Pure overlay geometry (v0.3.1) — the same frame math as
 * [GameView.onDraw], plus the per-console touch-overlay control
 * rects, so a plain unit test can prove no control ever overlaps
 * the game picture. The audit measured the B button ~227 px onto
 * the picture's bottom-right corner (frame x 572–1851, y 92–987 at
 * 2424x1080, integer scale 4); the overlay lives in the black
 * pillars only: the D-pad bottom-left, the action cluster
 * bottom-right. All sizes are pixels; the caller converts from
 * dp at the device density.
 *
 * v0.3.1: the rects follow the authentic pad per console (see
 * [ControllerPad]) — the Genesis A/B/C arc, the 6-button two
 * rows of three, the Game Gear diagonal 1/2 — never one generic
 * column. The Genesis face buttons are 0.85x (see
 * ControllerPad.buttonSizeFactor): three full-size buttons do
 * not fit the 572px right pillar at the largest scale.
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
 * Every overlay control's rect for one frame, for one console's
 * authentic pad ([ControllerPad]): the D-pad cluster bottom-left
 * (one rect — the cross / squircle / disc is a single control),
 * then the action cluster bottom-right in the pad's own
 * arrangement. [buttonPx] is the base button size in pixels
 * (the D-pad's size); the pad's face buttons scale from it by
 * [ControllerPad.buttonSizeFactor] and each spec's sizeFactor.
 * [padPx] and [gapPx] are the edge padding and inter-button gap
 * in pixels.
 *
 * Genesis arc: A leftmost and lowest, B centre and higher, C
 * rightmost and highest — C rises [ControllerPad.arcRisePx]
 * above A. 6-button: X/Y/Z directly above A/B/C, smaller.
 * Game Gear: 1 lower-left, 2 upper-right (diagonal). Master
 * System / SG-1000: 1/2 side by side, horizontal. Start sits
 * above its cluster (Genesis: top-centre; Game Gear: above
 * Button 2); Mode sits top-right above the 6-button grid.
 * Master System and SG-1000 have no Start on the pad at all.
 */
fun controllerButtonRects(
    viewW: Int, viewH: Int,
    pad: ControllerPad,
    buttonPx: Int, padPx: Int, gapPx: Int,
): List<PlacedControl> {
    val out = ArrayList<PlacedControl>()
    val facePx = (buttonPx * pad.buttonSizeFactor).roundToInt()
    val smallPx = (facePx * ControllerPad.SMALL_SIZE_FACTOR).roundToInt()
    // D-pad: one SQUARE cluster rect, bottom-left — the dish
    // is a circle, so the cluster is square: side two buttons
    // + gap (the cross's extent). A taller rect would stretch
    // the dish into an ellipse.
    val dpadSide = 2 * buttonPx + gapPx
    val dpadTop = viewH - padPx - dpadSide
    out += PlacedControl(
        "dpad",
        OverlayRect(padPx, dpadTop, padPx + dpadSide, dpadTop + dpadSide),
    )
    val bottom = viewH - padPx
    fun rect(left: Int, top: Int, size: Int) =
        OverlayRect(left, top, left + size, top + size)

    when (pad.layout) {
        PadLayout.GENESIS_THREE, PadLayout.GENESIS_SIX -> {
            // Three-wide arc row: A/B/C, C highest.
            val gridW = 3 * facePx + 2 * gapPx
            val gridLeft = viewW - padPx - gridW
            val rise = ControllerPad.arcRisePx(buttonPx, gapPx)
            val aTop = bottom - facePx
            val bTop = aTop - rise / 2
            val cTop = aTop - rise
            val colLeft = { col: Int -> gridLeft + col * (facePx + gapPx) }
            if (pad.layout == PadLayout.GENESIS_SIX) {
                // X/Y/Z row directly above A/B/C, smaller and
                // centred in their columns — and on the SAME
                // rising arc as A/B/C, not on a flat line
                // (v0.3.2: the flat row read as misaligned
                // against the arced row — each column's gap
                // differed by the rise). Z's bottom clears C's
                // top by one gap; Y clears B by the same gap,
                // X clears A by the same gap, because the top
                // row rises by the same rise / rise / 2 steps.
                // Its bottom sits above the HIGHEST point of
                // the arc (C's top), not above A's top — B and
                // C rise into the row otherwise (the arc lifts
                // C 79px at base scale).
                val xyzPx = (facePx * ControllerPad.XYZ_SIZE_FACTOR).roundToInt()
                val zTop = cTop - gapPx - xyzPx
                val yTop = zTop + rise / 2
                val xTop = zTop + rise
                val xyzTops = listOf(xTop, yTop, zTop)
                for ((col, id) in listOf(0 to "x", 1 to "y", 2 to "z")) {
                    out += PlacedControl(
                        id,
                        rect(colLeft(col) + (facePx - xyzPx) / 2, xyzTops[col], xyzPx),
                    )
                }
                // Start centre + Mode top-right, one row above
                // the X/Y/Z row — above its HIGHEST point (Z).
                val rowBottom = zTop - gapPx
                pad.start?.let {
                    out += PlacedControl(
                        "start",
                        rect(gridLeft + (gridW - smallPx) / 2, rowBottom - smallPx, smallPx),
                    )
                }
                pad.mode?.let {
                    out += PlacedControl(
                        "mode",
                        rect(viewW - padPx - smallPx, rowBottom - smallPx, smallPx),
                    )
                }
            } else {
                // Start top-centre above the arc row.
                pad.start?.let {
                    out += PlacedControl(
                        "start",
                        rect(gridLeft + (gridW - smallPx) / 2, cTop - gapPx - smallPx, smallPx),
                    )
                }
            }
            out += PlacedControl("a", rect(colLeft(0), aTop, facePx))
            out += PlacedControl("b", rect(colLeft(1), bTop, facePx))
            out += PlacedControl("c", rect(colLeft(2), cTop, facePx))
        }
        PadLayout.TWO_HORIZONTAL -> {
            // 1/2 side by side, horizontal, bottom-right.
            val rowW = 2 * facePx + gapPx
            val rowLeft = viewW - padPx - rowW
            val top = bottom - facePx
            out += PlacedControl("1", rect(rowLeft, top, facePx))
            out += PlacedControl("2", rect(rowLeft + facePx + gapPx, top, facePx))
        }
        PadLayout.TWO_DIAGONAL -> {
            // Game Gear: 1 lower-left, 2 upper-right.
            val clusterW = 2 * facePx + gapPx
            val clusterLeft = viewW - padPx - clusterW
            val oneTop = bottom - facePx
            val twoTop = bottom - 2 * facePx - gapPx
            out += PlacedControl("1", rect(clusterLeft, oneTop, facePx))
            out += PlacedControl("2", rect(clusterLeft + facePx + gapPx, twoTop, facePx))
            // Start small, above Button 2.
            pad.start?.let {
                out += PlacedControl(
                    "start",
                    rect(
                        clusterLeft + facePx + gapPx + (facePx - smallPx) / 2,
                        twoTop - gapPx - smallPx, smallPx,
                    ),
                )
            }
        }
    }
    return out
}
