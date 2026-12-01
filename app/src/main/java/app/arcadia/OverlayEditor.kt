package app.arcadia

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * The overlay editor (v0.3.1) — a page SIMULATING the actual
 * game page, replacing the v0.3.0 stepper/slider Settings page
 * outright (Robert, 2026-12-01 10:02: that design is rejected).
 *
 * The game picture is drawn where play draws it (the same
 * frame math), the overlay controls sit on top of it exactly
 * as they appear in play, and every control moves by DRAGGING
 * it on this page — no steppers, no sliders for movement.
 * Resize is direct manipulation too: pinch the canvas, or drag
 * the square handle on the selected control. Opacity is the
 * round handle on the selected control, dragged up/down. The
 * page fits the screen with no scrolling: a 64dp top bar, the
 * canvas, a 44dp bottom bar.
 *
 * THEME: the editor is a simulation of the game page, and the
 * game page is black — so this page is dark OLED always
 * (OledBlack canvas, dark chrome, white text), whatever the
 * light/dark setting says. The v0.3.0 editor lived inside the
 * scrolling Settings column and rendered white/light while the
 * rest of the app was dark; a page that simulates play cannot
 * do that again — its background IS the game page's background.
 *
 * Two modes, one screen: [game] null edits a per-console
 * default (Settings → Controls → Overlay editor, console
 * switchable in the bottom bar); [game] set edits that game's
 * per-game override (pause menu → Edit overlay for this game),
 * which overrides the console default for that game only.
 */
@Composable
fun OverlayEditorScreen(
    initialSystem: GameSystem,
    game: GameEntry?,
    loadLayout: (GameSystem) -> OverlayLayout,
    saveLayout: (GameSystem, OverlayLayout) -> Unit,
    resetLayout: (GameSystem) -> Unit,
    onDone: () -> Unit,
) {
    var system by remember { mutableStateOf(initialSystem) }
    // The working copy: reloaded whenever the console changes.
    // The pointerInput gestures below capture this State object
    // (stable), never its value, so a drag is never cancelled
    // by the layout changing under it.
    val working = remember(system, game) { mutableStateOf(loadLayout(system)) }
    var selectedId by remember(system) { mutableStateOf<String?>(null) }
    val pad = remember(system) { ControllerPad.forSystem(system) }

    Column(modifier = Modifier.fillMaxSize().background(ArcadiaTokens.OledBlack)) {
        EditorTopBar(
            system = system,
            game = game,
            onBack = onDone,
            onSave = {
                saveLayout(system, working.value)
                onDone()
            },
            onReset = {
                resetLayout(system)
                working.value = loadLayout(system)
                selectedId = null
            },
        )
        EditorCanvas(
            pad = pad,
            system = system,
            working = working,
            selectedId = selectedId,
            onSelect = { selectedId = it },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        EditorBottomBar(
            system = system,
            game = game,
            working = working.value,
            onSystemChange = { next ->
                system = next
                selectedId = null
            },
        )
    }
}

@Composable
private fun EditorTopBar(
    system: GameSystem,
    game: GameEntry?,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onReset: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(ArcadiaTokens.DarkPanel)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextBlade("Back", onClick = onBack)
        Column(modifier = Modifier.weight(1f)) {
            ArcadiaHeadline("Overlay editor", ArcadiaTokens.BoxWhite, 18)
            AText(
                text = if (game != null) {
                    "For ${game.title} — overrides the ${system.label} default"
                } else {
                    "${system.label} default — drag a button to move it"
                },
                color = ArcadiaTokens.MistBlue,
                fontFamily = ArcadiaFonts.body,
                fontWeight = FontWeight.Normal,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Normal,
                fontSizeSp = 12,
                maxLines = 1,
            )
        }
        TextBlade("Reset", onClick = onReset)
        BladeButton("Save", onClick = onSave, compact = true)
    }
}

