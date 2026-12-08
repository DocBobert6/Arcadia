package app.arcadia

import android.content.Context
import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * ArcadiaUI — Arcadia's own design system (Phase 1.5).
 *
 * This is the single source of truth for every visible surface in
 * the app. Nothing in here is ported from Atomic or Poing: no
 * Material 3 anywhere (not even M3 Text), no purple, no rounded-2xl
 * cards, no pill buttons, no bottom nav, no top app bar + FAB, no
 * centred dialogs.
 *
 * TOKEN RECONCILIATION (plan vs mockup): the full plan (v2) takes
 * precedence. Plan tokens — Sega blue #0060D0 -> #003A8C, ink navy
 * #0B1526, Genesis red #C00010, OLED #000000 — are used below.
 * The mockup's slightly different values (#0089CF / #003A70 /
 * #0B0E13 / #E60012) are superseded and appear nowhere in code.
 * See docs/UI-AUDIT.md for the full reconciliation note.
 *
 * Fonts: Barlow Condensed bold italic headlines (bundled OFL
 * files in res/font, from the Google Fonts source); Barlow for
 * body. If a font file ever fails to load, Compose falls back to
 * the system sans-serif — the layout never depends on the font.
 */

// ---------------------------------------------------------------- tokens

object ArcadiaTokens {
    val SegaBlue = Color(0xFF0060D0)
    val DeepBlue = Color(0xFF003A8C)
    val InkNavy = Color(0xFF0B1526)
    val GenesisRed = Color(0xFFC00010)
    val OledBlack = Color(0xFF000000)
    val BoxWhite = Color(0xFFFFFFFF)
    /** Light shelf background: pure white, the Sega-box look. */
    val ShelfWhite = Color(0xFFFFFFFF)
    /** Dark panel lifted from OLED black, never grey wash. */
    val DarkPanel = Color(0xFF05080F)
    val DarkPanel2 = Color(0xFF0D1828)
    /** Pale blue used for spec strips and dividers on light. */
    val IceBlue = Color(0xFFD6E9FF)
    /** Muted blue-grey for secondary text on light. */
    val Slate = Color(0xFF5A6B80)
    /** Secondary text on dark. */
    val MistBlue = Color(0xFF9FD4F2)
}

/** Every colour the UI may paint with. Nothing purple lives here. */
val ArcadiaPalette: List<Color>
    get() = listOf(
        ArcadiaTokens.SegaBlue,
        ArcadiaTokens.DeepBlue,
        ArcadiaTokens.InkNavy,
        ArcadiaTokens.GenesisRed,
        ArcadiaTokens.OledBlack,
        ArcadiaTokens.BoxWhite,
        ArcadiaTokens.ShelfWhite,
        ArcadiaTokens.DarkPanel,
        ArcadiaTokens.DarkPanel2,
        ArcadiaTokens.IceBlue,
        ArcadiaTokens.Slate,
        ArcadiaTokens.MistBlue,
    )

// ---------------------------------------------------------------- type

object ArcadiaFonts {
    val headline: FontFamily
        @Composable get() = FontFamily(
            Font(R.font.barlow_condensed_bold_italic, FontWeight.Bold, FontStyle.Italic),
            Font(R.font.barlow_condensed_bold, FontWeight.Bold, FontStyle.Normal),
            Font(R.font.barlow_condensed_regular, FontWeight.Normal, FontStyle.Normal),
        )
    val body: FontFamily
        @Composable get() = FontFamily(
            Font(R.font.barlow_regular, FontWeight.Normal, FontStyle.Normal),
            Font(R.font.barlow_regular, FontWeight.Bold, FontStyle.Normal),
        )
}

/** Arcadia's only text primitive: BasicText with an explicit
 *  TextStyle. Material 3 Text is never used — not even for plain
 *  labels — so no M3 typography or colour can leak onto a screen. */
