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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
 * The 6-step first-run onboarding (Phase 2), landscape, in
 * ArcadiaUI / Velocity Blue. Interrupt-safe: closing mid-flow
 * resumes at the first unfinished step — finished steps keep
 * their results, stored in [AppSettings]. Re-runnable from
 * Settings → Help → Run setup again, without wiping library,
 * BIOS, saves, or settings. No account, no network, no
 * permission walls — onboarding asks only for the folders the
 * user picks.
 */
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(AppSettings.onboardingStep(context)) }
    val dark = AppSettings.isDark(context)
    val bg = if (dark) ArcadiaTokens.OledBlack else ArcadiaTokens.ShelfWhite
    val ink = if (dark) ArcadiaTokens.BoxWhite else ArcadiaTokens.InkNavy

    fun done(s: Int) {
        AppSettings.completeStep(context, s)
        if (s >= 5) {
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
            .padding(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArcadiaHeadline("Set up Arcadia", ink, 30)
            ArcadiaBody("Step ${step + 1} of 6", ArcadiaTokens.SegaBlue, 14)
        }
        CheckerStrip()
        Spacer(Modifier.height(12.dp))
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (step) {
                0 -> OnboardingWelcome(ink) { done(0) }
                1 -> OnboardingGamesFolder(ink) { done(1) }
                2 -> OnboardingBios(ink) { done(2) }
                3 -> OnboardingBoxArt(ink) { done(3) }
                4 -> OnboardingDisplay(ink) { done(4) }
                else -> OnboardingControls(ink) { done(5) }
            }
        }
        if (step > 0) {
            Spacer(Modifier.height(10.dp))
            Row {
                TextBlade("Back", onClick = { step -= 1 })
            }
        }
    }
}

@Composable
private fun OnboardingWelcome(ink: androidx.compose.ui.graphics.Color, onNext: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.boot_wordmark),
            contentDescription = "ARCADIA",
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 80.dp),
        )
        ArcadiaBody(
            "Arcadia is a frontend for playing your own Sega games — " +
                "SG-1000, Master System, Game Gear, Genesis / Mega Drive and Sega CD — " +
                "with the Genesis Plus GX core.",
            ink, 16,
        )
        ArcadiaBody(
            "Free and open source, unofficial, and not affiliated with or endorsed by Sega. " +
                "No games or BIOS included — you add your own dumps.",
            ink, 16,
        )
        Spacer(Modifier.height(8.dp))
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
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ArcadiaHeadline("Point Arcadia at your games", ink, 26)
        ArcadiaBody(
            "Pick the folder your games live in. Arcadia scans it, groups files by system, " +
                "and shows the count per system. No file is copied or moved; " +
                "Arcadia remembers the folder grant.",
            ink,
        )
        BladeButton(
            if (folderUri == null) "Choose games folder…" else "Change folder…",
            onClick = { pickFolder.launch(null) },
        )
        if (scanning) {
            ArcadiaHeadline("Scanning…", ArcadiaTokens.SegaBlue, 22)
        } else if (folderUri != null) {
            ArcadiaBody("Found $total game${if (total == 1) "" else "s"}:", ink)
            for (system in GameSystem.entries) {
                val n = counts[system] ?: 0
                if (n > 0) ArcadiaBody("${system.label}: $n", ink)
            }
            if (total == 0) ArcadiaBody("No games found in this folder yet.", ink)
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BladeButton("Continue", onClick = onNext, modifier = Modifier.weight(1f))
            TextBlade("Skip — add later in Settings", onClick = onNext)
        }
    }
}

