package app.arcadia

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * The game page (Phase 1.5): full-bleed. Box art left on a slanted
 * blue panel, title huge and italic, system / core / pad facts as
 * a striped spec strip, one dominant slanted PLAY blade.
 * Secondary actions are text blades, not icon-card tiles.
 *
 * Box art is Phase 2 — until then the left panel carries the same
 * generated title cover as the shelf cart. PLAY launches the game
 * exactly as the library used to; nothing about launch changed.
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
    // v0.1.6: diagnostics capture is armed here, right before Play
    // — the flow Robert asked for: start the capture, then launch.
    var diagActive by remember { mutableStateOf(DiagnosticsCapture.isActive) }
    Row(modifier = Modifier.fillMaxSize().background(ArcadiaTokens.ShelfWhite)) {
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
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                ArcadiaHeadline(entry.title, ArcadiaTokens.InkNavy, 44)
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(5.dp)
                        .background(ArcadiaTokens.GenesisRed),
                )
                Spacer(Modifier.height(14.dp))
                SpecStrip(
                    listOf(
                        "System" to entry.system.label,
                        "Core" to CoreOptions.CORE_NAME,
                        "File" to entry.fileName,
                        "Size" to formatSize(entry.sizeBytes),
                    ),
                )
                Spacer(Modifier.height(14.dp))
                ArcadiaBody(
                    "Plays with ${CoreOptions.CORE_NAME} ${CoreOptions.CORE_VERSION}. " +
                        "Saves and save states are kept per game.",
                    ArcadiaTokens.Slate,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BladeButton(
                    "Play",
                    onClick = { onPlay(entry) },
                    modifier = Modifier.weight(1f),
                )
                TextBlade("Back to shelf", onClick = onBack)
            }
            Spacer(Modifier.height(10.dp))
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

fun formatSize(bytes: Long): String {
    return when {
        bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }
}
