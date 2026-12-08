package app.arcadia

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Settings (Phase 2): one hub page listing every section, each
 * opening its own full screen — Appearance (with a CRT shader
 * sub-page), Library (with a Box art sub-page), BIOS, Controls,
 * Haptics, Audio, Backup, About (Cores + Help folded in, v0.3.4),
 * Diagnostics. Every screen reachable, no dead ends, all in
 * ArcadiaUI with the status-bar insets from the v0.1.2 fold-in
 * kept. v0.3.4: every sub-page carries a Back blade at the TOP
 * as well as the bottom (R-2), so exiting never needs a scroll.
 *
 * The BIOS page and onboarding Step 3 share one importer
 * ([BiosImporter]); the diagnostics capture from v0.1.6/0.1.7
 * lives on the Diagnostics page, probe intact.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onRunSetup: () -> Unit = {},
) {
    val context = LocalContext.current
    val dark = AppSettings.isDark(context)
    val bg = if (dark) ArcadiaTokens.OledBlack else ArcadiaTokens.ShelfWhite
    val ink = if (dark) ArcadiaTokens.BoxWhite else ArcadiaTokens.InkNavy
    var page by remember { mutableStateOf(SettingsPage.MAIN) }

    // v0.3.1: the overlay editor is a full-screen simulated
    // game page (dark, like play) — not a page inside the
    // scrolling Settings column. The v0.3.0 stepper page lived
    // there and rendered white/light; this one replaces it
    // outright and never scrolls.
    if (page == SettingsPage.OVERLAY_EDITOR) {
        OverlayEditorScreen(
            initialSystem = GameSystem.GENESIS,
            game = null,
            loadLayout = { s -> AppSettings.overlayLayout(context, s) },
            saveLayout = { s, l ->
                // Done-on-default clears the override (v0.3.3):
                // a default identical to factory stores nothing.
                if (l.clamped() == OverlayLayout.DEFAULT) {
                    AppSettings.clearOverlayLayout(context, s)
                } else {
                    AppSettings.setOverlayLayout(context, s, l)
                }
            },
            resetLayout = { s ->
                AppSettings.clearOverlayLayout(context, s)
            },
            onFactoryDefault = { s ->
                AppSettings.clearOverlayLayout(context, s)
            },
            onDone = { page = SettingsPage.CONTROLS },
        )
        return
    }

    Row(modifier = Modifier.fillMaxSize().background(bg)) {
        LeftBladeRail(
            current = RailDestination.SETTINGS,
            onNavigate = { dest ->
                when (dest) {
                    RailDestination.LIBRARY -> onBack()
                    RailDestination.SEARCH -> onSearch()
                    RailDestination.SETTINGS -> { page = SettingsPage.MAIN }
                }
            },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                // v0.1.2 diagnosis: edge-to-edge (targetSdk 36) with
                // no insets slid the heading under the status bar.
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (page) {
                SettingsPage.MAIN -> SettingsHub(ink) { page = it }
                SettingsPage.APPEARANCE -> SettingsAppearance(ink, onOpenCrt = { page = SettingsPage.CRT }) { page = SettingsPage.MAIN }
                SettingsPage.CRT -> SettingsCrt(ink) { page = SettingsPage.APPEARANCE }
                SettingsPage.LIBRARY -> SettingsLibrary(ink, onOpenBoxArt = { page = SettingsPage.BOX_ART }) { page = SettingsPage.MAIN }
                SettingsPage.BOX_ART -> SettingsBoxArt(ink) { page = SettingsPage.LIBRARY }
                SettingsPage.BIOS -> SettingsBios(ink) { page = SettingsPage.MAIN }
                SettingsPage.CONTROLS -> SettingsControls(ink, onOpenOverlayEditor = { page = SettingsPage.OVERLAY_EDITOR }, onOpenHaptics = { page = SettingsPage.HAPTICS }) { page = SettingsPage.MAIN }
                SettingsPage.HAPTICS -> SettingsHaptics(ink) { page = SettingsPage.CONTROLS }
                // OVERLAY_EDITOR never reaches this Column: it is
                // rendered full-screen above (see the early return).
                SettingsPage.OVERLAY_EDITOR -> {}
                SettingsPage.AUDIO -> SettingsAudio(ink) { page = SettingsPage.MAIN }
                SettingsPage.BACKUP -> SettingsBackup(ink) { page = SettingsPage.MAIN }
                SettingsPage.ABOUT -> SettingsAbout(ink, onRunSetup) { page = SettingsPage.MAIN }
                SettingsPage.DIAGNOSTICS -> SettingsDiagnostics(ink) { page = SettingsPage.MAIN }
            }
        }
    }
}

private enum class SettingsPage {
    MAIN, APPEARANCE, CRT, LIBRARY, BOX_ART, BIOS, CONTROLS, HAPTICS, OVERLAY_EDITOR, AUDIO, BACKUP, ABOUT, DIAGNOSTICS
}