@Composable
fun AText(
    text: String,
    color: Color,
    fontFamily: FontFamily,
    fontWeight: FontWeight,
    fontStyle: FontStyle,
    fontSizeSp: Int,
    modifier: Modifier = Modifier,
    lineHeightSp: Int? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    // Ellipsis by default: a value that runs out of room truncates
    // with "…" instead of wrapping into a vertical sliver (the
    // v0.2.0 game-page "SIZE 1.0 MB", one character per line).
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontFamily = fontFamily,
            fontWeight = fontWeight,
            fontStyle = fontStyle,
            fontSize = fontSizeSp.sp,
            lineHeight = (lineHeightSp ?: fontSizeSp).sp,
            textAlign = textAlign ?: TextAlign.Unspecified,
        ),
        maxLines = maxLines,
        overflow = overflow,
    )
}

/** A headline: Barlow Condensed, bold, italic, uppercase, tight. */
@Composable
fun ArcadiaHeadline(
    text: String,
    color: Color,
    fontSizeSp: Int,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    AText(
        text = text.uppercase(),
        color = color,
        fontFamily = ArcadiaFonts.headline,
        fontWeight = FontWeight.Bold,
        fontStyle = FontStyle.Italic,
        fontSizeSp = fontSizeSp,
        lineHeightSp = (fontSizeSp * 0.95).toInt(),
        modifier = modifier,
        maxLines = maxLines,
    )
}

/** Body text: Barlow, upright, plain. */
@Composable
fun ArcadiaBody(
    text: String,
    color: Color,
    fontSizeSp: Int = 14,
    modifier: Modifier = Modifier,
) {
    AText(
        text = text,
        color = color,
        fontFamily = ArcadiaFonts.body,
        fontWeight = FontWeight.Normal,
        fontStyle = FontStyle.Normal,
        fontSizeSp = fontSizeSp,
        modifier = modifier,
    )
}

// ---------------------------------------------------------------- shapes

/** The blade cut: a hard 45-degree cut, never a radius. */
val BladeCut: Dp = 14.dp

/**
 * A parallelogram blade: the top-left and bottom-right corners are
 * clipped at 45 degrees. This is Arcadia's only card shape — there
 * are no rounded rectangles anywhere in the UI.
 *
 * Implemented as a custom Shape (not GenericShape) because the
 * 45-degree cut is a dp value and only createOutline receives a
 * Density to resolve it — GenericShape's builder has no Density
 * receiver, so Dp.toPx() does not resolve there.
 */
class BladeShape(private val cut: Dp, private val mirrored: Boolean) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val c = with(density) { cut.toPx() }
        val path = Path().apply {
            if (!mirrored) {
                moveTo(0f, c)
                lineTo(c, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height - c)
                lineTo(size.width - c, size.height)
                lineTo(0f, size.height)
            } else {
                moveTo(0f, 0f)
                lineTo(size.width - c, 0f)
                lineTo(size.width, c)
                lineTo(size.width, size.height)
                lineTo(c, size.height)
                lineTo(0f, size.height - c)
            }
            close()
        }
        return Outline.Generic(path)
    }
}

val ArcadiaBladeShape: Shape = BladeShape(BladeCut, mirrored = false)

/** The mirrored blade: cuts at top-right and bottom-left. */
val ArcadiaBladeShapeMirrored: Shape = BladeShape(BladeCut, mirrored = true)

// ---------------------------------------------------------------- motion

object ArcadiaMotion {
    /** Stripe-wipe duration, per plan: 150-220 ms, ease-out. */
    const val WIPE_MS = 180

    /** Reduced motion: when the system animator scale is off, wipes
     *  become instant cuts, per plan. */
    fun reducedMotion(context: Context): Boolean {
        return try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }

    @Composable
    fun wipeSpec() = if (reducedMotion(LocalContext.current)) {
        tween<Float>(durationMillis = 0)
    } else {
        tween(durationMillis = WIPE_MS)
    }
}

// ---------------------------------------------------------------- primitives

/**
 * A slanted blade button. Primary: solid Sega blue, white italic
 * condensed label. Secondary: deep navy blade. No pill, no rounded
 * corner, no Material button anywhere.
 */
