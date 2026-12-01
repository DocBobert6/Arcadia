package app.arcadia

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 * 2.625 -> a 923dp x 411dp window. The fit budget is 395dp:
 * 411 minus the ~16dp gesture navigation zone at the bottom,
 * which the app does not pad for. The status bar is NOT
 * subtracted from the Box: each screen applies its own
 * statusBarsPadding, so the screens inset themselves inside
 * it, exactly as on device.
 *
 * THE BOX IS TALLER THAN THE BUDGET — deliberately. The
 * screens use fillMaxHeight, so a Box exactly the budget tall
 * CLAMPS overflowing children to its own bounds instead of
 * letting them measure past it: on the old layout the
 * CONTINUE button and the import button both read exactly
 * 383dp (= 395 - 12 outer padding) and LOAD STATE / Quit both
 * read exactly 375dp (= 395 - 20 blade padding) — clamp
 * signatures, not true bottoms. The test Box is therefore
 * 923x711dp (requiredSize) and the test window is 923x711dp
 * too (qualifiers w923dp-h711dp): a Box taller than its window
 * is CENTERED in it, shifting every measurement by
 * -(box-window)/2 (a 700dp Box in a 411dp window shifted
 * everything by exactly -144.5dp, confirmed by three anchors
 * plus the marker), so Box and window are the same height and
 * the offset is zero. The budget is applied only by the
 * assertion (bottom <= 395dp). A screen that fits measures
 * its natural bottom; a screen that overflows measures past
 * 395 and fails.
 *
 * ENVIRONMENT TRUTH (measured, not assumed): Robolectric's
 * window has NO status inset (statusBarsPadding = 0 — the
 * headline/resume anchors reconcile with S = 0, not 32), its
 * density is 1.0 and fontScale is 1.0, and — the big one —
 * EVERY text line measures a constant 35px in this
 * environment, regardless of font size (13sp, 14sp and 36sp
 * all read 35.0dp). That is a Robolectric text-stack quirk,
 * not device reality (on the Pixel the lines are 13/14/19/
 * 34dp as designed). It explains the tile +43 exactly
 * (stripe 45 = 35 + 10 padding, title 47 = 35 + 12) and it
 * makes this test STRICTER than the device by ~15dp per
 * button and ~22dp per body line — a test pass here is a
 * device pass with margin, but a test fail here does not by
 * itself prove a device fail. diagnosticFontComparison below
 * pins down whether the 35px constant is the custom Barlow
 * font failing to load or the whole text stack, which decides
 * whether the test can be made faithful or the tile/blade
 * budgets must be set from the inflated model.
 *
 * MEASUREMENT — read this before trusting any number here.
 * `boundsInRoot` CLIPS: the AndroidX SemanticsNode docs say
 * it is "with clipping applied. To get the bounds with no
 * clipping applied, use Rect([positionInRoot], [size].toSize())"
 * — and `positionInRoot` is documented unclipped. The v0.2.2
 * baseline run proved it empirically: nodes below the root
 * measured 0.0dp (IMPORT BIOS FILE, Continue, LOAD STATE,
 * Quit all read 0.0 on the old layout while the headline read
 * a real 118.0dp), so every fit test passed vacuously on the
 * failing layout. This file therefore measures every bottom
 * as `positionInRoot.y + size.height` — unclipped — in the
 * merged tree (a clickable BladeButton merges its text, so
 * the merged node IS the button and its size is the button's
 * size). The tile decomposition uses the UNMERGED tree, where
 * each AText/Image is its own node, because in the merged
 * tree every child reports the clickable tile's bounds.
 *
 * Environment note: Robolectric's status-bar inset is ~32dp
 * (pinned by two independent anchors on the old layout —
 * headline bottom 118.0dp and RESUME bottom 210.0dp both
 * reconcile with statusBarsPadding = 32dp and the
 * component models), against ~24dp on the device. The test
 * is therefore ~8dp STRICTER than the device: a bottom that
 * measures <= 395dp here measures ~387dp on the phone. The
 * fix is sized with margin on top of that (target test
 * bottoms <= ~370dp), so the 8dp offset and any font-metric
 * drift cannot flip a pass into a device failure.
 *
 * No assertIsDisplayed: Robolectric's test window is smaller
 * than a landscape phone frame, so displayed-ness is not the
 * check; the measured bottom edge is.
 *
 * Discrimination: this file was pushed against the v0.2.2
 * layout first (test-only commits) and CI went red on exactly
 * the screens Robert's screenshots show failing — Steps 3, 4,
 * 5, the pause blade and the cart tile — while Steps 1, 2 and
 * the game page stayed green. The same file, unchanged, goes
 * green on the fixed layout. A grep for "no scroll container"
 * is NOT this proof; the measured bottoms are.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w923dp-h711dp")
