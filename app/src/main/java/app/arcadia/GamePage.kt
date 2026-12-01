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
 *
 * v0.2.2: the page does NOT scroll — PLAY is visible on arrival
 * (the v0.2.0 audit found it below the fold). The diagnostics
 * capture moved off this page entirely: arm it in Settings →
 * Diagnostics and Developer, or start it from the pause menu.
 * The BIOS gate uses the compact importer so it fits too.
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
    var biosGate by remember { mutableStateOf(false) }
    var artNonce by remember { mutableStateOf(0) }
    val artSource = AppSettings.artSource(context)
    // Phase 3: the per-game core. Only Genesis games get a
    // choice, and only with the BlastEm toggle on — every other
    // game is Genesis Plus GX, and the row stays hidden.
    val blastemOn = AppSettings.blastemEnabled(context)
    var coreId by remember(entry.id) {
        mutableStateOf(AppSettings.effectiveCoreId(context, entry))
    }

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
                .width(280.dp)
                .clip(ArcadiaBladeShape)
                .background(ArcadiaTokens.SegaBlue)
                .padding(16.dp),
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
                            .height(220.dp)
                            .clip(ArcadiaBladeShapeMirrored)
                            .background(ArcadiaTokens.InkNavy),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(ArcadiaBladeShapeMirrored)
                            .background(ArcadiaTokens.InkNavy)
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ArcadiaHeadline(entry.title, ArcadiaTokens.BoxWhite, 30)
                    }
                }
                Spacer(Modifier.height(10.dp))
                ArcadiaHeadline(entry.system.label, ArcadiaTokens.BoxWhite, 18)
                if (isZipped) {
                    Spacer(Modifier.height(6.dp))
                    ArcadiaBody("Zipped — plays in place", ArcadiaTokens.BoxWhite, 13)
                }
            }
        }
        // Right: title, spec strip, PLAY blade, secondary blades.
        // v0.2.2: no scrolling — everything fits the landscape
        // screen with PLAY visible on arrival.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                // v0.1.2 diagnosis: edge-to-edge (targetSdk 36) with
                // no insets slid content under the status bar.
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (biosGate) {
                // The gate is an error state, not the page: it may
                // scroll so Back is always reachable, even though
                // the normal page never scrolls (v0.2.2).
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ArcadiaHeadline("Sega CD BIOS needed", ink, 26)
                    ArcadiaBody(
                        "This Sega CD game needs a BIOS for its region before it can play. " +
                            "Import it here — no error code, no dead end.",
                        ink, 13,
                    )
                    BiosImporter(ink, compact = true)
                    TextBlade("Back", onClick = { biosGate = false })
                }
            } else {
                ArcadiaHeadline(entry.title, ink, 34)
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(5.dp)
                        .background(ArcadiaTokens.GenesisRed),
                )
                SpecStrip(
                    listOf(
                        "System" to entry.system.label,
                        // Short core name: the strip's columns are
                        // equal-weighted and truncate, so the full
                        // "Genesis Plus GX v1.7.4" lives in the
                        // line below instead.
                        "Core" to if (coreId == Cores.BLASTEM_ID) Cores.BLASTEM_NAME else Cores.GPGX_NAME,
                        "File" to entry.fileName,
                        "Size" to formatSize(entry.sizeBytes),
                    ),
                )
                ArcadiaBody(
                    "Plays with ${Cores.displayName(coreId)}. " +
                        "Saves and save states are kept per game.",
                    ArcadiaTokens.Slate,
                )
                // Phase 3: per-game core choice — Genesis only,
                // BlastEm toggle on. The choice is remembered per
                // game; turning the toggle off falls back to
                // Genesis Plus GX and the choice is picked back up
                // if the toggle returns. Keep-both vs choose-one
                // is Robert's call after his device test.
                if (entry.system == GameSystem.GENESIS && blastemOn) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ArcadiaBody("Core:", ink, 13)
                        Box(modifier = Modifier.weight(1f)) {
                            ChoiceBlade(
                                "Genesis Plus GX",
                                coreId == Cores.GPGX_ID,
                                compact = true,
                            ) {
                                coreId = Cores.GPGX_ID
                                AppSettings.setGameCoreId(context, entry.id, coreId)
                            }
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            ChoiceBlade(
                                "BlastEm — accuracy",
                                coreId == Cores.BLASTEM_ID,
                                compact = true,
                            ) {
                                coreId = Cores.BLASTEM_ID
                                AppSettings.setGameCoreId(context, entry.id, coreId)
                            }
                        }
                    }
                }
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
                // v0.2.2: the diagnostics capture no longer lives
                // on this page — it pushed PLAY below the fold.
                // Arm it in Settings → Diagnostics and Developer
                // before launching, or start it from the pause menu.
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
