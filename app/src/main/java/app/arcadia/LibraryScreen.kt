package app.arcadia

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.graphics.Bitmap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The library, rebuilt in ArcadiaUI (Phase 1.5): a left blade rail,
 * a horizontal rail of five large angled system blades (SG-1000 ->
 * Sega CD) across the top, and below it the selected system's shelf
 * as a full-bleed horizontal strip of oversized cartridge tiles.
 * No generic grid, no filter-chip row, no purple pills.
 *
 * Behaviour is unchanged from v0.1.2: the scan is recursive to
 * depth 16 and zip-transparent; tapping a cart opens the game
 * page (which then launches). Search filters the shelf by title.
 */
@Composable
fun LibraryScreen(
    onOpenGame: (GameEntry) -> Unit,
    onSettings: () -> Unit,
    searchNonce: Int = 0,
) {
    val context = LocalContext.current
    val dark = AppSettings.isDark(context)
    val bg = if (dark) ArcadiaTokens.OledBlack else ArcadiaTokens.ShelfWhite
    val ink = if (dark) ArcadiaTokens.BoxWhite else ArcadiaTokens.InkNavy
    var entries by remember { mutableStateOf<List<GameEntry>>(emptyList()) }
    var folderUri by remember { mutableStateOf<Uri?>(LibraryStore.savedFolderUri(context)) }
    var scanning by remember { mutableStateOf(false) }
    var selectedSystem by remember { mutableStateOf<GameSystem?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    fun rescan(uri: Uri?) {
        if (uri == null) return
        scanning = true
        try {
            val found = LibraryStore.scanFolder(context, uri)
            entries = LibraryScan.scan(found)
        } catch (_: Exception) {
            entries = emptyList()
        } finally {
            scanning = false
        }
    }

    // Rescan once when a folder is remembered.
    LaunchedEffect(folderUri) {
        if (folderUri != null && entries.isEmpty()) rescan(folderUri)
    }

    // A Search request from another screen's rail opens the search row.
    LaunchedEffect(searchNonce) {
        if (searchNonce > 0) searchOpen = true
    }

    val pickFolder = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            LibraryStore.saveFolderUri(context, uri)
            folderUri = uri
            rescan(uri)
        }
    }

    val counts = LibraryScan.counts(entries)
    val effectiveSystem = selectedSystem
        ?: GameSystem.entries.firstOrNull { (counts[it] ?: 0) > 0 }
        ?: GameSystem.GENESIS
    val shelfGames = entries
        .filter { it.system == effectiveSystem }
        .filter { query.isBlank() || it.title.contains(query, ignoreCase = true) }

    Row(modifier = Modifier.fillMaxSize().background(bg)) {
        LeftBladeRail(
            current = if (searchOpen) RailDestination.SEARCH else RailDestination.LIBRARY,
            onNavigate = { dest ->
                when (dest) {
                    RailDestination.LIBRARY -> { searchOpen = false; query = "" }
                    RailDestination.SEARCH -> { searchOpen = true }
                    RailDestination.SETTINGS -> onSettings()
                }
            },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                // v0.1.2 diagnosis: edge-to-edge (targetSdk 36) with
                // no insets slid the header under the status bar.
                .statusBarsPadding()
                // v0.2.3: 12dp, not 16 — the shelf strip needs
                // every dp: the tiles were cut off at the bottom
                // because the chrome above them ate the budget.
                .padding(12.dp),
        ) {
            // Header: wordmark + folder blade.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArcadiaHeadline("ARCADIA", ink, 30)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (folderUri != null) {
                        TextBlade("Rescan", onClick = { rescan(folderUri) })
                        Spacer(Modifier.width(8.dp))
                    }
                    BladeButton(
                        if (folderUri == null) "Choose games folder" else "Change folder",
                        onClick = { pickFolder.launch(null) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            // System-blade rail: all five systems, SG-1000 -> Sega CD.
            // A plain Row (not LazyRow): exactly five fixed blades,
            // so all of them are always composed — including the
            // last one, which a lazy row may never compose off-screen.
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (system in GameSystem.entries) {
                    SystemBlade(
                        system = system,
                        count = counts[system] ?: 0,
                        selected = system == effectiveSystem,
                        onClick = { selectedSystem = system },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            CheckerStrip()
            Spacer(Modifier.height(8.dp))
            if (searchOpen) {
                SearchRow(query = query, onQuery = { query = it })
                Spacer(Modifier.height(10.dp))
            }
            if (folderUri == null) {
                ArcadiaBody(
                    "Point Arcadia at your games folder. Games are scanned " +
                        "recursively — every subfolder, and games inside .zip " +
                        "files — and grouped by system. Nothing is copied or moved.",
                    ink,
                )
            } else if (scanning) {
                ArcadiaHeadline("Scanning…", ArcadiaTokens.SegaBlue, 22)
            } else if (entries.isEmpty()) {
                ArcadiaBody(
                    "No games found in this folder yet.",
                    ink,
                )
            } else if (shelfGames.isEmpty()) {
                ArcadiaBody(
                    "No ${effectiveSystem.label} games on this shelf" +
                        if (query.isNotBlank()) " matching \"$query\"." else ".",
                    ink,
                )
            } else {
                // The selected system's shelf: full-bleed horizontal
                // strip of oversized cartridge tiles.
                LazyRow(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(shelfGames, key = { it.id }) { game ->
                        ArtCartTile(game, onOpenGame)
                    }
                }
                Spacer(Modifier.height(6.dp))
                ArcadiaBody(
                    "${shelfGames.size} on the ${effectiveSystem.label} shelf — " +
                        "${entries.size} games in the library.",
                    ArcadiaTokens.Slate,
                    fontSizeSp = 12,
                )
            }
        }
    }
}

/**
 * A shelf tile with its cover loaded asynchronously from the
 * covers folder / cache (Rule 1: the library never waits for
 * art — the generated cover shows until the real one loads,
 * and a missing cover never blocks or errors anything).
 */
@Composable
private fun ArtCartTile(game: GameEntry, onLaunch: (GameEntry) -> Unit) {
    val context = LocalContext.current
    val artSource = AppSettings.artSource(context)
    var art by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(game.id, artSource) {
        art = if (artSource == AppSettings.ART_GENERATED) {
            null
        } else {
            withContext(Dispatchers.IO) {
                try {
                    BoxArtStore(context).loadBitmap(game)?.first
                } catch (_: Exception) {
                    null
                }
            }
        }
    }
    CartTile(game, onLaunch, art = art)
}

@Composable
private fun SearchRow(query: String, onQuery: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ArcadiaTokens.IceBlue)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArcadiaHeadline("Search", ArcadiaTokens.DeepBlue, 18)
        Spacer(Modifier.width(12.dp))
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(
                fontFamily = ArcadiaFonts.body,
                fontWeight = FontWeight.Normal,
                fontStyle = FontStyle.Normal,
                fontSize = 16.sp,
                color = ArcadiaTokens.InkNavy,
            ),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    ArcadiaBody("Type a game title…", ArcadiaTokens.Slate)
                }
                inner()
            },
        )
    }
}
