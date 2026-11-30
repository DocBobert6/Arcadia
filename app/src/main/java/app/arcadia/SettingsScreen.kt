package app.arcadia

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Settings: About (with the unofficial/trademark line), Licences
 * (the verbatim third-party notices), and the minimal Phase 1 BIOS
 * picker (pick file -> store in app-private storage -> status shown).
 * The full validated BIOS importer with a per-system status list is
 * Phase 2.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val biosStore = remember { BiosStore(java.io.File(context.filesDir, "bios")) }
    var biosFiles by remember { mutableStateOf(biosStore.list()) }
    var showLicences by remember { mutableStateOf(false) }
    var biosMessage by remember { mutableStateOf("") }

    val pickBios = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = queryDisplayName(context, uri) ?: "bios.bin"
        val ok = biosStore.import(context.contentResolver, uri, name)
        biosMessage = if (ok) "Imported $name." else "Import failed."
        biosFiles = biosStore.list()
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Color.White)
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Settings", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Button(onClick = onBack) { Text("Back") }
        }
        Text("Arcadia 0.1.1", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(
            "Arcadia is unofficial and is not affiliated with or endorsed by Sega. " +
                "Sega, Genesis, Mega Drive, Master System, Game Gear, Sega CD and " +
                "SG-1000 are trademarks of Sega, used here only to name the systems " +
                "a user's own games run on. Arcadia ships no games, BIOS files, or keys.",
            fontSize = 14.sp,
        )
        Text(
            "Core: ${CoreOptions.CORE_NAME} ${CoreOptions.CORE_VERSION} " +
                "(${CoreOptions.CORE_PIN}).",
            fontSize = 14.sp,
        )
        Button(onClick = { showLicences = !showLicences }) {
            Text(if (showLicences) "Hide licences" else "Licences")
        }
        if (showLicences) {
            Text(
                loadNoticeText(context),
                fontSize = 12.sp,
                modifier = Modifier.background(Color(0xFFF0F0F0)).padding(8.dp),
            )
        }
        Text("BIOS (Sega CD)", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(
            "Sega CD needs a BIOS per region (bios_CD_U.bin, bios_CD_E.bin, " +
                "bios_CD_J.bin). Other systems need no BIOS. Pick a file to store " +
                "it in Arcadia's private BIOS store. Full validated import with a " +
                "per-system status list arrives in Phase 2.",
            fontSize = 14.sp,
        )
        if (biosMessage.isNotEmpty()) Text(biosMessage, fontSize = 14.sp, color = Color(0xFF1B83C4))
        if (biosFiles.isEmpty()) {
            Text("No BIOS files stored.", fontSize = 14.sp)
        } else {
            for (f in biosFiles) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("${f.name} — ${f.status} (${f.sizeBytes} bytes)", fontSize = 14.sp)
                    Button(onClick = {
                        biosStore.remove(f.name)
                        biosFiles = biosStore.list()
                    }) { Text("Remove") }
                }
            }
        }
        Button(onClick = { pickBios.launch(arrayOf("*/*")) }) { Text("Import BIOS file…") }
        Text("Diagnostics", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        val report = LibraryStore.lastReport
        Text(
            if (report == null) "No library scan yet — pick a games folder first."
            else "Last library scan: ${report.directoriesVisited} folders visited, " +
                "${report.filesSeen} files seen, ${report.zipFilesSeen} zip files " +
                "(${report.zipMembersListed} game members), ${report.gamesFound} games found.",
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Phase 1 scope: library, play, saves. Onboarding, full BIOS importer, " +
                "box art, themes, per-console overlays, haptics, CRT shaders and " +
                "the BlastEm toggle arrive in later phases.",
            fontSize = 12.sp, color = Color.Gray,
        )
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(
                    android.provider.OpenableColumns.DISPLAY_NAME
                )
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    } catch (_: Exception) {
        null
    }
}

/** The verbatim third-party notices, shipped in res/raw/notice.txt. */
fun loadNoticeText(context: Context): String {
    return try {
        context.resources.openRawResource(R.raw.notice).bufferedReader().readText()
    } catch (_: Exception) {
        "Licences unavailable."
    }
}