@Composable
private fun SettingsHeading(text: String, ink: Color) {
    Column {
        ArcadiaHeadline(text, ArcadiaTokens.SegaBlue, 26)
        Spacer(Modifier.height(4.dp))
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(ArcadiaTokens.SegaBlue),
        )
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun BackBlade(onBack: () -> Unit) {
    TextBlade("Back to Settings", onClick = onBack)
}

@Composable
private fun SettingsHub(ink: Color, onOpen: (SettingsPage) -> Unit) {
    ArcadiaHeadline("Settings", ink, 34)
    CheckerStrip()
    Spacer(Modifier.height(6.dp))
    StripedRow {
        ArcadiaHeadline("Arcadia 0.3.4", ink, 18)
    }
    // v0.3.4 (R-1/R-5/R-6): Haptics and Box art gain hub rows
    // of their own; Cores and Help fold into About and lose
    // theirs. Net: still 10 rows, but every row now has
    // substance behind it.
    HubRow("Appearance", "Theme, display, CRT shaders", ink) { onOpen(SettingsPage.APPEARANCE) }
    HubRow("Library", "Games folder", ink) { onOpen(SettingsPage.LIBRARY) }
    HubRow("Box art", "Covers folder, online fetch, art cache", ink) { onOpen(SettingsPage.BOX_ART) }
    HubRow("BIOS — Sega CD", "Import BIOS files, per-system status", ink) { onOpen(SettingsPage.BIOS) }
    HubRow("Controls", "Touch overlay, gamepad, speed controls", ink) { onOpen(SettingsPage.CONTROLS) }
    HubRow("Haptics", "Master switch, strength, per-control preview", ink) { onOpen(SettingsPage.HAPTICS) }
    HubRow("Audio", "Low-pass, Nuked FM, Butterworth filters", ink) { onOpen(SettingsPage.AUDIO) }
    HubRow("Backup", "What is kept, export settings", ink) { onOpen(SettingsPage.BACKUP) }
    HubRow("About", "Arcadia 0.3.4, cores, licences, help", ink) { onOpen(SettingsPage.ABOUT) }
    HubRow("Diagnostics", "Library scan, diagnostics capture", ink) { onOpen(SettingsPage.DIAGNOSTICS) }
}

@Composable
private fun HubRow(title: String, subtitle: String, ink: Color, onClick: () -> Unit) {
    StripedRow {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ArcadiaHeadline(title, ink, 18)
                ArcadiaBody(subtitle, ArcadiaTokens.Slate, 13)
            }
            TextBlade("Open", onClick = onClick)
        }
    }
}

@Composable
private fun SettingsAppearance(ink: Color, onOpenCrt: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var theme by remember { mutableStateOf(AppSettings.theme(context)) }
    var integerScaling by remember { mutableStateOf(AppSettings.integerScaling(context)) }

    BackBlade(onBack)
    SettingsHeading("Appearance", ink)
    ArcadiaBody("Theme", ink)
    ChoiceBlade("Light", theme == AppSettings.THEME_LIGHT) {
        theme = AppSettings.THEME_LIGHT; AppSettings.setTheme(context, theme)
    }
    ChoiceBlade("Dark — OLED, true #000000 blacks", theme == AppSettings.THEME_DARK) {
        theme = AppSettings.THEME_DARK; AppSettings.setTheme(context, theme)
    }
    ChoiceBlade("System", theme == AppSettings.THEME_SYSTEM) {
        theme = AppSettings.THEME_SYSTEM; AppSettings.setTheme(context, theme)
    }
    // v0.3.4 (R-3): a switch-only row — dense padding, no
    // description block to protect.
    StripedRow(dense = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArcadiaBody("Integer scaling", ink)
            BladeSwitch(checked = integerScaling, onToggle = {
                integerScaling = it; AppSettings.setIntegerScaling(context, it)
            })
        }
    }
    // v0.3.4 (R-4): the CRT rows live on their own sub-page
    // now — Appearance keeps only the link. ~550dp of fat
    // rows off this page.
    HubRow("CRT shader", "Per-console presets — Ember, Beacon, Matinee, Frost", ink) { onOpenCrt() }
    Spacer(Modifier.height(8.dp))
    BackBlade(onBack)
}

/**
 * v0.3.4 (R-4): the CRT shader block moves off Appearance
 * into its own sub-page — five compact rows, one per console
 * (Off vs its era preset), the per-row descriptions dropped:
 * the preset names (Ember / Beacon / Matinee / Frost) carry
 * the identity now. Appearance drops ~550dp to ~150dp.
 */
@Composable
private fun SettingsCrt(ink: Color, onBack: () -> Unit) {
    val context = LocalContext.current

    BackBlade(onBack)
    SettingsHeading("CRT shader", ink)
    ArcadiaBody(
        "Optional, per console, OFF by default. Sharp integer-scaled pixels " +
            "are Arcadia's reference image; a preset is an authenticity layer " +
            "for the set a player actually had that year — never one generic " +
            "“retro” filter. Game Gear gets an LCD simulation, not a CRT preset.",
        ink,
    )
    // Phase 3: one preset per console, remembered separately.
    // Each console offers Off and its own era preset only.
    for (system in GameSystem.entries) {
        val preset = CrtPresets.presetFor(system)
        var chosen by remember(system) {
            mutableStateOf(AppSettings.crtPreset(context, system))
        }
        StripedRow {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ArcadiaHeadline(system.label, ink, 18)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        ChoiceBlade(
                            "Off — sharp",
                            chosen == CrtPreset.OFF,
                            compact = true,
                        ) {
                            chosen = CrtPreset.OFF
                            AppSettings.setCrtPreset(context, system, chosen)
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        ChoiceBlade(
                            preset.label,
                            chosen == preset,
                            compact = true,
                        ) {
                            chosen = preset
                            AppSettings.setCrtPreset(context, system, chosen)
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    BackBlade(onBack)
}

@Composable
private fun SettingsLibrary(ink: Color, onOpenBoxArt: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var folderUri by remember { mutableStateOf<Uri?>(LibraryStore.savedFolderUri(context)) }

    val pickFolder = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            LibraryStore.saveFolderUri(context, uri)
            folderUri = uri
        }
    }

    BackBlade(onBack)
    SettingsHeading("Library", ink)
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaHeadline("Games folder", ink, 18)
            ArcadiaBody(
                if (folderUri == null) "No games folder picked yet."
                else "Games folder picked. Nothing is copied or moved.",
                ink,
            )
            val report = LibraryStore.lastReport
            if (report != null) {
                ArcadiaBody(
                    "Last scan: ${report.gamesFound} games found " +
                        "(${report.directoriesVisited} folders, ${report.filesSeen} files, " +
                        "${report.zipFilesSeen} zips).",
                    ink, 13,
                )
            }
        }
    }
    BladeButton(
        if (folderUri == null) "Choose games folder…" else "Change games folder…",
        onClick = { pickFolder.launch(null) },
        modifier = Modifier.fillMaxWidth(),
    )
    // v0.3.4 (R-5): Box art is its own hub page now —
    // Library had two H1 headings, the only page that did.
    HubRow("Box art", "Covers folder, online fetch, art cache", ink) { onOpenBoxArt() }
    Spacer(Modifier.height(8.dp))
    BackBlade(onBack)
}

