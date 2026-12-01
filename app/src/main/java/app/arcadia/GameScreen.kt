package app.arcadia

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

/**
 * In-game screen, rebuilt in ArcadiaUI (Phase 1.5): the game view
 * fills the landscape frame, the touch overlay sits on the edges
 * (never over the centre) as blade-shaped buttons, and the device
 * back button opens the pause menu — a blue blade sliding in from
 * the left over the dimmed game, not a centred dialog.
 *
 * v0.2.2 overlay placement: the action buttons stand in a
 * vertical column in the right black pillar and the D-pad sits
 * bottom-left — no button overlaps the game picture (the audit
 * measured the old horizontal row's B button ~227 px onto the
 * picture). The rects are computed by [overlayButtonRects] in
 * GameView.kt and proved disjoint from the frame in a unit test.
 *
 * Phase 1 overlay: D-pad + the console's action buttons + Start.
 * Phase 3: the Genesis / Sega CD pad is the 6-button pad (X / Y /
 * Z + Mode in a second column), every control has its own haptic
 * (see Haptics.kt), and the overlay layout (move / resize /
 * opacity, per console) comes from the editor in Settings →
 * Controls. Launch, saves and input behaviour are unchanged
 * from v0.1.2.
 */
@Composable
fun GameScreen(entry: GameEntry, folderUri: Uri?, onQuit: () -> Unit) {
    val context = LocalContext.current
    var session by remember { mutableStateOf<GameSession?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var paused by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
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

    BackHandler(enabled = session != null && error == null) {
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
    }
}

@Composable
private fun OverlayPad(
    entry: GameEntry,
    haptics: HapticsPlayer,
    onMask: (Int) -> Unit,
) {
    val context = LocalContext.current
    // Phase 3: the per-console overlay layout (move / resize /
    // opacity) from the editor. The button size comes from the
    // layout, so the Compose layout and the pure geometry in
    // editedOverlayRects agree exactly; the offsets shift the
    // D-pad and the action column(s) inside the black pillars.
    val layout = remember(entry.system) { AppSettings.overlayLayout(context, entry.system) }
    val buttonSize = layout.buttonSizeDp().dp
    var up by remember { mutableStateOf(false) }
    var down by remember { mutableStateOf(false) }
    var left by remember { mutableStateOf(false) }
    var right by remember { mutableStateOf(false) }
    var b1 by remember { mutableStateOf(false) }
    var b2 by remember { mutableStateOf(false) }
    var b3 by remember { mutableStateOf(false) }
    var x by remember { mutableStateOf(false) }
    var y by remember { mutableStateOf(false) }
    var z by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(false) }
    var start by remember { mutableStateOf(false) }
    // Phase 3 haptics: the D-pad fires on direction change only
    // — the last mask is remembered, and a change to a new
    // direction (diagonals count as one change, not two) fires
    // the light tick; a change back to neutral fires the
    // release tick. Silence while held or sliding.
    var lastDpadMask by remember { mutableStateOf(0) }

    val isGenesisPad = entry.system == GameSystem.GENESIS ||
        entry.system == GameSystem.SEGA_CD

    fun push() {
        val dpad = InputMap.dpadMask(up, down, left, right)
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
                // b2 is the "A" button, b1 is "B", b3 is "C".
                InputMap.genesisMask(b2, b1, b3, start) or
                    InputMap.genesis6Extra(x, y, z, mode)
            else -> InputMap.twoButtonMask(b1, b2, start)
        }
        onMask(dpad or buttons)
    }

    fun fire(control: HapticControl, pressed: Boolean) {
        haptics.play(entry.system, control, pressed)
    }

    // Genesis overlay labels A/B/C (A is the leftmost here, B primary
    // centre, C rightmost — the mapping to retropad ids is InputMap's
    // job, not the labels'). 8-bit overlays label the buttons 1 / 2.
    val (label1, label2, label3) = when (entry.system) {
        GameSystem.GENESIS, GameSystem.SEGA_CD -> Triple("B", "A", "C")
        else -> Triple("1", "2", "")
    }
    // The SMS Start blade is the console Pause button (Genesis
    // Plus GX maps START to the SMS pause); it gets the Pause
    // haptic — longer, firmer, with the faint thud tail — not
    // the Start click. Every other system keeps Start.
    val startControl = if (entry.system == GameSystem.MASTER_SYSTEM) {
        HapticControl.PAUSE
    } else {
        HapticControl.START
    }

    Box(
        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = layout.opacity },
    ) {
        // D-pad, bottom-left, in the left black pillar.
        // Gaps are 8 dp throughout, matching overlayButtonRects
        // in GameView.kt — the unit test proves these exact rects
        // clear of the game picture, so the layout and the proof
        // must never drift apart.
        Column(
            modifier = Modifier.align(Alignment.BottomStart)
                .padding(12.dp)
                .offset(layout.dpadDxDp.dp, layout.dpadDyDp.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PadButton("▲", buttonSize, pressed = up, onChange = { up = it; push() })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PadButton("◀", buttonSize, pressed = left, onChange = { left = it; push() })
                PadButton("▶", buttonSize, pressed = right, onChange = { right = it; push() })
            }
            PadButton("▼", buttonSize, pressed = down, onChange = { down = it; push() })
        }
        // Action buttons, bottom-right, in a vertical column in
        // the right black pillar — never over the picture. The
        // old horizontal row put B ~227 px onto the picture's
        // bottom-right corner (v0.2.0 audit); the column's x is
        // the screen edge minus padding and one button width,
        // always right of the frame's right edge.
        // Phase 3: the Genesis / Sega CD pad is the 6-button pad
        // — X / Y / Z + Mode in a second column on the same rows,
        // left of the main column. The pillar is wide enough that
        // the second column still clears the picture (proved in
        // OverlayGeometryTest).
        Row(
            modifier = Modifier.align(Alignment.BottomEnd)
                .padding(12.dp)
                .offset(layout.actionDxDp.dp, layout.actionDyDp.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            if (isGenesisPad) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PadButton("X", buttonSize, pressed = x, onChange = { x = it; push() }) { pressed ->
                        fire(HapticControl.BUTTON_X, pressed)
                    }
                    PadButton("Y", buttonSize, pressed = y, onChange = { y = it; push() }) { pressed ->
                        fire(HapticControl.BUTTON_Y, pressed)
                    }
                    PadButton("Z", buttonSize, pressed = z, onChange = { z = it; push() }) { pressed ->
                        fire(HapticControl.BUTTON_Z, pressed)
                    }
                    PadButton("Mode", buttonSize, small = true, pressed = mode, onChange = { mode = it; push() }) { pressed ->
                        fire(HapticControl.MODE, pressed)
                    }
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PadButton(label1, buttonSize, pressed = b1, onChange = { b1 = it; push() }) { pressed ->
                    fire(if (isGenesisPad) HapticControl.BUTTON_B else HapticControl.BUTTON_1, pressed)
                }
                if (label3.isNotEmpty()) {
                    PadButton(label3, buttonSize, pressed = b3, onChange = { b3 = it; push() }) { pressed ->
                        fire(HapticControl.BUTTON_C, pressed)
                    }
                }
                PadButton(label2, buttonSize, pressed = b2, onChange = { b2 = it; push() }) { pressed ->
                    fire(if (isGenesisPad) HapticControl.BUTTON_A else HapticControl.BUTTON_2, pressed)
                }
                PadButton("Start", buttonSize, small = true, pressed = start, onChange = { start = it; push() }) { pressed ->
                    fire(startControl, pressed)
                }
            }
        }
    }
}

