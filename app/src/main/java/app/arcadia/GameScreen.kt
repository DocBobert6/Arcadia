package app.arcadia

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

/**
 * In-game screen, rebuilt in ArcadiaUI (Phase 1.5): the game view
 * fills the landscape frame, the touch overlay sits on the edges
 * (never over the centre) as the console's authentic pad drawn
 * outline-only (v0.3.1 — no fills, no colour, with a visible
 * depressed state), and the device back button opens the pause
 * menu — a blue blade sliding in from the left over the dimmed
 * game, not a centred dialog.
 *
 * v0.3.1 overlay placement: the D-pad bottom-left and the action
 * cluster bottom-right, in each console's own arrangement (the
 * Genesis A/B/C arc, the 6-button two rows of three, the Game
 * Gear diagonal 1/2). The rects are computed by
 * [controllerButtonRects] in GameView.kt and proved disjoint
 * from the frame in a unit test; the editor drags against the
 * same rects, so play and the editor agree exactly. The pause
 * menu opens the per-game overlay editor for this game.
 *
 * Phase 1 overlay: D-pad + the console's action buttons + Start.
 * Phase 3: the Genesis / Sega CD pad is the 6-button pad (X / Y /
 * Z in a row above A / B / C, Mode on the top edge), every control
 * has its own haptic (see Haptics.kt), and the overlay layout (free drag / resize /
 * opacity, per console with a per-game override) comes from the
 * editor in Settings → Controls or the pause menu. Launch, saves
 * and input behaviour are unchanged from v0.1.2.
 */
