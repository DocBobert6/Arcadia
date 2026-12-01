package app.arcadia

import kotlin.math.roundToInt

/**
 * The authentic controller model (v0.3.1): one definition per
 * console, each true to its real hardware — never one generic
 * Arcadia pad. The shapes, labels and arrangements below come
 * from the researched per-console spec (2026-12-01); items the
 * spec marks not-verified are flagged where they are used, and
 * nothing beyond the spec is asserted as fact.
 *
 * RENDERING (Robert, 2026-12-01 10:08): outline-only. The
 * researched button colours (red A/B/C, blue Start, etc.) are
 * SUPERSEDED and deliberately absent from this model — the
 * overlay draws strokes only, no fills, with depth conveyed
 * through the outline/shading itself and a visible depressed
 * state on press (see ControllerPadView.kt). So this file
 * carries shapes, labels, sizes and layout — never colours.
 *
 * SIZES: the spec's sizes are relative (D-pad diameter = 1.0)
 * with no official mm dimensions found. The overlay keeps its
 * proved 56dp grid (see OverlayLayout): main buttons at base
 * size, X/Y/Z at 0.8x, Start/Mode small. Only the Genesis arc
 * rise is hardware-relative: C sits 0.25 x the D-pad diameter
 * higher than A (an estimate — the spec says verify against a
 * photo), B half that.
 *
 * Sega CD has no own controller: it uses the Genesis pads
 * (3-button default, 6-button option) — [forSystem] returns
 * the Genesis pad for it, exactly as the spec says.
 */
enum class PadControlShape {
    /** Genesis / Game Gear: plus/cross inside a circular
     *  recessed dish, with a small centre dimple (Genesis). */
    CROSS_DISH,
    /** Master System: a rounded-square plate, NOT a cross
     *  (Nintendo had patented the cross). */
    SQUIRCLE,
    /** SG-1000 SJ-150: a full round disc — not a cross and
     *  not a square. Drawn plain (the screw-in thumbstick is
     *  an accessory, never drawn). */
    DISC,
    /** A round face button. */
    ROUND,
}

/** The right cluster's arrangement, per console. */
enum class PadLayout {
    /** Genesis 3-button: A/B/C on a rising arc, Start above. */
    GENESIS_THREE,
    /** Genesis 6-button: X/Y/Z row above the A/B/C arc row,
     *  Start centre, Mode top edge. */
    GENESIS_SIX,
    /** Master System / SG-1000: 1/2 side by side, horizontal. */
    TWO_HORIZONTAL,
    /** Game Gear: 1/2 diagonal — 1 lower-left, 2 upper-right. */
    TWO_DIAGONAL,
}

/**
 * One control on a pad. [sizeFactor] is relative to the
 * overlay's base button (56dp at scale 1.0). [tactileDot] is
 * the small raised dot on the face (Genesis 6-button B and Y).
 */
data class PadControlSpec(
    val id: String,
    val label: String,
    val shape: PadControlShape = PadControlShape.ROUND,
    val sizeFactor: Float = 1.0f,
    val tactileDot: Boolean = false,
)

/**
 * A console's whole pad: D-pad shape, face buttons, Start /
 * Mode where the hardware has them. [start] is null where the
 * pad has none — Master System and SG-1000: Button 1 doubles
 * as Start, and Pause is a physical button ON THE CONSOLE, so
 * no Pause/Start control is drawn on the pad at all; the
 * overlay's Pause lives in the pause blade instead.
 */