/**
 * v0.3.4 (R-5): Box art splits off Library into its own hub
 * page — Library had two H1 headings, the only page that did.
 * Three source choices + folder picker + cache management,
 * enough for a page of its own.
 */
@Composable
private fun SettingsBoxArt(ink: Color, onBack: () -> Unit) {
    val context = LocalContext.current
    val artStore = remember { BoxArtStore(context) }
    var coversUri by remember { mutableStateOf<Uri?>(AppSettings.coversFolderUri(context)) }
    var coversCount by remember { mutableStateOf<Int?>(null) }
    var artSource by remember { mutableStateOf(AppSettings.artSource(context)) }
    var cacheMessage by remember { mutableStateOf("") }
    var cacheInfo by remember { mutableStateOf(artStore.cacheCount() to artStore.cacheSizeBytes()) }
    val scope = rememberCoroutineScope()

    fun refreshCovers(uri: Uri?) {
        if (uri == null) {
            coversCount = null
            return
        }
        scope.launch {
            coversCount = withContext(Dispatchers.IO) { BoxArtStore(context).listCovers().size }
        }
    }

    val pickCovers = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            AppSettings.saveCoversFolderUri(context, uri)
            coversUri = uri
            refreshCovers(uri)
        }
    }

    BackBlade(onBack)
    SettingsHeading("Box art", ink)
    ArcadiaBody(
        "Covers come from your own covers folder (PNG / JPG / WEBP), matched by CRC, " +
            "then file name, then cleaned title. No match there and the source is online " +
            "(the default) → Arcadia fetches the cover from the free libretro-thumbnails " +
            "collection and saves it into the art cache, so the next load is local. " +
            "No match anywhere → a generated title cover. Online fetch needs the " +
            "internet; covers-folder and generated covers work fully offline.",
        ink,
    )
    ChoiceBlade(
        "Covers folder + online fetch + generated covers",
        artSource == AppSettings.ART_ONLINE,
    ) { artSource = AppSettings.ART_ONLINE; AppSettings.setArtSource(context, artSource) }
    ChoiceBlade(
        "Covers folder only (generated covers as fallback)",
        artSource == AppSettings.ART_COVERS,
    ) { artSource = AppSettings.ART_COVERS; AppSettings.setArtSource(context, artSource) }
    ChoiceBlade(
        "Generated title covers only",
        artSource == AppSettings.ART_GENERATED,
    ) { artSource = AppSettings.ART_GENERATED; AppSettings.setArtSource(context, artSource) }
    if (artSource != AppSettings.ART_GENERATED) {
        BladeButton(
            if (coversUri == null) "Choose covers folder…" else "Change covers folder…",
            onClick = { pickCovers.launch(null) },
            modifier = Modifier.fillMaxWidth(),
        )
        if (coversUri != null) {
            if (coversCount == null) refreshCovers(coversUri)
            ArcadiaBody(
                if (coversCount != null) "$coversCount cover image(s) in the covers folder."
                else "Counting covers…",
                ink,
            )
        }
    }
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaHeadline("Art cache", ink, 18)
            ArcadiaBody(
                "Matched covers are copied into Arcadia's cache once (${cacheInfo.first} file(s), " +
                    "${formatSize(cacheInfo.second)} of ${formatSize(BoxArtStore.MAX_CACHE_BYTES)}), " +
                    "so removing the covers folder later doesn't strip the library.",
                ink,
            )
            if (cacheMessage.isNotEmpty()) ArcadiaBody(cacheMessage, ArcadiaTokens.SegaBlue)
        }
    }
    BladeButton(
        "Clear art cache",
        onClick = {
            val (count, freed) = artStore.clearCache()
            cacheInfo = artStore.cacheCount() to artStore.cacheSizeBytes()
            cacheMessage = "Cleared $count cached cover(s), freed ${formatSize(freed)}. " +
                "The library is unchanged — covers re-match from the covers folder, " +
                "or generated covers fill in."
        },
        primary = false,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    BackBlade(onBack)
}

@Composable
private fun SettingsBios(ink: Color, onBack: () -> Unit) {
    BackBlade(onBack)
    SettingsHeading("BIOS", ink)
    BiosImporter(ink)
    Spacer(Modifier.height(8.dp))
    BackBlade(onBack)
}

