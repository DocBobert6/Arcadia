package app.arcadia

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.roundToInt

/**
 * The overlay editor (v0.3.1) — rewritten for v0.3.3 (parity
 * alignment, D-1 to D-10).
 *
 * D-1: the editor sits over the REAL paused game. The game
 * view behind this editor is still composed (GameScreen keeps
 * it), showing the last frame — this page is transparent over
 * it, with a dim, not a simulated stand-in frame. Opened from
 * Settings (no game running) it is black instead, with the
 * same controls. The v0.3.1 simulated page is gone — it
 * reversed Robert's own v0.3.1 instruction on his word.
 *
 * SELECTION (v0.3.2, Robert 2026-12-01 11:06): one control,
 * a pair, or a whole group. Tap a control to select it alone;
 * the Actions blade selects all the action buttons as one
 * group; Pair mode adds a second control to the selection (any
 * two, resized together). Dragging any selected control moves
 * the whole selection. D-10 (v0.3.3): the Together switch —
 * grouped by default, SESSION-ONLY (never persisted) — so
 * dragging an action button drags the whole action group
 * unless Pair mode is on. The D-pad is always its own cluster.
 *
 * RESIZE (D-6, v0.3.3): BOTH the corner handle AND the
 * stepper — the square handle on the selection's bounding
 * box, plus − / + steppers (±4dp) in the bottom bar. Pinch
 * is GONE (Robert: "Pinch gone.").
 *
 * SIZE READOUT (D-7, v0.3.3): the size in dp is drawn INSIDE
 * the selected control. The % in the bottom bar is gone.
 *
 * OPACITY (D-9, v0.3.3): ONE whole-layout stepper, 0–100 in
 * steps of 5, in the bottom bar. The round handle and the
 * per-control opacities are gone. At 0 the overlay is
 * invisible AND untouchable in play (Atomic's rule).
 *
 * SNAP (D-8, v0.3.3): 8dp snap, ON by default, with a toggle
 * — PERSISTED in Settings (Atomic model).
 *
 * SPEED CHIPS (v0.3.3, Atomic model): enabled chips are
 * shown at their fixed top-edge positions, non-interactive;
 * hidden ones are NOT shown — a note at the top of the canvas
 * says which are off in Settings → Controls.
 *
 * STATUS BAR (v0.3.3): the system bars hide while the editor
 * is open (and come back when it closes); the top bar keeps
 * statusBarsPadding as the floor.
 *
 * SAFE AREA (v0.3.3, Atomic model): drags clamp to the safe
 * drawing area, so a control cannot land under a cutout or
 * the status / nav bars.
 *
 * THEME: the editor is a page over the game page, and the
 * game page is black — so this page is dark OLED always
 * (OledBlack canvas, dark chrome, white text), whatever the
 * light/dark setting says.
 *
 * Two modes, one screen: [game] null edits a per-console
 * default (Settings → Controls → Overlay editor, console
 * switchable in the bottom bar); [game] set edits that game's
 * per-game override (pause menu → Edit overlay for this game),
 * which overrides the console default for that game only.
 * The page fits the screen with no scrolling: a 64dp top bar,
 * the canvas, a 132dp bottom bar (selection row + steppers
 * row + console row).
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

/** Snap a dp offset to the 8dp grid (D-8). */
// Snap to the nearest 8dp grid point, ties away from zero
// (-12 -> -16, exactly as +12 -> +16). roundToInt() rounds
// ties toward +infinity on the JVM, which would snap -12 to
// -8 — asymmetric, and a drag left would not mirror a drag
// right. Integer arithmetic: shift by half a cell, truncate,
// scale back.
fun snap8dp(value: Int): Int =
    ((value + if (value >= 0) 4 else -4) / 8) * 8

