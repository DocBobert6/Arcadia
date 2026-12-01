package app.arcadia

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Audio (v0.2.1): the three research steps.
 *
 * Core options: exactly one filter, ever — the core low-pass and
 * the bridge Butterworth never stack (Atomic's rule), Sega CD is
 * never filtered (CD-DA is mastered audio), and Nuked combines
 * with either filter (different stages). The value strings were
 * confirmed against the shipped core binary's own strings.
 * Cutoff mappings: the slider at 40 is the 10 kHz Butterworth
 * default and the ≈ 6.9 kHz Model 1 low-pass match.
 */
class AudioOptionsTest {

    @Test
    fun genesisLowpassDefault() {
        val opts = CoreOptions.audioOptions(
            GameSystem.GENESIS, lowpassEnabled = true, strength = 40,
            nukedEnabled = false, butterworthEnabled = false,
        )
        assertEquals("low-pass", opts[CoreOptions.AUDIO_FILTER_KEY])
        assertEquals("40", opts[CoreOptions.LOWPASS_RANGE_KEY])
        assertEquals("mame (ym2612)", opts[CoreOptions.YM2612_KEY])
    }

    @Test
    fun masterSystemAndGameGearShareTheLowpass() {
        for (system in listOf(GameSystem.MASTER_SYSTEM, GameSystem.GAME_GEAR)) {
            val opts = CoreOptions.audioOptions(
                system, lowpassEnabled = true, strength = 40,
                nukedEnabled = false, butterworthEnabled = false,
            )
            assertEquals("low-pass", opts[CoreOptions.AUDIO_FILTER_KEY])
            assertEquals("40", opts[CoreOptions.LOWPASS_RANGE_KEY])
        }
    }

    @Test
    fun segaCdNeverFiltered() {
        val opts = CoreOptions.audioOptions(
            GameSystem.SEGA_CD, lowpassEnabled = true, strength = 40,
            nukedEnabled = false, butterworthEnabled = false,
        )
        assertEquals("disabled", opts[CoreOptions.AUDIO_FILTER_KEY])
        assertFalse(opts.containsKey(CoreOptions.LOWPASS_RANGE_KEY))
    }

    @Test
    fun butterworthReplacesCoreLowpass() {
        val opts = CoreOptions.audioOptions(
            GameSystem.GENESIS, lowpassEnabled = true, strength = 40,
            nukedEnabled = false, butterworthEnabled = true,
        )
        assertEquals("disabled", opts[CoreOptions.AUDIO_FILTER_KEY])
        assertFalse(opts.containsKey(CoreOptions.LOWPASS_RANGE_KEY))
        assertTrue(CoreOptions.butterworthActive(GameSystem.GENESIS, true))
    }

    @Test
    fun butterworthOffForSegaCd() {
        assertFalse(CoreOptions.butterworthActive(GameSystem.SEGA_CD, true))
        val opts = CoreOptions.audioOptions(
            GameSystem.SEGA_CD, lowpassEnabled = false, strength = 40,
            nukedEnabled = false, butterworthEnabled = true,
        )
        assertEquals("disabled", opts[CoreOptions.AUDIO_FILTER_KEY])
    }

    @Test
    fun lowpassOffIsDisabled() {
        val opts = CoreOptions.audioOptions(
            GameSystem.GENESIS, lowpassEnabled = false, strength = 40,
            nukedEnabled = false, butterworthEnabled = false,
        )
        assertEquals("disabled", opts[CoreOptions.AUDIO_FILTER_KEY])
        assertFalse(opts.containsKey(CoreOptions.LOWPASS_RANGE_KEY))
    }

    @Test
    fun nukedCombinesWithEitherFilter() {
        val withLowpass = CoreOptions.audioOptions(
            GameSystem.GENESIS, lowpassEnabled = true, strength = 40,
            nukedEnabled = true, butterworthEnabled = false,
        )
        assertEquals("low-pass", withLowpass[CoreOptions.AUDIO_FILTER_KEY])
        assertEquals("nuked (ym3438)", withLowpass[CoreOptions.YM2612_KEY])
        val withButterworth = CoreOptions.audioOptions(
            GameSystem.GENESIS, lowpassEnabled = false, strength = 40,
            nukedEnabled = true, butterworthEnabled = true,
        )
        assertEquals("disabled", withButterworth[CoreOptions.AUDIO_FILTER_KEY])
        assertEquals("nuked (ym3438)", withButterworth[CoreOptions.YM2612_KEY])
    }

    @Test
    fun strengthIsClamped() {
        val opts = CoreOptions.audioOptions(
            GameSystem.GENESIS, lowpassEnabled = true, strength = 500,
            nukedEnabled = false, butterworthEnabled = false,
        )
        assertEquals("95", opts[CoreOptions.LOWPASS_RANGE_KEY])
    }

    @Test
    fun butterworthCutoffMapping() {
        assertEquals(10000, CoreOptions.butterworthCutoffHz(40))
        assertEquals(2125, CoreOptions.butterworthCutoffHz(5))
        assertEquals(20000, CoreOptions.butterworthCutoffHz(95))
        // Monotonic: a higher slider is a higher cutoff.
        assertTrue(
            CoreOptions.butterworthCutoffHz(20) <
                CoreOptions.butterworthCutoffHz(60),
        )
    }

    @Test
    fun lowpassApproxCutoffAnchors() {
        assertEquals(9700, CoreOptions.lowpassApproxCutoffHz(30))
        assertEquals(6900, CoreOptions.lowpassApproxCutoffHz(40))
        assertEquals(5100, CoreOptions.lowpassApproxCutoffHz(50))
        assertEquals(3700, CoreOptions.lowpassApproxCutoffHz(60))
        assertEquals(2500, CoreOptions.lowpassApproxCutoffHz(70))
        // Between anchors it interpolates; outside it clamps to
        // the nearest measured value — never an invented anchor.
        val between = CoreOptions.lowpassApproxCutoffHz(45)
        assertTrue(between in 5101..6899)
        assertEquals(9700, CoreOptions.lowpassApproxCutoffHz(5))
        assertEquals(2500, CoreOptions.lowpassApproxCutoffHz(95))
    }
}

/** The two filter toggles are mutually exclusive in storage, not
 *  just in the UI: enabling one turns the other off. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AudioSettingsExclusionTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // Clean slate: the exclusion tests mutate the same prefs
        // file, and JUnit does not guarantee test order.
        context.getSharedPreferences("arcadia-settings", Context.MODE_PRIVATE)
            .edit().clear().apply()
    }

    @Test
    fun enablingButterworthTurnsLowpassOff() {
        AppSettings.setLowpassEnabled(context, true)
        assertTrue(AppSettings.lowpassEnabled(context))
        AppSettings.setButterworthEnabled(context, true)
        assertTrue(AppSettings.butterworthEnabled(context))
        assertFalse(AppSettings.lowpassEnabled(context))
    }

    @Test
    fun enablingLowpassTurnsButterworthOff() {
        AppSettings.setButterworthEnabled(context, true)
        assertTrue(AppSettings.butterworthEnabled(context))
        AppSettings.setLowpassEnabled(context, true)
        assertTrue(AppSettings.lowpassEnabled(context))
        assertFalse(AppSettings.butterworthEnabled(context))
    }

    @Test
    fun audioDefaults() {
        // Fresh prefs (Robolectric starts clean): low-pass on at
        // 40, Nuked off, Butterworth off.
        assertTrue(AppSettings.lowpassEnabled(context))
        assertEquals(40, AppSettings.lowpassStrength(context))
        assertFalse(AppSettings.nukedEnabled(context))
        assertFalse(AppSettings.butterworthEnabled(context))
    }
}
