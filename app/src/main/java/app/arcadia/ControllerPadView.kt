package app.arcadia

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The overlay's look (v0.3.1, Robert 2026-12-01 10:08):
 * OUTLINE-ONLY, no colour, no fill. Every control is drawn in
 * white strokes on the black game page, and depth comes from
 * the strokes themselves — an outer ring, a dimmer inner ring,
 * a bright arc on the lit edge and a faint arc on the shaded
 * edge, like a bevel. The researched button colours (red A/B/C,
 * blue Start, …) are SUPERSEDED and appear nowhere here.
 *
 * PRESSED STATE: a touched control must read as pushed in. The
 * pressed drawing inverts the bevel (the lit arc moves to the
 * opposite edge), sinks the outline inward a couple of dp, and
 * thickens the inner edge — a physical button going down, not
 * a flat colour flash. The same drawing is used in-game and in
 * the editor, over the real paused game.
 *
 * v0.3.2 polish (Robert 2026-12-01 11:05 — "refine and
 * perfect"): one stroke family for every control (the D-pad
 * dish and the face buttons used different stroke rules, so
 * the dish read heavier than the buttons); the cross is drawn
 * ONCE (it was drawn twice, a bright pass over a dim pass,
 * which doubled its edge); the dish and the disc carry the
 * same lit/shaded bevel arcs as the face buttons; and the
 * letters are centred on their INK (the glyph's own bounding
 * box), not on the text line box — the line box's ascender
 * sits the glyph a touch high, which is why the letters read
 * slightly off-centre in their rings. Layouts, shapes and the
 * outline-only rule are unchanged.
 *
 * No rounded-shape or Material primitives are used: everything
 * is Canvas strokes, so the ArcadiaUI guard (no rounded shapes
 * in visible UI sources) is untouched.
 */

private val PadInk = Color(0xFFFFFFFF)
private val PadInkStrong = Color(0xFFF2F2F2)

/** One stroke family, in dp, for every control: the outer
 *  ring, the inner (bevel) ring and the bevel arcs. A fixed
 *  dp weight — not a fraction of each control's own size — is
 *  what makes the dish, the disc and the buttons read as one
 *  family instead of three weights. */
private val OuterStrokeDp = 3.dp
private val InnerStrokeDp = 2.dp
private val BevelStrokeDp = 2.5.dp

private fun strokeAlpha(pressed: Boolean): Float = if (pressed) 0.55f else 0.95f

/** Label size for a face button, by its size factor. */
private fun faceLabelSp(spec: PadControlSpec): Int = when {
    spec.sizeFactor <= 0.65f -> 10
    spec.sizeFactor <= 0.85f -> 16
    else -> 20
}

/**
 * One round face button, outline-only: outer ring, dim inner
 * ring, lit arc top-left and shaded arc bottom-right. Pressed:
 * sunk inward, bevel inverted, inner edge thickened.
 * [onChange] fires true on press, false on release.
 * [interactive] false draws the button only — the editor uses
 * it, so its own drag gestures own the touch.
 *
 * The label is drawn in the same Canvas (not a Text child):
 * it is centred on the glyph's INK bounding box, so an
 * italic bold letter — whose line box sits it a touch high —
 * reads exactly centred in its ring (v0.3.2 polish).
 */
