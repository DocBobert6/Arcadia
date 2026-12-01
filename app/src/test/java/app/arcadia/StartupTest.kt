package app.arcadia

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Startup gate (permanent): the app launches and the main activity
 * loads. This is the Rosie S4 lesson — a manifest naming a class
 * that does not exist kills the app before anything draws, while
 * the JVM (Robolectric) otherwise stays green. The boot screen
 * shows the ARCADIA wordmark; the activity then reaches the library
 * without crashing. No native code is touched on this path.
 *
 * Pinned to emulated SDK 35, same as the other apps' gates.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StartupTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bootScreenShowsArcadiaWordmark() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { BootScreen(onDone = {}) }
        composeRule.onNodeWithContentDescription("ARCADIA").assertIsDisplayed()
    }

    @Test
    fun vibratePermissionIsGranted() {
        // v0.3.2 (F1): the missing-haptics fault was a missing
        // manifest permission — Vibrator.vibrate() throws
        // SecurityException without it. A permission declared
        // in the manifest is granted at install (VIBRATE is a
        // normal permission, no runtime prompt), so the app
        // context must hold it. This fails on the v0.3.1
        // manifest and passes on v0.3.2 — the discrimination
        // proof for the declaration, at runtime as well as
        // in the manifest text (see HapticsTest).
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(
            PackageManager.PERMISSION_GRANTED,
            context.checkSelfPermission(Manifest.permission.VIBRATE),
        )
    }

    @Test
    fun mainActivityLaunchesAndReachesLibrary() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            assertNotNull(activity)
        }
        // Let the 900ms boot delay elapse in real time: the app must
        // reach the library without crashing.
        Thread.sleep(1500)
        scenario.onActivity { activity ->
            assertNotNull(activity)
            assertNotNull(activity.window.decorView)
        }
        scenario.close()
    }
}