@Composable
private fun SettingsControls(
    ink: Color,
    onOpenOverlayEditor: () -> Unit,
    onOpenHaptics: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var input by remember { mutableStateOf(AppSettings.primaryInput(context)) }
    // v0.3.3: overlay on/off (D-4, default ON), snap-to-grid
    // (D-8, default ON, persisted), and the speed-chip toggles
    // (all OFF by default).
    var overlayOn by remember { mutableStateOf(AppSettings.overlayEnabled(context)) }
    var snapOn by remember { mutableStateOf(AppSettings.snapEnabled(context)) }
    var ffOn by remember { mutableStateOf(AppSettings.ffEnabled(context)) }
    var rwOn by remember { mutableStateOf(AppSettings.rwEnabled(context)) }
    var halfOn by remember { mutableStateOf(AppSettings.halfEnabled(context)) }

    BackBlade(onBack)
    SettingsHeading("Controls", ink)
    ArcadiaBody("Primary input", ink)
    ChoiceBlade("Touch overlay", input == AppSettings.INPUT_TOUCH) {
        input = AppSettings.INPUT_TOUCH; AppSettings.setPrimaryInput(context, input)
    }
    ChoiceBlade("Gamepad", input == AppSettings.INPUT_GAMEPAD) {
        input = AppSettings.INPUT_GAMEPAD; AppSettings.setPrimaryInput(context, input)
    }
    ChoiceBlade("Both", input == AppSettings.INPUT_BOTH) {
        input = AppSettings.INPUT_BOTH; AppSettings.setPrimaryInput(context, input)
    }
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaHeadline("Gamepad", ink, 18)
            ArcadiaBody(
                "Touch overlay is the default — no choice is asked in setup. " +
                    "A gamepad pairs in Android Settings → Bluetooth (or plugs in over " +
                    "USB); Arcadia picks up any connected gamepad automatically when " +
                    "you launch a game — D-pad, A / B / C and Start map to the " +
                    "console's controls. Set \"Gamepad\" above to make it the " +
                    "primary input, or \"Both\" to keep the overlay alongside it.",
                ink,
            )
        }
    }
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaHeadline("Overlay", ink, 18)
            ArcadiaBody(
                "The console's own pad — D-pad bottom-left, action " +
                    "buttons bottom-right, Start where the hardware " +
                    "has it — drawn outline-only on the edges of the " +
                    "screen. Genesis and Sega CD use the 6-button pad " +
                    "(X / Y / Z in a row above A / B / C, Mode on the " +
                    "top edge); a game can be switched to the 3-button " +
                    "pad from its pause menu. Open the editor below " +
                    "to drag the controls anywhere on the game page, " +
                    "per console; a game can have its own layout " +
                    "from its pause menu.",
                ink,
            )
        }
    }
    BladeButton(
        "Overlay editor…",
        onClick = onOpenOverlayEditor,
        modifier = Modifier.fillMaxWidth(),
    )
    // v0.3.3 (D-4): the overlay on/off — here and in the
    // pause menu, one global value, default ON.
    StripedRow {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ArcadiaHeadline("Overlay on", ink, 18)
                ArcadiaBody(
                    "Show the touch overlay while playing. Off " +
                        "hides it entirely — the game still plays, " +
                        "and the pause menu still opens with Back.",
                    ArcadiaTokens.Slate, 13,
                )
            }
            BladeSwitch(checked = overlayOn, onToggle = {
                overlayOn = it; AppSettings.setOverlayEnabled(context, it)
            })
        }
    }
    // v0.3.3 (D-8): snap-to-grid in the editor — drags round
    // to 8dp. On by default, persisted.
    StripedRow {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ArcadiaHeadline("Snap to grid", ink, 18)
                ArcadiaBody(
                    "Editor drags snap to an 8dp grid, so controls " +
                        "line up. Off drags freely, to the pixel.",
                    ArcadiaTokens.Slate, 13,
                )
            }
            BladeSwitch(checked = snapOn, onToggle = {
                snapOn = it; AppSettings.setSnapEnabled(context, it)
            })
        }
    }
    // v0.3.3: speed controls — FF / RW / half-speed chips on
    // the overlay and in the pause menu, each behind its own
    // toggle, all OFF by default. No haptics on FF/RW.
    // Rewind is 8/16-bit only: it never appears on Sega CD.
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaHeadline("Speed controls", ink, 18)
            ArcadiaBody(
                "Hold a chip on the overlay to run it, release to " +
                    "return to normal speed; the pause menu latches " +
                    "one instead. Fast-forward runs three frames a " +
                    "tick, half-speed every other frame, rewind " +
                    "steps back through the last minute of play.",
                ink,
            )
        }
    }
    StripedRow {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ArcadiaHeadline("Fast-forward", ink, 18)
                ArcadiaBody("FF chip on the overlay and in the pause menu.", ArcadiaTokens.Slate, 13)
            }
            BladeSwitch(checked = ffOn, onToggle = {
                ffOn = it; AppSettings.setFfEnabled(context, it)
            })
        }
    }
    StripedRow {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ArcadiaHeadline("Rewind", ink, 18)
                ArcadiaBody(
                    "RW chip on the overlay and in the pause menu. " +
                        "8/16-bit systems only — never Sega CD.",
                    ArcadiaTokens.Slate, 13,
                )
            }
            BladeSwitch(checked = rwOn, onToggle = {
                rwOn = it; AppSettings.setRwEnabled(context, it)
            })
        }
    }
    StripedRow {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ArcadiaHeadline("Half-speed", ink, 18)
                ArcadiaBody("½× chip on the overlay and in the pause menu.", ArcadiaTokens.Slate, 13)
            }
            BladeSwitch(checked = halfOn, onToggle = {
                halfOn = it; AppSettings.setHalfEnabled(context, it)
            })
        }
    }
    // v0.3.4 (R-1): haptics lives on its own hub page now —
    // the master switch, strength, preview rows and overrides
    // moved there whole. This row is the way back to them.
    HubRow("Haptics", "Master switch, strength, per-control preview", ink) { onOpenHaptics() }
    Spacer(Modifier.height(8.dp))
    BackBlade(onBack)
}

