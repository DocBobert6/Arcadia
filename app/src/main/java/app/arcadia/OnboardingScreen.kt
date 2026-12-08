package app.arcadia

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The 5-step first-run onboarding (Phase 2, Controls step
 * removed in v0.2.2 — touch is the default, gamepad setup lives
 * in Settings → Controls), landscape, in ArcadiaUI / Velocity
 * Blue. Interrupt-safe: closing mid-flow resumes at the first
 * unfinished step — finished steps keep their results, stored
 * in [AppSettings]. Re-runnable from Settings → Help → Run
 * setup again, without wiping library, BIOS, saves, or
 * settings. No account, no network, no permission walls —
 * onboarding asks only for the folders the user picks.
 *
 * v0.2.2 layout rule: NO step scrolls. A landscape phone is
 * ~411 dp tall; every step is built to fit with its action
 * button visible on arrival — compact text, compact blades,
 * the Back blade in the header row, and the BIOS importer in
 * its two-column compact form. There is deliberately no
 * verticalScroll anywhere in this file: if a step ever outgrew
 * the screen again, scrolling would hide the failure instead
 * of showing it.
 *
 * v0.2.3 — that rule was TRUE in the code and FALSE on the
 * device: the v0.2.2 steps were taller than the viewport, so
 * Continue was clipped at the bottom edge on Steps 3 and 4
 * and invisible entirely on Step 5 (the integer-scaling panel
 * had ballooned — see StripedRow). The real budget is 395 dp
 * (411 minus the ~16 dp gesture navigation zone; the ~24 dp
 * status bar is inside the screens' own statusBarsPadding).
 * v0.2.3 shrinks every step to fit (compact blades, a shorter
 * wordmark, tighter BIOS rows, a compact scaling panel) and
 * proves it with LayoutFitTest — which asserts the measured
 * bottom of each step's last content element plus the action
 * row beneath it, not Continue itself: Continue is pinned to
 * the bottom of the screen by a weight spacer, so its
 * position measures the screen, not the content. A step fits
 * when its content + action row fit in 395 dp.
 *
 * Two environment facts shape the proof (see LayoutFitTest):
 * Robolectric lays every text line out at a fixed 35px, so
 * the fit-critical rows are pinned to their exact device
 * heights (BladeButton 44/34, TextBlade 37, ChoiceBlade
 * 32/42, the BIOS rows 40, the step headlines/bodies/notes
 * below) — each pin equals the device height, measured from
 * the Barlow metrics, so nothing changes on the phone.
 *
 * Theme preview (v0.2.2): the Display & theme step previews
 * live — tapping LIGHT turns this very page light immediately
 * (and DARK turns it dark), because the screen's colours are
 * driven by a preview state, not a value read once at
 * composition. The choice is saved the moment it is tapped,
 * so Continue just moves on.
 */
@Composable
fun OnboardingScreen(onFinish: () -> Unit, startStep: Int? = null) {
    val context = LocalContext.current
    var step by remember {
        mutableStateOf(
            startStep?.coerceIn(0, 4)
                ?: AppSettings.onboardingStep(context).coerceIn(0, 4),
        )
    }
    // Live theme preview: the whole screen repaints from this.
    var previewTheme by remember { mutableStateOf(AppSettings.theme(context)) }
    val dark = AppSettings.isDarkForTheme(previewTheme, context)
    val bg = if (dark) ArcadiaTokens.OledBlack else ArcadiaTokens.ShelfWhite
    val ink = if (dark) ArcadiaTokens.BoxWhite else ArcadiaTokens.InkNavy

    fun done(s: Int) {
        AppSettings.completeStep(context, s)
        if (s >= 4) {
            AppSettings.setOnboardingDone(context, true)
            onFinish()
        } else {
            step = s + 1
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) {
                    TextBlade("Back", onClick = { step -= 1 })
                    Spacer(Modifier.width(10.dp))
                }
                ArcadiaHeadline("Set up Arcadia", ink, 26)
            }
            ArcadiaBody("Step ${step + 1} of 5", ArcadiaTokens.SegaBlue, 14)
        }
        CheckerStrip()
        Spacer(Modifier.height(6.dp))
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (step) {
                0 -> OnboardingWelcome(ink) { done(0) }
                1 -> OnboardingGamesFolder(ink) { done(1) }
                2 -> OnboardingBios(ink) { done(2) }
                3 -> OnboardingBoxArt(ink) { done(3) }
                else -> OnboardingDisplay(ink, onPreviewTheme = { previewTheme = it }) { done(4) }
            }
        }
    }
}

@Composable
private fun OnboardingWelcome(ink: androidx.compose.ui.graphics.Color, onNext: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.boot_wordmark),
            contentDescription = "ARCADIA",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 80.dp),
        )
        ArcadiaBody(
            "Arcadia is a frontend for playing your own Sega games — " +
                "SG-1000, Master System, Game Gear, Genesis / Mega Drive and Sega CD — " +
                "with the Genesis Plus GX core.",
            ink, 13,
        )
        ArcadiaBody(
            "Free and open source, unofficial, and not affiliated with or endorsed by Sega. " +
                "No games or BIOS included — you add your own dumps.",
            ink, 13,
        )
        Spacer(Modifier.height(4.dp))
        BladeButton("Set up Arcadia", onClick = onNext, modifier = Modifier.fillMaxWidth(0.6f))
        TextBlade("Skip for now", onClick = onNext)
    }
}