@Composable
fun OverlayEditorScreen(
    initialSystem: GameSystem,
    game: GameEntry?,
    sixButton: Boolean = true,
    hasGame: Boolean = false,
    ffOn: Boolean = false,
    rwOn: Boolean = false,
    halfOn: Boolean = false,
    loadLayout: (GameSystem) -> OverlayLayout,
    saveLayout: (GameSystem, OverlayLayout) -> Unit,
    resetLayout: (GameSystem) -> Unit,
    onFactoryDefault: (GameSystem) -> Unit = {},
    onDone: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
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
    // D-10: Together, grouped by default, SESSION-ONLY — a
    // plain remember, never persisted. Freshly true every
    // time the editor opens.
    val together = remember(system, game) { mutableStateOf(true) }
    // D-8: snap, persisted in Settings (Atomic model).
    var snapOn by remember(system, game) {
        mutableStateOf(AppSettings.snapEnabled(context))
    }
    val pad = remember(system, sixButton) { ControllerPad.forSystem(system, sixButton) }
    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val placed = remember(canvasSize, working.value, pad) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) {
            emptyList()
        } else {
            editedOverlayRects(
                canvasSize.width, canvasSize.height, working.value, pad, density.density,
            )
        }
    }

    // Status bar: hide the system bars while the editor is
    // open (D-1 follow-up — Atomic, and HowlingDog, hide
    // them for the whole playing screen); they come back on
    // dispose. The top bar keeps statusBarsPadding as the
    // floor if hiding proves infeasible on some device.
    val view = LocalView.current
    DisposableEffect(Unit) {
        // Best-effort: on a device without a real window
        // (Robolectric, some test hosts) the controller
        // cannot be built — the top bar's statusBarsPadding
        // is the floor then, and the editor still works.
        val controller = try {
            val window = (view.context as? Activity)?.window
            window?.let { WindowInsetsControllerCompat(it, view) }
        } catch (_: Exception) {
            null
        }
        try {
            controller?.hide(WindowInsetsCompat.Type.systemBars())
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } catch (_: Exception) {
            /* hiding is best-effort */
        }
        onDispose {
            try {
                controller?.show(WindowInsetsCompat.Type.systemBars())
            } catch (_: Exception) {
                /* showing is best-effort */
            }
        }
    }

    // Size stepper (D-6): ±4dp. Nothing selected adjusts the
    // global scale; a selection adjusts each selected
    // control's own size factor by the same dp step.
    fun stepSize(deltaDp: Int) {
        val sel = selection.value
        if (sel.isEmpty()) {
            val next = ((56f * working.value.scale + deltaDp) / 56f)
                .coerceIn(OverlayLayout.SCALE_MIN, OverlayLayout.SCALE_MAX)
            working.value = working.value.copy(scale = next).clamped(pad)
        } else {
            val next = sel.associateWith { id ->
                val rect = placed.firstOrNull { it.id == id }?.rect
                val wDp = if (rect != null) {
                    (rect.right - rect.left) / density.density
                } else {
                    56f * working.value.scale
                }
                val factor = working.value.controlSizeFactor(id)
                factor * (wDp + deltaDp).coerceAtLeast(8f) / wDp
            }
            working.value = working.value.withControlSizes(next, pad)
        }
    }

    // Opacity stepper (D-9): whole layout, 0–100 in steps of 5.
    fun stepOpacity(deltaPct: Int) {
        val next = ((working.value.opacity * 100).toInt() + deltaPct)
            .coerceIn(0, 100) / 100f
        working.value = working.value.copy(opacity = next).clamped(pad)
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .background(if (hasGame) Color.Transparent else ArcadiaTokens.OledBlack),
    ) {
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
            onFactoryDefault = {
                onFactoryDefault(system)
                working.value = loadLayout(system)
                selection.value = emptyList()
            },
        )
        EditorCanvas(
            pad = pad,
            working = working,
            selection = selection,
            pairMode = pairMode,
            together = together,
            snapOn = snapOn,
            placed = placed,
            hasGame = hasGame,
            ffOn = ffOn,
            rwOn = rwOn,
            halfOn = halfOn,
            onCanvasSize = { canvasSize = it },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        EditorBottomBar(
            system = system,
            game = game,
            pad = pad,
            working = working.value,
            selection = selection,
            pairMode = pairMode,
            together = together,
            snapOn = snapOn,
            placed = placed,
            onToggleTogether = { together.value = !together.value },
            onToggleSnap = {
                snapOn = !snapOn
                AppSettings.setSnapEnabled(context, snapOn)
            },
            onStepSize = { stepSize(it) },
            onStepOpacity = { stepOpacity(it) },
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
    onFactoryDefault: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(ArcadiaTokens.DarkPanel)
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // v0.3.4 (R-7/R-8): compact 34dp blades — the 37dp blades
        // + 10dp padding over-constrained the 64dp bar (57dp of
        // chrome before statusBarsPadding) and the 44dp bottom rows
        // by 1dp. The bar stays 64dp: 34 + 20 = 54dp leaves 10dp of
        // headroom, and the system bars hide while the editor is
        // open, so the inset is 0 in practice.
        TextBlade("Back", onClick = onBack, heightDp = 34.dp)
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
        TextBlade("Reset", onClick = onReset, heightDp = 34.dp)
        // Factory default (Atomic model): clears a customised
        // per-console default back to factory, with nothing
        // stored. Per-console mode only — a per-game edit has
        // no customised default to clear (Reset covers it).
        if (game == null) {
            TextBlade("Factory default", onClick = onFactoryDefault, heightDp = 34.dp)
        }
        BladeButton("Done", onClick = onSave, compact = true)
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
    together: MutableState<Boolean>,
    snapOn: Boolean,
    placed: List<PlacedControl>,
    onToggleTogether: () -> Unit,
    onToggleSnap: () -> Unit,
    onStepSize: (Int) -> Unit,
    onStepOpacity: (Int) -> Unit,
    onSystemChange: (GameSystem) -> Unit,
) {
    val density = LocalDensity.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp)
            .background(ArcadiaTokens.DarkPanel),
    ) {
        // Row 1: the selection — what is selected, the group /
        // pair / clear controls, and the Together + Snap
        // switches (D-10, D-8).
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
            TextBlade("Actions", onClick = { selection.value = actionGroupIds(pad) }, heightDp = 34.dp)
            TextBlade(
                if (pairMode.value) "Pair on" else "Pair",
                onClick = { pairMode.value = !pairMode.value },
                heightDp = 34.dp,
            )
            TextBlade("Clear", onClick = { selection.value = emptyList() }, heightDp = 34.dp)
            TextBlade(
                if (together.value) "Together on" else "Together",
                onClick = onToggleTogether,
                heightDp = 34.dp,
            )
            TextBlade(
                if (snapOn) "Snap on" else "Snap",
                onClick = onToggleSnap,
                heightDp = 34.dp,
            )
        }
        // Row 2: the steppers (D-6, D-9) — size ±4dp, opacity
        // ±5 (whole layout, 0–100). The % readout in the old
        // bottom bar is gone (D-7: dp lives inside the
        // selected control now).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArcadiaBody("Size", ArcadiaTokens.BoxWhite, 13)
            TextBlade("-", onClick = { onStepSize(-4) }, heightDp = 34.dp)
            val sel = selection.value
            val sizeDp = if (sel.isEmpty()) {
                (56f * working.scale).roundToInt()
            } else {
                val rect = placed.firstOrNull { it.id == sel.first() }?.rect
                if (rect != null) {
                    ((rect.right - rect.left) / density.density).roundToInt()
                } else {
                    (56f * working.scale).roundToInt()
                }
            }
            ArcadiaBody("${sizeDp}dp", ArcadiaTokens.BoxWhite, 13)
            TextBlade("+", onClick = { onStepSize(4) }, heightDp = 34.dp)
            Spacer(Modifier.weight(1f))
            ArcadiaBody("Opacity", ArcadiaTokens.BoxWhite, 13)
            TextBlade("-", onClick = { onStepOpacity(-5) }, heightDp = 34.dp)
            ArcadiaBody(
                "${(working.opacity * 100).toInt()}%",
                ArcadiaTokens.BoxWhite, 13,
            )
            TextBlade("+", onClick = { onStepOpacity(5) }, heightDp = 34.dp)
        }
        // Row 3: the console switch (per-console mode) or the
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
                    TextBlade(label, onClick = { onSystemChange(s) }, heightDp = 34.dp)
                }
            } else {
                ArcadiaBody(
                    "Tap to select • Actions selects the group • Pair adds a second • " +
                        "Together drags the group • Corner handle or steppers resize",
                    ArcadiaTokens.MistBlue, 12,
                )
            }
        }
    }
}

