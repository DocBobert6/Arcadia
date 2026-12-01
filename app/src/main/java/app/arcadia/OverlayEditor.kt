package app.arcadia

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitPointerEvent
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
 *
 * SELECTION (v0.3.2, Robert 2026-12-01 11:06): one control,
 * a pair, or a whole group. Tap a control to select it alone;
 * the Actions blade selects all the action buttons as one
 * group; Pair mode adds a second control to the selection (any
 * two, resized together). Dragging any selected control moves
 * the whole selection; the resize and fade handles act on the
 * whole selection at once. RESIZE IS ONE GESTURE: a single
 * square handle on the selection's bounding box (or pinch on
 * the canvas for the whole overlay) — no fiddly per-corner
 * handles. Opacity is the round handle on the same box.
 * Per-control sizes and opacities are stored in the layout
 * (see OverlayLayout), so a group / pair resize or fade
 * touches only its selection, and play renders it exactly.
 * The page fits the screen with no scrolling: a 64dp top bar,
 * the canvas, an 88dp bottom bar (selection row + console row).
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

/** The action-button group for a pad: every face button
 *  (A/B/C, X/Y/Z, 1/2) — the group the editor selects as one.
 *  Start / Mode are not action buttons; they select singly
 *  or as a pair. */
fun actionGroupIds(pad: ControllerPad): List<String> = pad.actions.map { it.id }

/** The selection's label for the bottom bar: "Nothing
 *  selected", "D-pad", "A", "A, B", "Actions (6)". */
fun selectionLabel(ids: List<String>, pad: ControllerPad): String {
    if (ids.isEmpty()) return "Nothing selected"
    if (ids == actionGroupIds(pad)) return "Actions (${ids.size})"
    return ids.joinToString(", ") { if (it == "dpad") "D-pad" else it.uppercase() }
}

/** The selection's bounding box (the union of its placed
 *  rects), or null when nothing is selected. The handles sit
 *  on this box, not on any one control. */
fun selectionBBox(placed: List<PlacedControl>, ids: List<String>): OverlayRect? {
    var box: OverlayRect? = null
    for (p in placed) {
        if (p.id !in ids) continue
        val r = p.rect
        box = if (box == null) r else OverlayRect(
            minOf(box.left, r.left), minOf(box.top, r.top),
            maxOf(box.right, r.right), maxOf(box.bottom, r.bottom),
        )
    }
    return box
}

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
    // The selection (stable State objects, same pattern as the
    // layout — the drag detectors read .value at drag start,
    // so a selection change never cancels a drag in flight).
    val selection = remember(system, game) { mutableStateOf<List<String>>(emptyList()) }
    val pairMode = remember(system) { mutableStateOf(false) }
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
                selection.value = emptyList()
            },
        )
        EditorCanvas(
            pad = pad,
            system = system,
            working = working,
            selection = selection,
            pairMode = pairMode,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        EditorBottomBar(
            system = system,
            game = game,
            pad = pad,
            working = working.value,
            selection = selection,
            pairMode = pairMode,
            onSystemChange = { next ->
                system = next
                selection.value = emptyList()
                pairMode.value = false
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
                    "${system.label} default — tap to select, drag to move"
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
    pad: ControllerPad,
    working: OverlayLayout,
    selection: MutableState<List<String>>,
    pairMode: MutableState<Boolean>,
    onSystemChange: (GameSystem) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(88.dp)
            .background(ArcadiaTokens.DarkPanel),
    ) {
        // Row 1: the selection — what is selected, the group /
        // pair / clear controls, and the selection's size and
        // opacity (the global values when nothing is selected).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArcadiaBody(
                selectionLabel(selection.value, pad),
                ArcadiaTokens.BoxWhite, 13,
            )
            TextBlade("Actions", onClick = { selection.value = actionGroupIds(pad) })
            TextBlade(
                if (pairMode.value) "Pair on" else "Pair",
                onClick = { pairMode.value = !pairMode.value },
            )
            TextBlade("Clear", onClick = { selection.value = emptyList() })
            Spacer(Modifier.weight(1f))
            val sel = selection.value
            val sizePct = if (sel.isEmpty()) {
                (working.scale * 100).toInt()
            } else {
                (sel.sumOf { working.controlSizeFactor(it).toDouble() } / sel.size * 100).toInt()
            }
            val opPct = if (sel.isEmpty()) {
                (working.opacity * 100).toInt()
            } else {
                (sel.sumOf { working.controlOpacity(it).toDouble() } / sel.size * 100).toInt()
            }
            ArcadiaBody(
                "Size $sizePct% • Opacity $opPct%",
                ArcadiaTokens.BoxWhite, 13,
            )
        }
        // Row 2: the console switch (per-console mode) or the
        // hint (per-game mode).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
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
                    "Tap to select • Actions selects the group • Pair adds a second • Square handle resizes the selection",
                    ArcadiaTokens.MistBlue, 12,
                )
            }
        }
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
    selection: MutableState<List<String>>,
    pairMode: MutableState<Boolean>,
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
        // wrapper below owns the drag). Each control renders at
        // its own opacity, so a group fade is visible here.
        for (p in placed) {
            EditorControl(
                placed = p,
                pad = pad,
                working = working,
                selected = p.id in selection.value,
                selection = selection,
                pairMode = pairMode,
                density = density,
            )
        }
        // ONE resize handle (square) and ONE opacity handle
        // (round) on the SELECTION's bounding box — one simple
        // gesture for whatever is selected, applied to
        // everything in it at once. No per-corner handles.
        val box = selectionBBox(placed, selection.value)
        if (box != null) {
            EditorHandle(
                box = box,
                ids = selection.value,
                round = false,
                density = density,
                onDrag = { starts, acc ->
                    val factor = 1f + (acc.x - acc.y) / 400f
                    val next = starts.mapValues { (_, start) -> start * factor }
                    working.value = working.value.withControlSizes(next, pad)
                },
                getStarts = {
                    selection.value.associateWith { working.value.controlSizeFactor(it) }
                },
            )
            EditorHandle(
                box = box,
                ids = selection.value,
                round = true,
                density = density,
                onDrag = { starts, acc ->
                    val next = starts.mapValues { (_, start) -> start + -acc.y / 300f }
                    working.value = working.value.withControlOpacities(next, pad)
                },
                getStarts = {
                    selection.value.associateWith { working.value.controlOpacity(it) }
                },
            )
        }
    }
}