@Composable
fun GameScreen(entry: GameEntry, folderUri: Uri?, onQuit: () -> Unit) {
    val context = LocalContext.current
    var session by remember { mutableStateOf<GameSession?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var paused by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    // v0.3.1: the overlay editor, opened from the pause menu
    // for THIS game. The game stays paused while it is open;
    // the editor simulates the game page (black, like play).
    var editingOverlay by remember { mutableStateOf(false) }
    // The layout this game plays with: its per-game override
    // when one exists, else its console's default. Refreshed
    // when the editor saves, so play picks it up at once.
    var overlayLayout by remember(entry.id) {
        mutableStateOf(AppSettings.effectiveOverlayLayout(context, entry))
    }
    // v0.1.6: the "capturing" indicator. Polled, not driven by
    // the session — the render loop must not do UI work per frame.
    var capturing by remember { mutableStateOf(DiagnosticsCapture.isCapturing) }
    LaunchedEffect(Unit) {
        while (true) {
            capturing = DiagnosticsCapture.isCapturing
            delay(500)
        }
    }

    // ONE shared GameView, created exactly once (v0.1.2 diagnosis):
    // the old code created view B in the effect for the session
    // while AndroidView's factory created a different view A when
    // gameView was still null — frames went to detached B and the
    // displayed A painted black forever. The same instance goes to
    // both the session and AndroidView; there is no second view.
    val gameView = remember { GameView(context) }
    // Phase 2: integer scaling is a setting (on by default).
    gameView.integerScaling = AppSettings.integerScaling(context)
    // Phase 3: the per-console CRT / LCD preset (OFF by default).
    gameView.crtPreset = AppSettings.crtPreset(context, entry.system)
    // Phase 3: haptics — one player for the overlay, the pause
    // menu and the launch-error warning.
    val haptics = remember { HapticsPlayer(context.applicationContext) }
    // A launch failure is a warning: the app's only vibrate.
    LaunchedEffect(error) {
        if (error != null) {
            haptics.playEffects(
                entry.system,
                HapticMap.pressEffects(entry.system, HapticControl.WARNING),
            )
        }
    }

    DisposableEffect(entry) {
        val staged = GameStaging.stage(context, entry, folderUri)
        if (staged == null) {
            error = "Could not stage ${entry.fileName} for launch."
        } else {
            // Phase 3: the per-game core (Genesis Plus GX unless
            // this Genesis game chose BlastEm with the toggle on).
            val coreFile = Cores.fileFor(AppSettings.effectiveCoreId(context, entry))
            val s = GameSession(context, entry, staged, gameView, { msg -> error = msg }, coreFile)
            session = s
            if (!s.start()) session = null
        }
        onDispose { session?.stop(); session = null }
    }

    BackHandler(enabled = session != null && error == null && !editingOverlay) {
        val s = session ?: return@BackHandler
        if (paused) {
            paused = false
            s.paused = false
            // Menu close: single tick (Phase 3 haptics).
            haptics.play(entry.system, HapticControl.MENU, true)
            // v0.1.7: resume event — the v0.1.6 report had no
            // pause/resume events at all.
            DiagnosticsCapture.noteResume()
        } else {
            s.persistMemory()
            s.paused = true
            paused = true
            // Menu open: single tick (Phase 3 haptics).
            haptics.play(entry.system, HapticControl.MENU, true)
            // v0.1.7: pause event — explains the frame gap in
            // the capture without Robert's word.
            DiagnosticsCapture.notePause()
        }
    }

    // v0.3.1: Back closes the overlay editor (added after the
    // session handler, so it wins while the editor is open).
    BackHandler(enabled = editingOverlay) {
        editingOverlay = false
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            // The same remembered instance as the session's — never
            // a second GameView (see the note above).
            factory = { gameView },
            update = { /* same instance every frame; nothing to update */ },
            modifier = Modifier.fillMaxSize(),
        )
        if (error != null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(5.dp)
                        .background(ArcadiaTokens.GenesisRed),
                )
                Spacer(Modifier.height(12.dp))
                ArcadiaHeadline("Could not launch", ArcadiaTokens.BoxWhite, 28)
                Spacer(Modifier.height(8.dp))
                ArcadiaBody(error ?: "", ArcadiaTokens.MistBlue)
                Spacer(Modifier.height(16.dp))
                BladeButton("Back to library", onClick = onQuit)
            }
        } else if (session != null && !paused) {
            OverlayPad(
                entry = entry,
                layout = overlayLayout,
                haptics = haptics,
                onMask = { mask -> session?.inputMask = mask },
            )
        }
        // v0.1.6: the only overlay during play while a capture
        // runs — a small blade at the top edge, never over the
        // centre of the game.
        if (capturing && error == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp)
                    .clip(ArcadiaBladeShape)
                    .background(ArcadiaTokens.DeepBlue)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                ArcadiaBody(
                    "● CAPTURING DIAGNOSTICS",
                    ArcadiaTokens.BoxWhite,
                    12,
                )
            }
        }
        if (paused) {
            // Dimmed game behind the blade.
            Box(modifier = Modifier.fillMaxSize().background(Color(0x99000000)))
            PauseBlade(
                entry = entry,
                session = session,
                status = status,
                onStatus = { status = it },
                haptics = haptics,
                onEditOverlay = { editingOverlay = true },
                onResume = {
                    paused = false
                    session?.paused = false
                    // Menu close: single tick (Phase 3 haptics).
                    haptics.play(entry.system, HapticControl.MENU, true)
                    // v0.1.7: resume event (the pause menu's own
                    // resume path, alongside the Back handler's).
                    DiagnosticsCapture.noteResume()
                },
                onQuit = onQuit,
            )
        }
        if (editingOverlay) {
            // v0.3.1: the per-game overlay editor, over the
            // paused game. Saving stores the override for this
            // game only; Reset forgets it (back to the console
            // default); Back/Done just closes, keeping the game
            // paused. The session is untouched — resume still
            // comes from the pause blade.
            OverlayEditorScreen(
                initialSystem = entry.system,
                game = entry,
                loadLayout = { AppSettings.effectiveOverlayLayout(context, entry) },
                saveLayout = { _, layout ->
                    AppSettings.setGameOverlayLayout(context, entry.id, layout)
                    overlayLayout = layout
                },
                resetLayout = {
                    AppSettings.clearGameOverlayLayout(context, entry.id)
                    overlayLayout = AppSettings.overlayLayout(context, entry.system)
                },
                onDone = { editingOverlay = false },
            )
        }
    }
}

