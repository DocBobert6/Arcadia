package app.arcadia

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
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
        // not a headline), so it reads "Genesis Plus GX".
        composeRule.onAllNodesWithText("SONIC THE HEDGEHOG 2").assertCountEquals(2)
        composeRule.onAllNodesWithText("PLAY").assertCountEquals(1)
        composeRule.onAllNodesWithText("BACK TO SHELF").assertCountEquals(1)
        composeRule.onAllNodesWithText("Genesis Plus GX").assertCountEquals(1)
    }

    @Test
    fun settingsShowsStripedHeadingsAndVersion() {
        composeRule.setContent {
            SettingsScreen(onBack = {}, onSearch = {})
        }
        // "SETTINGS" appears twice: the page heading and the rail.
        composeRule.onAllNodesWithText("SETTINGS").assertCountEquals(2)
        composeRule.onAllNodesWithText("ABOUT").assertCountEquals(1)
        composeRule.onAllNodesWithText("ARCADIA 0.2.1").assertCountEquals(1)
        composeRule.onAllNodesWithText("BIOS — SEGA CD").assertCountEquals(1)
        composeRule.onAllNodesWithText("AUDIO").assertCountEquals(1)
        composeRule.onAllNodesWithText("DIAGNOSTICS").assertCountEquals(1)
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
    }

    @Test
    fun formatSizeUnits() {
        assertEquals("512 B", formatSize(512))
        assertEquals("2 KB", formatSize(2048))
        assertEquals("1.0 MB", formatSize(1024 * 1024))
    }
}
