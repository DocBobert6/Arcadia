package app.arcadia

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * In-game screen: the game view fills the landscape frame, the
 * touch overlay sits on the edges (never over the centre), and the
 * device back button opens the pause menu.
 *
 * Phase 1 overlay: D-pad + the console's action buttons + Start.
 * Per-console overlays (6-button Genesis pad, Game Gear layout) and
 * haptics are Phase 3.
 */
@Composable
fun GameScreen(entry: GameEntry, folderUri: Uri?, onQuit: () -> Unit) {
    val context = LocalContext.current
    var session by remember { mutableStateOf<GameSession?>(null) }
    var gameView by remember { mutableStateOf<GameView?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var paused by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    DisposableEffect(entry) {
        val view = GameView(context)
        gameView = view
        val staged = GameStaging.stage(context, entry, folderUri)
        if (staged == null) {
            error = "Could not stage ${entry.fileName} for launch."
        } else {
            val s = GameSession(context, entry, staged, view) { msg -> error = msg }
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
        } else {
            s.persistMemory()
            s.paused = true
            paused = true
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { gameView ?: GameView(it) },
            modifier = Modifier.fillMaxSize(),
        )
        if (error != null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(error ?: "", color = Color.White, fontSize = 16.sp)
                Button(onClick = onQuit, modifier = Modifier.padding(top = 16.dp)) {
                    Text("Back to library")
                }
            }
        } else if (session != null && !paused) {
            OverlayPad(
                entry = entry,
                onMask = { mask -> session?.inputMask = mask },
            )
        }
        if (paused) {
            PauseMenu(
                entry = entry,
                session = session,
                status = status,
                onStatus = { status = it },
                onResume = {
                    paused = false
                    session?.paused = false
                },
                onQuit = onQuit,
            )
        }
    }
}

@Composable
private fun OverlayPad(entry: GameEntry, onMask: (Int) -> Unit) {
    var up by remember { mutableStateOf(false) }
    var down by remember { mutableStateOf(false) }
    var left by remember { mutableStateOf(false) }
    var right by remember { mutableStateOf(false) }
    var b1 by remember { mutableStateOf(false) }
    var b2 by remember { mutableStateOf(false) }
    var b3 by remember { mutableStateOf(false) }
    var start by remember { mutableStateOf(false) }

    fun push() {
        val dpad = InputMap.dpadMask(up, down, left, right)
        val buttons = when (entry.system) {
            GameSystem.GENESIS, GameSystem.SEGA_CD ->
                // b2 is the "A" button, b1 is "B", b3 is "C".
                InputMap.genesisMask(b2, b1, b3, start)
            else -> InputMap.twoButtonMask(b1, b2, start)
        }
        onMask(dpad or buttons)
    }

    // Genesis overlay labels A/B/C (A is the leftmost here, B primary
    // centre, C rightmost — the mapping to retropad ids is InputMap's
    // job, not the labels'). 8-bit overlays label the buttons 1 / 2.
    val (label1, label2, label3) = when (entry.system) {
        GameSystem.GENESIS, GameSystem.SEGA_CD -> Triple("B", "A", "C")
        else -> Triple("1", "2", "")
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // D-pad, bottom-left.
        Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PadButton("▲", pressed = up, onChange = { up = it; push() })
            Row {
                PadButton("◀", pressed = left, onChange = { left = it; push() })
                PadButton("▶", pressed = right, onChange = { right = it; push() })
            }
            PadButton("▼", pressed = down, onChange = { down = it; push() })
        }
        // Action buttons, bottom-right.
        Row(
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PadButton(label1, pressed = b1, onChange = { b1 = it; push() })
            if (label3.isNotEmpty()) {
                PadButton(label3, pressed = b3, onChange = { b3 = it; push() })
            }
            PadButton(label2, pressed = b2, onChange = { b2 = it; push() })
            PadButton("Start", small = true, pressed = start, onChange = { start = it; push() })
        }
    }
}

@Composable
private fun PadButton(
    label: String,
    pressed: Boolean,
    small: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    val size = if (small) 56.dp else 64.dp
    Box(
        modifier = Modifier
            .size(size)
            .background(
                if (pressed) Color(0xFF1B83C4) else Color(0x8005080F),
                CircleShape,
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onChange(true)
                        tryAwaitRelease()
                        onChange(false)
                    }
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = if (small) 12.sp else 18.sp)
    }
}

@Composable
private fun PauseMenu(
    entry: GameEntry,
    session: GameSession?,
    status: String,
    onStatus: (String) -> Unit,
    onResume: () -> Unit,
    onQuit: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xCC000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Paused — ${entry.title}", color = Color.White, fontSize = 18.sp)
            if (status.isNotEmpty()) Text(status, color = Color(0xFF9FD4F2), fontSize = 14.sp)
            Button(onClick = onResume) { Text("Resume") }
            Button(onClick = {
                val ok = session?.saveState() == true
                session?.persistMemory()
                onStatus(if (ok) "State saved." else "State save failed.")
            }) { Text("Save state") }
            Button(
                onClick = {
                    val ok = session?.loadState() == true
                    onStatus(if (ok) "State loaded." else "No saved state yet.")
                },
                enabled = session?.hasState() == true,
            ) { Text("Load state") }
            Button(onClick = {
                session?.persistMemory()
                onQuit()
            }) { Text("Quit to library") }
        }
    }
}