/**
 * The in-game touch overlay (v0.3.1): the console's authentic
 * pad, outline-only (see ControllerPadView.kt), placed by the
 * same pure geometry the editor uses ([editedOverlayRects]) —
 * so the editor's simulated page and play agree exactly. The
 * D-pad is one control (direction from touch position, with
 * diagonals and a centre dead zone); each face button is its
 * own round outline button. The layout is the game's effective
 * layout (per-game override, else the console default).
 *
 * Master System / SG-1000 have no Start on the pad: Button 1
 * doubles as Start (games begin on it) and Pause lives in the
 * pause blade (Back button). Game Gear keeps its blue Start
 * above the diagonal 1/2. Genesis / Sega CD use the 6-button
 * pad (X/Y/Z + Mode), as in v0.3.0.
 */
@Composable
private fun OverlayPad(
    entry: GameEntry,
    layout: OverlayLayout,
    haptics: HapticsPlayer,
    onMask: (Int) -> Unit,
) {
    val pad = remember(entry.system) { ControllerPad.forSystem(entry.system) }
    val density = LocalDensity.current
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var dpadMask by remember { mutableStateOf(0) }
    var aBtn by remember { mutableStateOf(false) }
    var bBtn by remember { mutableStateOf(false) }
    var cBtn by remember { mutableStateOf(false) }
    var xBtn by remember { mutableStateOf(false) }
    var yBtn by remember { mutableStateOf(false) }
    var zBtn by remember { mutableStateOf(false) }
    var modeBtn by remember { mutableStateOf(false) }
    var startBtn by remember { mutableStateOf(false) }
    var oneBtn by remember { mutableStateOf(false) }
    var twoBtn by remember { mutableStateOf(false) }
    // Phase 3 haptics: the D-pad fires on direction change only
    // — the last mask is remembered, and a change to a new
    // direction (diagonals count as one change, not two) fires
    // the light tick; a change back to neutral fires the
    // release tick. Silence while held or sliding.
    var lastDpadMask by remember { mutableStateOf(0) }

    fun pressedFor(id: String): Boolean = when (id) {
        "a" -> aBtn
        "b" -> bBtn
        "c" -> cBtn
        "x" -> xBtn
        "y" -> yBtn
        "z" -> zBtn
        "mode" -> modeBtn
        "start" -> startBtn
        "1" -> oneBtn
        "2" -> twoBtn
        else -> false
    }

    fun setPressed(id: String, value: Boolean) {
        when (id) {
            "a" -> aBtn = value
            "b" -> bBtn = value
            "c" -> cBtn = value
            "x" -> xBtn = value
            "y" -> yBtn = value
            "z" -> zBtn = value
            "mode" -> modeBtn = value
            "start" -> startBtn = value
            "1" -> oneBtn = value
            "2" -> twoBtn = value
        }
    }

    fun controlFor(id: String): HapticControl = when (id) {
        "a" -> HapticControl.BUTTON_A
        "b" -> HapticControl.BUTTON_B
        "c" -> HapticControl.BUTTON_C
        "x" -> HapticControl.BUTTON_X
        "y" -> HapticControl.BUTTON_Y
        "z" -> HapticControl.BUTTON_Z
        "mode" -> HapticControl.MODE
        "start" -> HapticControl.START
        "1" -> HapticControl.BUTTON_1
        "2" -> HapticControl.BUTTON_2
        else -> HapticControl.BUTTON_1
    }

    fun push() {
        val dpad = dpadMask
        if (dpad != lastDpadMask) {
            if (dpad == 0) {
                haptics.play(entry.system, HapticControl.DPAD, false)
            } else {
                haptics.play(entry.system, HapticControl.DPAD, true)
            }
            lastDpadMask = dpad
        }
        val buttons = when (entry.system) {
            GameSystem.GENESIS, GameSystem.SEGA_CD ->
                InputMap.genesisMask(aBtn, bBtn, cBtn, startBtn) or
                    InputMap.genesis6Extra(xBtn, yBtn, zBtn, modeBtn)
            // Master System / Game Gear / SG-1000: buttons 1
            // and 2 + Start where the pad has one (Game Gear).
            // SMS / SG-1000 have no Start button — startBtn is
            // always false there, and Button 1 starts games.
            else -> InputMap.twoButtonMask(oneBtn, twoBtn, startBtn)
        }
        onMask(dpad or buttons)
    }

    // The placed rects, recomputed when the view size or the
    // layout changes — the same math the editor drags against,
    // so play and the editor can never drift apart.
    val placed = remember(viewSize, layout, pad) {
        if (viewSize.width <= 0 || viewSize.height <= 0) {
            emptyList()
        } else {
            editedOverlayRects(
                viewSize.width, viewSize.height, layout, pad, density.density,
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { viewSize = it },
    ) {
        for (p in placed) {
            val wDp = with(density) { (p.rect.right - p.rect.left).toDp() }
            val hDp = with(density) { (p.rect.bottom - p.rect.top).toDp() }
            Box(
                modifier = Modifier
                    .offset { IntOffset(p.rect.left, p.rect.top) }
                    .size(wDp, hDp)
                    // v0.3.2: no whole-overlay alpha — each
                    // control carries its own opacity
                    // (layout.controlOpacity, defaulting to
                    // the global one), so a group / pair fade
                    // in the editor applies to that selection
                    // only, in play exactly as in the editor.
                    .graphicsLayer { alpha = layout.controlOpacity(p.id) },
            ) {
                if (p.id == "dpad") {
                    PadDpad(
                        pad = pad,
                        size = wDp,
                        pressedMask = dpadMask,
                        onMask = { mask ->
                            dpadMask = mask
                            push()
                        },
                    )
                } else {
                    val spec = pad.specFor(p.id) ?: continue
                    PadRoundButton(
                        spec = spec,
                        size = wDp,
                        pressed = pressedFor(p.id),
                        onChange = { value ->
                            setPressed(p.id, value)
                            push()
                        },
                        onHaptic = { pressed ->
                            haptics.play(entry.system, controlFor(p.id), pressed)
                        },
                    )
                }
            }
        }
    }
}

/**
 * The pause menu as a blue blade sliding in from the left over the
 * dimmed game (150-220 ms stripe-wipe, instant cut under reduced
 * motion). Never a centred dialog.
 *
 * v0.2.3 fit: the blade's content was ~422 dp tall in a ~387 dp
 * blade, so LOAD STATE was clipped mid-text and Quit sat
 * off-screen — Robert could resume (Resume and Back both work,
 * confirmed by him 2026-11-30 23:06; the Resume/Back paths are
 * NOT touched by this fix) but could not quit out to the
 * library. The content is now ~318 dp (compact blades, 8 dp
 * spacing, 14 dp padding, smaller title), so every button
 * including Quit is visible and tappable; LayoutFitTest
 * measures Quit's bottom edge at the device viewport. v0.3.1
 * adds one compact blade (Edit overlay for this game, +42 dp
 * → ~360 dp), still inside the 395 dp budget — the test
 * measures it too.
 */
@Composable
fun PauseBlade(
    entry: GameEntry,
    session: GameSession?,
    status: String,
    onStatus: (String) -> Unit,
    onResume: () -> Unit,
    onQuit: () -> Unit,
    // Phase 3 haptics (nullable so existing call sites — and the
    // LayoutFitTest — keep working without a player).
    haptics: HapticsPlayer? = null,
    // v0.3.1: per-game overlay editor, opened from this menu.
    // Nullable with a no-op default so existing call sites keep
    // working; GameScreen passes the real opener.
    onEditOverlay: () -> Unit = {},
) {
    val context = LocalContext.current
    val wipeMs = if (ArcadiaMotion.reducedMotion(context)) 0 else ArcadiaMotion.WIPE_MS
    AnimatedVisibility(
        visible = true,
        enter = slideInHorizontally(
            animationSpec = tween(durationMillis = wipeMs),
        ) { fullWidth -> -fullWidth },
        exit = slideOutHorizontally(
            animationSpec = tween(durationMillis = wipeMs),
        ) { fullWidth -> -fullWidth },
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(340.dp)
                .clip(ArcadiaBladeShapeMirrored)
                .background(ArcadiaTokens.DeepBlue)
                // v0.1.2 diagnosis: the full-height blade's top
                // must clear the status bar under edge-to-edge.
                .statusBarsPadding()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ArcadiaHeadline("Paused", ArcadiaTokens.BoxWhite, 32)
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(5.dp)
                    .background(ArcadiaTokens.GenesisRed),
            )
            ArcadiaHeadline(entry.title, ArcadiaTokens.MistBlue, 18, maxLines = 2)
            if (status.isNotEmpty()) {
                ArcadiaBody(status, ArcadiaTokens.BoxWhite)
            }
            Spacer(Modifier.height(4.dp))
            BladeButton(
                "Resume",
                onClick = onResume,
                compact = true,
                modifier = Modifier.fillMaxWidth(),
            )
            // v0.2.2: the capture moved off the game page (it
            // pushed PLAY below the fold). Start it here mid-game,
            // or arm it before launching in Settings → Diagnostics
            // and Developer — either way the export below is the
            // same flow as v0.1.6: the file lands in Downloads
            // and the share sheet opens.
            if (!DiagnosticsCapture.isActive && !DiagnosticsCapture.hasReport(context)) {
                BladeButton(
                    "Start diagnostics capture",
                    onClick = {
                        DiagnosticsCapture.startCapture(context)
                        onStatus("Capture started — it records from now until you export.")
                    },
                    primary = false,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // v0.1.6: stop the capture and export the report from
            // the pause menu — the file lands in Downloads and the
            // share sheet opens, no bug report or computer needed.
            if (DiagnosticsCapture.isActive || DiagnosticsCapture.hasReport(context)) {
                BladeButton(
                    "Stop & export report",
                    onClick = {
                        DiagnosticsCapture.freeze()
                        val name = DiagnosticsCapture.exportReport(context)
                        if (name != null) {
                            onStatus("Report saved to Downloads/$name.")
                            DiagnosticsCapture.shareLastExport(context)
                        } else {
                            onStatus("Nothing to export yet.")
                        }
                    },
                    primary = false,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            BladeButton(
                "Save state",
                onClick = {
                    // Save: double tick (Phase 3 haptics).
                    haptics?.play(entry.system, HapticControl.SAVE, true)
                    val ok = session?.saveState() == true
                    session?.persistMemory()
                    onStatus(if (ok) "State saved." else "State save failed.")
                },
                primary = false,
                compact = true,
                modifier = Modifier.fillMaxWidth(),
            )
            // v0.3.1: per-game overlay editor — this game's layout
            // only, overriding the console default. One compact
            // blade: the blade's content stays ~360dp, inside the
            // 395dp fit budget (LayoutFitTest measures Quit).
            BladeButton(
                "Edit overlay for this game",
                onClick = {
                    haptics?.play(entry.system, HapticControl.MENU, true)
                    onEditOverlay()
                },
                primary = false,
                compact = true,
                modifier = Modifier.fillMaxWidth(),
            )
            BladeButton(
                "Load state",
                onClick = {
                    // Load: single tick (Phase 3 haptics).
                    haptics?.play(entry.system, HapticControl.LOAD, true)
                    val ok = session?.loadState() == true
                    onStatus(if (ok) "State loaded." else "No saved state yet.")
                },
                primary = false,
                compact = true,
                enabled = session?.hasState() == true,
                modifier = Modifier.fillMaxWidth(),
            )
            TextBlade(
                "Quit to library",
                onClick = {
                    // Menu close: single tick (Phase 3 haptics).
                    haptics?.play(entry.system, HapticControl.MENU, true)
                    session?.persistMemory()
                    onQuit()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