/**
 * v0.3.4 (R-1): Haptics splits off Controls into its own hub
 * page — Controls was ~372 lines / ~33 blocks mixing four
 * concerns, and the 13 preview rows alone were ~975dp of
 * scroll. Everything that buzzes lives here now: the master
 * switch, strength, the per-control preview rows, and the
 * per-console overrides. The preview rows move WITH the page
 * — they are not deleted, and the preview still bypasses the
 * master toggle so the motor itself can be tested.
 */
@Composable
private fun SettingsHaptics(ink: Color, onBack: () -> Unit) {
    val context = LocalContext.current
    var haptics by remember { mutableStateOf(AppSettings.hapticsEnabled(context)) }
    var strength by remember { mutableStateOf(AppSettings.hapticsStrength(context)) }

    // v0.3.2: the per-control preview — one player for the
    // preview rows below, created from the application
    // context like the in-game player.
    val previewPlayer = remember { HapticsPlayer(context.applicationContext) }
    val previewReady = remember { previewPlayer.canVibrate() }

    fun setStrength(value: Int) {
        val v = value.coerceIn(0, 100)
        strength = v
        AppSettings.setHapticsStrength(context, v)
    }

    BackBlade(onBack)
    SettingsHeading("Haptics", ink)
    // Phase 3 haptics: per CONTROL, not per console (see
    // docs/HAPTICS-PLAN.md). The master toggle, a global
    // strength (0-100, default Light 50) and a per-console
    // override per console. Each control's feel is in the map
    // (HapticMap) — the device feel gate judges it per control.
    StripedRow {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ArcadiaHeadline("Haptics", ink, 18)
                ArcadiaBody(
                    "Master toggle. Each control feels different: D-pad tick, " +
                        "Genesis Snap vs Crisp clicks, Start light click, SMS Pause " +
                        "longer and firmer, Mode a very light tick, save double tick, " +
                        "load and menu single ticks, warnings the only vibrate. " +
                        "Release is each control's own lighter tick, never silent, " +
                        "never a second click. Silence only for D-pad hold, " +
                        "scrolling, fast-forward and non-control events.",
                    ArcadiaTokens.Slate, 13,
                )
            }
            BladeSwitch(checked = haptics, onToggle = {
                haptics = it; AppSettings.setHapticsEnabled(context, it)
            })
        }
    }
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaHeadline("Haptics strength", ink, 18)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextBlade(
                    "-",
                    onClick = { setStrength(strength - 10) },
                    enabled = haptics,
                )
                BladeSlider(
                    value = strength,
                    range = 0..100,
                    onValueChange = { setStrength(it) },
                    modifier = Modifier.weight(1f),
                    enabled = haptics,
                )
                TextBlade(
                    "+",
                    onClick = { setStrength(strength + 10) },
                    enabled = haptics,
                )
            }
            ArcadiaBody(
                "Strength $strength — 50 is Light, the default. 0 is silent.",
                ink,
            )
        }
    }
    // v0.3.2: per-control haptic preview — tap a row to feel
    // that control's exact press haptic, without launching a
    // game. The preview bypasses the master toggle (it tests
    // the motor and the engine, not the toggle), so if a row
    // is felt here and the same control is silent in play,
    // the fault is in the gameplay wiring; if it is silent
    // here too, the fault is in the engine or the permission.
    // Pause plays the Master System Pause feel; the rest play
    // the Genesis feel (D-pad, Save, Load and Menu are the
    // same on every console).
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaHeadline("Try each control", ink, 18)
            ArcadiaBody(
                if (previewReady) {
                    "Vibration ready — tap a row to feel that control's " +
                        "exact haptic. It plays even while the master " +
                        "switch above is off, so you can test the motor " +
                        "itself; gameplay still honours the switch."
                } else {
                    "Vibration is not available on this device — no " +
                        "vibrator, or the VIBRATE permission is missing. " +
                        "Nothing below will feel anything until that is fixed."
                },
                ink,
            )
        }
    }
    for ((name, control, system) in listOf(
        Triple("D-pad", HapticControl.DPAD, GameSystem.GENESIS),
        Triple("A", HapticControl.BUTTON_A, GameSystem.GENESIS),
        Triple("B", HapticControl.BUTTON_B, GameSystem.GENESIS),
        Triple("C", HapticControl.BUTTON_C, GameSystem.GENESIS),
        Triple("X", HapticControl.BUTTON_X, GameSystem.GENESIS),
        Triple("Y", HapticControl.BUTTON_Y, GameSystem.GENESIS),
        Triple("Z", HapticControl.BUTTON_Z, GameSystem.GENESIS),
        Triple("Start", HapticControl.START, GameSystem.GENESIS),
        Triple("Mode", HapticControl.MODE, GameSystem.GENESIS),
        Triple("Save", HapticControl.SAVE, GameSystem.GENESIS),
        Triple("Load", HapticControl.LOAD, GameSystem.GENESIS),
        Triple("Menu", HapticControl.MENU, GameSystem.GENESIS),
        Triple("Pause", HapticControl.PAUSE, GameSystem.MASTER_SYSTEM),
    )) {
        StripedRow {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    ArcadiaHeadline(name, ink, 18)
                    ArcadiaBody(describePress(system, control), ArcadiaTokens.Slate, 13)
                }
                TextBlade(
                    "Feel it",
                    onClick = { previewPlayer.playPreview(system, control) },
                    enabled = previewReady,
                )
            }
        }
    }
    // Per-console override: on, and that console uses its own
    // strength instead of the global one.
    for (system in GameSystem.entries) {
        var override by remember(system) {
            mutableStateOf(AppSettings.hapticsOverrideEnabled(context, system))
        }
        var perStrength by remember(system) {
            mutableStateOf(AppSettings.hapticsStrengthFor(context, system))
        }
        // v0.3.4 (R-3): a switch/slider row with no description
        // block — dense padding.
        StripedRow(dense = true) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ArcadiaHeadline("${system.label} override", ink, 18)
                    BladeSwitch(checked = override, onToggle = {
                        override = it
                        AppSettings.setHapticsOverrideEnabled(context, system, it)
                    })
                }
                if (override) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextBlade(
                            "-",
                            onClick = {
                                val v = (perStrength - 10).coerceIn(0, 100)
                                perStrength = v
                                AppSettings.setHapticsStrengthFor(context, system, v)
                            },
                            enabled = haptics,
                        )
                        BladeSlider(
                            value = perStrength,
                            range = 0..100,
                            onValueChange = {
                                perStrength = it
                                AppSettings.setHapticsStrengthFor(context, system, it)
                            },
                            modifier = Modifier.weight(1f),
                            enabled = haptics,
                        )
                        TextBlade(
                            "+",
                            onClick = {
                                val v = (perStrength + 10).coerceIn(0, 100)
                                perStrength = v
                                AppSettings.setHapticsStrengthFor(context, system, v)
                            },
                            enabled = haptics,
                        )
                    }
                    ArcadiaBody("Strength $perStrength for ${system.label}.", ink)
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    BackBlade(onBack)
}

