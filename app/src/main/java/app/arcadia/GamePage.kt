package app.arcadia

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The game page (Phase 2): full-bleed. Box art left on a slanted
 * blue panel — the matched cover when one exists, else the same
 * generated title cover as the shelf cart — title huge and italic,
 * system / core / pad facts as a striped spec strip, one dominant
 * slanted PLAY blade. Secondary actions are text blades, not
 * icon-card tiles.
 *
 * Box art: the match source is shown, and a wrong match can be
 * fixed here (Game → Box art → Choose image / Remove).
 *
 * Sega CD gate: launching a Sega CD game with no matching BIOS
 * opens the importer directly instead of failing with an error
 * code.
 */
@Composable
fun GamePage(
    entry: GameEntry,
    onPlay: (GameEntry) -> Unit,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
) {
    val isZipped = entry.zipUri != null
    val context = LocalContext.current
    val dark = AppSettings.isDark(context)
    val bg = if (dark) ArcadiaTokens.OledBlack else ArcadiaTokens.ShelfWhite
    val ink = if (dark) ArcadiaTokens.BoxWhite else ArcadiaTokens.InkNavy
    // v0.1.6: diagnostics capture is armed here, right before Play
    // — the flow Robert asked for: start the capture, then launch.
    var diagActive by remember { mutableStateOf(DiagnosticsCapture.isActive) }
    var biosGate by remember { mutableStateOf(false) }
    var artNonce by remember { mutableStateOf(0) }
    val artSource = AppSettings.artSource(context)

    // Matched cover, loaded off the main thread. Null = generated
    // cover; the page never waits for art.
    val art by produceState<Pair<Bitmap, BoxArtMatcher.Source>?>(initialValue = null, entry.id, artNonce, artSource) {
        value = if (artSource == AppSettings.ART_GENERATED) {
            null
        } else {
            withContext(Dispatchers.IO) {
                try {
                    BoxArtStore(context).loadBitmap(entry)
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = queryDisplayName(context, uri) ?: "cover.png"
        val ok = BoxArtStore(context).setOverride(entry, uri, name)
        if (ok) artNonce++
    }

    fun playOrGate() {
        if (entry.system == GameSystem.SEGA_CD) {
            val store = BiosStore(java.io.File(context.filesDir, "bios"))
            if (!store.hasSegaCdBios()) {
                biosGate = true
                return
            }
        }
        onPlay(entry)
    }

    Row(modifier = Modifier.fillMaxSize().background(bg)) {
        LeftBladeRail(
            current = RailDestination.LIBRARY,
            onNavigate = { dest ->
                when (dest) {
                    RailDestination.LIBRARY -> onBack()
                    RailDestination.SEARCH -> onSearch()
                    RailDestination.SETTINGS -> onSettings()
                }
            },
        )
        // Left: box art on a slanted blue panel.
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(300.dp)
                .clip(ArcadiaBladeShape)
                .background(ArcadiaTokens.SegaBlue)
                .padding(18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (art != null) {
                    Image(
                        bitmap = art!!.first.asImageBitmap(),
                        contentDescription = "${entry.title} box art",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .clip(ArcadiaBladeShapeMirrored)
                            .background(ArcadiaTokens.InkNavy),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(ArcadiaBladeShapeMirrored)
                            .background(ArcadiaTokens.InkNavy)
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ArcadiaHeadline(entry.title, ArcadiaTokens.BoxWhite, 34)
                    }
                }
                Spacer(Modifier.height(12.dp))
                ArcadiaHeadline(entry.system.label, ArcadiaTokens.BoxWhite, 20)
                if (isZipped) {
                    Spacer(Modifier.height(6.dp))
                    ArcadiaBody("Zipped — plays in place", ArcadiaTokens.BoxWhite, 13)
                }
            }
        }
        // Right: title, spec strip, PLAY blade, secondary blades.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                // v0.1.2 diagnosis: edge-to-edge (targetSdk 36) with
                // no insets slid content under the status bar.
                .statusBarsPadding()
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (biosGate) {
                ArcadiaHeadline("Sega CD BIOS needed", ink, 30)
                ArcadiaBody(
                    "This Sega CD game needs a BIOS for its region before it can play. " +
                        "Import it here — no error code, no dead end.",
                    ink,
                )
                BiosImporter(ink)
                TextBlade("Back", onClick = { biosGate = false })
            } else {
                ArcadiaHeadline(entry.title, ink, 44)
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(5.dp)
                        .background(ArcadiaTokens.GenesisRed),
                )
                SpecStrip(
                    listOf(
                        "System" to entry.system.label,
                        "Core" to CoreOptions.CORE_NAME,
                        "File" to entry.fileName,
                        "Size" to formatSize(entry.sizeBytes),
                    ),
                )
                ArcadiaBody(
                    "Plays with ${CoreOptions.CORE_NAME} ${CoreOptions.CORE_VERSION}. " +
                        "Saves and save states are kept per game.",
                    ArcadiaTokens.Slate,
                )
                ArcadiaBody(
                    BoxArtMatcher.sourceLabel(art?.second ?: BoxArtMatcher.Source.GENERATED),
                    ArcadiaTokens.Slate, 13,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ArcadiaBody("Box art:", ink, 13)
                    TextBlade("Choose image", onClick = { pickImage.launch(arrayOf("image/*")) })
                    TextBlade("Remove", onClick = {
                        BoxArtStore(context).removeArt(entry)
                        artNonce++
                    })
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BladeButton(
                        "Play",
                        onClick = { playOrGate() },
                        modifier = Modifier.weight(1f),
                    )
                    TextBlade("Back to shelf", onClick = onBack)
                }
                // v0.1.6 diagnostics: arm the capture BEFORE tapping
                // Play, so the load line and every frame from t=0 are
                // recorded to the phone. Export from the pause menu or
                // Settings → Diagnostics afterwards.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (diagActive) {
                        ArcadiaBody(
                            "● Diagnostics capturing — tap Play, then export " +
                                "from the pause menu or Settings.",
                            ArcadiaTokens.GenesisRed,
                            modifier = Modifier.weight(1f),
                        )
                        TextBlade(
                            "Stop capture",
                            onClick = {
                                DiagnosticsCapture.cancel()
                                diagActive = false
                            },
                        )
                    } else {
                        TextBlade(
                            "Start diagnostics capture",
                            onClick = {
                                DiagnosticsCapture.startCapture(context)
                                diagActive = true
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

fun formatSize(bytes: Long): String {
    return when {
        bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }
}