data class ControllerPad(
    val system: GameSystem,
    val padName: String,
    val model: String,
    val dpadShape: PadControlShape,
    val layout: PadLayout,
    val actions: List<PadControlSpec>,
    val start: PadControlSpec?,
    val mode: PadControlSpec?,
    /**
     * Face-button size relative to the overlay's base button.
     * The Genesis rows are three wide, and the right pillar
     * (572px at the audit geometry) cannot hold three
     * full-size buttons at the largest scale (1.15x): the row
     * would start 9px onto the game picture. So the Genesis
     * face buttons are 0.8x — the 6-button pad's buttons are
     * smaller than the 3-button's on the hardware too, and the
     * 3-button row needs the same room. The D-pad stays full
     * size; only the face buttons shrink.
     */
    val buttonSizeFactor: Float = 1.0f,
    /**
     * How far left the action cluster may drag, in dp. The
     * 2-button consoles keep the proved -60dp; the 3-wide
     * Genesis rows need -20dp — at 0.8x and 1.15x scale the
     * row's left edge sits 93px right of the picture, and
     * -20dp (52px) still clears it by 41px, while -60dp
     * would push it 92px onto the picture. Proved in
     * [OverlayLayoutTest] at the worst corners.
     */
    val actionDxMinDp: Int = -60,
) {
    companion object {
        /** Genesis arc rise: C sits this fraction of the
         *  D-pad diameter higher than A; B rises half of it.
         *  Estimate — verify against a photo (spec). */
        const val ARC_RISE_FACTOR = 0.25f

        /** X/Y/Z are slightly smaller than A/B/C (spec: ~0.8x). */
        const val XYZ_SIZE_FACTOR = 0.8f

        /** Start / Mode are small round buttons (spec: ~0.3x the
         *  D-pad diameter — mapped onto the overlay's grid). */
        const val SMALL_SIZE_FACTOR = 0.6f

        private val GENESIS_START = PadControlSpec(
            "start", "START", sizeFactor = SMALL_SIZE_FACTOR,
        )
        private val GENESIS_MODE = PadControlSpec(
            "mode", "MODE", sizeFactor = SMALL_SIZE_FACTOR,
        )

        /** Genesis 3-button pad (SJ-3500 JP / MK-1650 NA/EU,
         *  1988-89): wide low boomerang shell, circular-dish
         *  cross D-pad, three large round A/B/C on a rising
         *  crescent arc — A leftmost and lowest, C rightmost
         *  and highest — Start small and round, top-centre. */
        val GENESIS_THREE = ControllerPad(
            system = GameSystem.GENESIS,
            padName = "Genesis 3-Button Pad",
            model = "SJ-3500 / MK-1650",
            dpadShape = PadControlShape.CROSS_DISH,
            layout = PadLayout.GENESIS_THREE,
            actions = listOf(
                PadControlSpec("a", "A"),
                PadControlSpec("b", "B"),
                PadControlSpec("c", "C"),
            ),
            start = GENESIS_START,
            mode = null,
            buttonSizeFactor = 0.8f,
            actionDxMinDp = -20,
        )

        /** Genesis 6-button pad (SJ-6000 JP / MK-1653 NA/EU,
         *  1993 — MK-1653, NOT the misprinted number). Shell
         *  smaller and rounder than the 3-button, same dish
         *  cross D-pad, two rows of three round buttons: X/Y/Z
         *  directly above A/B/C, the bottom row on the same
         *  rising arc, B and Y with a tactile dot. Start moved
         *  to the centre of the pad; Mode is a small round
         *  button on the top edge, top-right. */
        val GENESIS_SIX = ControllerPad(
            system = GameSystem.GENESIS,
            padName = "Genesis 6-Button Pad",
            model = "SJ-6000 / MK-1653",
            dpadShape = PadControlShape.CROSS_DISH,
            layout = PadLayout.GENESIS_SIX,
            actions = listOf(
                PadControlSpec("x", "X", sizeFactor = XYZ_SIZE_FACTOR),
                PadControlSpec("y", "Y", sizeFactor = XYZ_SIZE_FACTOR, tactileDot = true),
                PadControlSpec("z", "Z", sizeFactor = XYZ_SIZE_FACTOR),
                PadControlSpec("a", "A"),
                PadControlSpec("b", "B", tactileDot = true),
                PadControlSpec("c", "C"),
            ),
            start = GENESIS_START,
            mode = GENESIS_MODE,
            buttonSizeFactor = 0.8f,
            actionDxMinDp = -20,
        )

        /** Master System Control Pad (No. 3020, 1986): flat
         *  rectangle shell, rounded-square D-pad plate with
         *  four printed arrows, two round buttons 1/2 side by
         *  side on a horizontal line. NO Start/Pause on the pad
         *  — Button 1 doubles as Start. Button colour is
         *  not-verified (black drawn; one source says red). */
        val MASTER_SYSTEM = ControllerPad(
            system = GameSystem.MASTER_SYSTEM,
            padName = "Master System Control Pad",
            model = "No. 3020",
            dpadShape = PadControlShape.SQUIRCLE,
            layout = PadLayout.TWO_HORIZONTAL,
            actions = listOf(
                PadControlSpec("1", "1"),
                PadControlSpec("2", "2"),
            ),
            start = null,
            mode = null,
        )

        /** Game Gear built-in controls (1990-91): dish cross
         *  D-pad (smaller), 1/2 round buttons DIAGONAL — 1
         *  lower-left, 2 upper-right — never a horizontal row.
         *  Start small and round, above the 1/2 cluster. The
         *  diagonal placement is photo-inspected, not
         *  text-verified — confirm against a front-on photo. */
        val GAME_GEAR = ControllerPad(
            system = GameSystem.GAME_GEAR,
            padName = "Game Gear",
            model = "Built-in controls",
            dpadShape = PadControlShape.CROSS_DISH,
            layout = PadLayout.TWO_DIAGONAL,
            actions = listOf(
                PadControlSpec("1", "1"),
                PadControlSpec("2", "2"),
            ),
            start = PadControlSpec(
                "start", "START", sizeFactor = SMALL_SIZE_FACTOR,
            ),
            mode = null,
        )

        /** SG-1000 SJ-150 joypad (SG-1000 II, 1984) — the
         *  D-pad joypad, NOT the SJ-200 tabletop joystick
         *  (stick + side buttons, unrepresentable as a flat
         *  touch overlay without inventing a layout). Flat
         *  rectangle shell, round-disc D-pad, two round buttons
         *  1/2 side by side horizontally. NO Start/Pause on the
         *  pad. Button colours/labels are NOT text-verified —
         *  assumed from the SG-1000 / Mark III standard. */
        val SG1000 = ControllerPad(
            system = GameSystem.SG1000,
            padName = "SG-1000 SJ-150 Joypad",
            model = "SJ-150",
            dpadShape = PadControlShape.DISC,
            layout = PadLayout.TWO_HORIZONTAL,
            actions = listOf(
                PadControlSpec("1", "1"),
                PadControlSpec("2", "2"),
            ),
            start = null,
            mode = null,
        )

        /**
         * The pad for a system. Genesis / Sega CD take the
         * 6-button pad when [sixButton] (the in-game default,
         *  as in v0.3.0) and the 3-button pad otherwise. Sega CD
         *  has no own controller — it uses the Genesis pads.
         *  Every other system ignores [sixButton].
         */
        fun forSystem(system: GameSystem, sixButton: Boolean = true): ControllerPad {
            val base = when (system) {
                GameSystem.GENESIS, GameSystem.SEGA_CD ->
                    if (sixButton) GENESIS_SIX else GENESIS_THREE
                GameSystem.MASTER_SYSTEM -> MASTER_SYSTEM
                GameSystem.GAME_GEAR -> GAME_GEAR
                GameSystem.SG1000 -> SG1000
            }
            // Sega CD has no own controller — it uses the Genesis
            // pad, but the pad carries the game's system so the
            // D-pad's own checks (arrows, dimple) match the game.
            return if (system == GameSystem.SEGA_CD) base.copy(system = system) else base
        }

        /** The D-pad's diameter in the overlay: the dish's
         *  diameter — two buttons plus one gap (the cross's
         *  extent). The arc rise is measured against this. */
        fun dpadDiameterPx(buttonPx: Int, gapPx: Int): Int =
            2 * buttonPx + gapPx

        /** Genesis arc rise in pixels: C above A. */
        fun arcRisePx(buttonPx: Int, gapPx: Int): Int =
            (dpadDiameterPx(buttonPx, gapPx) * ARC_RISE_FACTOR).roundToInt()
    }

    /** Every control id this pad draws, D-pad first. */
    fun controlIds(): List<String> {
        val ids = ArrayList<String>()
        ids += "dpad"
        ids += actions.map { it.id }
        if (start != null) ids += start.id
        if (mode != null) ids += mode.id
        return ids
    }

    /** The spec for one control id, or null. */
    fun specFor(id: String): PadControlSpec? {
        if (id == "dpad") {
            return PadControlSpec("dpad", "", dpadShape)
        }
        actions.firstOrNull { it.id == id }?.let { return it }
        if (start?.id == id) return start
        if (mode?.id == id) return mode
        return null
    }

    /** True when this pad has a Start control of its own. */
    fun hasStart(): Boolean = start != null
}