/** Hz as "6.9 kHz" below 10 kHz, "10 kHz" at and above. */
private fun formatKhz(hz: Int): String {
    val khz = hz / 1000.0
    return if (khz < 10) "%.1f kHz".format(khz) else "${khz.toInt()} kHz"
}

/**
 * Audio (v0.2.1): the three research steps, each its own toggle.
 * Exactly one filter at a time — turning the Butterworth on
 * turns the core low-pass off, and vice versa (the setters
 * enforce it; the UI mirrors it). The low-pass combines freely
 * with Nuked (different stages: Nuked is the FM emulation, the
 * filter shapes the mixed output). Sega CD games always play
 * unfiltered — CD-DA is mastered recorded audio.
 *
 * Settings is not reachable while a game is running, so these
 * take effect the next time a game is launched.
 */
@Composable
private fun SettingsAudio(ink: Color, onBack: () -> Unit) {
    val context = LocalContext.current
    var lowpass by remember { mutableStateOf(AppSettings.lowpassEnabled(context)) }
    var strength by remember { mutableStateOf(AppSettings.lowpassStrength(context)) }
    var nuked by remember { mutableStateOf(AppSettings.nukedEnabled(context)) }
    var butterworth by remember { mutableStateOf(AppSettings.butterworthEnabled(context)) }

    fun setStrength(value: Int) {
        val v = value.coerceIn(
            CoreOptions.FILTER_STRENGTH_MIN, CoreOptions.FILTER_STRENGTH_MAX,
        )
        strength = v
        AppSettings.setLowpassStrength(context, v)
    }

    val activeFilter = when {
        butterworth -> "Active filter: Butterworth — " +
            "${formatKhz(CoreOptions.butterworthCutoffHz(strength))} cutoff"
        lowpass -> "Active filter: core low-pass — $strength% " +
            "(≈ ${formatKhz(CoreOptions.lowpassApproxCutoffHz(strength))})"
        else -> "Active filter: off — raw core output"
    }

    BackBlade(onBack)
    SettingsHeading("Audio", ink)
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaBody(
                "Changes take effect the next time you launch a game.",
                ink,
            )
            ArcadiaBody(activeFilter, ArcadiaTokens.SegaBlue)
        }
    }
    StripedRow {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ArcadiaHeadline("Core low-pass filter", ink, 18)
                ArcadiaBody(
                    "The Genesis Plus GX one-pole low-pass (6 dB/octave) on the " +
                        "mixed output. Default on, 40% (≈ 6.9 kHz) — the Model 1 " +
                        "sound. Higher % = duller; 60% (≈ 3.7 kHz) is genuinely " +
                        "muffled. Sega CD games always play unfiltered.",
                    ArcadiaTokens.Slate, 13,
                )
            }
            BladeSwitch(checked = lowpass, onToggle = {
                lowpass = it
                AppSettings.setLowpassEnabled(context, it)
                if (it) butterworth = false
            })
        }
    }
    StripedRow {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ArcadiaHeadline("Nuked YM3438 FM", ink, 18)
                ArcadiaBody(
                    "Cycle-accurate FM chip emulation (the YM3438 from later " +
                        "Mega Drives) instead of the MAME YM2612. Same music, " +
                        "more accurate — but it costs more CPU, so it stays off " +
                        "until it proves itself at full speed on your phone. " +
                        "Combines with either filter.",
                    ArcadiaTokens.Slate, 13,
                )
            }
            BladeSwitch(checked = nuked, onToggle = {
                nuked = it
                AppSettings.setNukedEnabled(context, it)
            })
        }
    }
    StripedRow {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ArcadiaHeadline("Butterworth low-pass", ink, 18)
                ArcadiaBody(
                    "A 2nd-order Butterworth low-pass in Arcadia's audio bridge — " +
                        "an alternative to the core's one-pole, never both at once. " +
                        "Turning this on turns the core low-pass off. The strength " +
                        "slider below becomes its cutoff (40 → 10.0 kHz).",
                    ArcadiaTokens.Slate, 13,
                )
            }
            BladeSwitch(checked = butterworth, onToggle = {
                butterworth = it
                AppSettings.setButterworthEnabled(context, it)
                if (it) lowpass = false
            })
        }
    }
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaHeadline("Strength", ink, 18)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextBlade(
                    "-",
                    onClick = { setStrength(strength - 5) },
                    enabled = lowpass || butterworth,
                )
                BladeSlider(
                    value = strength,
                    range = CoreOptions.FILTER_STRENGTH_MIN..CoreOptions.FILTER_STRENGTH_MAX,
                    onValueChange = { setStrength(it) },
                    modifier = Modifier.weight(1f),
                    enabled = lowpass || butterworth,
                )
                TextBlade(
                    "+",
                    onClick = { setStrength(strength + 5) },
                    enabled = lowpass || butterworth,
                )
            }
            ArcadiaBody(
                when {
                    butterworth -> "Cutoff ${formatKhz(CoreOptions.butterworthCutoffHz(strength))} " +
                        "— the slider sets the Butterworth cutoff (40 → 10.0 kHz). " +
                        "Lower = duller."
                    lowpass -> "Strength $strength% — ≈ " +
                        "${formatKhz(CoreOptions.lowpassApproxCutoffHz(strength))} cutoff. " +
                        "Higher % = duller."
                    else -> "Slider idle — turn a filter on to use it."
                },
                ink,
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    BackBlade(onBack)
}

