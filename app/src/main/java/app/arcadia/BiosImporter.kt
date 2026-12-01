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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
 *
 * [compact] is the onboarding / game-page form: the same six
 * rows in two columns with smaller text, so the whole importer
 * fits a landscape screen with no scrolling. Settings keeps the
 * full form.
 */
@Composable
fun BiosImporter(ink: androidx.compose.ui.graphics.Color, compact: Boolean = false) {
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

    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp)) {
        ArcadiaBody(
            if (compact) {
                "Sega CD needs a BIOS for the region your games are from — " +
                    "US, EU or JP. The rest need none."
            } else {
                BiosCatalog.needsSummary()
            },
            ink, if (compact) 13 else 14,
            // v0.2.3: the compact intro is one 13sp line on the
            // device (measured 522dp of 883dp in Barlow Regular),
            // pinned so the test measures the device height, not
            // Robolectric's fixed 35px text lines (LayoutFitTest).
            // The full form is longer and wraps — no pin there.
            modifier = if (compact) Modifier.height(13.dp) else Modifier,
        )
        if (!compact) {
            ArcadiaBody(
                "Pick a BIOS file — or a .zip holding BIOS files among others, " +
                    "and Arcadia imports the BIOS files it recognises and ignores the rest. " +
                    "Nothing ships with Arcadia and nothing is downloaded.",
                ink,
            )
        }
        if (progress.isNotEmpty()) {
            ArcadiaBody(progress, ArcadiaTokens.SegaBlue)
        }
        if (message.isNotEmpty()) {
            ArcadiaBody(message, ArcadiaTokens.SegaBlue)
        }
        if (compact) {
            BiosRowsCompact(ink, status, biosStore, onStatus = { status = biosStore.statusList() },
                onMessage = { message = it })
        } else {
            for (row in status) {
                BiosRowFull(row, ink, biosStore, onStatus = { status = biosStore.statusList() },
                    onMessage = { message = it })
            }
        }
        BladeButton(
            if (importing) "Importing…" else "Import BIOS file…",
            onClick = { pickBios.launch(arrayOf("*/*")) },
            enabled = !importing,
            // v0.2.3: the compact blade buys back ~10dp on the
            // BIOS step, where Continue was clipped ~22dp past
            // the bottom edge on Robert's phone.
            compact = compact,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        ArcadiaBody(
            if (compact) {
                "Re-import replaces a stored file; Remove deletes it."
            } else {
                "Re-import replaces a stored file; Remove deletes it. " +
                    "A Sega CD game with no matching BIOS opens this importer instead of failing."
            },
            ArcadiaTokens.Slate, 12,
            // v0.2.3: the compact note is one 12sp line on the
            // device; pinned for the same reason as the intro
            // above. The full form wraps — no pin there.
            modifier = if (compact) Modifier.height(12.dp) else Modifier,
        )
    }
}

/** One compact status row: label + status on two tight lines,
 *  in a light panel (not a StripedRow — its 14 dp padding would
 *  push the six rows past the no-scroll budget). v0.2.3: the
 *  stripe is 40 dp (was 46) and the type a point smaller —
 *  the grid drops from ~150 dp to ~132 dp, which is what the
 *  BIOS step needed to bring Continue back on screen. */
@Composable
private fun BiosRowCompact(
    row: BiosStore.BiosStatus,
    ink: androidx.compose.ui.graphics.Color,
    biosStore: BiosStore,
    onStatus: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val dark = AppSettings.isDark(context)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // v0.2.3: pinned to 40dp — the row is already 40dp
            // on the device (the blue bar is height(40.dp) and
            // the two text lines + padding come to 32dp), so the
            // pin changes nothing on the phone. In Robolectric
            // the two lines measure 70dp and would otherwise
            // stretch the row to 78dp and the grid to ~246dp.
            .height(40.dp)
            .background(if (dark) ArcadiaTokens.DarkPanel2 else ArcadiaTokens.BoxWhite),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(40.dp)
                .background(ArcadiaTokens.SegaBlue),
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                ArcadiaHeadline(
                    row.slot.systemLabel +
                        (if (row.slot.region != null) " — ${row.slot.region}" else "") +
                        " · " + BiosCatalog.slotLabel(row.slot),
                    ink, 13,
                )
                ArcadiaBody(
                    if (row.ready) {
                        "${row.fileName} — Ready (${formatSize(row.sizeBytes ?: 0)}" +
                            (if (row.sha256Short != null) ", sha256 ${row.sha256Short}…" else "") +
                            ")"
                    } else {
                        "${row.slot.canonicalName} — Missing"
                    },
                    ink, 11,
                )
            }
            if (row.ready) {
                TextBlade("Remove", onClick = {
                    biosStore.remove(row.fileName!!)
                    onStatus()
                    onMessage("Removed ${row.fileName}.")
                })
            }
        }
    }
}

/** The compact grid: six rows in two columns of three. */
@Composable
private fun BiosRowsCompact(
    ink: androidx.compose.ui.graphics.Color,
    status: List<BiosStore.BiosStatus>,
    biosStore: BiosStore,
    onStatus: () -> Unit,
    onMessage: (String) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (col in 0..1) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (i in col until status.size step 2) {
                    BiosRowCompact(
                        row = status[i],
                        ink = ink,
                        biosStore = biosStore,
                        onStatus = onStatus,
                        onMessage = onMessage,
                    )
                }
            }
        }
    }
}

/** One full-size status row (Settings form). */
@Composable
private fun BiosRowFull(
    row: BiosStore.BiosStatus,
    ink: androidx.compose.ui.graphics.Color,
    biosStore: BiosStore,
    onStatus: () -> Unit,
    onMessage: (String) -> Unit,
) {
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
                        " · " + BiosCatalog.slotLabel(row.slot),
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
                    onStatus()
                    onMessage("Removed ${row.fileName}.")
                })
            }
        }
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