/**
 * The game picture's native frame per system, for the editor's
 * simulated game page (the same sizes the geometry tests use).
 */
fun frameSizeFor(system: GameSystem): Pair<Int, Int> = when (system) {
    GameSystem.GENESIS, GameSystem.SEGA_CD -> 320 to 224
    GameSystem.MASTER_SYSTEM -> 256 to 224
    GameSystem.GAME_GEAR -> 160 to 144
    GameSystem.SG1000 -> 256 to 192
}

/**
 * D-pad direction mask from a touch position inside the D-pad
 * box ([sizePx] square, origin top-left). Pure math, shared by
 * the in-game pad and the editor's preview: the dominant axis
 * wins, both axes count past the diagonal threshold (so
 * diagonals work), and the centre dead zone is neutral.
 * Bits are [InputMap.UP]/[InputMap.DOWN]/[InputMap.LEFT]/
 * [InputMap.RIGHT].
 */
fun dpadMaskFromPosition(x: Float, y: Float, sizePx: Float): Int {
    if (sizePx <= 0f) return 0
    val cx = x - sizePx / 2f
    val cy = y - sizePx / 2f
    val half = sizePx / 2f
    val ax = kotlin.math.abs(cx)
    val ay = kotlin.math.abs(cy)
    // Centre dead zone: a thumb resting in the middle of the
    // dish is neutral, not a direction.
    if (ax < half * 0.24f && ay < half * 0.24f) return 0
    var mask = 0
    // Diagonal threshold: past ~35% of half on both axes, both
    // directions count; otherwise only the dominant axis.
    val diag = half * 0.35f
    if (ax > diag && ay > diag) {
        if (cy < 0) mask = mask or InputMap.bit(InputMap.UP)
        else mask = mask or InputMap.bit(InputMap.DOWN)
        if (cx < 0) mask = mask or InputMap.bit(InputMap.LEFT)
        else mask = mask or InputMap.bit(InputMap.RIGHT)
    } else if (ax >= ay) {
        mask = mask or InputMap.bit(if (cx < 0) InputMap.LEFT else InputMap.RIGHT)
    } else {
        mask = mask or InputMap.bit(if (cy < 0) InputMap.UP else InputMap.DOWN)
    }
    return mask
}