/**
 * The editor canvas: the REAL paused game behind it (D-1) —
 * this page is transparent over the GameView, so the game
 * shows through; from Settings (no game) the background is
 * black. The overlay controls sit on top at their edited
 * positions, draggable anywhere (D-5) within the safe area.
 * Enabled speed chips are drawn at their fixed top-edge
 * positions; hidden ones are absent, with a note (Atomic
 * model) saying which are off in Settings → Controls.
 */
@Composable
private fun EditorCanvas(
    pad: ControllerPad,
    working: MutableState<OverlayLayout>,
    selection: MutableState<List<String>>,
    pairMode: MutableState<Boolean>,
    together: MutableState<Boolean>,
    snapOn: Boolean,
    placed: List<PlacedControl>,
    hasGame: Boolean,
    ffOn: Boolean,
    rwOn: Boolean,
    halfOn: Boolean,
    onCanvasSize: (IntSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    // Safe-area drag bounds (Atomic model): the safe drawing
    // area — cutout + status / nav bars — in pixels.
    // WindowInsets.safeDrawing is a @Composable property, so
    // it is read here in composable scope; the plain
    // getLeft/getTop/getRight/getBottom calls run inside
    // remember.
    val safeDrawing = WindowInsets.safeDrawing
    val layoutDirection = LocalLayoutDirection.current
    val safeBounds = remember(canvasSize, safeDrawing) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) {
            OverlayRect(0, 0, 0, 0)
        } else {
            OverlayRect(
                safeDrawing.getLeft(density, layoutDirection),
                safeDrawing.getTop(density),
                canvasSize.width - safeDrawing.getRight(density, layoutDirection),
                canvasSize.height - safeDrawing.getBottom(density),
            )
        }
    }

    Box(
        modifier = modifier
            .background(if (hasGame) Color(0xB3000000) else Color.Black)
            .onSizeChanged {
                canvasSize = it
                onCanvasSize(it)
            },
    ) {
        // The controls, at their edited positions, outline-only
        // like in play (same drawing, non-interactive here — the
        // wrapper below owns the drag). Each control renders at
        // the layout's whole opacity.
        for (p in placed) {
            EditorControl(
                placed = p,
                placedAll = placed,
                safeBounds = safeBounds,
                pad = pad,
                working = working,
                selected = p.id in selection.value,
                selection = selection,
                pairMode = pairMode,
                together = together,
                snapOn = snapOn,
                density = density,
            )
        }
        // Enabled speed chips at their fixed positions (the
        // same top-edge spots as in play) — drawn, never
        // dragged, never selectable.
        if (rwOn) {
            EditorSpeedChip(
                "RW",
                Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 12.dp),
            )
        }
        if (ffOn) {
            EditorSpeedChip(
                "FF",
                Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 12.dp),
            )
        }
        if (halfOn) {
            EditorSpeedChip(
                "½×",
                Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 60.dp),
            )
        }
        // Hidden chips, with a note (Atomic model): the chips
        // that are off in Settings → Controls are absent
        // above, and this pill says so.
        val hidden = buildList {
            if (!rwOn) add("Rewind")
            if (!ffOn) add("Fast-forward")
            if (!halfOn) add("Half-speed")
        }
        if (hidden.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
                    .background(Color(0x99000000))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                ArcadiaBody(
                    "${hidden.joinToString(" • ")} off — enable in Settings → Controls",
                    ArcadiaTokens.MistBlue, 12,
                )
            }
        }
        // ONE resize handle (square, bottom-right corner) on
        // the SELECTION's bounding box — one simple gesture
        // for whatever is selected, applied to everything in
        // it at once. No per-corner handles, no pinch (D-6),
        // no opacity handle (D-9: the stepper owns opacity).
        val box = selectionBBox(placed, selection.value)
        if (box != null) {
            EditorHandle(
                box = box,
                ids = selection.value,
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
        }
    }
}