@Composable
fun PadRoundButton(
    spec: PadControlSpec,
    size: Dp,
    pressed: Boolean,
    onChange: (Boolean) -> Unit,
    onHaptic: ((Boolean) -> Unit)? = null,
    interactive: Boolean = true,
) {
    val textMeasurer = rememberTextMeasurer()
    // ArcadiaFonts.headline is a @Composable getter, so it must
    // be resolved here in the composable body — the Canvas
    // onDraw lambda below is a DrawScope, not a @Composable
    // context, and calling it there fails compile
    // (CI 46690369154: ControllerPadView.kt:203:43).
    val headlineFont = ArcadiaFonts.headline
    Box(
        modifier = Modifier
            .size(size)
            .then(
                if (!interactive) Modifier
                else Modifier.pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            onChange(true)
                            onHaptic?.invoke(true)
                            tryAwaitRelease()
                            onChange(false)
                            onHaptic?.invoke(false)
                        },
                    )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val px = size.toPx()
            val cx = px / 2f
            val cy = px / 2f
            // One stroke family for every control (see the
            // file header): the same dp weights on a button,
            // a dish and a disc.
            val sw = OuterStrokeDp.toPx()
            val swInner = InnerStrokeDp.toPx()
            val swBevel = BevelStrokeDp.toPx()
            // Pressed sinks inward: every ring draws smaller.
            val sink = if (pressed) 2.5.dp.toPx() else 0f
            val rOuter = px / 2f - sw / 2f - sink
            // Outer ring.
            drawCircle(
                color = PadInk,
                radius = rOuter,
                center = Offset(cx, cy),
                alpha = strokeAlpha(pressed),
                style = Stroke(width = sw),
            )
            // Inner ring: the bevel's second edge. Idle it is
            // dim (a raised button catches light on its outer
            // edge); pressed it is strong and thick (the sunk
            // inner edge is what the eye reads as "down").
            val rInner = rOuter - sw - 3.dp.toPx()
            if (rInner > 0f) {
                drawCircle(
                    color = PadInk,
                    radius = rInner,
                    center = Offset(cx, cy),
                    alpha = if (pressed) 0.9f else 0.35f,
                    style = Stroke(width = if (pressed) swInner * 1.4f else swInner * 0.7f),
                )
            }
            // Bevel arcs: idle, light falls top-left; pressed,
            // the light inverts to the bottom-right (the button
            // has gone down into its well).
            val rArc = rOuter - sw / 2f
            val arcRect = Rect(cx - rArc, cy - rArc, cx + rArc, cy + rArc)
            if (pressed) {
                drawArc(
                    color = PadInk, startAngle = 0f, sweepAngle = 90f,
                    useCenter = false, topLeft = arcRect.topLeft, size = arcRect.size,
                    alpha = 0.8f, style = Stroke(width = swBevel),
                )
            } else {
                drawArc(
                    color = PadInk, startAngle = 180f, sweepAngle = 90f,
                    useCenter = false, topLeft = arcRect.topLeft, size = arcRect.size,
                    alpha = 0.8f, style = Stroke(width = swBevel),
                )
                drawArc(
                    color = PadInk, startAngle = 0f, sweepAngle = 90f,
                    useCenter = false, topLeft = arcRect.topLeft, size = arcRect.size,
                    alpha = 0.25f, style = Stroke(width = swBevel),
                )
            }
            // Tactile dot (Genesis 6-button B and Y): a small
            // ring near the top of the face, never a fill.
            if (spec.tactileDot) {
                drawCircle(
                    color = PadInk,
                    radius = 2.dp.toPx(),
                    center = Offset(cx, cy - rOuter * 0.55f),
                    alpha = 0.9f,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            // The label, centred on its INK: the union of the
            // glyph bounding boxes, so the letter's visual
            // centre — not its line box, which sits an italic
            // bold glyph a touch high — is the button's
            // centre. Under a text stack that reports no ink
            // boxes, fall back to the layout box.
            val labelStyle = TextStyle(
                color = PadInkStrong,
                fontFamily = headlineFont,
                fontWeight = FontWeight.Bold,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                fontSize = faceLabelSp(spec).sp,
            )
            val labelLayout = textMeasurer.measure(spec.label, labelStyle)
            var inkLeft = Float.MAX_VALUE
            var inkTop = Float.MAX_VALUE
            var inkRight = -Float.MAX_VALUE
            var inkBottom = -Float.MAX_VALUE
            var hasInk = false
            for (i in spec.label.indices) {
                val b = labelLayout.getBoundingBox(i)
                if (b.width <= 0f || b.height <= 0f) continue
                hasInk = true
                inkLeft = minOf(inkLeft, b.left)
                inkTop = minOf(inkTop, b.top)
                inkRight = maxOf(inkRight, b.right)
                inkBottom = maxOf(inkBottom, b.bottom)
            }
            val origin = if (hasInk) {
                Offset(
                    cx - (inkLeft + inkRight) / 2f,
                    cy - (inkTop + inkBottom) / 2f,
                )
            } else {
                Offset(
                    cx - labelLayout.size.width / 2f,
                    cy - labelLayout.size.height / 2f,
                )
            }
            drawText(labelLayout, topLeft = origin)
        }
    }
}

/**
 * The D-pad as ONE control, drawn to the pad's authentic shape
 * (see [ControllerPad]): a plus/cross in a circular dish
 * (Genesis, Game Gear), a rounded-square plate (Master System)
 * or a plain round disc (SG-1000). Outline-only, like the face
 * buttons; the pressed direction sinks inward with a thicker
 * outline and an inverted bevel, and the centre dead zone is
 * neutral. [pressedMask] is the [InputMap] direction bits
 * currently held; [onMask] fires on every direction change and
 * on release (mask 0). [interactive] false draws the pad only
 * — the editor uses it, so its own drag gestures own the touch.
 */