@Composable
private fun OnboardingBios(ink: androidx.compose.ui.graphics.Color, onNext: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ArcadiaHeadline("BIOS import", ink, 26)
        ArcadiaBody(
            "Only Sega CD truly needs one; everything else plays without. " +
                "Import now, or skip entirely — the same importer lives in Settings → BIOS.",
            ink,
        )
        BiosImporter(ink)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BladeButton("Continue", onClick = onNext, modifier = Modifier.weight(1f))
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
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ArcadiaHeadline("Box art", ink, 26)
        ArcadiaBody(
            "Choose where covers come from. The library is usable the moment this step ends — " +
                "art fills in afterwards, it never gates. Changeable any time in Settings → Library.",
            ink,
        )
        ChoiceBlade(
            label = "Covers folder + generated covers",
            selected = source == AppSettings.ART_BOTH,
            onClick = { choose(AppSettings.ART_BOTH) },
        )
        ChoiceBlade(
            label = "Covers folder only (generated covers as fallback)",
            selected = source == AppSettings.ART_COVERS,
            onClick = { choose(AppSettings.ART_COVERS) },
        )
        ChoiceBlade(
            label = "Generated title covers only",
            selected = source == AppSettings.ART_GENERATED,
            onClick = { choose(AppSettings.ART_GENERATED) },
        )
        if (source != AppSettings.ART_GENERATED) {
            BladeButton(
                if (coversUri == null) "Choose covers folder…" else "Change covers folder…",
                onClick = { pickCovers.launch(null) },
            )
            if (coversUri != null && coversCount != null) {
                ArcadiaBody("$coversCount cover image(s) found in the covers folder.", ink)
            } else if (coversUri == null) {
                ArcadiaBody("No covers folder yet — generated covers will fill in.", ink)
            }
        }
        Spacer(Modifier.weight(1f))
        BladeButton("Continue", onClick = onNext, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun OnboardingDisplay(ink: androidx.compose.ui.graphics.Color, onNext: () -> Unit) {
    val context = LocalContext.current
    var theme by remember { mutableStateOf(AppSettings.theme(context)) }
    var integerScaling by remember { mutableStateOf(AppSettings.integerScaling(context)) }

    fun chooseTheme(value: String) {
        theme = value
        AppSettings.setTheme(context, value)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ArcadiaHeadline("Display & theme", ink, 26)
        ArcadiaBody("Theme", ink)
        ChoiceBlade("Light", theme == AppSettings.THEME_LIGHT) { chooseTheme(AppSettings.THEME_LIGHT) }
        ChoiceBlade("Dark — OLED, true #000000 blacks", theme == AppSettings.THEME_DARK) {
            chooseTheme(AppSettings.THEME_DARK)
        }
        ChoiceBlade("System", theme == AppSettings.THEME_SYSTEM) { chooseTheme(AppSettings.THEME_SYSTEM) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArcadiaBody("Integer scaling", ink)
            BladeSwitch(checked = integerScaling, onToggle = {
                integerScaling = it
                AppSettings.setIntegerScaling(context, it)
            })
        }
        ArcadiaBody(
            "CRT shaders: Off. They are optional per-console presets to try later " +
                "in Settings → Display (Phase 3). Sharp integer-scaled pixels are " +
                "Arcadia's reference image.",
            ink,
        )
        Spacer(Modifier.weight(1f))
        BladeButton("Continue", onClick = onNext, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun OnboardingControls(ink: androidx.compose.ui.graphics.Color, onNext: () -> Unit) {
    val context = LocalContext.current
    var input by remember { mutableStateOf(AppSettings.primaryInput(context)) }
    var haptics by remember { mutableStateOf(AppSettings.hapticsEnabled(context)) }
    var topSystem by remember { mutableStateOf<GameSystem?>(null) }

    LaunchedEffect(Unit) {
        val folder = LibraryStore.savedFolderUri(context)
        if (folder != null) {
            val entries = withContext(Dispatchers.IO) {
                try {
                    LibraryScan.scan(LibraryStore.scanFolder(context, folder))
                } catch (_: Exception) {
                    emptyList()
                }
            }
            val counts = LibraryScan.counts(entries)
            topSystem = GameSystem.entries.maxByOrNull { counts[it] ?: 0 }
                ?.takeIf { (counts[it] ?: 0) > 0 }
        }
    }

    fun choose(value: String) {
        input = value
        AppSettings.setPrimaryInput(context, value)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ArcadiaHeadline("Controls", ink, 26)
        ArcadiaBody("Pick your primary input:", ink)
        ChoiceBlade("Gamepad", input == AppSettings.INPUT_GAMEPAD) { choose(AppSettings.INPUT_GAMEPAD) }
        ChoiceBlade("Touch overlay", input == AppSettings.INPUT_TOUCH) { choose(AppSettings.INPUT_TOUCH) }
        ChoiceBlade("Both", input == AppSettings.INPUT_BOTH) { choose(AppSettings.INPUT_BOTH) }
        ArcadiaBody(
            "Touch overlay: D-pad + the console's action buttons + Start, on the edges " +
                "of the screen, never over the centre" +
                (if (topSystem != null) " — shown for ${topSystem!!.label}, your most-scanned system." else "."),
            ink,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArcadiaBody("Haptics", ink)
            BladeSwitch(checked = haptics, onToggle = {
                haptics = it
                AppSettings.setHapticsEnabled(context, it)
            })
        }
        ArcadiaBody(
            "Haptics are on by default. Per-control feel, adjustable per console, " +
                "arrives in Phase 3.",
            ArcadiaTokens.Slate, 12,
        )
        Spacer(Modifier.weight(1f))
        BladeButton("Finish — open the library", onClick = onNext, modifier = Modifier.fillMaxWidth())
    }
}

/** A full-width choice blade: selected = solid Sega blue, else navy.
 *  [onClick] is last so call sites can use a trailing lambda. */
@Composable
fun ChoiceBlade(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(ArcadiaBladeShape)
            .background(if (selected) ArcadiaTokens.SegaBlue else ArcadiaTokens.InkNavy)
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        AText(
            text = label.uppercase(),
            color = ArcadiaTokens.BoxWhite,
            fontFamily = ArcadiaFonts.headline,
            fontWeight = FontWeight.Bold,
            fontStyle = FontStyle.Italic,
            fontSizeSp = 18,
        )
    }
}