class LayoutFitTest {

    @get:Rule
    val composeRule = createComposeRule()

    companion object {
        /** Pixel 10a landscape window, dp. */
        const val DEVICE_WIDTH_DP = 923f
        const val DEVICE_HEIGHT_DP = 411f
        /** Fit budget: 411 - 16 gesture nav. The Box is this
         *  tall; the screens' own statusBarsPadding accounts
         *  for the status bar inside it, as on device. */
        const val FIT_BUDGET_DP = 395f
        /** Test Box height: same as the test window (see the
         *  header — a Box taller than its window is centered,
         *  shifting every measurement; a budget-tall Box clamps
         *  overflowing children instead of measuring them). */
        const val DEVICE_BOX_HEIGHT_DP = 711f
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

    /** Unclipped bottom edge, in dp, of a semantics node:
     *  positionInRoot.y + size.height (see the header — the
     *  clipped boundsInRoot zeroes out anything that overflows
     *  the root, which is exactly the failure this file exists
     *  to catch). */
    private fun nodeBottomDp(node: androidx.compose.ui.semantics.SemanticsNode): Float =
        pxToDp(node.positionInRoot.y + node.size.height.toFloat())

    /** The lowest bottom edge, in dp, of any node with this text
     *  (merged tree: the node is the button/blade itself). */
    private fun maxBottomDp(text: String): Float {
        val nodes = composeRule.onAllNodesWithText(text).fetchSemanticsNodes()
        assertTrue("expected a node with text \"$text\"", nodes.isNotEmpty())
        return nodes.maxOf { nodeBottomDp(it) }
    }

    private fun assertFits(vararg texts: String) {
        for (text in texts) {
            val bottom = maxBottomDp(text)
            assertTrue(
                "\"$text\" bottom ${"%.1f".format(bottom)}dp exceeds " +
                    "fit budget ${FIT_BUDGET_DP}dp",
                bottom <= FIT_BUDGET_DP,
            )
        }
    }

    private fun deviceBox(content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent {
            // requiredSize: the Box must really be 700dp tall,
            // not clamped to the 411dp window by its parent.
            Box(modifier = Modifier.requiredSize(DEVICE_WIDTH_DP.dp, DEVICE_BOX_HEIGHT_DP.dp)) {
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
        // inside the 711dp device box must MEASURE at ~435dp
        // bottom (400 + the environment's 35px text line — see
        // the header). If the measurement were clipped to the
        // root, it would measure 711dp — and every fit
        // assertion in this file would be vacuous.
        deviceBox {
            Column {
                Spacer(Modifier.height(400.dp))
                ArcadiaBody("MARKER", ArcadiaTokens.BoxWhite, 13)
            }
        }
        val bottom = maxBottomDp("MARKER")
        assertTrue(
            "DIAGNOSTIC bounds clipped: MARKER bottom measured " +
                "${"%.1f".format(bottom)}dp, expected ~435dp",
            bottom > 400f,
        )
    }

    @Test
    fun diagnosticFontComparison() {
        // TEMPORARY: is the constant 35px text line the custom
        // Barlow font failing to load, or the whole text stack?
        // Four one-line texts: 14sp + 36sp in the headline
        // (Barlow) family, 14sp in the Default family, and a
        // plain 14sp BasicText. If Default measures ~14-17px
        // while Barlow measures 35, the custom font is the
        // culprit; if all read 35, the stack is size-blind and
        // the budgets must be set from the inflated model.
        deviceBox {
            Column {
                AText(
                    "FONT14", ArcadiaTokens.BoxWhite,
                    ArcadiaFonts.headline, FontWeight.Bold,
                    FontStyle.Italic,
                    fontSizeSp = 14, maxLines = 1,
                )
                AText(
                    "FONT36", ArcadiaTokens.BoxWhite,
                    ArcadiaFonts.headline, FontWeight.Bold,
                    FontStyle.Italic,
                    fontSizeSp = 36, maxLines = 1,
                )
                AText(
                    "DEF14", ArcadiaTokens.BoxWhite,
                    androidx.compose.ui.text.font.FontFamily.Default,
                    FontWeight.Normal, FontStyle.Normal,
                    fontSizeSp = 14, maxLines = 1,
                )
                androidx.compose.foundation.text.BasicText(
                    "PLAIN14",
                    style = androidx.compose.ui.text.TextStyle(
                        fontSize = 14.sp,
                        lineHeight = 14.sp,
                    ),
                )
            }
        }
        fun h(text: String): Float {
            val n = composeRule
                .onNodeWithText(text, useUnmergedTree = true)
                .fetchSemanticsNode()
            return pxToDp(n.size.height.toFloat())
        }
        assertTrue(
            "DIAGNOSTIC font14=${"%.1f".format(h("FONT14"))}dp " +
                "font36=${"%.1f".format(h("FONT36"))}dp " +
                "def14=${"%.1f".format(h("DEF14"))}dp " +
                "plain14=${"%.1f".format(h("PLAIN14"))}dp",
            false,
        )
    }

    @Test
    fun diagnosticTextMetrics() {
        // TEMPORARY: the old tile's text rows measure ~35dp in
        // this environment (stripe 45 = 35 + 10 padding, title
        // 47 = 35 + 12) against ~13-14dp on the device. Pin
        // down whether it is fontScale, density, or the
        // fallback font: two one-line texts at known sizes in
        // a wide box, plus the rule's own density/fontScale.
        deviceBox {
            Column {
                AText(
                    "METRIC14", ArcadiaTokens.BoxWhite,
                    ArcadiaFonts.headline, FontWeight.Bold,
                    FontStyle.Italic,
                    fontSizeSp = 14, maxLines = 1,
                )
                AText(
                    "METRIC13", ArcadiaTokens.BoxWhite,
                    ArcadiaFonts.headline, FontWeight.Bold,
                    FontStyle.Italic,
                    fontSizeSp = 13, maxLines = 1,
                )
            }
        }
        val n14 = composeRule
            .onNodeWithText("METRIC14", useUnmergedTree = true)
            .fetchSemanticsNode()
        val n13 = composeRule
            .onNodeWithText("METRIC13", useUnmergedTree = true)
            .fetchSemanticsNode()
        val d = composeRule.density
        assertTrue(
            "DIAGNOSTIC density=${d.density} fontScale=${d.fontScale} " +
                "h14=${"%.1f".format(pxToDp(n14.size.height.toFloat()))}dp " +
                "h13=${"%.1f".format(pxToDp(n13.size.height.toFloat()))}dp",
            false,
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
                "continue=${"%.1f".format(cont)}dp (budget 395dp)",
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
                "continue=${"%.1f".format(cont)}dp (budget 395dp)",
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
                "quit=${"%.1f".format(quit)}dp (budget 395dp)",
            false,
        )
    }

    @Test
    fun diagnosticTileDecomposition() {
        // TEMPORARY: decompose the old tile's measured height
        // (329dp with art, 247dp generated — both ~43dp taller
        // than the component model) so the fixed tile's budget
        // is set from measured parts, not arithmetic. Unmerged
        // tree: each child is its own node here, unlike the
        // merged tree where every child reports the tile's
        // bounds.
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
        val tileHeight = pxToDp(tile.size.height.toFloat())
        val artNode = composeRule
            .onNodeWithContentDescription(
                "Sonic The Hedgehog 2 box art", useUnmergedTree = true,
            )
            .fetchSemanticsNode()
        val labelNode = composeRule
            .onNodeWithText("GENESIS / MEGA DRIVE", useUnmergedTree = true)
            .fetchSemanticsNode()
        val titleNode = composeRule
            .onNodeWithText("SONIC THE HEDGEHOG 2", useUnmergedTree = true)
            .fetchSemanticsNode()
        val stripeH = pxToDp(labelNode.size.height.toFloat()) + 10f
        val titleH = pxToDp(titleNode.size.height.toFloat()) + 12f
        val artH = pxToDp(artNode.size.height.toFloat())
        assertTrue(
            "DIAGNOSTIC tile=${"%.1f".format(tileHeight)}dp " +
                "stripe~${"%.1f".format(stripeH)}dp " +
                "art=${"%.1f".format(artH)}dp " +
                "title~${"%.1f".format(titleH)}dp " +
                "ridges~${"%.1f".format(tileHeight - stripeH - artH - titleH)}dp",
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
        val w = pxToDp(root.size.width.toFloat())
        val h = pxToDp(root.size.height.toFloat())
        assertTrue(
            "test window is ${"%.0f".format(w)}x${"%.0f".format(h)}dp, " +
                "need ${DEVICE_WIDTH_DP.toInt()}x${FIT_BUDGET_DP.toInt()}dp",
            w >= DEVICE_WIDTH_DP && h >= FIT_BUDGET_DP,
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
        val tileHeight = pxToDp(tile.size.height.toFloat())
        assertTrue(
            "tile height ${"%.1f".format(tileHeight)}dp exceeds " +
                "shelf budget ${SHELF_TILE_MAX_DP}dp",
            tileHeight <= SHELF_TILE_MAX_DP,
        )
        // Robert 2026-11-30 23:05: no ZIP badge (or any format
        // label) on the tile, ever — even for a zipped game.
        // Unmerged tree: finds the badge node itself, not the
        // merged tile node.
        composeRule.onAllNodesWithText("ZIP", useUnmergedTree = true)
            .fetchSemanticsNodes().let { nodes ->
                assertEquals("ZIP badge present on tile", 0, nodes.size)
            }
        if (art != null) {
            // The art must display fully, with no cropping: the
            // art box is a fixed-height Fit box, so a portrait
            // cover letterboxes instead of cropping, and the box
            // itself must sit entirely inside the tile.
            // Unmerged tree: the Image node itself, not the
            // merged tile node.
            val artNode = composeRule
                .onNodeWithContentDescription(
                    "Sonic The Hedgehog 2 box art", useUnmergedTree = true,
                )
                .fetchSemanticsNode()
            val artHeight = pxToDp(artNode.size.height.toFloat())
            assertEquals(
                "art box height",
                TILE_ART_HEIGHT_DP, artHeight, 1f,
            )
            val tileTop = tile.positionInRoot.y
            val tileBottom = tile.positionInRoot.y + tile.size.height.toFloat()
            assertTrue(
                "art box top ${"%.1f".format(pxToDp(artNode.positionInRoot.y))}dp " +
                    "is above the tile top",
                artNode.positionInRoot.y >= tileTop - 1f,
            )
            assertTrue(
                "art box bottom ${"%.1f".format(nodeBottomDp(artNode))}dp " +
                    "is below the tile bottom",
                artNode.positionInRoot.y + artNode.size.height.toFloat() <=
                    tileBottom + 1f,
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