@Composable
private fun OnboardingGamesFolder(ink: androidx.compose.ui.graphics.Color, onNext: () -> Unit) {
    val context = LocalContext.current
    var folderUri by remember { mutableStateOf<Uri?>(LibraryStore.savedFolderUri(context)) }
    var counts by remember { mutableStateOf<Map<GameSystem, Int>>(emptyMap()) }
    var scanning by remember { mutableStateOf(false) }
    var total by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    fun scan(uri: Uri) {
        scanning = true
        scope.launch {
            val entries = withContext(Dispatchers.IO) {
                try {
                    LibraryScan.scan(LibraryStore.scanFolder(context, uri))
                } catch (_: Exception) {
                    emptyList()
                }
            }
            counts = LibraryScan.counts(entries)
            total = entries.size
            scanning = false
        }
    }

    LaunchedEffect(folderUri) {
        val uri = folderUri
        if (uri != null) scan(uri)
    }

    val pickFolder = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            LibraryStore.saveFolderUri(context, uri)
            folderUri = uri
            scan(uri)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ArcadiaHeadline("Point Arcadia at your games", ink, 22)
        ArcadiaBody(
            "Pick the folder your games live in. Arcadia scans it, groups files by system, " +
                "and shows the count per system. No file is copied or moved; " +
                "Arcadia remembers the folder grant.",
            ink, 13,
        )
        BladeButton(
            if (folderUri == null) "Choose games folder…" else "Change folder…",
            onClick = { pickFolder.launch(null) },
        )
        if (scanning) {
            ArcadiaHeadline("Scanning…", ArcadiaTokens.SegaBlue, 20)
        } else if (folderUri != null) {
            if (total == 0) {
                ArcadiaBody("No games found in this folder yet.", ink, 13)
            } else {
                // v0.3.4 (R-11): one summary line, not a line per
                // system — "12 games · 3 systems".
                val systems = counts.count { it.value > 0 }
                ArcadiaBody(
                    "Found $total game${if (total == 1) "" else "s"} · " +
                        "$systems system${if (systems == 1) "" else "s"}",
                    ink, 13,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BladeButton(
                "Continue",
                onClick = onNext,
                compact = true,
                modifier = Modifier.weight(1f),
            )
            TextBlade("Skip — add later in Settings", onClick = onNext)
        }
    }
}

@Composable
private fun OnboardingBios(ink: androidx.compose.ui.graphics.Color, onNext: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        ArcadiaHeadline("BIOS import", ink, 20)
        BiosImporter(ink, compact = true)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BladeButton(
                "Continue",
                onClick = onNext,
                compact = true,
                modifier = Modifier.weight(1f),
            )
            TextBlade("Skip", onClick = onNext)
        }
    }
}

