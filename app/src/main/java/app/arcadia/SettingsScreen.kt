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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Settings, rebuilt in ArcadiaUI (Phase 1.5): full-width striped
 * rows grouped under huge condensed headings, toggles restyled as
 * blue blade switches, left blade rail for navigation.
 *
 * Behaviour is unchanged from v0.1.2: About (with the
 * unofficial/trademark line), Licences (the verbatim third-party
 * notices), the minimal Phase 1 BIOS picker, and Diagnostics.
 * The full validated BIOS importer, themes, CRT, haptics and the
 * BlastEm toggle are later phases — nothing new is added here.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, onSearch: () -> Unit) {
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

    Row(modifier = Modifier.fillMaxSize().background(ArcadiaTokens.ShelfWhite)) {
        LeftBladeRail(
            current = RailDestination.SETTINGS,
            onNavigate = { dest ->
                when (dest) {
                    RailDestination.LIBRARY -> onBack()
                    RailDestination.SEARCH -> onSearch()
                    RailDestination.SETTINGS -> { /* already here */ }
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
            ArcadiaHeadline("Settings", ArcadiaTokens.InkNavy, 34)
            CheckerStrip()
            Spacer(Modifier.height(6.dp))

            SettingsHeading("About")
            StripedRow {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ArcadiaHeadline("Arcadia 0.1.5", ArcadiaTokens.InkNavy, 20)
                    ArcadiaBody(
                        "Arcadia is unofficial and is not affiliated with or endorsed by Sega. " +
                            "Sega, Genesis, Mega Drive, Master System, Game Gear, Sega CD and " +
                            "SG-1000 are trademarks of Sega, used here only to name the systems " +
                            "a user's own games run on. Arcadia ships no games, BIOS files, or keys.",
                        ArcadiaTokens.InkNavy,
                    )
                    ArcadiaBody(
                        "Core: ${CoreOptions.CORE_NAME} ${CoreOptions.CORE_VERSION} " +
                            "(${CoreOptions.CORE_PIN}).",
                        ArcadiaTokens.InkNavy,
                    )
                }
            }
            StripedRow {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ArcadiaHeadline("Licences", ArcadiaTokens.InkNavy, 20)
                    BladeSwitch(checked = showLicences, onToggle = { showLicences = it })
                }
            }
            if (showLicences) {
                StripedRow {
                    ArcadiaBody(loadNoticeText(context), ArcadiaTokens.InkNavy, 12)
                }
            }

            SettingsHeading("BIOS — Sega CD")
            StripedRow {
                ArcadiaBody(
                    "Sega CD needs a BIOS per region (bios_CD_U.bin, bios_CD_E.bin, " +
                        "bios_CD_J.bin). Other systems need no BIOS. Pick a file to store " +
                        "it in Arcadia's private BIOS store. Full validated import with a " +
                        "per-system status list arrives in Phase 2.",
                    ArcadiaTokens.InkNavy,
                )
            }
            if (biosMessage.isNotEmpty()) {
                ArcadiaBody(biosMessage, ArcadiaTokens.SegaBlue)
            }
            if (biosFiles.isEmpty()) {
                StripedRow { ArcadiaBody("No BIOS files stored.", ArcadiaTokens.InkNavy) }
            } else {
                for (f in biosFiles) {
                    StripedRow {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ArcadiaBody(
                                "${f.name} — ${f.status} (${f.sizeBytes} bytes)",
                                ArcadiaTokens.InkNavy,
                            )
                            TextBlade("Remove", onClick = {
                                biosStore.remove(f.name)
                                biosFiles = biosStore.list()
                            })
                        }
                    }
                }
            }
            BladeButton(
                "Import BIOS file…",
                onClick = { pickBios.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth(),
            )

            SettingsHeading("Diagnostics")
            StripedRow {
                val report = LibraryStore.lastReport
                ArcadiaBody(
                    if (report == null) "No library scan yet — pick a games folder first."
                    else "Last library scan: ${report.directoriesVisited} folders visited, " +
                        "${report.filesSeen} files seen, ${report.zipFilesSeen} zip files " +
                        "(${report.zipMembersListed} game members), ${report.gamesFound} games found.",
                    ArcadiaTokens.InkNavy,
                )
            }
            Spacer(Modifier.height(8.dp))
            ArcadiaBody(
                "Phase 1 scope: library, play, saves. Onboarding, full BIOS importer, " +
                    "box art, themes, per-console overlays, haptics, CRT shaders and " +
                    "the BlastEm toggle arrive in later phases.",
                ArcadiaTokens.Slate,
                12,
            )
        }
    }
}

@Composable
private fun SettingsHeading(text: String) {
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
