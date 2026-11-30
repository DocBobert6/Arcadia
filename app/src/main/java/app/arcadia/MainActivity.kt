package app.arcadia

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Arcadia — single activity, landscape locked (manifest).
 * Screens: Boot -> Library -> Game / Settings.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ArcadiaApp() }
    }
}

private sealed interface Screen {
    data object Boot : Screen
    data object Library : Screen
    data class Game(val entry: GameEntry) : Screen
    data object Settings : Screen
}

@Composable
fun ArcadiaApp() {
    var screen by remember { mutableStateOf<Screen>(Screen.Boot) }
    val context = LocalContext.current
    val folderUri = remember { LibraryStore.savedFolderUri(context) }
    when (val s = screen) {
        Screen.Boot -> BootScreen(onDone = { screen = Screen.Library })
        Screen.Library -> LibraryScreen(
            onLaunch = { screen = Screen.Game(it) },
            onSettings = { screen = Screen.Settings },
        )
        is Screen.Game -> GameScreen(
            entry = s.entry,
            folderUri = folderUri,
            onQuit = { screen = Screen.Library },
        )
        Screen.Settings -> SettingsScreen(onBack = { screen = Screen.Library })
    }
}

/**
 * Boot screen: just ARCADIA, the full wordmark on black. No icon,
 * no version text, no tagline — as approved.
 */
@Composable
fun BootScreen(onDone: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(900)
        onDone()
    }
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.boot_wordmark),
            contentDescription = "ARCADIA",
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 48.dp),
        )
    }
}