@Composable
private fun SettingsBackup(ink: Color, onBack: () -> Unit) {
    val context = LocalContext.current
    var exportMessage by remember { mutableStateOf("") }
    val savesRoot = java.io.File(context.filesDir, "saves")
    val saveCount = savesRoot.walkTopDown().count { it.isFile }
    val biosCount = BiosStore(java.io.File(context.filesDir, "bios")).list().size

    val exportSettings = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val json = JSONObject().apply {
                put("theme", AppSettings.theme(context))
                put("integerScaling", AppSettings.integerScaling(context))
                put("hapticsEnabled", AppSettings.hapticsEnabled(context))
                put("primaryInput", AppSettings.primaryInput(context))
                put("artSource", AppSettings.artSource(context))
                put("audioLowpassEnabled", AppSettings.lowpassEnabled(context))
                put("audioLowpassStrength", AppSettings.lowpassStrength(context))
                put("audioNukedEnabled", AppSettings.nukedEnabled(context))
                put("audioButterworthEnabled", AppSettings.butterworthEnabled(context))
                // v0.3.0: haptics strength, and the per-console
                // CRT presets. Overlay layouts are per-console /
                // per-game and are not part of this export.
                // (v0.3.3: the BlastEm toggle is gone — BlastEm
                // is the Genesis core, not a setting.)
                                put("hapticsStrength", AppSettings.hapticsStrength(context))
                for (system in GameSystem.entries) {
                    put(
                        "crt-${system.name}",
                        AppSettings.crtPreset(context, system).name,
                    )
                }
                put("onboardingDone", AppSettings.onboardingDone(context))
            }
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toString(2).toByteArray())
            }
            exportMessage = "Settings exported."
        } catch (_: Exception) {
            exportMessage = "Export failed."
        }
    }

    BackBlade(onBack)
    SettingsHeading("Backup", ink)
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaBody(
                "Kept on this device, in Arcadia's private storage (and in Android's " +
                    "automatic app backup): $saveCount save file(s), $biosCount BIOS file(s), " +
                    "your library folder grant, covers folder, and these settings.",
                ink,
            )
            ArcadiaBody(
                "Games themselves are never copied — they stay in your games folder.",
                ink,
            )
            if (exportMessage.isNotEmpty()) ArcadiaBody(exportMessage, ArcadiaTokens.SegaBlue)
        }
    }
    BladeButton(
        "Export settings…",
        onClick = { exportSettings.launch("arcadia-settings.json") },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    BackBlade(onBack)
}