@Composable
private fun EditorBottomBar(
    system: GameSystem,
    game: GameEntry?,
    working: OverlayLayout,
    onSystemChange: (GameSystem) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(ArcadiaTokens.DarkPanel)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (game == null) {
            // Per-console mode: switch consoles without leaving
            // the editor. The current console is in the title.
            for (s in GameSystem.entries) {
                val label = when (s) {
                    GameSystem.SG1000 -> "SG-1000"
                    GameSystem.MASTER_SYSTEM -> "SMS"
                    GameSystem.GAME_GEAR -> "GG"
                    GameSystem.GENESIS -> "GENESIS"
                    GameSystem.SEGA_CD -> "SEGA CD"
                }
                TextBlade(label, onClick = { onSystemChange(s) })
            }
        } else {
            ArcadiaBody(
                "Pinch to resize • Square handle resizes • Round handle fades",
                ArcadiaTokens.MistBlue, 12,
            )
        }
        Spacer(Modifier.weight(1f))
        ArcadiaBody(
            "Size ${(working.scale * 100).toInt()}% • Opacity ${(working.opacity * 100).toInt()}%",
            ArcadiaTokens.BoxWhite, 13,
        )
    }
}

/**
 * The simulated game page: the picture frame where play draws
 * it, the overlay controls on top at their edited positions,
 * draggable. Pinch anywhere on the canvas resizes (scale).
 */
@Composable
private fun EditorCanvas(
    pad: ControllerPad,
    system: GameSystem,
    working: MutableState<OverlayLayout>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val layout = working.value
    val placed = remember(canvasSize, layout, pad) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) {
            emptyList()
        } else {
            editedOverlayRects(
                canvasSize.width, canvasSize.height, layout, pad, density.density,
            )
        }
    }
    val (frameW, frameH) = frameSizeFor(system)

    Box(
        modifier = modifier
            .background(Color.Black)
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                // Pinch to resize, on the canvas background.
                // Single-finger drags on empty canvas do nothing
                // (zoom stays 1.0); controls own their own drags.
                detectTransformGestures { _, _, zoom, _ ->
                    if (zoom != 1f) {
                        working.value = working.value.copy(
                            scale = (working.value.scale * zoom)
                                .coerceIn(
                                    OverlayLayout.SCALE_MIN,
                                    OverlayLayout.SCALE_MAX,
                                ),
                        ).clamped(pad)
                    }
                }
            },
    ) {
        // The simulated game picture, where play draws it.
        if (canvasSize.width > 0) {
            val frame = gameFrameRect(
                canvasSize.width, canvasSize.height, frameW, frameH, true,
            )
            Canvas(
                modifier = Modifier
                    .offset { IntOffset(frame.left, frame.top) }
                    .size(
                        with(density) { (frame.right - frame.left).toDp() },
                        with(density) { (frame.bottom - frame.top).toDp() },
                    ),
            ) {
                drawRect(color = ArcadiaTokens.DarkPanel2)
                // Diagonal stripes, faint — a picture that is
                // plainly a stand-in, never a game.
                val step = 48.dp.toPx()
                var x = -size.height
                while (x < size.width) {
                    drawLine(
                        color = Color.White,
                        start = Offset(x, 0f),
                        end = Offset(x + size.height, size.height),
                        alpha = 0.05f,
                        strokeWidth = 2.dp.toPx(),
                    )
                    x += step
                }
                drawRect(
                    color = Color.White, alpha = 0.3f,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset(frame.left, frame.top) }
                    .size(
                        with(density) { (frame.right - frame.left).toDp() },
                        with(density) { (frame.bottom - frame.top).toDp() },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AText(
                        text = "SIMULATED GAME PICTURE",
                        color = ArcadiaTokens.MistBlue,
                        fontFamily = ArcadiaFonts.headline,
                        fontWeight = FontWeight.Bold,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                        fontSizeSp = 14,
                        textAlign = TextAlign.Center,
                    )
                    ArcadiaBody(system.label, ArcadiaTokens.MistBlue, 12)
                }
            }
        }
        // The controls, at their edited positions, outline-only
        // like in play (same drawing, non-interactive here — the
        // wrapper below owns the drag).
        for (p in placed) {
            EditorControl(
                placed = p,
                pad = pad,
                working = working,
                selected = selectedId == p.id,
                density = density,
                onSelect = onSelect,
            )
        }
        // Handles on the selected control: square = resize,
        // round = opacity. Both are editor chrome (white
        // outlines on the dark canvas), not pad buttons.
        val selected = placed.firstOrNull { it.id == selectedId }
        if (selected != null) {
            EditorHandle(
                placed = selected,
                round = false,
                density = density,
                onDrag = { start, acc ->
                    val factor = 1f + (acc.x - acc.y) / 400f
                    working.value = working.value.copy(
                        scale = (start * factor).coerceIn(
                            OverlayLayout.SCALE_MIN,
                            OverlayLayout.SCALE_MAX,
                        ),
                    ).clamped(pad)
                },
                getStart = { working.value.scale },
            )
            EditorHandle(
                placed = selected,
                round = true,
                density = density,
                onDrag = { start, acc ->
                    working.value = working.value.copy(
                        opacity = (start + -acc.y / 300f).coerceIn(
                            OverlayLayout.OPACITY_MIN,
                            OverlayLayout.OPACITY_MAX,
                        ),
                    ).clamped(pad)
                },
                getStart = { working.value.opacity },
            )
        }
    }
}