/** A blade-shaped overlay button: 45-degree cut, dark glass when
 *  idle, solid Sega blue when pressed. No circles, no pills.
 *  56 dp: with 12 dp edge padding the D-pad and the action column
 *  both fit inside the black pillars at the audit geometry
 *  (2424x1080, density 2.625) — see [overlayButtonRects]. The
 *  size comes from the overlay-editor layout (56 dp at 1.0x).
 *  [onHaptic] fires the control's press / release haptic; the
 *  D-pad's own haptic is handled in OverlayPad, which is the
 *  only place that can see direction changes. */
@Composable
private fun PadButton(
    label: String,
    size: androidx.compose.ui.unit.Dp,
    pressed: Boolean,
    small: Boolean = false,
    onChange: (Boolean) -> Unit,
    onHaptic: ((Boolean) -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(ArcadiaBladeShape)
            .background(
                if (pressed) ArcadiaTokens.SegaBlue
                else ArcadiaTokens.DarkPanel.copy(alpha = 0.5f),
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onChange(true)
                        onHaptic?.invoke(true)
                        tryAwaitRelease()
                        onChange(false)
                        onHaptic?.invoke(false)
                    }
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        AText(
            text = label,
            color = ArcadiaTokens.BoxWhite,
            fontFamily = ArcadiaFonts.headline,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
            fontSizeSp = if (small) 13 else 20,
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
 * measures Quit's bottom edge at the device viewport.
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
