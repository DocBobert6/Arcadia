package app.arcadia

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The library: horizontal shelves in landscape, grouped by system
 * with counts. Fully usable with zero box art — every game always
 * has a title placeholder (box art is Phase 2).
 */
@Composable
fun LibraryScreen(onLaunch: (GameEntry) -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    var entries by remember { mutableStateOf<List<GameEntry>>(emptyList()) }
    var folderUri by remember { mutableStateOf<Uri?>(LibraryStore.savedFolderUri(context)) }
    var scanning by remember { mutableStateOf(false) }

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
    androidx.compose.runtime.LaunchedEffect(folderUri) {
        if (folderUri != null && entries.isEmpty()) rescan(folderUri)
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

    val grouped = LibraryScan.groupBySystem(entries)
    val counts = LibraryScan.counts(entries)

    Column(
        modifier = Modifier.fillMaxSize().background(Color.White).padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("ARCADIA", color = Color(0xFF1B83C4), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Row {
                Button(onClick = { pickFolder.launch(null) }) {
                    Text(if (folderUri == null) "Choose games folder" else "Change folder")
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onSettings) { Text("Settings") }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (folderUri == null) {
            Text(
                "Point Arcadia at your games folder. Games are scanned and " +
                    "grouped by system — nothing is copied or moved.",
                fontSize = 14.sp,
            )
        } else if (scanning) {
            Text("Scanning…", fontSize = 14.sp)
        } else if (entries.isEmpty()) {
            Text("No games found in this folder yet.", fontSize = 14.sp)
        }
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            for ((system, games) in grouped) {
                item(key = "header-${system.name}") {
                    Text(
                        "${system.label} — ${counts[system] ?: games.size}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                    )
                }
                item(key = "shelf-${system.name}") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(end = 8.dp),
                    ) {
                        items(games, key = { it.id }) { game ->
                            GameCard(game, onLaunch)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameCard(game: GameEntry, onLaunch: (GameEntry) -> Unit) {
    Box(
        modifier = Modifier
            .width(180.dp)
            .height(110.dp)
            .background(Color(0xFF0D1828))
            .clickable { onLaunch(game) }
            .padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(game.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(game.system.label, color = Color(0xFF9FD4F2), fontSize = 11.sp)
            Text(game.fileName, color = Color(0xFF7A8A9A), fontSize = 10.sp)
        }
    }
}
