package app.arcadia

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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
 * 2.625 -> a 923dp x 411dp window. The fit budget is 395dp:
 * 411 minus the ~16dp gesture navigation zone at the bottom,
 * which the app does not pad for. The status bar (~24dp) is
 * inside the screens' own statusBarsPadding.
 *
 * MEASUREMENT — three things the baseline runs proved, each
 * the hard way:
 *
 * 1. `boundsInRoot` CLIPS: the AndroidX SemanticsNode docs say
 * it is "with clipping applied. To get the bounds with no
 * clipping applied, use Rect([positionInRoot], [size].toSize())"
 * — and `positionInRoot` is documented unclipped. The first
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
 * 2. A Box taller than its window is CENTERED in it. The
 * screens use fillMaxHeight, so a budget-tall Box clamps
 * overflowing children to its own bounds (old layout
 * CONTINUE/import both read exactly 383dp = 395-12 padding,
 * LOAD/Quit exactly 375dp = 395-20 padding — clamp
 * signatures, not true bottoms). But a 700dp Box in a 411dp
 * window shifted every measurement by exactly -144.5dp
 * (-(700-411)/2, confirmed by three anchors plus the marker
 * control). So the test Box and the test window are the SAME
 * height, 923x711dp (requiredSize): offset zero, no clamping,
 * and the budget is applied only by the assertion.
 *
 * 3. Continue's position measures the SCREEN, not the
 * content. Each onboarding step pins its action row to the
 * bottom with a weight spacer, so in a 711dp Box Continue
 * reads 699dp on every step, fitting or not. The fit
 * observable is therefore the bottom of each step's LAST
 * CONTENT element, plus the action row beneath it: a step
 * fits when contentBottom + gap + actionRowHeight <= 395dp.
 * The pause blade has no weight spacer, so its buttons are
 * asserted directly; the game page's PLAY is content-placed
 * too. (True old-layout bottoms from the diagnostic runs:
 * step 3 import 482dp, step 5 scaling 535dp, pause resume
 * 210 / load 423 / quit 490dp, tile 329/247dp.)
 *
 * ENVIRONMENT TRUTH (measured, not assumed): Robolectric's
 * window has NO status inset (statusBarsPadding = 0), its
 * density is 1.0 and fontScale is 1.0, and EVERY text line
 * measures a constant 35px in this environment, regardless
 * of font size or family — 13sp, 14sp and 36sp, Barlow
 * Condensed, Barlow Regular, FontFamily.Default and plain
 * BasicText all read 35.0dp. The text stack is size-blind;
 * no test-side setting fixes it. The tile +43 is exactly
 * this: stripe 45 = 35 + 10 padding, title 47 = 35 + 12.
 *
 * So the fit-critical rows are PINNED to their exact device
 * heights, each verified against the real Barlow glyph widths
 * (measured from the shipped TTFs, not estimated): BladeButton
 * 44/34dp, TextBlade 37dp, ChoiceBlade 32/42dp, the cart tile
 * stripe 23dp and title 26dp, the BIOS rows 40dp, the step
 * headlines 19dp, the step-4 body 26dp (two lines), the step-5
 * body and CRT note 13dp each (one line), the BIOS intro 13dp
 * and note 12dp (one line each). A pin equals the height the
 * row already has on the device — it changes nothing on the
 * phone, it only stops the test environment inflating it.
 * Unpinned text still inflates in the test (the step-3
 * headline and note, the step-2 body), which makes this test
 * STRICTER than the device on those steps, never looser.
 *
 * CROSS-CHECK (device, independent of this test): the new
 * layout's device heights are computed directly from its
 * structure — status bar 24dp, the true Barlow line heights
 * (measured from the shipped TTFs: every onboarding text is
 * one line except the step-2 body, step-4 body and step-1
 * body 1, which are two), and the pinned component heights.
 * Step 1: 307dp; step 2: 239dp; step 3: 358dp; step 4:
 * 344dp; step 5: 345dp; pause Quit: 323dp; tile: 195dp
 * against its 209dp shelf budget. All inside 395dp with
 * 37dp or more to spare (the tile has 14dp against its own
 * budget). The numbers are in VERIFY-0.2.3.md. The old
 * layout's screenshot bottoms (433 / 399 / off-screen /
 * ~422 / 295dp) are the baseline that motivated the fix;
 * the fix's savings are all in fixed-dp structure, so no
 * text line changes height or wraps differently on the
 * device.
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
        /** Fit budget: 411 - 16 gesture nav. The Box is 711dp
         *  tall (same as the test window — see the header) and
         *  the screens' own statusBarsPadding accounts for the
         *  status bar inside it, as on device. */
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

    /** The lowest bottom edge, in dp, of any node with any of
     *  these texts; fails if none exists. For the step-2 folder
     *  button, whose label depends on whether a folder is
     *  already picked ("Choose…" vs "Change…"). */
    private fun bottomOfEither(vararg texts: String): Float {
        val bottoms = texts.mapNotNull { text ->
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes()
                .takeIf { it.isNotEmpty() }?.maxOf { nodeBottomDp(it) }
        }
        assertTrue("expected a node with one of ${texts.toList()}", bottoms.isNotEmpty())
        return bottoms.max()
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

    /** Onboarding fit: the step's last content element plus
     *  everything beneath it (gap + action row) must fit in
     *  the budget. Continue itself is weight-pinned to the
     *  bottom of the screen, so its position cannot prove
     *  anything — the content bottom is the observable (see
     *  the header). */
    private fun assertContentFits(lastText: String, belowDp: Float) {
        val bottom = maxBottomDp(lastText)
        assertTrue(
            "\"$lastText\" bottom ${"%.1f".format(bottom)}dp + " +
                "${"%.0f".format(belowDp)}dp below it exceeds " +
                "fit budget ${FIT_BUDGET_DP}dp",
            bottom + belowDp <= FIT_BUDGET_DP,
        )
    }

    private fun deviceBox(content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent {
            // requiredSize: the Box must really be 711dp tall,
            // not clamped to the window by its parent.
            Box(modifier = Modifier.requiredSize(DEVICE_WIDTH_DP.dp, DEVICE_BOX_HEIGHT_DP.dp)) {
                content()
            }
        }
        composeRule.waitForIdle()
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
                "need ${DEVICE_WIDTH_DP.toInt()}x${DEVICE_BOX_HEIGHT_DP.toInt()}dp",
            w >= DEVICE_WIDTH_DP && h >= DEVICE_BOX_HEIGHT_DP,
        )
    }

    @Test
    fun onboardingStep1WelcomeFits() {
        deviceBox { OnboardingScreen(onFinish = {}, startStep = 0) }
        // "Skip for now" is the lowest element on this step
        // (the welcome column has no weight spacer), so its
        // bottom is the step's bottom.
        assertFits("SKIP FOR NOW")
    }

    @Test
    fun onboardingStep2GamesFolderFits() {
        deviceBox { OnboardingScreen(onFinish = {}, startStep = 1) }
        // Last content element: the folder button. Beneath it
        // sit an 8dp gap and the 37dp action row (Continue 34 /
        // Skip 37). Old-layout diagnostic: Continue read 699dp
        // — the weight spacer, not the content.
        val buttonBottom = bottomOfEither(
            "CHOOSE GAMES FOLDER…", "CHANGE FOLDER…",
        )
        assertTrue(
            "folder button bottom ${"%.1f".format(buttonBottom)}dp + 45dp " +
                "exceeds fit budget ${FIT_BUDGET_DP}dp",
            buttonBottom + 45f <= FIT_BUDGET_DP,
        )
    }

    @Test
    fun onboardingStep3BiosFits() {
        deviceBox { OnboardingScreen(onFinish = {}, startStep = 2) }
        // Last content element: the BIOS note. Beneath it sit
        // a 5dp gap and the 37dp action row (Continue 34 /
        // Skip 37). v0.2.2 device measurement: CONTINUE bottom
        // ~433dp; diagnostic run: import bottom 482dp.
        assertContentFits(
            "Re-import replaces a stored file; Remove deletes it.",
            belowDp = 42f,
        )
    }

    @Test
    fun onboardingStep4BoxArtFits() {
        deviceBox { OnboardingScreen(onFinish = {}, startStep = 3) }
        // Last content element: the covers note. Beneath it sit
        // a 5dp gap and the 34dp full-width Continue. v0.2.2
        // device measurement: CONTINUE bottom ~399dp, zero
        // margin under the gesture bar.
        assertContentFits(
            "No covers folder yet — online fetch and generated covers fill in.",
            belowDp = 39f,
        )
    }

    @Test
    fun onboardingStep5DisplayFits() {
        deviceBox { OnboardingScreen(onFinish = {}, startStep = 4) }
        // Last content element: the CRT note. Beneath it sit a
        // 5dp gap and the 34dp full-width Continue. v0.2.2
        // device measurement: no Continue visible at all — the
        // integer-scaling panel ran off the bottom (diagnostic
        // run: scaling bottom 535dp).
        assertContentFits(
            "CRT shaders: Off by default — per-console presets in Settings → Appearance.",
            belowDp = 39f,
        )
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
    fun gamePageShowsBlastEmDefault() {
        // v0.3.3: BlastEm IS the Genesis core — no toggle, no
        // per-game choice row any more. The spec strip names
        // BlastEm, and PLAY is still visible on arrival.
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
        composeRule.onNodeWithText("BlastEm").assertExists()
        composeRule.onNodeWithText("GENESIS PLUS GX").assertDoesNotExist()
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
        // v0.2.2: LOAD STATE clipped mid-text, Quit off-screen
        // (diagnostic run: resume 210 / load 423 / quit 490dp).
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
        // v0.3.3: the pause menu grows the overlay toggle
        // and the per-game pad switch (speed chips stay
        // hidden — all OFF by default); Save/Load share a
        // row to pay for them. Quit must still fit.
        assertFits("RESUME", "SAVE STATE", "LOAD STATE", "QUIT TO LIBRARY", "EDIT OVERLAY FOR THIS GAME", "OVERLAY ON", "PAD 6-BUTTON")
        DiagnosticsCapture.reset()
    }

    @Test
    fun overlayEditorFits() {
        // v0.3.3: the editor is one 923x411dp page — 64dp top
        // bar, the real-game canvas, 132dp bottom bar
        // (selection row + steppers row + console row) — with
        // no scrolling. The top bar's buttons must sit inside
        // the 395dp budget; the console blades must exist
        // (they sit in the bottom bar, at the very bottom edge
        // like the in-game overlay's own bottom row, so they
        // are asserted present, not budgeted). The selection
        // row (Actions / Pair / Clear / Together / Snap) sits
        // two rows above them, inside the budget. "Save" is
        // "Done" now, and the simulated picture is gone (D-1:
        // the editor sits over the real paused game).
        composeRule.setContent {
            Box(modifier = Modifier.requiredSize(923.dp, 411.dp)) {
                OverlayEditorScreen(
                    initialSystem = GameSystem.GENESIS,
                    game = null,
                    loadLayout = { OverlayLayout.DEFAULT },
                    saveLayout = { _, _ -> },
                    resetLayout = {},
                    onDone = {},
                )
            }
        }
        composeRule.waitForIdle()
        assertFits("DONE", "RESET", "BACK", "ACTIONS", "TOGETHER ON", "SNAP ON")
        composeRule.onNodeWithText("SEGA CD").assertExists()
        composeRule.onNodeWithText("GENESIS").assertExists()
        composeRule.onNodeWithText("PAIR").assertExists()
        composeRule.onNodeWithText("CLEAR").assertExists()
        composeRule.onNodeWithText("Nothing selected").assertExists()
        composeRule.onNodeWithText("SIMULATED GAME PICTURE").assertDoesNotExist()
        // All three speed chips are off by default, so the
        // editor shows the hidden-chip note (Atomic model).
        composeRule.onNodeWithText(
            "Rewind • Fast-forward • Half-speed off — enable in Settings → Controls",
        ).assertExists()
    }

    @Test
    fun editorGroupSelectionSelectsActions() {
        // v0.3.2: the Actions blade selects all the action
        // buttons as one group (Genesis 6-button: 6).
        composeRule.setContent {
            Box(modifier = Modifier.requiredSize(923.dp, 411.dp)) {
                OverlayEditorScreen(
                    initialSystem = GameSystem.GENESIS,
                    game = null,
                    loadLayout = { OverlayLayout.DEFAULT },
                    saveLayout = { _, _ -> },
                    resetLayout = {},
                    onDone = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ACTIONS").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Actions (6)").assertExists()
    }

    @Test
    fun editorPairSelectionSelectsTwo() {
        // v0.3.2: Pair mode adds a second control to the
        // selection — any two, resized together.
        composeRule.setContent {
            Box(modifier = Modifier.requiredSize(923.dp, 411.dp)) {
                OverlayEditorScreen(
                    initialSystem = GameSystem.GENESIS,
                    game = null,
                    loadLayout = { OverlayLayout.DEFAULT },
                    saveLayout = { _, _ -> },
                    resetLayout = {},
                    onDone = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PAIR").performClick()
        composeRule.waitForIdle()
        clickControl("a")
        clickControl("b")
        composeRule.onNodeWithText("A, B").assertExists()
    }

    /** Tap a control on the simulated game page, by its
     *  content description — a real touch at its centre, so
     *  the drag detector's press path runs. */
    private fun clickControl(id: String) {
        val node = composeRule
            .onNodeWithContentDescription("Overlay control $id")
            .fetchSemanticsNode()
        val center = node.boundsInRoot.center
        composeRule.onRoot().performTouchInput { click(center) }
        composeRule.waitForIdle()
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
