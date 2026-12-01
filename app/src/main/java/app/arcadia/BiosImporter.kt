package app.arcadia

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The BIOS importer — one screen, one code path, two entrances
 * (onboarding Step 3 and Settings → BIOS, the Poing pattern).
 * Import once, either place; both show the same live status from
 * the same [BiosStore].
 *
 * The user supplies dumps of their own hardware. Arcadia contains
 * no BIOS files and fetches none.
 */
@Composable
fun BiosImporter(ink: androidx.compose.ui.graphics.Color) {
    val context = LocalContext.current
    val biosStore = remember { BiosStore(java.io.File(context.filesDir, "bios")) }
    var status by remember { mutableStateOf(biosStore.statusList()) }
    var message by remember { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val pickBios = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = queryDisplayName(context, uri) ?: "bios.bin"
        importing = true
        progress = "Reading $name…"
        message = ""
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                biosStore.importValidated(
                    context.contentResolver, uri, name,
                ) { copied, total ->
                    progress = "Importing $name — ${formatSize(copied)} of ${formatSize(total)}…"
                }
            }
            importing = false
            progress = ""
            message = when (outcome) {
                is BiosStore.ImportOutcome.Imported ->
                    "Imported: ${outcome.imported.joinToString(", ")}."
                is BiosStore.ImportOutcome.Partial ->
                    "Imported: ${outcome.imported.joinToString(", ")}. " +
                        "Not imported: ${outcome.rejected.joinToString(" ")}"
                is BiosStore.ImportOutcome.Rejected -> outcome.reason
            }
            status = biosStore.statusList()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ArcadiaBody(BiosCatalog.needsSummary(), ink)
        ArcadiaBody(
            "Pick a BIOS file — or a .zip holding BIOS files among others, " +
                "and Arcadia imports the BIOS files it recognises and ignores the rest. " +
                "Nothing ships with Arcadia and nothing is downloaded.",
            ink,
        )
        if (progress.isNotEmpty()) {
            ArcadiaBody(progress, ArcadiaTokens.SegaBlue)
        }
        if (message.isNotEmpty()) {
            ArcadiaBody(message, ArcadiaTokens.SegaBlue)
        }
        for (row in status) {
            StripedRow {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        ArcadiaHeadline(
                            row.slot.systemLabel +
                                (if (row.slot.region != null) " — ${row.slot.region}" else "") +
                                if (row.slot.required) " · Required" else " · Optional",
                            ink, 16,
                        )
                        ArcadiaBody(
                            if (row.ready) {
                                "${row.fileName} — Ready (${formatSize(row.sizeBytes ?: 0)}" +
                                    (if (row.sha256Short != null) ", sha256 ${row.sha256Short}…" else "") +
                                    ")"
                            } else {
                                "${row.slot.canonicalName} — Missing"
                            },
                            ink, 13,
                        )
                    }
                    if (row.ready) {
                        TextBlade("Remove", onClick = {
                            biosStore.remove(row.fileName!!)
                            status = biosStore.statusList()
                            message = "Removed ${row.fileName}."
                        })
                    }
                }
            }
        }
        BladeButton(
            if (importing) "Importing…" else "Import BIOS file…",
            onClick = { pickBios.launch(arrayOf("*/*")) },
            enabled = !importing,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        ArcadiaBody(
            "Re-import replaces a stored file; Remove deletes it. " +
                "A Sega CD game with no matching BIOS opens this importer instead of failing.",
            ArcadiaTokens.Slate, 12,
        )
    }
}

fun queryDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(
                    android.provider.OpenableColumns.DISPLAY_NAME,
                )
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    } catch (_: Exception) {
        null
    }
}
