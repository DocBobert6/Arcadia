package app.arcadia

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The v0.3.3 settings (parity alignment): overlay on/off
 * (D-4, default ON), snap-to-grid (D-8, default ON,
 * persisted), speed-chip toggles (all OFF by default), the
 * per-game Genesis pad (6-button default), done-on-default
 * clearing the per-game override, and the factory-default
 * clear for a customised console default.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppSettingsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("arcadia-settings", Context.MODE_PRIVATE)
            .edit().clear().apply()
    }

    @Test
    fun overlaySnapAndSpeedDefaults() {
        assertTrue(AppSettings.overlayEnabled(context))
        assertTrue(AppSettings.snapEnabled(context))
        assertFalse(AppSettings.ffEnabled(context))
        assertFalse(AppSettings.rwEnabled(context))
        assertFalse(AppSettings.halfEnabled(context))
    }

    @Test
    fun overlayTogglePersists() {
        AppSettings.setOverlayEnabled(context, false)
        assertFalse(AppSettings.overlayEnabled(context))
        AppSettings.setOverlayEnabled(context, true)
        assertTrue(AppSettings.overlayEnabled(context))
    }

    @Test
    fun snapTogglePersists() {
        AppSettings.setSnapEnabled(context, false)
        assertFalse(AppSettings.snapEnabled(context))
    }

    @Test
    fun speedTogglesPersistIndependently() {
        AppSettings.setFfEnabled(context, true)
        assertTrue(AppSettings.ffEnabled(context))
        assertFalse(AppSettings.rwEnabled(context))
        AppSettings.setRwEnabled(context, true)
        AppSettings.setHalfEnabled(context, true)
        assertTrue(AppSettings.rwEnabled(context))
        assertTrue(AppSettings.halfEnabled(context))
    }

    @Test
    fun genesisPadDefaultsToSixButtonPerGame() {
        assertTrue(AppSettings.genesisSixButton(context, "sonic2"))
        AppSettings.setGenesisSixButton(context, "sonic2", false)
        assertFalse(AppSettings.genesisSixButton(context, "sonic2"))
        // Per game: another game is untouched.
        assertTrue(AppSettings.genesisSixButton(context, "streets-of-rage"))
    }

    @Test
    fun doneOnDefaultClearsTheOverride() {
        val consoleDefault = OverlayLayout.DEFAULT
        AppSettings.setOverlayLayout(context, GameSystem.GENESIS, consoleDefault)
        // Saving a per-game layout identical to the console
        // default drops the override instead of storing it.
        AppSettings.setGameOverlayLayout(
            context, "sonic2",
            OverlayLayout(),
            consoleDefault,
        )
        assertNull(AppSettings.gameOverlayLayout(context, "sonic2"))
        // A different layout stores.
        AppSettings.setGameOverlayLayout(
            context, "sonic2",
            OverlayLayout(dpadDxDp = 10),
            consoleDefault,
        )
        assertEquals(
            10, AppSettings.gameOverlayLayout(context, "sonic2")?.dpadDxDp,
        )
        // ...and saving the default again clears it.
        AppSettings.setGameOverlayLayout(
            context, "sonic2",
            OverlayLayout(),
            consoleDefault,
        )
        assertNull(AppSettings.gameOverlayLayout(context, "sonic2"))
    }

    @Test
    fun factoryDefaultClearsTheCustomisedDefault() {
        val custom = OverlayLayout(10, -10, 0, 0, 1.1f, 1.0f)
        AppSettings.setOverlayLayout(context, GameSystem.GENESIS, custom)
        assertEquals(custom, AppSettings.overlayLayout(context, GameSystem.GENESIS))
        AppSettings.clearOverlayLayout(context, GameSystem.GENESIS)
        assertEquals(
            OverlayLayout.DEFAULT,
            AppSettings.overlayLayout(context, GameSystem.GENESIS),
        )
    }
}
