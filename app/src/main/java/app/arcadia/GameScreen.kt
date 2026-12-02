package app.arcadia

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
 * as the console's authentic pad drawn outline-only (v0.3.1 — no
 * fills, no colour, with a visible depressed state), and the
 * device back button opens the pause menu — a blue blade sliding
 * in from the left over the dimmed game, not a centred dialog.
 *
 * v0.3.3 overlay placement: the D-pad bottom-left and the action
 * cluster bottom-right, in each console's own arrangement (the
 * Genesis A/B/C arc, the 6-button two rows of three, the Game
 * Gear diagonal 1/2). The rects are computed by
 * [controllerButtonRects] in GameView.kt and proved disjoint
 * from the frame in a unit test at the DEFAULT layout; the
 * editor may now move a button anywhere, even over the picture
 * (parity D-5), so edited rects are proved on-screen only. The
 * pause menu opens the per-game overlay editor for this game,
 * over the REAL paused game (parity D-1).
 *
 * Phase 1 overlay: D-pad + the console's action buttons + Start.
 * Phase 3: the Genesis / Sega CD pad is the 6-button pad by
 * default, with a per-game 3-button switch in the pause menu
 * (v0.3.3), every control has its own haptic (see Haptics.kt),
 * and the overlay layout (free drag / resize / opacity, per
 * console with a per-game override) comes from the editor in
 * Settings → Controls or the pause menu. Launch, saves and
 * input behaviour are unchanged from v0.1.2.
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
    // v0.3.3: the per-game Genesis pad — 6-button by default,
    // 3-button when this game was switched in the pause menu.
    // Other systems ignore it.
    var sixButton by remember(entry.id) {
        mutableStateOf(AppSettings.genesisSixButton(context, entry.id))
    }
    // v0.3.3 (D-4): the overlay on/off, one global value
    // toggled from Settings and the pause menu. Default ON.
    var overlayEnabled by remember {
        mutableStateOf(AppSettings.overlayEnabled(context))
    }
    // v0.3.3: speed chips — which of FF / RW / half-speed are
    // enabled in Settings (all OFF by default). Rewind is
    // never offered on Sega CD (its state does not rewind).
    val ffOn = AppSettings.ffEnabled(context)
    val rwOn = AppSettings.rwEnabled(context) && entry.system != GameSystem.SEGA_CD
    val halfOn = AppSettings.halfEnabled(context)
    // The session's speed mode, mirrored as state so the
    // overlay chips and the pause menu read the same value.
    // Keyed by game: a fresh game starts at normal speed.
    var speedMode by remember(entry.id) { mutableStateOf(SpeedMode.NORMAL) }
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
            // v0.3.3: the per-game core — BlastEm for Genesis,
            // Genesis Plus GX for every other system. No
            // toggle, no per-game choice any more.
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
        } else if (session != null && !paused && overlayEnabled) {
            OverlayPad(
                entry = entry,
                layout = overlayLayout,
                sixButton = sixButton,
                haptics = haptics,
                ffOn = ffOn,
                rwOn = rwOn,
                halfOn = halfOn,
                speedMode = speedMode,
                onSpeedMode = { mode ->
                    speedMode = mode
                    session?.speedMode = mode
                },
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
        if (paused && !editingOverlay) {
            // Dimmed game behind the blade. The blade hides
            // while the editor is open — the editor sits over
            // the real paused game, not over the blade (D-1).
            Box(modifier = Modifier.fillMaxSize().background(Color(0x99000000)))
            PauseBlade(
                entry = entry,
                session = session,
                status = status,
                onStatus = { status = it },
                haptics = haptics,
                onEditOverlay = { editingOverlay = true },
                ffOn = ffOn,
                rwOn = rwOn,
                halfOn = halfOn,
                speedMode = speedMode,
                onSpeedMode = { mode ->
                    speedMode = mode
                    session?.speedMode = mode
                    // A latched speed resumes the game — the
                    // pause menu cannot fast-forward a paused
                    // game, so the choice takes effect at once.
                    if (mode != SpeedMode.NORMAL) {
                        paused = false
                        session?.paused = false
                        DiagnosticsCapture.noteResume()
                    }
                },
                overlayEnabled = overlayEnabled,
                onOverlayToggle = { value ->
                    overlayEnabled = value
                    AppSettings.setOverlayEnabled(context, value)
                },
                sixButton = sixButton,
                onSixButtonToggle = { value ->
                    sixButton = value
                    AppSettings.setGenesisSixButton(context, entry.id, value)
                    // The switch's own haptic: one menu tick.
                    haptics.play(entry.system, HapticControl.MENU, true)
                },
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
            // v0.3.3: the per-game overlay editor, over the
            // REAL paused game (D-1) — the GameView behind
            // this editor is still composed, showing the last
            // frame. Saving stores the override for this game
            // only — unless it equals the console default,
            // in which case the override is dropped (D-1
            // follow-up); Reset forgets it (back to the
            // console default); Back/Done just closes, keeping
            // the game paused. The session is untouched —
            // resume still comes from the pause blade.
            OverlayEditorScreen(
                initialSystem = entry.system,
                game = entry,
                sixButton = sixButton,
                hasGame = true,
                ffOn = ffOn,
                rwOn = rwOn,
                halfOn = halfOn,
                loadLayout = { AppSettings.effectiveOverlayLayout(context, entry) },
                saveLayout = { _, layout ->
                    AppSettings.setGameOverlayLayout(
                        context, entry.id, layout,
                        AppSettings.overlayLayout(context, entry.system),
                    )
                    overlayLayout = AppSettings.effectiveOverlayLayout(context, entry)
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
 * so the editor's page and play agree exactly. The D-pad is
 * one control (direction from touch position, with diagonals
 * and a centre dead zone); each face button is its own round
 * outline button. The layout is the game's effective layout
 * (per-game override, else the console default).
 *
 * v0.3.3: at opacity 0 the pad is invisible AND untouchable
 * (D-9, Atomic's rule) — nothing is composed at all. The
 * speed chips (FF / RW / half-speed) sit at the top edge,
 * only when enabled in Settings; they are hold-to-run, with
 * NO haptics (utility controls — the plan's rule). Master
 * System / SG-1000 have no Start on the pad: Button 1
 * doubles as Start (games begin on it) and Pause lives in
 * the pause blade (Back button). Game Gear keeps its blue Start
 * above the diagonal 1/2. Genesis / Sega CD use the 6-button
 * pad by default, or the 3-button pad when this game was
 * switched in the pause menu.
 */
@Composable
private fun OverlayPad(
    entry: GameEntry,
    layout: OverlayLayout,
    sixButton: Boolean = true,
    haptics: HapticsPlayer,
    ffOn: Boolean = false,
    rwOn: Boolean = false,
    halfOn: Boolean = false,
    speedMode: SpeedMode = SpeedMode.NORMAL,
    onSpeedMode: (SpeedMode) -> Unit = {},
    onMask: (Int) -> Unit,
) {
    val pad = remember(entry.system, sixButton) {
        ControllerPad.forSystem(entry.system, sixButton)
    }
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
        // v0.3.3 (D-9): at opacity 0 the pad is invisible AND
        // untouchable — no controls are composed at all. The
        // speed chips below are not part of the layout, so
        // they still show.
        if (layout.opacity > 0f) {
            for (p in placed) {
            val wDp = with(density) { (p.rect.right - p.rect.left).toDp() }
            val hDp = with(density) { (p.rect.bottom - p.rect.top).toDp() }
            Box(
                modifier = Modifier
                    .offset { IntOffset(p.rect.left, p.rect.top) }
                    .size(wDp, hDp)
                    // v0.3.3 (D-9): one whole-layout opacity —
                    // the editor's stepper, 0–100 in steps of 5.
                    .graphicsLayer { alpha = layout.opacity },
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
        // v0.3.3: the speed chips — top edge, only the ones
        // enabled in Settings. Hold-to-run: press sets the
        // mode, release returns to normal. NO haptics on
        // FF/RW (utility controls — the plan's rule, matching
        // Poing). RW sits top-left, FF top-right, half-speed
        // under FF. The chips are not part of the layout, so
        // the editor never moves them — enabled ones are
        // shown there as fixed chips, hidden ones with a note
        // (Atomic model).
        if (rwOn) {
            SpeedChip(
                label = "RW",
                active = speedMode == SpeedMode.REWIND,
                modifier = Modifier.align(Alignment.TopStart)
                    .padding(start = 12.dp, top = 12.dp),
                onMode = { held ->
                    onSpeedMode(if (held) SpeedMode.REWIND else SpeedMode.NORMAL)
                },
            )
        }
        if (ffOn) {
            SpeedChip(
                label = "FF",
                active = speedMode == SpeedMode.FAST_FORWARD,
                modifier = Modifier.align(Alignment.TopEnd)
                    .padding(end = 12.dp, top = 12.dp),
                onMode = { held ->
                    onSpeedMode(if (held) SpeedMode.FAST_FORWARD else SpeedMode.NORMAL)
                },
            )
        }
        if (halfOn) {
            SpeedChip(
                label = "½×",
                active = speedMode == SpeedMode.HALF_SPEED,
                modifier = Modifier.align(Alignment.TopEnd)
                    .padding(end = 12.dp, top = 60.dp),
                onMode = { held ->
                    onSpeedMode(if (held) SpeedMode.HALF_SPEED else SpeedMode.NORMAL)
                },
            )
        }
    }
}

/**
 * One speed chip on the overlay (v0.3.3): a small outlined
 * blade at the top edge, hold-to-run. Press sets the mode,
 * release returns to normal; no haptics, ever. The caller
 * positions it (top-left for RW, top-right for FF, one row
 * down for half-speed) — the chip itself is just the blade.
 */
@Composable
private fun SpeedChip(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onMode: (Boolean) -> Unit,
) {
    Box(
        modifier = modifier
            .size(width = 64.dp, height = 40.dp)
            .clip(ArcadiaBladeShape)
            .background(
                if (active) ArcadiaTokens.SegaBlue else Color(0x99000000),
            )
            .border(
                width = 2.dp,
                color = ArcadiaTokens.BoxWhite,
                shape = ArcadiaBladeShape,
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onMode(true)
                        tryAwaitRelease()
                        onMode(false)
                    },
                )
            },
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
 * measures it too. v0.3.3 adds two rows (speed chips, overlay
 * + pad) and merges Save/Load onto one row to pay for them —
 * Quit stays inside the budget, and the test measures it too.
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
    // v0.3.3: speed chips (only the ones enabled in Settings),
    // the overlay on/off, and the per-game Genesis pad switch.
    // All defaulted so existing call sites keep working.
    ffOn: Boolean = false,
    rwOn: Boolean = false,
    halfOn: Boolean = false,
    speedMode: SpeedMode = SpeedMode.NORMAL,
    onSpeedMode: (SpeedMode) -> Unit = {},
    overlayEnabled: Boolean = true,
    onOverlayToggle: (Boolean) -> Unit = {},
    sixButton: Boolean = true,
    onSixButtonToggle: (Boolean) -> Unit = {},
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
            // v0.3.3: Save and Load share one row — the pause
            // menu grows two new rows below (speed chips,
            // overlay + pad), and Quit must stay inside the
            // 395dp fit budget (LayoutFitTest measures it).
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
                    modifier = Modifier.weight(1f),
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
                    modifier = Modifier.weight(1f),
                )
            }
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
            // v0.3.3: speed controls — one row of chips, only
            // the ones enabled in Settings. Tapping latches
            // the mode and resumes the game (a paused game
            // cannot fast-forward); tapping the active chip
            // turns it off and stays paused. No haptics on
            // FF/RW — utility controls, the plan's rule.
            if (ffOn || rwOn || halfOn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (rwOn) {
                        TextBlade(
                            if (speedMode == SpeedMode.REWIND) "RW on" else "RW",
                            onClick = {
                                onSpeedMode(
                                    if (speedMode == SpeedMode.REWIND) {
                                        SpeedMode.NORMAL
                                    } else {
                                        SpeedMode.REWIND
                                    },
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (ffOn) {
                        TextBlade(
                            if (speedMode == SpeedMode.FAST_FORWARD) "FF on" else "FF",
                            onClick = {
                                onSpeedMode(
                                    if (speedMode == SpeedMode.FAST_FORWARD) {
                                        SpeedMode.NORMAL
                                    } else {
                                        SpeedMode.FAST_FORWARD
                                    },
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (halfOn) {
                        TextBlade(
                            if (speedMode == SpeedMode.HALF_SPEED) "½× on" else "½×",
                            onClick = {
                                onSpeedMode(
                                    if (speedMode == SpeedMode.HALF_SPEED) {
                                        SpeedMode.NORMAL
                                    } else {
                                        SpeedMode.HALF_SPEED
                                    },
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            // v0.3.3 (D-4): the overlay on/off lives here as
            // well as in Settings — one global value, default
            // ON. Beside it, the per-game Genesis pad switch
            // (6-button default, 3-button per game), with its
            // own menu tick on toggle.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextBlade(
                    if (overlayEnabled) "Overlay on" else "Overlay off",
                    onClick = { onOverlayToggle(!overlayEnabled) },
                    modifier = Modifier.weight(1f),
                )
                if (entry.system == GameSystem.GENESIS ||
                    entry.system == GameSystem.SEGA_CD
                ) {
                    TextBlade(
                        if (sixButton) "Pad 6-button" else "Pad 3-button",
                        onClick = { onSixButtonToggle(!sixButton) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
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