@Composable
fun PadDpad(
    pad: ControllerPad,
    size: Dp,
    pressedMask: Int,
    onMask: (Int) -> Unit,
    interactive: Boolean = true,
) {
    var sizePx by remember { mutableStateOf(0f) }
    Box(
        modifier = Modifier
            .size(size)
            .then(if (!interactive) Modifier else Modifier.onSizeChanged { sizePx = it.width.toFloat() })
            .then(
                if (!interactive) Modifier
                else Modifier.pointerInput(sizePx) {
                    if (sizePx <= 0f) return@pointerInput
                    awaitPointerEventScope {
                        var current = 0
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: continue
                            if (!change.pressed) {
                                if (current != 0) {
                                    current = 0
                                    onMask(0)
                                }
                            } else {
                                val m = dpadMaskFromPosition(
                                    change.position.x, change.position.y, sizePx,
                                )
                                if (m != current) {
                                    current = m
                                    onMask(m)
                                }
                            }
                        }
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val px = size.toPx()
            val cx = px / 2f
            val cy = px / 2f
            // One stroke family for every control (see the
            // file header): the same dp weights on the dish
            // as on the buttons.
            val sw = OuterStrokeDp.toPx()
            val swInner = InnerStrokeDp.toPx()
            val swBevel = BevelStrokeDp.toPx()
            val anyPressed = pressedMask != 0
            when (pad.dpadShape) {
                PadControlShape.CROSS_DISH -> {
                    // Dish: outer ring + dim inner ring + the
                    // same lit/shaded bevel arcs as the face
                    // buttons (v0.3.2: the dish had no bevel,
                    // so it read flatter than the buttons).
                    drawCircle(
                        color = PadInk, radius = px / 2f - sw / 2f,
                        center = Offset(cx, cy),
                        alpha = if (anyPressed) 0.6f else 0.95f,
                        style = Stroke(width = sw),
                    )
                    drawCircle(
                        color = PadInk, radius = px / 2f - sw - 4.dp.toPx(),
                        center = Offset(cx, cy),
                        alpha = 0.3f, style = Stroke(width = swInner * 0.7f),
                    )
                    val rArc = px / 2f - sw
                    val arcRect = Rect(cx - rArc, cy - rArc, cx + rArc, cy + rArc)
                    if (anyPressed) {
                        drawArc(
                            color = PadInk, startAngle = 0f, sweepAngle = 90f,
                            useCenter = false, topLeft = arcRect.topLeft, size = arcRect.size,
                            alpha = 0.8f, style = Stroke(width = swBevel),
                        )
                    } else {
                        drawArc(
                            color = PadInk, startAngle = 180f, sweepAngle = 90f,
                            useCenter = false, topLeft = arcRect.topLeft, size = arcRect.size,
                            alpha = 0.8f, style = Stroke(width = swBevel),
                        )
                        drawArc(
                            color = PadInk, startAngle = 0f, sweepAngle = 90f,
                            useCenter = false, topLeft = arcRect.topLeft, size = arcRect.size,
                            alpha = 0.25f, style = Stroke(width = swBevel),
                        )
                    }
                    // Cross: a plus outline, arm width a third
                    // of the dish. Drawn ONCE, one clean stroke
                    // (v0.3.2: it was drawn twice — a bright
                    // pass over a dim narrower pass — which
                    // doubled its edge in the screenshot). The
                    // centre dimple is a small ring (Genesis);
                    // Game Gear has none.
                    val a = px / 6f
                    val plus = Path().apply {
                        moveTo(cx - a, 0f)
                        lineTo(cx + a, 0f)
                        lineTo(cx + a, cy - a)
                        lineTo(px, cy - a)
                        lineTo(px, cy + a)
                        lineTo(cx + a, cy + a)
                        lineTo(cx + a, px)
                        lineTo(cx - a, px)
                        lineTo(cx - a, cy + a)
                        lineTo(0f, cy + a)
                        lineTo(0f, cy - a)
                        lineTo(cx - a, cy - a)
                        close()
                    }
                    drawPath(
                        path = plus, color = PadInk,
                        alpha = 0.95f, style = Stroke(width = sw),
                    )
                    // Raised arrow triangles at the four arm
                    // tips (Genesis only — Game Gear's cross is
                    // plain). Each is a stroked triangle, never
                    // a filled marker.
                    if (pad.system == GameSystem.GENESIS ||
                        pad.system == GameSystem.SEGA_CD
                    ) {
                        drawDpadArrows(cx, cy, a, px, sw, pressedMask)
                    }
                    // Centre dimple (Genesis).
                    if (pad.system == GameSystem.GENESIS ||
                        pad.system == GameSystem.SEGA_CD
                    ) {
                        drawCircle(
                            color = PadInk, radius = px * 0.045f,
                            center = Offset(cx, cy),
                            alpha = 0.6f, style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                    // Pressed direction: that arm's outline
                    // sinks inward and thickens.
                    drawPressedArm(cx, cy, a, px, sw, pressedMask)
                }
                PadControlShape.SQUIRCLE -> {
                    // Rounded-square plate: outer + dim inner
                    // outline, corner radius a little over a
                    // quarter of the size.
                    val corner = px * 0.28f
                    drawRoundRect(
                        color = PadInk, topLeft = Offset(sw / 2f, sw / 2f),
                        size = androidx.compose.ui.geometry.Size(px - sw, px - sw),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner, corner),
                        alpha = if (anyPressed) 0.6f else 0.95f,
                        style = Stroke(width = sw),
                    )
                    val inset = sw + 4.dp.toPx()
                    drawRoundRect(
                        color = PadInk, topLeft = Offset(inset, inset),
                        size = androidx.compose.ui.geometry.Size(px - inset * 2f, px - inset * 2f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner * 0.8f, corner * 0.8f),
                        alpha = 0.3f, style = Stroke(width = swInner * 0.7f),
                    )
                    // Four printed arrows (Master System): small
                    // stroked triangles pointing outwards.
                    drawDpadArrows(cx, cy, px / 6f, px, sw, pressedMask)
                    drawPressedArm(cx, cy, px / 6f, px, sw, pressedMask)
                }
                PadControlShape.DISC -> {
                    // Plain round disc (SG-1000 SJ-150): two
                    // concentric rings, plus the same lit/shaded
                    // bevel arcs as the dish and the buttons
                    // (v0.3.2: it read flatter than the rest).
                    // A pressed direction shows as a thick arc
                    // segment on that side, sunk inward.
                    drawCircle(
                        color = PadInk, radius = px / 2f - sw / 2f,
                        center = Offset(cx, cy),
                        alpha = if (anyPressed) 0.6f else 0.95f,
                        style = Stroke(width = sw),
                    )
                    drawCircle(
                        color = PadInk, radius = px / 2f - sw - 4.dp.toPx(),
                        center = Offset(cx, cy),
                        alpha = 0.3f, style = Stroke(width = swInner * 0.7f),
                    )
                    val rArc = px / 2f - sw
                    val arcRect = Rect(cx - rArc, cy - rArc, cx + rArc, cy + rArc)
                    if (anyPressed) {
                        drawArc(
                            color = PadInk, startAngle = 0f, sweepAngle = 90f,
                            useCenter = false, topLeft = arcRect.topLeft, size = arcRect.size,
                            alpha = 0.8f, style = Stroke(width = swBevel),
                        )
                    } else {
                        drawArc(
                            color = PadInk, startAngle = 180f, sweepAngle = 90f,
                            useCenter = false, topLeft = arcRect.topLeft, size = arcRect.size,
                            alpha = 0.8f, style = Stroke(width = swBevel),
                        )
                        drawArc(
                            color = PadInk, startAngle = 0f, sweepAngle = 90f,
                            useCenter = false, topLeft = arcRect.topLeft, size = arcRect.size,
                            alpha = 0.25f, style = Stroke(width = swBevel),
                        )
                    }
                    if (pressedMask and InputMap.bit(InputMap.UP) != 0) {
                        drawDiscPressedArc(cx, cy, px, sw, 270f)
                    }
                    if (pressedMask and InputMap.bit(InputMap.DOWN) != 0) {
                        drawDiscPressedArc(cx, cy, px, sw, 90f)
                    }
                    if (pressedMask and InputMap.bit(InputMap.LEFT) != 0) {
                        drawDiscPressedArc(cx, cy, px, sw, 180f)
                    }
                    if (pressedMask and InputMap.bit(InputMap.RIGHT) != 0) {
                        drawDiscPressedArc(cx, cy, px, sw, 0f)
                    }
                }
                PadControlShape.ROUND -> {
                    // A D-pad is never a plain round button; the
                    // disc case above is the round pad shape.
                    drawCircle(
                        color = PadInk, radius = px / 2f - sw / 2f,
                        center = Offset(cx, cy),
                        alpha = 0.9f, style = Stroke(width = sw),
                    )
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDiscPressedArc(
    cx: Float, cy: Float, px: Float, sw: Float, centreAngle: Float,
) {
    val r = px / 2f - sw - 6.dp.toPx()
    val rect = Rect(cx - r, cy - r, cx + r, cy + r)
    drawArc(
        color = PadInk, startAngle = centreAngle - 30f, sweepAngle = 60f,
        useCenter = false, topLeft = rect.topLeft, size = rect.size,
        alpha = 0.95f, style = Stroke(width = sw * 1.8f),
    )
}

/**
 * Four small arrow triangles at the arm tips, stroked, pointing
 * outwards. A pressed direction's arrow draws thicker and sunk
 * a couple of dp toward the centre.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDpadArrows(
    cx: Float, cy: Float, a: Float, px: Float, sw: Float, pressedMask: Int,
) {
    val tip = px * 0.10f
    val half = tip * 0.55f
    val sink = 2.dp.toPx()
    fun triangle(points: List<Offset>, thick: Boolean) {
        val path = Path().apply {
            moveTo(points[0].x, points[0].y)
            lineTo(points[1].x, points[1].y)
            lineTo(points[2].x, points[2].y)
            close()
        }
        drawPath(
            path = path, color = PadInk, alpha = 0.9f,
            style = Stroke(width = if (thick) sw * 1.7f else sw),
        )
    }
    val upPressed = pressedMask and InputMap.bit(InputMap.UP) != 0
    val downPressed = pressedMask and InputMap.bit(InputMap.DOWN) != 0
    val leftPressed = pressedMask and InputMap.bit(InputMap.LEFT) != 0
    val rightPressed = pressedMask and InputMap.bit(InputMap.RIGHT) != 0
    val upDy = if (upPressed) sink else 0f
    val downDy = if (downPressed) -sink else 0f
    val leftDx = if (leftPressed) sink else 0f
    val rightDx = if (rightPressed) -sink else 0f
    // Up: tip at the top arm's end.
    triangle(
        listOf(
            Offset(cx, tip + upDy),
            Offset(cx - half, tip + half + upDy),
            Offset(cx + half, tip + half + upDy),
        ),
        upPressed,
    )
    // Down.
    triangle(
        listOf(
            Offset(cx, px - tip + downDy),
            Offset(cx - half, px - tip - half + downDy),
            Offset(cx + half, px - tip - half + downDy),
        ),
        downPressed,
    )
    // Left.
    triangle(
        listOf(
            Offset(tip + leftDx, cy),
            Offset(tip + half + leftDx, cy - half),
            Offset(tip + half + leftDx, cy + half),
        ),
        leftPressed,
    )
    // Right.
    triangle(
        listOf(
            Offset(px - tip + rightDx, cy),
            Offset(px - tip - half + rightDx, cy - half),
            Offset(px - tip - half + rightDx, cy + half),
        ),
        rightPressed,
    )
}

/**
 * The pressed arm's outline, sunk inward and thickened: the
 * "pushed in" read for the cross / squircle D-pads. Each arm is
 * drawn as its own stroked rectangle, inset toward the centre.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPressedArm(
    cx: Float, cy: Float, a: Float, px: Float, sw: Float, pressedMask: Int,
) {
    val inset = 2.dp.toPx()
    val w = sw * 1.7f
    if (pressedMask and InputMap.bit(InputMap.UP) != 0) {
        drawRect(
            color = PadInk,
            topLeft = Offset(cx - a + inset, inset),
            size = androidx.compose.ui.geometry.Size(a * 2f - inset * 2f, cy - a - inset),
            alpha = 0.95f, style = Stroke(width = w),
        )
    }
    if (pressedMask and InputMap.bit(InputMap.DOWN) != 0) {
        drawRect(
            color = PadInk,
            topLeft = Offset(cx - a + inset, cy + a + inset),
            size = androidx.compose.ui.geometry.Size(a * 2f - inset * 2f, px - (cy + a) - inset * 2f),
            alpha = 0.95f, style = Stroke(width = w),
        )
    }
    if (pressedMask and InputMap.bit(InputMap.LEFT) != 0) {
        drawRect(
            color = PadInk,
            topLeft = Offset(inset, cy - a + inset),
            size = androidx.compose.ui.geometry.Size(cx - a - inset, a * 2f - inset * 2f),
            alpha = 0.95f, style = Stroke(width = w),
        )
    }
    if (pressedMask and InputMap.bit(InputMap.RIGHT) != 0) {
        drawRect(
            color = PadInk,
            topLeft = Offset(cx + a + inset, cy - a + inset),
            size = androidx.compose.ui.geometry.Size(px - (cx + a) - inset * 2f, a * 2f - inset * 2f),
            alpha = 0.95f, style = Stroke(width = w),
        )
    }
}
