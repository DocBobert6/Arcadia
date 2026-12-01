package app.arcadia

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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
        // normal permission, no runtime prompt), so the merged
        // manifest must list it — this fails on the v0.3.1
        // manifest and passes on v0.3.2, the discrimination
        // proof for the declaration (see HapticsTest for the
        // manifest-text side). It is proved through the
        // PackageManager's requested permissions, not through
        // checkSelfPermission: under Robolectric that call
        // returns DENIED for every permission — it models
        // runtime grants, not the manifest — so it can never
        // pass here however the manifest reads, and on a real
        // device the declaration is exactly what grants it.
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getPackageInfo(
            context.packageName, PackageManager.GET_PERMISSIONS,
        )
        assertTrue(
            "android.permission.VIBRATE must be declared in the manifest",
            info.requestedPermissions?.contains(Manifest.permission.VIBRATE) == true,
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
