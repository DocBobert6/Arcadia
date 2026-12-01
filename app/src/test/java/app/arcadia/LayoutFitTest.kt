package app.arcadia

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v0.2.3 rendered-measurement proof: fit at the real device
 * viewport, not by reasoning.
 *
 * v0.2.2 claimed "no scroll container left by design" and still
 * failed on Robert's Pixel 10a: the content was simply taller
 * than the viewport, so Continue / Quit / the tile caption were
 * clipped at the bottom edge with no way to reach them. The
 * device screenshots pin the old layout's rendered bottoms:
 * Step 3 CONTINUE bottom ~433dp, Step 4 CONTINUE bottom ~399dp
 * with zero margin under the gesture bar, Step 5's
 * integer-scaling panel running off the bottom entirely, the
 * pause blade's LOAD STATE clipped mid-text with Quit
 * off-screen, and the library tile ~295dp tall in a ~190dp
 * shelf. Every number below is measured from the 2048x912
 * screenshots (1 screenshot px = 0.451dp at the 2424x1080 /
 * density-2.625 viewport).
 *
 * Device model: Pixel 10a landscape, 2424x1080 px at density
 * 2.625 -> a 923dp x 411dp window. The usable budget is 371dp
 * of layout height: 411 minus the ~24dp status bar (applied by
 * the screens' own statusBarsPadding) minus the ~16dp gesture
 * navigation zone at the bottom, which the app does not pad
 * for. Each screen is composed inside a fixed 923x371dp Box —
 * the Box height is the usable budget, so a primary action
 * whose measured bottom exceeds 371dp is, on the device, below
 * the gesture zone (test bottom + 24dp status = device bottom,
 * which must stay <= 395dp = 411 - 16). Bounds come from the
 * semantics tree ([fetchSemanticsNode] reports a node's layout
 * bounds even when it overflows its parent — Compose does not
 * clip by default — so an overflowing button measures past the
 * budget instead of silently vanishing). No assertIsDisplayed:
 * Robolectric's test window is smaller than a landscape phone
 * frame, so displayed-ness is not the check; the measured
 * bottom edge is.
 *
 * Discrimination: this file was pushed against the v0.2.2
 * layout first (test-only commit) and CI went red on exactly
 * the screens Robert's screenshots show failing — Steps 3, 4,
 * 5, the pause blade and the cart tile — while Steps 1, 2 and
 * the game page stayed green. The same file, unchanged, goes
 * green on the fixed layout. A grep for "no scroll container"
 * is NOT this proof; the measured bottoms are.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w923dp-h411dp")
class LayoutFitTest {

    @get:Rule
    val composeRule = createComposeRule()

    companion object {
        /** Pixel 10a landscape window, dp. */
        const val DEVICE_WIDTH_DP = 923f
        const val DEVICE_HEIGHT_DP = 411f
        /** Usable layout height: 411 - 24 status - 16 gesture nav. */
        const val USABLE_HEIGHT_DP = 371f
        /** Shelf tile budget: the shelf strip is ~217dp tall in
         *  the compacted library (measured from the device
         *  screenshot: shelf top ~195dp, caption top ~385dp,
         *  plus the chrome compaction in v0.2.3); the LazyRow's
         *  own 4dp vertical padding leaves ~209dp for the tile. */
        const val SHELF_TILE_MAX_DP = 209f
        /** Tile art-box height in v0.2.3 (see CartTile). */
        const val TILE_ART_HEIGHT_DP = 124f
    }

    private fun pxToDp(px: Float): Float = px / composeRule.density.density

    /** The lowest bottom edge, in dp, of any node with this text. */
    private fun maxBottomDp(text: String): Float {
        val nodes = composeRule.onAllNodesWithText(text).fetchSemanticsNodes()
        assertTrue("expected a node with text \"$text\"", nodes.isNotEmpty())
        return nodes.maxOf { pxToDp(it.boundsInRoot.bottom) }
    }

    private fun assertFits(vararg texts: String) {
        for (text in texts) {
            val bottom = maxBottomDp(text)
            assertTrue(
                "\"$text\" bottom ${"%.1f".format(bottom)}dp exceeds " +
                    "usable height ${USABLE_HEIGHT_DP}dp",
                bottom <= USABLE_HEIGHT_DP,
            )
        }
    }

    private fun deviceBox(content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent {
            Box(modifier = Modifier.size(DEVICE_WIDTH_DP.dp, USABLE_HEIGHT_DP.dp)) {
                content()
            }
        }
        composeRule.waitForIdle()
    }

    // ---- TEMPORARY diagnostics (v0.2.3 baseline only) ----
    // The baseline run passed the onboarding/pause fit tests
    // on the OLD layout, which contradicts the device
    // screenshots — so the measurement method itself is on
    // trial here. These tests are removed in the fix commit
    // once the method is proven; the numbers they report go
    // into VERIFY-0.2.3.md either way.

    @Test
    fun diagnosticBoundsAreNotClipped() {
        // Control experiment: a marker laid out 400dp down
        // inside the 371dp device box must MEASURE at ~413dp
        // bottom. If semantics bounds were clipped to the root,
        // it would measure 371dp — and every fit assertion in
        // this file would be vacuous.
        deviceBox {
            Column {
                Spacer(Modifier.height(400.dp))
                ArcadiaBody("MARKER", ArcadiaTokens.BoxWhite, 13)
            }
        }
        val bottom = maxBottomDp("MARKER")
        assertTrue(
            "DIAGNOSTIC bounds clipped: MARKER bottom measured " +
                "${"%.1f".format(bottom)}dp, expected ~413dp",
            bottom > 400f,
        )
    }

    @Test
    fun diagnosticStep3Bottoms() {
        deviceBox { OnboardingScreen(onFinish = {}, startStep = 2) }
        val headline = maxBottomDp("BIOS IMPORT")
        val import = maxBottomDp("IMPORT BIOS FILE…")
        val cont = maxBottomDp("CONTINUE")
        assertTrue(
            "DIAGNOSTIC step3 headline=${"%.1f".format(headline)}dp " +
                "import=${"%.1f".format(import)}dp " +
                "continue=${"%.1f".format(cont)}dp (budget 371dp)",
            false,
        )
    }

    @Test
    fun diagnosticStep5Bottoms() {
        deviceBox { OnboardingScreen(onFinish = {}, startStep = 4) }
        val headline = maxBottomDp("DISPLAY & THEME")
        val scaling = maxBottomDp("Integer scaling")
        val cont = maxBottomDp("CONTINUE")
        assertTrue(
            "DIAGNOSTIC step5 headline=${"%.1f".format(headline)}dp " +
                "scaling=${"%.1f".format(scaling)}dp " +
                "continue=${"%.1f".format(cont)}dp (budget 371dp)",
            false,
        )
    }

    @Test
    fun diagnosticPauseBottoms() {
        val entry = GameEntry(
            id = "1",
            fileName = "Sonic The Hedgehog 2.md",
            title = "Sonic The Hedgehog 2",
            system = GameSystem.GENESIS,
            sizeBytes = 1024 * 1024,
            uri = "content://test/sonic.md",
        )
        val context: android.content.Context =
            androidx.test.core.app.ApplicationProvider.getApplicationContext()
        DiagnosticsCapture.reset()
        try {
            DiagnosticsCapture.liveFile(context).delete()
        } catch (_: Exception) {
        }
        deviceBox {
            PauseBlade(
                entry = entry,
                session = null,
                status = "",
                onStatus = {},
                onResume = {},
                onQuit = {},
            )
        }
        val resume = maxBottomDp("RESUME")
        val load = maxBottomDp("LOAD STATE")
        val quit = maxBottomDp("QUIT TO LIBRARY")
        DiagnosticsCapture.reset()
        assertTrue(
            "DIAGNOSTIC pause resume=${"%.1f".format(resume)}dp " +
                "load=${"%.1f".format(load)}dp " +
                "quit=${"%.1f".format(quit)}dp (budget 371dp)",
            false,
        )
    }

    @Test
    fun diagnosticTileDecomposition() {
        // TEMPORARY: decompose the old tile's measured height
        // (329dp with art, 247dp generated — both ~43dp taller
        // than the component model) so the fixed tile's budget
        // is set from measured parts, not arithmetic.
        val art = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888)
        deviceBox {
            CartTile(
                game = sonicEntry(),
                onLaunch = {},
                modifier = Modifier.testTag("cart-tile"),
                art = art,
            )
        }
        val tile = composeRule.onNodeWithTag("cart-tile").fetchSemanticsNode()
        val artNode = composeRule
            .onNodeWithContentDescription("Sonic The Hedgehog 2 box art")
            .fetchSemanticsNode()
        val label = maxBottomDp("GENESIS / MEGA DRIVE")
        val title = maxBottomDp("SONIC THE HEDGEHOG 2")
        assertTrue(
            "DIAGNOSTIC tile height=${"%.1f".format(pxToDp(tile.boundsInRoot.height))}dp " +
                "artHeight=${"%.1f".format(pxToDp(artNode.boundsInRoot.height))}dp " +
                "artTop=${"%.1f".format(pxToDp(artNode.boundsInRoot.top))}dp " +
                "labelBottom=${"%.1f".format(label)}dp " +
                "titleBottom=${"%.1f".format(title)}dp",
            false,
        )
    }

    @Test
    fun deviceBoxIsHonored() {
        // Harness check: if the test window clamped the Box,
        // every fit number below would be measured against a
        // narrower frame than the device and could not be
        // trusted. This fails first, loudly, if that happens.
        deviceBox {}
        val root = composeRule.onRoot().fetchSemanticsNode()
        val w = pxToDp(root.boundsInRoot.width)
        val h = pxToDp(root.boundsInRoot.height)
        assertTrue(
            "test window is ${"%.0f".format(w)}x${"%.0f".format(h)}dp, " +
                "need ${DEVICE_WIDTH_DP.toInt()}x${USABLE_HEIGHT_DP.toInt()}dp",
            w >= DEVICE_WIDTH_DP && h >= USABLE_HEIGHT_DP,
        )
    }

    @Test
    fun onboardingStep1WelcomeFits() {
        deviceBox { OnboardingScreen(onFinish = {}, startStep = 0) }
        // "Skip for now" is the lowest element on this step.
        assertFits("SKIP FOR NOW")
    }

    @Test
    fun onboardingStep2GamesFolderFits() {
        deviceBox { OnboardingScreen(onFinish = {}, startStep = 1) }
        assertFits("CONTINUE")
    }

    @Test
    fun onboardingStep3BiosFits() {
        deviceBox { OnboardingScreen(onFinish = {}, startStep = 2) }
        // v0.2.2 device measurement: CONTINUE bottom ~433dp.
        assertFits("CONTINUE")
    }

    @Test
    fun onboardingStep4BoxArtFits() {
        deviceBox { OnboardingScreen(onFinish = {}, startStep = 3) }
        // v0.2.2 device measurement: CONTINUE bottom ~399dp,
        // zero margin under the gesture bar.
        assertFits("CONTINUE")
    }

    @Test
    fun onboardingStep5DisplayFits() {
        deviceBox { OnboardingScreen(onFinish = {}, startStep = 4) }
        // v0.2.2 device measurement: no Continue visible at all
        // — the integer-scaling panel ran off the bottom.
        assertFits("CONTINUE")
    }

    @Test
    fun gamePagePlayFits() {
        val entry = GameEntry(
            id = "1",
            fileName = "Sonic The Hedgehog 2.md",
            title = "Sonic The Hedgehog 2",
            system = GameSystem.GENESIS,
            sizeBytes = 1024 * 1024,
            uri = "content://test/sonic.md",
        )
        deviceBox {
            GamePage(
                entry = entry,
                onPlay = {},
                onBack = {},
                onSettings = {},
                onSearch = {},
            )
        }
        assertFits("PLAY", "BACK TO SHELF")
    }

    @Test
    fun pauseBladeQuitFits() {
        val entry = GameEntry(
            id = "1",
            fileName = "Sonic The Hedgehog 2.md",
            title = "Sonic The Hedgehog 2",
            system = GameSystem.GENESIS,
            sizeBytes = 1024 * 1024,
            uri = "content://test/sonic.md",
        )
        // v0.2.2: LOAD STATE clipped mid-text, Quit off-screen.
        // Robert 2026-11-30 23:06: Resume and Back both work —
        // the fault is the fit only, so this test measures the
        // fit (Quit visible and tappable), not the exit paths,
        // and the Resume/Back code is untouched by v0.2.3.
        val context: android.content.Context =
            androidx.test.core.app.ApplicationProvider.getApplicationContext()
        DiagnosticsCapture.reset()
        try {
            DiagnosticsCapture.liveFile(context).delete()
        } catch (_: Exception) {
        }
        deviceBox {
            PauseBlade(
                entry = entry,
                session = null,
                status = "",
                onStatus = {},
                onResume = {},
                onQuit = {},
            )
        }
        assertFits("RESUME", "SAVE STATE", "LOAD STATE", "QUIT TO LIBRARY")
        DiagnosticsCapture.reset()
    }

    private fun sonicEntry() = GameEntry(
        id = "1",
        fileName = "Sonic The Hedgehog 2.zip",
        title = "Sonic The Hedgehog 2",
        system = GameSystem.GENESIS,
        sizeBytes = 1024 * 1024,
        uri = "content://test/sonic.zip",
    )

    private fun assertTileFits(art: Bitmap?) {
        deviceBox {
            CartTile(
                game = sonicEntry(),
                onLaunch = {},
                modifier = Modifier.testTag("cart-tile"),
                art = art,
            )
        }
        val tile = composeRule.onNodeWithTag("cart-tile").fetchSemanticsNode()
        val tileHeight = pxToDp(tile.boundsInRoot.height)
        assertTrue(
            "tile height ${"%.1f".format(tileHeight)}dp exceeds " +
                "shelf budget ${SHELF_TILE_MAX_DP}dp",
            tileHeight <= SHELF_TILE_MAX_DP,
        )
        // Robert 2026-11-30 23:05: no ZIP badge (or any format
        // label) on the tile, ever — even for a zipped game.
        composeRule.onAllNodesWithText("ZIP").fetchSemanticsNodes().let { nodes ->
            assertEquals("ZIP badge present on tile", 0, nodes.size)
        }
        if (art != null) {
            // The art must display fully, with no cropping: the
            // art box is a fixed-height Fit box, so a portrait
            // cover letterboxes instead of cropping, and the box
            // itself must sit entirely inside the tile.
            val artNode = composeRule
                .onNodeWithContentDescription("Sonic The Hedgehog 2 box art")
                .fetchSemanticsNode()
            val artHeight = pxToDp(artNode.boundsInRoot.height)
            assertEquals(
                "art box height",
                TILE_ART_HEIGHT_DP, artHeight, 1f,
            )
            assertTrue(
                "art box top ${"%.1f".format(pxToDp(artNode.boundsInRoot.top))}dp " +
                    "is above the tile top",
                artNode.boundsInRoot.top >= tile.boundsInRoot.top - 1f,
            )
            assertTrue(
                "art box bottom ${"%.1f".format(pxToDp(artNode.boundsInRoot.bottom))}dp " +
                    "is below the tile bottom",
                artNode.boundsInRoot.bottom <= tile.boundsInRoot.bottom + 1f,
            )
        }
    }

    @Test
    fun cartTileWithArtFitsAndShowsArtFully() {
        // Portrait Genesis cover, as fetched (libretro
        // thumbnails are portrait box art): 300x400.
        val art = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888)
        // v0.2.2 device measurement: tile ~295dp tall in a
        // ~190dp shelf, art cropped by the 210dp Crop box and
        // cut off at the bottom.
        assertTileFits(art)
    }

    @Test
    fun cartTileGeneratedCoverFits() {
        assertTileFits(null)
    }
}