/**
 * One control on the simulated page: drawn exactly as in play
 * (outline-only), moved by dragging it. Pressing selects it —
 * alone, or added to the pair / kept in the group, per the
 * selection mode — and dragging it moves the whole selection.
 * The D-pad drags as one cluster.
 */
@Composable
private fun EditorControl(
    placed: PlacedControl,
    pad: ControllerPad,
    working: MutableState<OverlayLayout>,
    selected: Boolean,
    selection: MutableState<List<String>>,
    pairMode: MutableState<Boolean>,
    density: Density,
) {
    val wDp = with(density) { (placed.rect.right - placed.rect.left).toDp() }
    val hDp = with(density) { (placed.rect.bottom - placed.rect.top).toDp() }
    // The selection resolves on PRESS, from the live State
    // (never a key, so the detector is never restarted by
    // the selection changing under a drag): a member drags
    // its selection; Pair mode adds the control (a rolling
    // pair of two — the oldest drops out); else the control
    // selects alone. Tap selects without dragging, so this
    // runs on press (below) as well as on drag start —
    // detectDragGestures never fires on a tap, so without
    // the press path a tap selected nothing at all.
    fun resolveSelection(): List<String> {
        val current = selection.value
        val resolved: List<String> = when {
            placed.id in current -> current
            pairMode.value -> {
                val added = current + placed.id
                if (added.size <= 2) added else added.drop(1)
            }
            else -> listOf(placed.id)
        }
        if (resolved != current) selection.value = resolved
        return resolved
    }
    Box(
        modifier = Modifier
            .offset { IntOffset(placed.rect.left, placed.rect.top) }
            .size(wDp, hDp)
            .semantics { contentDescription = "Overlay control ${placed.id}" }
            .graphicsLayer { alpha = working.value.controlOpacity(placed.id) }
            .then(
                if (!selected) Modifier
                else Modifier.border(2.dp, ArcadiaTokens.BoxWhite),
            )
            .pointerInput(placed.id, pad) {
                // Tap to select: resolve on press, observing
                // only — nothing is consumed, so the drag
                // detector below still sees the same down and
                // a drag works exactly as before.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    resolveSelection()
                    do {
                        val event = awaitPointerEvent()
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(placed.id, pad) {
                var acc = Offset.Zero
                var movedIds: List<String> = listOf(placed.id)
                var startOffsets: Map<String, ControlOffset> = emptyMap()
                detectDragGestures(
                    onDragStart = {
                        movedIds = resolveSelection()
                        startOffsets = movedIds.associateWith {
                            working.value.controlOffset(it)
                        }
                        acc = Offset.Zero
                    },
                    onDrag = { _, dragAmount ->
                        acc += dragAmount
                        val next = movedIds.associateWith { id ->
                            val s = startOffsets[id] ?: ControlOffset()
                            ControlOffset(
                                (s.dxDp + acc.x / density.density).roundToInt(),
                                (s.dyDp + acc.y / density.density).roundToInt(),
                            )
                        }
                        working.value = working.value.withControlOffsets(next, pad)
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
 * A direct-manipulation handle on the SELECTION's bounding
 * box. Square, bottom-right: drag to resize the whole
 * selection (each control scales by its own start × the one
 * drag factor, so a pair scales together and keeps its
 * relative layout). Round, bottom-left: drag up/down to fade
 * the whole selection. Both are white outlines on the dark
 * canvas — editor chrome, not buttons.
 */
@Composable
private fun EditorHandle(
    box: OverlayRect,
    ids: List<String>,
    round: Boolean,
    density: Density,
    onDrag: (starts: Map<String, Float>, acc: Offset) -> Unit,
    getStarts: () -> Map<String, Float>,
) {
    val handleDp = 28.dp
    // Square handle bottom-right, round handle bottom-left of
    // the selection box; half overhanging its corner.
    val xPx = if (round) {
        box.left - with(density) { (handleDp / 2).roundToPx() }
    } else {
        box.right - with(density) { (handleDp / 2).roundToPx() }
    }
    val yPx = box.bottom - with(density) { (handleDp / 2).roundToPx() }
    Box(
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .size(handleDp)
            .pointerInput(ids, round) {
                var acc = Offset.Zero
                var starts = emptyMap<String, Float>()
                detectDragGestures(
                    onDragStart = {
                        starts = getStarts()
                        acc = Offset.Zero
                    },
                    onDrag = { _, dragAmount ->
                        acc += dragAmount
                        onDrag(starts, acc)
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