@Composable
fun BladeButton(
    text: String,
    onClick: () -> Unit,
    primary: Boolean = true,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    // v0.2.3 compact form: 8dp vertical padding + 18sp label
    // (~34dp tall vs ~44dp) for blades that must share a
    // landscape screen with a lot of other content — onboarding
    // actions, the pause menu. Full-size everywhere else.
    //
    // The height is pinned, not derived from the text: the
    // label is a single line at a fixed size (20sp / 18sp),
    // so the button is exactly 44dp / 34dp on the device.
    // Pinning also keeps the height honest in Robolectric,
    // whose text stack lays every line out at a fixed 35px
    // regardless of size (see LayoutFitTest) — an unpinned
    // button would measure 59dp there and 44dp on the phone.
    compact: Boolean = false,
) {
    val bg = when {
        !enabled -> ArcadiaTokens.Slate
        primary -> ArcadiaTokens.SegaBlue
        else -> ArcadiaTokens.DeepBlue
    }
    Box(
        modifier = modifier
            .height(if (compact) 34.dp else 44.dp)
            .clip(ArcadiaBladeShape)
            .background(bg)
            .clickable(enabled = enabled) { onClick() }
            .padding(
                horizontal = 22.dp,
                vertical = if (compact) 8.dp else 12.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AText(
            text = text.uppercase(),
            color = ArcadiaTokens.BoxWhite,
            fontFamily = ArcadiaFonts.headline,
            fontWeight = FontWeight.Bold,
            fontStyle = FontStyle.Italic,
            fontSizeSp = if (compact) 18 else 20,
            textAlign = TextAlign.Center,
        )
    }
}

/** A text blade: an italic condensed label on a navy blade, used
 *  for secondary actions (no icon-card tiles). Single-line 17sp
 *  label, 10dp vertical padding: exactly 37dp tall on the
 *  device, and pinned here for the same reason as BladeButton
 *  (see above — Robolectric's fixed 35px text lines would
 *  otherwise make it measure 55dp in the test and 37dp on the
 *  phone).
 *
 *  v0.3.4: [heightDp] pins a different height where the audit
 *  measured one — 34dp (8dp padding) for the editor's top and
 *  bottom bars (R-7/R-8: the 37dp blades over-constrained their
 *  44dp rows by 1dp), 44dp for the game page's "Back to shelf"
 *  so it matches PLAY (R-9). The default stays 37dp. */
@Composable
fun TextBlade(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    heightDp: Dp = 37.dp,
) {
    Box(
        modifier = modifier
            .height(heightDp)
            .clip(ArcadiaBladeShapeMirrored)
            .background(if (enabled) ArcadiaTokens.InkNavy else ArcadiaTokens.Slate)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 18.dp, vertical = if (heightDp == 34.dp) 8.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        AText(
            text = text.uppercase(),
            color = ArcadiaTokens.BoxWhite,
            fontFamily = ArcadiaFonts.headline,
            fontWeight = FontWeight.Bold,
            fontStyle = FontStyle.Italic,
            fontSizeSp = 17,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * A blue blade switch: a slanted track with a white blade thumb
 * that slides left/right. Replaces the M3 switch.
 */
@Composable
fun BladeSwitch(
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(width = 64.dp, height = 28.dp)
            .clip(ArcadiaBladeShape)
            .background(if (checked) ArcadiaTokens.SegaBlue else ArcadiaTokens.Slate)
            .clickable { onToggle(!checked) },
    ) {
        Box(
            modifier = Modifier
                .align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = 3.dp)
                .size(width = 24.dp, height = 20.dp)
                .clip(ArcadiaBladeShape)
                .background(ArcadiaTokens.BoxWhite),
        )
    }
}

/**
 * A blade slider: a square Sega-blue thumb on a flat track,
 * tap-to-set or drag. Foundation primitives only — no M3
 * Slider anywhere in Arcadia. The thumb is square, never a
 * pill; the track never rounds. [value] is clamped to [range]
 * by the caller; the thumb travels the full track width minus
 * its own size so it never overflows the ends. Disabled: slate
 * track and thumb, gestures ignored.
 */
@Composable
fun BladeSlider(
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val density = LocalDensity.current
    val thumbPx = with(density) { 20.dp.toPx() }
    var widthPx by remember { mutableStateOf(0) }
    val span = (range.last - range.first).coerceAtLeast(1)
    val fraction = ((value - range.first).toFloat() / span).coerceIn(0f, 1f)
    fun valueFromX(x: Float): Int {
        if (widthPx <= 0) return value
        val travel = (widthPx - thumbPx).coerceAtLeast(1f)
        val f = ((x - thumbPx / 2f) / travel).coerceIn(0f, 1f)
        return (range.first + (f * span).roundToInt())
            .coerceIn(range.first, range.last)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .onSizeChanged { widthPx = it.width }
            .pointerInput(widthPx, range, enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset -> onValueChange(valueFromX(offset.x)) }
            }
            .pointerInput(widthPx, range, enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures { change, _ ->
                    onValueChange(valueFromX(change.position.x))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        // Track.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(
                    if (enabled) ArcadiaTokens.IceBlue else ArcadiaTokens.Slate,
                ),
        )
        // Filled portion, up to the thumb centre.
        Box(
            modifier = Modifier
                .width(
                    with(density) {
                        (thumbPx / 2f + fraction * (widthPx - thumbPx).coerceAtLeast(0f))
                            .toDp()
                    },
                )
                .height(8.dp)
                .background(
                    if (enabled) ArcadiaTokens.SegaBlue else ArcadiaTokens.Slate,
                ),
        )
        // Square thumb.
        Box(
            modifier = Modifier
                .offset {
                    val travel = (widthPx - thumbPx).coerceAtLeast(0f)
                    IntOffset((fraction * travel).roundToInt(), 0)
                }
                .size(20.dp)
                .background(
                    if (enabled) ArcadiaTokens.SegaBlue else ArcadiaTokens.Slate,
                ),
        )
    }
}

/**
 * The checker strip: a thin blue/white checker divider, the one
 * rationed signature. Used at most once per screen, never as a
 * background wash.
 */
@Composable
fun CheckerStrip(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp),
    ) {
        val cell = 10.dp.toPx()
        var row = 0
        var y = 0f
        while (y < size.height) {
            var x = if (row % 2 == 0) 0f else cell
            while (x < size.width) {
                drawRect(
                    color = ArcadiaTokens.SegaBlue,
                    topLeft = Offset(x, y),
                    size = Size(cell, cell),
                )
                x += cell * 2
            }
            y += cell
            row++
        }
    }
}

