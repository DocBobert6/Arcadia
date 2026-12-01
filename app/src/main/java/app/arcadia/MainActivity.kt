package app.arcadia

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Arcadia — single activity, landscape locked (manifest).
 * Screens: Boot -> Library -> Game page -> Game / Settings.
 * Screen changes use a 180 ms stripe-wipe slide (instant cut
 * under reduced motion), per the ArcadiaUI motion rule.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ArcadiaApp() }
    }
}

private sealed interface Screen {
    data object Boot : Screen
    data object Onboarding : Screen
    data object Library : Screen
    data class GamePage(val entry: GameEntry) : Screen
    data class Game(val entry: GameEntry) : Screen
    data object Settings : Screen
}

@Composable
fun ArcadiaApp() {
    var screen by remember { mutableStateOf<Screen>(Screen.Boot) }
    var searchNonce by remember { mutableStateOf(0) }
    val context = LocalContext.current
    val folderUri = remember { LibraryStore.savedFolderUri(context) }
    val wipeMs = if (ArcadiaMotion.reducedMotion(context)) 0 else ArcadiaMotion.WIPE_MS

    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            slideInHorizontally(
                animationSpec = tween(durationMillis = wipeMs),
            ) { fullWidth -> fullWidth / 3 } togetherWith
                slideOutHorizontally(
                    animationSpec = tween(durationMillis = wipeMs),
                ) { fullWidth -> -fullWidth / 3 }
        },
        label = "ArcadiaScreenWipe",
    ) { s ->
        when (s) {
            Screen.Boot -> BootScreen(onDone = {
                screen = if (AppSettings.onboardingDone(context)) {
                    Screen.Library
                } else {
                    Screen.Onboarding
                }
            })
            Screen.Onboarding -> OnboardingScreen(onFinish = { screen = Screen.Library })
            Screen.Library -> LibraryScreen(
                onOpenGame = { screen = Screen.GamePage(it) },
                onSettings = { screen = Screen.Settings },
                searchNonce = searchNonce,
            )
            is Screen.GamePage -> GamePage(
                entry = s.entry,
                onPlay = { screen = Screen.Game(it) },
                onBack = { screen = Screen.Library },
                onSettings = { screen = Screen.Settings },
                onSearch = { searchNonce++; screen = Screen.Library },
            )
            is Screen.Game -> GameScreen(
                entry = s.entry,
                folderUri = folderUri,
                onQuit = { screen = Screen.Library },
            )
            Screen.Settings -> SettingsScreen(
                onBack = { screen = Screen.Library },
                onSearch = { searchNonce++; screen = Screen.Library },
                onRunSetup = {
                    AppSettings.resetOnboarding(context)
                    screen = Screen.Onboarding
                },
            )
        }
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
        modifier = Modifier.fillMaxSize().background(ArcadiaTokens.OledBlack),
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