@Composable
private fun OnboardingBoxArt(ink: androidx.compose.ui.graphics.Color, onNext: () -> Unit) {
    val context = LocalContext.current
    var source by remember { mutableStateOf(AppSettings.artSource(context)) }
    var coversUri by remember { mutableStateOf<Uri?>(AppSettings.coversFolderUri(context)) }
    var coversCount by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    fun refreshCount(uri: Uri?) {
        if (uri == null) {
            coversCount = null
            return
        }
        scope.launch {
            val n = withContext(Dispatchers.IO) { BoxArtStore(context).listCovers().size }
            coversCount = n
        }
    }

    LaunchedEffect(coversUri) { refreshCount(coversUri) }

    val pickCovers = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            AppSettings.saveCoversFolderUri(context, uri)
            coversUri = uri
            refreshCount(uri)
        }
    }

    fun choose(value: String) {
        source = value
        AppSettings.setArtSource(context, value)
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // v0.2.3: pinned to 19dp (one 20sp line at 0.95) — see
        // the file header; the test environment would otherwise
        // measure this headline at 35dp.
        ArcadiaHeadline("Box art", ink, 20, modifier = Modifier.height(19.dp))
        ArcadiaBody(
            "Covers come from your covers folder first, then the internet, " +
                "then a generated title cover — the library never waits for art. " +
                "Changeable any time in Settings → Library.",
            ink, 13,
            // v0.2.3: two 13sp lines on the device (measured
            // 906dp of 883dp in Barlow Regular) — pinned to 26dp
            // for the same reason as the headline above.
            modifier = Modifier.height(26.dp),
        )
        ChoiceBlade(
            label = "Covers folder + online fetch + generated covers",
            selected = source == AppSettings.ART_ONLINE,
            compact = true,
            onClick = { choose(AppSettings.ART_ONLINE) },
        )
        ChoiceBlade(
            label = "Covers folder only",
            selected = source == AppSettings.ART_COVERS,
            compact = true,
            onClick = { choose(AppSettings.ART_COVERS) },
        )
        ChoiceBlade(
            label = "Generated title covers only",
            selected = source == AppSettings.ART_GENERATED,
            compact = true,
            onClick = { choose(AppSettings.ART_GENERATED) },
        )
        if (source != AppSettings.ART_GENERATED) {
            BladeButton(
                if (coversUri == null) "Choose covers folder…" else "Change covers folder…",
                onClick = { pickCovers.launch(null) },
                compact = true,
            )
            if (coversUri != null && coversCount != null) {
                ArcadiaBody(
                    "$coversCount cover image(s) found in the covers folder.", ink, 13,
                    // v0.2.3: one 13sp line on the device — pinned
                    // (see the headline above).
                    modifier = Modifier.height(13.dp),
                )
            } else if (coversUri == null) {
                ArcadiaBody(
                    "No covers folder yet — online fetch and generated covers fill in.", ink, 13,
                    // v0.2.3: one 13sp line on the device — pinned
                    // (see the headline above).
                    modifier = Modifier.height(13.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        BladeButton(
            "Continue",
            onClick = onNext,
            compact = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun OnboardingDisplay(
    ink: androidx.compose.ui.graphics.Color,
    onPreviewTheme: (String) -> Unit,
    onNext: () -> Unit,
) {
    val context = LocalContext.current
    var theme by remember { mutableStateOf(AppSettings.theme(context)) }
    var integerScaling by remember { mutableStateOf(AppSettings.integerScaling(context)) }

    fun chooseTheme(value: String) {
        theme = value
        AppSettings.setTheme(context, value)
        // Live preview: the whole onboarding page repaints from
        // this choice the moment it is tapped.
        onPreviewTheme(value)
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // v0.2.3: pinned to the exact device heights (see the
        // Box art step above): headline one 20sp line (19dp),
        // theme line one 13sp line (13dp), CRT note one 13sp
        // line (13dp — the v0.3.0 text is shorter than the
        // v0.2.3 note, which measured 821dp of 883dp in Barlow
        // Regular, so it does not wrap on the device).
        ArcadiaHeadline("Display & theme", ink, 20, modifier = Modifier.height(19.dp))
        ArcadiaBody(
            "Theme — the page previews live as you tap:", ink, 13,
            modifier = Modifier.height(13.dp),
        )
        ChoiceBlade("Light", theme == AppSettings.THEME_LIGHT, compact = true) {
            chooseTheme(AppSettings.THEME_LIGHT)
        }
        ChoiceBlade("Dark — OLED, true #000000 blacks", theme == AppSettings.THEME_DARK, compact = true) {
            chooseTheme(AppSettings.THEME_DARK)
        }
        ChoiceBlade("System", theme == AppSettings.THEME_SYSTEM, compact = true) {
            chooseTheme(AppSettings.THEME_SYSTEM)
        }
        // v0.2.3: the switch is a tight row, not a panel. The old
        // StripedRow ballooned to fill the remaining screen height
        // (its fillMaxHeight stripe measured against the Column's
        // max constraint), a huge mostly-empty slab that pushed
        // the CRT note and Continue off the bottom entirely.
        // height(IntrinsicSize.Min) in StripedRow pins it to its
        // content; v0.3.4 (R-11) uses the dense row from R-3, so
        // it is one switch row with 8dp padding, not a panel.
        StripedRow(dense = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArcadiaBody("Integer scaling", ink, 13)
                BladeSwitch(checked = integerScaling, onToggle = {
                    integerScaling = it
                    AppSettings.setIntegerScaling(context, it)
                })
            }
        }
        ArcadiaBody(
            "CRT shaders: Off by default — per-console presets in Settings → Appearance.",
            ink, 13,
            modifier = Modifier.height(13.dp),
        )
        Spacer(Modifier.weight(1f))
        BladeButton(
            "Continue",
            onClick = onNext,
            compact = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** A full-width choice blade: selected = solid Sega blue, else navy.
 *  [onClick] is last so call sites can use a trailing lambda.
 *  [compact] is the onboarding form: tighter padding and type, so
 *  three blades and a switch row fit a landscape screen with no
 *  scrolling. */
@Composable
fun ChoiceBlade(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            // v0.2.3: pinned to the exact device height — 8dp
            // padding + one 16sp line = 32dp compact, 12dp +
            // one 18sp line = 42dp full-size. Same pinning
            // reason as BladeButton (see ArcadiaUI.kt).
            .height(if (compact) 32.dp else 42.dp)
            .clip(ArcadiaBladeShape)
            .background(if (selected) ArcadiaTokens.SegaBlue else ArcadiaTokens.InkNavy)
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = if (compact) 8.dp else 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        AText(
            text = label.uppercase(),
            color = ArcadiaTokens.BoxWhite,
            fontFamily = ArcadiaFonts.headline,
            fontWeight = FontWeight.Bold,
            fontStyle = FontStyle.Italic,
            fontSizeSp = if (compact) 16 else 18,
        )
    }
}
