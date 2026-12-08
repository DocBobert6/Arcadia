package app.arcadia

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ArcadiaUI tests (Phase 1.5): the design system is the plan's
 * tokens, nothing purple, blades not rounded rectangles, and every
 * rebuilt screen renders its Arcadia chrome.
 *
 * These are deliberately host-side and deterministic — no emulator,
 * no screenshots. The blind-screenshot comparison itself is a
 * code + mockup audit recorded in docs/UI-AUDIT.md: Robolectric
 * cannot render faithful device screenshots in CI, so no
 * screenshot is fabricated here.
 *
 * Visibility assertions use onAllNodesWithText count checks, not
 * assertIsDisplayed (and not assertExists, which is not a
 * top-level function in this Compose version): Robolectric's test
 * window is smaller than a landscape phone frame, so shelf blades,
 * the PLAY blade and below-fold settings rows can sit outside the
 * viewport while still rendering — existence in the semantics tree
 * is the check. The pause blade is full-height and always in view,
 * so it keeps assertIsDisplayed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArcadiaUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun hueOf(color: Color): Float {
        val r = color.red
        val g = color.green
        val b = color.blue
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        if (max == min) return 0f
        val d = max - min
        val h = when (max) {
            r -> (g - b) / d + (if (g < b) 6f else 0f)
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        }
        return h * 60f
    }

    @Test
    fun tokensAreThePlanTokens() {
        assertEquals(Color(0xFF0060D0), ArcadiaTokens.SegaBlue)
        assertEquals(Color(0xFF003A8C), ArcadiaTokens.DeepBlue)
        assertEquals(Color(0xFF0B1526), ArcadiaTokens.InkNavy)
        assertEquals(Color(0xFFC00010), ArcadiaTokens.GenesisRed)
        assertEquals(Color(0xFF000000), ArcadiaTokens.OledBlack)
        assertEquals(Color(0xFFFFFFFF), ArcadiaTokens.BoxWhite)
    }

    @Test
    fun paletteHasNoPurple() {
        // Purple / violet lives at hue 250-300. Sega blue sits
        // near 211, Genesis red near 355; nothing may sit between.
        for (color in ArcadiaPalette) {
            val hue = hueOf(color)
            val isChromatic = maxOf(color.red, color.green, color.blue) -
                minOf(color.red, color.green, color.blue) > 0.05f
            if (isChromatic) {
                assertTrue("purple hue $hue in palette: $color", hue !in 250f..300f)
            }
        }
    }

    @Test
    fun bladeShapeIsAClipCutNotARoundedRectangle() {
        assertTrue(ArcadiaBladeShape is BladeShape)
        assertTrue(ArcadiaBladeShapeMirrored is BladeShape)
        assertTrue(ArcadiaBladeShape !is RoundedCornerShape)
        assertEquals(14, BladeCut.value.toInt())
        assertEquals(180, ArcadiaMotion.WIPE_MS)
    }

    @Test
    fun libraryShowsFiveSystemBlades() {
        composeRule.setContent {
            LibraryScreen(onOpenGame = {}, onSettings = {})
        }
        // "ARCADIA" appears twice: the header headline and the rail.
        composeRule.onAllNodesWithText("ARCADIA").assertCountEquals(2)
        composeRule.onAllNodesWithText("SG-1000").assertCountEquals(1)
        composeRule.onAllNodesWithText("MASTER SYSTEM").assertCountEquals(1)
        composeRule.onAllNodesWithText("GAME GEAR").assertCountEquals(1)
        composeRule.onAllNodesWithText("GENESIS / MEGA DRIVE").assertCountEquals(1)
        composeRule.onAllNodesWithText("SEGA CD").assertCountEquals(1)
        composeRule.onAllNodesWithText("LIBRARY").assertCountEquals(1)
        composeRule.onAllNodesWithText("SEARCH").assertCountEquals(1)
        composeRule.onAllNodesWithText("SETTINGS").assertCountEquals(1)
    }

    @Test
    fun gamePageShowsPlayBladeAndSpecStrip() {
        val entry = GameEntry(
            id = "1",
            fileName = "Sonic The Hedgehog 2.md",
            title = "Sonic The Hedgehog 2",
            system = GameSystem.GENESIS,
            sizeBytes = 1024 * 1024,
            uri = "content://test/sonic.md",
        )
        composeRule.setContent {
            GamePage(
                entry = entry,
                onPlay = {},
                onBack = {},
                onSettings = {},
                onSearch = {},
            )
        }
        // The title appears twice: the cover panel and the headline.
        // The spec-strip core value is NOT uppercased (it is a fact,
        // not a headline), so it reads "BlastEm nightly 2026-12-01"
        // — v0.3.3: BlastEm is the Genesis core, not Genesis Plus GX.
        composeRule.onAllNodesWithText("SONIC THE HEDGEHOG 2").assertCountEquals(2)
        composeRule.onAllNodesWithText("PLAY").assertCountEquals(1)
        composeRule.onAllNodesWithText("BACK TO SHELF").assertCountEquals(1)
        composeRule.onAllNodesWithText("BlastEm").assertCountEquals(1)
        // v0.2.2: the diagnostics capture moved off the game page —
        // it pushed PLAY below the fold. It lives in Settings →
        // Diagnostics and in the pause menu now.
        composeRule.onAllNodesWithText("START DIAGNOSTICS CAPTURE").assertCountEquals(0)
    }

    @Test
    fun settingsShowsStripedHeadingsAndVersion() {
        composeRule.setContent {
            SettingsScreen(onBack = {}, onSearch = {})
        }
        // "SETTINGS" appears twice: the page heading and the rail.
        composeRule.onAllNodesWithText("SETTINGS").assertCountEquals(2)
        composeRule.onAllNodesWithText("ABOUT").assertCountEquals(1)
        composeRule.onAllNodesWithText("ARCADIA 0.3.4").assertCountEquals(1)
        composeRule.onAllNodesWithText("BIOS — SEGA CD").assertCountEquals(1)
        composeRule.onAllNodesWithText("AUDIO").assertCountEquals(1)
        composeRule.onAllNodesWithText("DIAGNOSTICS").assertCountEquals(1)
    }

    // v0.3.4 (R-1/R-5/R-6): Haptics and Box art gain hub rows
    // of their own; Cores and Help fold into About and lose
    // theirs. Hub order: Appearance, Library, Box art, BIOS,
    // Controls, Haptics, Audio, Backup, About, Diagnostics.
    @Test
    fun settingsHubHasHapticsAndBoxArtNoCoresOrHelp() {
        composeRule.setContent {
            SettingsScreen(onBack = {}, onSearch = {})
        }
        composeRule.onAllNodesWithText("HAPTICS").assertCountEquals(1)
        composeRule.onAllNodesWithText("BOX ART").assertCountEquals(1)
        composeRule.onAllNodesWithText("CORES").assertCountEquals(0)
        composeRule.onAllNodesWithText("HELP").assertCountEquals(0)
        composeRule.onAllNodesWithText("CONTROLS").assertCountEquals(1)
    }

    @Test
    fun settingsHapticsPageHasPreviewsAndOverrides() {
        // v0.3.4 (R-1): the Haptics page holds the master switch,
        // the strength slider, all 13 per-control preview rows
        // and the 5 per-console overrides — moved whole from
        // Controls, not deleted. Top AND bottom Back blades.
        composeRule.setContent {
            SettingsScreen(onBack = {}, onSearch = {})
        }
        composeRule.onAllNodesWithText("OPEN")[5].performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("TRY EACH CONTROL").assertCountEquals(1)
        composeRule.onAllNodesWithText("HAPTICS STRENGTH").assertCountEquals(1)
        composeRule.onAllNodesWithText("FEEL IT").assertCountEquals(13)
        composeRule.onAllNodesWithText("BACK TO SETTINGS").assertCountEquals(2)
    }

    @Test
    fun settingsCrtPageHasFiveSystems() {
        // v0.3.4 (R-4): the CRT rows live on their own sub-page
        // off Appearance — five systems, Off vs its era preset,
        // no description paragraphs (the names carry it).
        composeRule.setContent {
            SettingsScreen(onBack = {}, onSearch = {})
        }
        composeRule.onAllNodesWithText("OPEN")[0].performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("CRT SHADER").assertCountEquals(1)
        composeRule.onAllNodesWithText("OPEN")[0].performScrollTo().performClick()
        composeRule.waitForIdle()
        // Ember is the preset for two systems (SG-1000 and
        // Master System), so the CRT page has two EMBER blades.
        composeRule.onAllNodesWithText("EMBER").assertCountEquals(2)
        composeRule.onAllNodesWithText("BEACON").assertCountEquals(1)
        composeRule.onAllNodesWithText("MATINEE").assertCountEquals(1)
        composeRule.onAllNodesWithText("FROST").assertCountEquals(1)
        composeRule.onAllNodesWithText("OFF — SHARP").assertCountEquals(5)
        composeRule.onAllNodesWithText("BACK TO SETTINGS").assertCountEquals(2)
    }

    @Test
    fun settingsBoxArtPageHasCache() {
        // v0.3.4 (R-5): Box art is its own hub page off Library
        // — the source choices, the covers folder picker and the
        // art cache all moved with it.
        composeRule.setContent {
            SettingsScreen(onBack = {}, onSearch = {})
        }
        composeRule.onAllNodesWithText("OPEN")[1].performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("BOX ART").assertCountEquals(1)
        composeRule.onAllNodesWithText("OPEN")[0].performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("ART CACHE").assertCountEquals(1)
        composeRule.onAllNodesWithText("CLEAR ART CACHE").assertCountEquals(1)
        composeRule.onAllNodesWithText("BACK TO SETTINGS").assertCountEquals(2)
    }

    @Test
    fun settingsAboutHoldsCoresAndHelp() {
        // v0.3.4 (R-6): the Cores info blocks and the Help
        // "Run setup again" action fold into About — no hub
        // rows spent on either any more.
        composeRule.setContent {
            SettingsScreen(onBack = {}, onSearch = {})
        }
        composeRule.onAllNodesWithText("OPEN")[8].performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("BLASTEM NIGHTLY 2026-12-01").assertCountEquals(1)
        composeRule.onAllNodesWithText("GENESIS PLUS GX V1.7.4").assertCountEquals(1)
        composeRule.onAllNodesWithText("RUN SETUP AGAIN").assertCountEquals(2)
        composeRule.onAllNodesWithText("BACK TO SETTINGS").assertCountEquals(2)
    }

    // One test per step: createComposeRule's setContent can only
    // be called once per test, so the four steps are four tests.
    @Test
    fun onboardingStep1Welcome() {
        // Step 1 (Welcome): the wordmark step, action visible.
        // "SET UP ARCADIA" appears twice: the header headline
        // and the action blade. The step label is body text, so
        // it keeps its case: "Step 1 of 5".
        composeRule.setContent { OnboardingScreen(onFinish = {}, startStep = 0) }
        composeRule.onAllNodesWithText("Step 1 of 5").assertCountEquals(1)
        composeRule.onAllNodesWithText("SET UP ARCADIA").assertCountEquals(2)
        composeRule.onAllNodesWithText("SKIP FOR NOW").assertCountEquals(1)
    }

    @Test
    fun onboardingStep3BiosHasNoSg1000() {
        // Step 3 (BIOS): six rows, no SG-1000, regions named.
        composeRule.setContent { OnboardingScreen(onFinish = {}, startStep = 2) }
        composeRule.onAllNodesWithText("Step 3 of 5").assertCountEquals(1)
        composeRule.onAllNodesWithText("CONTINUE").assertCountEquals(1)
        composeRule.onAllNodesWithText("SG-1000").assertCountEquals(0)
    }

    @Test
    fun onboardingStep4BoxArtOffersOnlineFetch() {
        // Step 4 (Box art): the online-fetch option is the default.
        composeRule.setContent { OnboardingScreen(onFinish = {}, startStep = 3) }
        composeRule.onAllNodesWithText("Step 4 of 5").assertCountEquals(1)
        composeRule.onAllNodesWithText("COVERS FOLDER + ONLINE FETCH + GENERATED COVERS").assertCountEquals(1)
        composeRule.onAllNodesWithText("CONTINUE").assertCountEquals(1)
    }

    @Test
    fun onboardingStep5DisplayIsLastNoControlsStep() {
        // Step 5 (Display & theme): no Controls step after it.
        composeRule.setContent { OnboardingScreen(onFinish = {}, startStep = 4) }
        composeRule.onAllNodesWithText("Step 5 of 5").assertCountEquals(1)
        composeRule.onAllNodesWithText("CONTINUE").assertCountEquals(1)
        composeRule.onAllNodesWithText("GAMEPAD").assertCountEquals(0)
    }

    @Test
    fun pauseBladeSlidesInFromTheLeft() {
        val entry = GameEntry(
            id = "1",
            fileName = "Sonic The Hedgehog 2.md",
            title = "Sonic The Hedgehog 2",
            system = GameSystem.GENESIS,
            sizeBytes = 1024 * 1024,
            uri = "content://test/sonic.md",
        )
        // v0.2.2: the capture starts here now (it moved off the
        // game page). Clear any leaked capture state — including
        // the live file — so the Start blade is the one shown.
        val context: android.content.Context =
            androidx.test.core.app.ApplicationProvider.getApplicationContext()
        DiagnosticsCapture.reset()
        try {
            DiagnosticsCapture.liveFile(context).delete()
        } catch (_: Exception) {
        }
        composeRule.setContent {
            PauseBlade(
                entry = entry,
                session = null,
                status = "",
                onStatus = {},
                onResume = {},
                onQuit = {},
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PAUSED").assertIsDisplayed()
        composeRule.onNodeWithText("RESUME").assertIsDisplayed()
        composeRule.onNodeWithText("SAVE STATE").assertIsDisplayed()
        composeRule.onNodeWithText("QUIT TO LIBRARY").assertIsDisplayed()
        composeRule.onAllNodesWithText("START DIAGNOSTICS CAPTURE").assertCountEquals(1)
        DiagnosticsCapture.reset()
    }

    @Test
    fun formatSizeUnits() {
        assertEquals("512 B", formatSize(512))
        assertEquals("2 KB", formatSize(2048))
        assertEquals("1.0 MB", formatSize(1024 * 1024))
    }
}