/** A full-width striped row: blue edge stripe + content, used by
 *  Settings and by the game page spec strip. Dark-aware: the
 *  panel is lifted dark blue in OLED dark mode, white in light.
 *
 *  v0.2.3 — the stripe Box is fillMaxHeight, and a Row measures
 *  a fillMaxHeight child against the Row's own max-height
 *  constraint, which inside a fillMaxSize Column is the whole
 *  remaining screen height. Without an intrinsic height the
 *  Row ballooned to fill that constraint: on the Display &
 *  theme step the integer-scaling panel grew to a huge
 *  mostly-empty slab running off the bottom and pushed the CRT
 *  note and Continue off-screen entirely (Robert's 2026-11-30
 *  screenshots). height(IntrinsicSize.Min) pins the Row to its
 *  content height, so the stripe fills exactly the panel.
 *  [compact] tightens the inner padding for the onboarding
 *  form (10dp vs 14dp).
 *  v0.3.4 (R-3): [dense] tightens it further (8dp) for rows
 *  that are just a switch or a slider, with no description
 *  block to protect — the labels stay 20sp/13sp, only the
 *  air goes. Keep 14dp wherever a description lives. */
@Composable
fun StripedRow(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    dense: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = AppSettings.isDark(LocalContext.current)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(if (dark) ArcadiaTokens.DarkPanel2 else ArcadiaTokens.BoxWhite),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(8.dp)
                .fillMaxHeight()
                .background(ArcadiaTokens.SegaBlue),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(
                    when {
                        dense -> 8.dp
                        compact -> 10.dp
                        else -> 14.dp
                    },
                ),
        ) { content() }
    }
}