@Composable
private fun SettingsAbout(ink: Color, onRunSetup: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var showLicences by remember { mutableStateOf(false) }

    BackBlade(onBack)
    SettingsHeading("About", ink)
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaHeadline("Arcadia 0.3.4", ink, 18)
            ArcadiaBody(
                "Arcadia is unofficial and is not affiliated with or endorsed by Sega. " +
                    "Sega, Genesis, Mega Drive, Master System, Game Gear, Sega CD and " +
                    "SG-1000 are trademarks of Sega, used here only to name the systems " +
                    "a user's own games run on. Arcadia ships no games, BIOS files, or keys.",
                ink,
            )
            ArcadiaBody(
                "Genesis core: ${Cores.BLASTEM_NAME} ${Cores.BLASTEM_VERSION}. " +
                    "Other systems: ${CoreOptions.CORE_NAME} ${CoreOptions.CORE_VERSION} " +
                    "(${CoreOptions.CORE_PIN}).",
                ink,
            )
        }
    }
    // v0.3.4 (R-6): the Cores page folds in here — two info
    // blocks, no controls, it never needed a hub row. BlastEm
    // IS the Genesis engine (device-proven on Robert's Pixel
    // 10a), so there is nothing to choose: Genesis plays on
    // BlastEm, every other system on Genesis Plus GX. Never
    // Sega CD in v1 (partial CD/32X coverage, broken audio —
    // GPGX stays the Sega CD engine).
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaHeadline("${Cores.BLASTEM_NAME} ${Cores.BLASTEM_VERSION}", ink, 18)
            ArcadiaBody(
                "The Genesis core — libretro buildbot nightly, Android arm64. " +
                    "Genesis only, never Sega CD. Arcadia is the frontend; " +
                    "it does not fork or rebrand the core.",
                ink,
            )
        }
    }
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaHeadline("${CoreOptions.CORE_NAME} ${CoreOptions.CORE_VERSION}", ink, 18)
            ArcadiaBody(
                "The core for SG-1000, Master System, Game Gear and Sega CD " +
                    "(${CoreOptions.CORE_PIN}). Arcadia is the frontend; " +
                    "it does not fork or rebrand the core.",
                ink,
            )
        }
    }
    // v0.3.4 (R-3): a switch-only row, no description block —
    // dense padding.
    StripedRow(dense = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArcadiaHeadline("Licences", ink, 18)
            BladeSwitch(checked = showLicences, onToggle = { showLicences = it })
        }
    }
    if (showLicences) {
        StripedRow {
            ArcadiaBody(loadNoticeText(context), ink, 12)
        }
    }
    // v0.3.4 (R-6): Help folds in here too — one action + one
    // note, it never needed a hub row either.
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaHeadline("Run setup again", ink, 18)
            ArcadiaBody(
                "Replays the whole 5-step onboarding — games folder, BIOS, box art, " +
                    "display — without wiping your library, BIOS, saves, or settings.",
                ink,
            )
        }
    }
    BladeButton(
        "Run setup again",
        onClick = onRunSetup,
        modifier = Modifier.fillMaxWidth(),
    )
    StripedRow {
        ArcadiaBody(
            "Arcadia is free and open source, unofficial, and ships no games or BIOS. " +
                "You add your own dumps.",
            ink,
        )
    }
    Spacer(Modifier.height(8.dp))
    BackBlade(onBack)
}

@Composable
private fun SettingsDiagnostics(ink: Color, onBack: () -> Unit) {
    val context = LocalContext.current
    var diagRefresh by remember { mutableStateOf(0) }
    var diagMessage by remember { mutableStateOf("") }
    @Suppress("UNUSED_VARIABLE")
    val diagTick = diagRefresh
    val diagStatus = DiagnosticsCapture.statusText()
    val diagHasReport = DiagnosticsCapture.hasReport(context)

    BackBlade(onBack)
    SettingsHeading("Diagnostics", ink)
    StripedRow {
        val report = LibraryStore.lastReport
        ArcadiaBody(
            if (report == null) "No library scan yet — pick a games folder first."
            else "Last library scan: ${report.directoriesVisited} folders visited, " +
                "${report.filesSeen} files seen, ${report.zipFilesSeen} zip files " +
                "(${report.zipMembersListed} game members), ${report.gamesFound} games found.",
            ink,
        )
    }
    // v0.1.6: in-app diagnostics capture. Start it BEFORE
    // you tap Play — it records the load line, every frame,
    // slow-frame warnings and the audio state to a file on
    // the phone, so a black screen can be diagnosed without
    // a bug report or a computer. Off unless started here
    // (or from the pause menu); it changes nothing in play
    // except a small capturing indicator.
    StripedRow {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ArcadiaHeadline("Diagnostics capture", ink, 18)
            ArcadiaBody(
                "Start this before you launch a game. It records the load line " +
                    "(staged ROM size + SHA-256, core version), every frame, " +
                    "slow-frame warnings, the AudioTrack state and the quit lines " +
                    "to a file on the phone.",
                ink,
            )
            ArcadiaBody("Status: $diagStatus", ArcadiaTokens.SegaBlue)
            if (diagHasReport) {
                ArcadiaBody(
                    "Events captured: ${DiagnosticsCapture.eventCount}.",
                    ink,
                )
            }
            if (diagMessage.isNotEmpty()) {
                ArcadiaBody(diagMessage, ArcadiaTokens.SegaBlue)
            }
        }
    }
    if (DiagnosticsCapture.isActive) {
        BladeButton(
            "Stop capture",
            onClick = {
                DiagnosticsCapture.freeze()
                diagMessage = "Capture stopped. Export the report below."
                diagRefresh++
            },
            primary = false,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        BladeButton(
            "Start diagnostics capture",
            onClick = {
                DiagnosticsCapture.startCapture(context)
                diagMessage = "Capture armed — now launch a game and it records from t=0."
                diagRefresh++
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (diagHasReport) {
        BladeButton(
            "Export report to Downloads",
            onClick = {
                val name = DiagnosticsCapture.exportReport(context)
                diagMessage = if (name != null) {
                    "Report saved to Downloads/$name."
                } else {
                    "Export failed — nothing to export yet."
                }
                diagRefresh++
            },
            primary = false,
            modifier = Modifier.fillMaxWidth(),
        )
        if (DiagnosticsCapture.lastExportUri != null) {
            BladeButton(
                "Share report",
                onClick = { DiagnosticsCapture.shareLastExport(context) },
                primary = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    BackBlade(onBack)
}

/** The verbatim third-party notices, shipped in res/raw/notice.txt. */
fun loadNoticeText(context: Context): String {
    return try {
        context.resources.openRawResource(R.raw.notice).bufferedReader().readText()
    } catch (_: Exception) {
        "Licences unavailable."
    }
}