/** A speed chip as the editor shows it: fixed position,
 *  drawn only, never interactive. */
@Composable
private fun EditorSpeedChip(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(width = 64.dp, height = 40.dp)
            .border(
                width = 2.dp,
                color = ArcadiaTokens.BoxWhite,
                shape = ArcadiaBladeShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AText(
            text = label,
            color = ArcadiaTokens.BoxWhite,
            fontFamily = ArcadiaFonts.headline,
            fontWeight = FontWeight.Bold,
            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
            fontSizeSp = 17,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * One control on the game page: drawn exactly as in play
 * (outline-only), moved by dragging it. Pressing selects it —
 * alone, or added to the pair / kept in the group, per the
 * selection mode — and dragging it moves the whole selection.
 * The D-pad drags as one cluster. Together ON (the default)
 * drags the whole action group when an action button is
 * dragged; Pair mode overrides it with its rolling pair.
 * The drag clamps to the safe area, and rounds to the 8dp
 * grid while snap is on (D-8). The size in dp is drawn
 * inside the control while it is selected (D-7).
 */
@Composable
private fun EditorControl(
    placed: PlacedControl,
    placedAll: List<PlacedControl>,
    safeBounds: OverlayRect,
    pad: ControllerPad,
    working: MutableState<OverlayLayout>,
    selected: Boolean,
    selection: MutableState<List<String>>,
    pairMode: MutableState<Boolean>,
    together: MutableState<Boolean>,
    snapOn: Boolean,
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
            .graphicsLayer { alpha = working.value.opacity }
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
                // The safe-area drag window for this drag: the
                // moved controls' union box, clamped to the
                // safe bounds, in pixels.
                var minAcc = Offset.Zero
                var maxAcc = Offset.Zero
                detectDragGestures(
                    onDragStart = {
                        movedIds = when {
                            pairMode.value -> resolveSelection()
                            together.value && placed.id in actionGroupIds(pad) ->
                                actionGroupIds(pad)
                            placed.id in selection.value -> selection.value
                            else -> listOf(placed.id)
                        }
                        startOffsets = movedIds.associateWith {
                            working.value.controlOffset(it)
                        }
                        acc = Offset.Zero
                        val box = selectionBBox(placedAll, movedIds)
                        if (box != null) {
                            minAcc = Offset(
                                (safeBounds.left - box.left).toFloat(),
                                (safeBounds.top - box.top).toFloat(),
                            )
                            maxAcc = Offset(
                                (safeBounds.right - box.right).toFloat(),
                                (safeBounds.bottom - box.bottom).toFloat(),
                            )
                        }
                    },
                    onDrag = { _, dragAmount ->
                        acc += dragAmount
                        // The min/max can invert if the box
                        // already sits outside the safe area
                        // (a layout from before the clamp) —
                        // coerceIn throws on an inverted range,
                        // so normalise it first.
                        acc = Offset(
                            acc.x.coerceIn(
                                minOf(minAcc.x, maxAcc.x),
                                maxOf(minAcc.x, maxAcc.x),
                            ),
                            acc.y.coerceIn(
                                minOf(minAcc.y, maxAcc.y),
                                maxOf(minAcc.y, maxAcc.y),
                            ),
                        )
                        val next = movedIds.associateWith { id ->
                            val s = startOffsets[id] ?: ControlOffset()
                            var dx = (s.dxDp + acc.x / density.density).roundToInt()
                            var dy = (s.dyDp + acc.y / density.density).roundToInt()
                            if (snapOn) {
                                dx = snap8dp(dx)
                                dy = snap8dp(dy)
                            }
                            ControlOffset(dx, dy)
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
        // D-7: the size in dp, inside the selected control.
        if (selected) {
            AText(
                text = "${wDp.value.roundToInt()}dp",
                color = ArcadiaTokens.BoxWhite,
                fontFamily = ArcadiaFonts.body,
                fontWeight = FontWeight.Bold,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Normal,
                fontSizeSp = 12,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * A direct-manipulation handle on the SELECTION's bounding
 * box. Square, bottom-right: drag to resize the whole
 * selection (each control scales by its own start × the one
 * drag factor, so a pair scales together and keeps its
 * relative layout). White outline on the dark canvas —
 * editor chrome, not a button. The corner handle (D-6) —
 * the stepper in the bottom bar is the other half of it.
 */
@Composable
private fun EditorHandle(
    box: OverlayRect,
    ids: List<String>,
    density: Density,
    onDrag: (starts: Map<String, Float>, acc: Offset) -> Unit,
    getStarts: () -> Map<String, Float>,
) {
    val handleDp = 28.dp
    // Square handle bottom-right of the selection box, half
    // overhanging its corner.
    val xPx = box.right - with(density) { (handleDp / 2).roundToPx() }
    val yPx = box.bottom - with(density) { (handleDp / 2).roundToPx() }
    Box(
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .size(handleDp)
            .pointerInput(ids) {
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
            drawRect(
                color = Color.White,
                topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(px - 4.dp.toPx(), px - 4.dp.toPx()),
                alpha = 0.95f, style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}