// ---------------------------------------------------------------- rail

enum class RailDestination { LIBRARY, SEARCH, SETTINGS }

/**
 * The left blade rail (landscape): a narrow deep-blue vertical
 * blade with a diagonal top cut holding Library / Search /
 * Settings as stacked italic labels. Content fills the rest of
 * the screen edge-to-edge. No bottom nav, no top app bar.
 */
@Composable
fun LeftBladeRail(
    current: RailDestination,
    onNavigate: (RailDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(92.dp)
            .clip(ArcadiaBladeShapeMirrored)
            .background(ArcadiaTokens.DeepBlue)
            // v0.1.2 diagnosis: targetSdk 36 enforces edge-to-edge,
            // so the rail's top must clear the status bar.
            .statusBarsPadding()
            .padding(top = 18.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ArcadiaHeadline("ARCADIA", ArcadiaTokens.BoxWhite, 20, Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(4.dp)
                .background(ArcadiaTokens.GenesisRed),
        )
        Spacer(Modifier.height(18.dp))
        for (dest in RailDestination.entries) {
            val selected = dest == current
            val label = when (dest) {
                RailDestination.LIBRARY -> "LIBRARY"
                RailDestination.SEARCH -> "SEARCH"
                RailDestination.SETTINGS -> "SETTINGS"
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .clip(ArcadiaBladeShape)
                    .background(
                        if (selected) ArcadiaTokens.SegaBlue
                        else Color.Transparent,
                    )
                    .clickable { onNavigate(dest) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                AText(
                    text = label,
                    color = if (selected) ArcadiaTokens.BoxWhite else ArcadiaTokens.MistBlue,
                    fontFamily = ArcadiaFonts.headline,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    fontSizeSp = 16,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        AText(
            text = "2D SEGA",
            color = ArcadiaTokens.MistBlue,
            fontFamily = ArcadiaFonts.headline,
            fontWeight = FontWeight.Bold,
            fontStyle = FontStyle.Italic,
            fontSizeSp = 13,
        )
    }
}

/**
 * A system blade: a large angled tab for the system rail. The
 * selected system is solid Sega blue; the rest are navy blades.
 * Genesis red appears only as the selected blade's edge — the
 * live/selected state, per plan.
 */
@Composable
fun SystemBlade(
    system: GameSystem,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .clip(ArcadiaBladeShape)
                .background(
                    if (selected) ArcadiaTokens.SegaBlue else ArcadiaTokens.InkNavy,
                )
                .clickable { onClick() }
                .padding(horizontal = 18.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AText(
                    text = system.label.uppercase(),
                    color = ArcadiaTokens.BoxWhite,
                    fontFamily = ArcadiaFonts.headline,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    fontSizeSp = 18,
                    textAlign = TextAlign.Center,
                )
                AText(
                    text = "$count GAME${if (count == 1) "" else "S"}",
                    color = ArcadiaTokens.MistBlue,
                    fontFamily = ArcadiaFonts.body,
                    fontWeight = FontWeight.Normal,
                    fontStyle = FontStyle.Normal,
                    fontSizeSp = 11,
                )
            }
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(ArcadiaTokens.GenesisRed),
            )
        }
    }
}

/**
 * A cartridge tile: portrait box on a dark shelf, thick top label
 * stripe, grip ridges under the title, system name as a spine
 * label. Phase 2: [art] is the matched cover (real portrait box
 * art) when one exists; otherwise the generated title cover in
 * the system shelf style — never a blank box, never another
 * game's art.
 *
 * v0.2.3 — two fixes from Robert's 2026-11-30 verdict:
 * (1) NO format label on the tile: the old "ZIP" badge is gone
 * entirely, and nothing on the tile names the file format.
 * (2) The art displays FULLY, with no cropping: the old
 * 210dp Crop box cut the cover off at the bottom of the shelf
 * (the whole tile was ~295dp tall in a ~190dp shelf strip).
 * The art box is now a fixed 124dp Fit box — a portrait cover
 * letterboxes on the InkNavy face instead of cropping — and
 * the tile totals ~188dp, inside the ~209dp shelf budget
 * (LayoutFitTest measures it at the device viewport).
 */
@Composable
fun CartTile(
    game: GameEntry,
    onLaunch: (GameEntry) -> Unit,
    modifier: Modifier = Modifier,
    art: Bitmap? = null,
) {
    Column(
        modifier = modifier
            .width(168.dp)
            .clip(ArcadiaBladeShape)
            .background(ArcadiaTokens.DarkPanel2)
            .clickable { onLaunch(game) },
    ) {
        // Top label stripe: system colour band + spine label.
        // Pinned to 23dp (5dp padding + a single 13sp line):
        // the system label is one line on the device (measured
        // 101dp of 148dp available in Barlow Condensed), and
        // the pin keeps the tile's height a function of its
        // structure, not of the test environment's 35px lines.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(23.dp)
                .background(ArcadiaTokens.SegaBlue)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AText(
                text = game.system.label.uppercase(),
                color = ArcadiaTokens.BoxWhite,
                fontFamily = ArcadiaFonts.headline,
                fontWeight = FontWeight.Bold,
                fontStyle = FontStyle.Italic,
                fontSizeSp = 13,
                modifier = Modifier.weight(1f),
            )
        }
        // Cover: matched box art fitted fully inside the tile
        // (letterboxed when its ratio differs from the box —
        // never cropped), else the generated title cover.
        if (art != null) {
            Image(
                bitmap = art.asImageBitmap(),
                contentDescription = "${game.title} box art",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
                    .background(ArcadiaTokens.InkNavy),
            )
        } else {
            // Generated title cover: the game title, huge and italic,
            // over the dark cart face.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
                    .background(ArcadiaTokens.InkNavy)
                    .padding(10.dp),
                contentAlignment = Alignment.Center,
            ) {
                AText(
                    text = game.title.uppercase(),
                    color = ArcadiaTokens.BoxWhite,
                    fontFamily = ArcadiaFonts.headline,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    fontSizeSp = 22,
                    lineHeightSp = 22,
                    textAlign = TextAlign.Center,
                )
            }
        }
        // Grip ridges under the title.
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
            repeat(2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(ArcadiaTokens.Slate),
                )
                Spacer(Modifier.height(3.dp))
            }
        }
        // Title blade at the foot of the cart. Pinned to 26dp
        // (6dp padding + a single 14sp line, maxLines = 1):
        // the title is one line on the device (measured 112dp
        // of 148dp in Barlow Condensed). Same pinning reason
        // as the stripe above.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .background(ArcadiaTokens.DeepBlue)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            AText(
                text = game.title.uppercase(),
                color = ArcadiaTokens.BoxWhite,
                fontFamily = ArcadiaFonts.headline,
                fontWeight = FontWeight.Bold,
                fontStyle = FontStyle.Italic,
                fontSizeSp = 14,
                maxLines = 1,
            )
        }
    }
}

/** A diagonal striped spec strip (system / core / file facts).
 *  v0.2.2: every fact gets an equal weighted column, so a long
 *  file name can no longer squeeze the size column to a few
 *  pixels wide — the v0.2.0 audit's "SIZE 1.0 MB" rendered one
 *  character per line down the right edge. Long values truncate
 *  with an ellipsis on one line instead. */
@Composable
fun SpecStrip(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(ArcadiaBladeShape)
            .background(ArcadiaTokens.DeepBlue)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, (label, value) ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(22.dp)
                        .background(ArcadiaTokens.SegaBlue),
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                AText(
                    text = label.uppercase(),
                    color = ArcadiaTokens.MistBlue,
                    fontFamily = ArcadiaFonts.body,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Normal,
                    fontSizeSp = 10,
                    maxLines = 1,
                )
                AText(
                    text = value,
                    color = ArcadiaTokens.BoxWhite,
                    fontFamily = ArcadiaFonts.headline,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    fontSizeSp = 15,
                    maxLines = 1,
                )
            }
            if (index < items.lastIndex) Spacer(Modifier.width(12.dp))
        }
    }
}