/**
 * One control on the simulated page: drawn exactly as in play
 * (outline-only), moved by dragging it. Tapping (pressing)
 * selects it. The D-pad drags as one cluster.
 */
@Composable
private fun EditorControl(
    placed: PlacedControl,
    pad: ControllerPad,
    working: MutableState<OverlayLayout>,
    selected: Boolean,
    density: Density,
    onSelect: (String) -> Unit,
) {
    val wDp = with(density) { (placed.rect.right - placed.rect.left).toDp() }
    val hDp = with(density) { (placed.rect.bottom - placed.rect.top).toDp() }
    Box(
        modifier = Modifier
            .offset { IntOffset(placed.rect.left, placed.rect.top) }
            .size(wDp, hDp)
            .then(
                if (!selected) Modifier
                else Modifier.border(2.dp, ArcadiaTokens.BoxWhite),
            )
            .pointerInput(placed.id, pad) {
                var acc = Offset.Zero
                var start = ControlOffset()
                detectDragGestures(
                    onDragStart = {
                        onSelect(placed.id)
                        start = working.value.controlOffset(placed.id)
                        acc = Offset.Zero
                    },
                    onDrag = { _, dragAmount ->
                        acc += dragAmount
                        val dx = (start.dxDp + acc.x / density.density).roundToInt()
                        val dy = (start.dyDp + acc.y / density.density).roundToInt()
                        working.value = working.value.withControlOffset(
                            placed.id, dx, dy, pad,
                        )
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (placed.id == "dpad") {
            PadDpad(pad, wDp, 0, {}, interactive = false)
        } else {
            val spec = pad.specFor(placed.id)
            if (spec != null) {
                PadRoundButton(spec, wDp, false, {}, interactive = false)
            }
        }
    }
}

/**
 * A direct-manipulation handle on the selected control.
 * Square, bottom-right: drag to resize (scale). Round,
 * bottom-left: drag up/down to fade (opacity). Both are white
 * outlines on the dark canvas — editor chrome, not buttons.
 */
@Composable
private fun EditorHandle(
    placed: PlacedControl,
    round: Boolean,
    density: Density,
    onDrag: (start: Float, acc: Offset) -> Unit,
    getStart: () -> Float,
) {
    val handleDp = 28.dp
    // Square handle bottom-right, round handle bottom-left of
    // the selected control; half overhanging its corner.
    val xPx = if (round) {
        placed.rect.left - with(density) { (handleDp / 2).roundToPx() }
    } else {
        placed.rect.right - with(density) { (handleDp / 2).roundToPx() }
    }
    val yPx = placed.rect.bottom - with(density) { (handleDp / 2).roundToPx() }
    Box(
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .size(handleDp)
            .pointerInput(placed.id, round) {
                var acc = Offset.Zero
                var start = 0f
                detectDragGestures(
                    onDragStart = {
                        start = getStart()
                        acc = Offset.Zero
                    },
                    onDrag = { _, dragAmount ->
                        acc += dragAmount
                        onDrag(start, acc)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(handleDp)) {
            val px = handleDp.toPx()
            if (round) {
                drawCircle(
                    color = Color.White, radius = px / 2f - 2.dp.toPx(),
                    alpha = 0.95f, style = Stroke(width = 2.dp.toPx()),
                )
            } else {
                drawRect(
                    color = Color.White,
                    topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(px - 4.dp.toPx(), px - 4.dp.toPx()),
                    alpha = 0.95f, style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }
}
