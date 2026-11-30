package app.arcadia

/**
 * libretro joypad ids (RETRO_DEVICE_ID_JOYPAD_*), and Arcadia's
 * mapping of on-screen buttons onto them.
 *
 * Mapping verified against Genesis Plus GX upstream libretro.c
 * (v1.7.4, osd_input_update_internal_bitmasks):
 *  - Genesis A = JOYPAD_Y, B = JOYPAD_B, C = JOYPAD_A,
 *    X = JOYPAD_L, Y = JOYPAD_X, Z = JOYPAD_R,
 *    Mode = JOYPAD_SELECT, Start = JOYPAD_START.
 *  - SMS / Game Gear / SG-1000 (2-button pad):
 *    button 1 = JOYPAD_B, button 2 = JOYPAD_A, Start = JOYPAD_START.
 *  - D-pad is the standard Up/Down/Left/Right ids on every system.
 *
 * Phase 1 overlay shows A/B/C + Start only (the 6-button pad with
 * X/Y/Z + Mode is Phase 3); the mapping for X/Y/Z/Mode is defined
 * here already so Phase 3 does not have to re-derive it.
 */
object InputMap {
    const val B = 0
    const val Y = 1
    const val SELECT = 2
    const val START = 3
    const val UP = 4
    const val DOWN = 5
    const val LEFT = 6
    const val RIGHT = 7
    const val A = 8
    const val X = 9
    const val L = 10
    const val R = 11

    fun bit(id: Int): Int = 1 shl id

    /** Genesis 3-button: A/B/C + Start, from overlay button names. */
    fun genesisMask(a: Boolean, b: Boolean, c: Boolean, start: Boolean): Int {
        var m = 0
        if (a) m = m or bit(Y)
        if (b) m = m or bit(B)
        if (c) m = m or bit(A)
        if (start) m = m or bit(START)
        return m
    }

    /** Genesis 6-button additions: X/Y/Z + Mode. */
    fun genesis6Extra(x: Boolean, y: Boolean, z: Boolean, mode: Boolean): Int {
        var m = 0
        if (x) m = m or bit(L)
        if (y) m = m or bit(X)
        if (z) m = m or bit(R)
        if (mode) m = m or bit(SELECT)
        return m
    }

    /** SG-1000 / SMS / Game Gear: buttons 1 and 2 + Start. */
    fun twoButtonMask(one: Boolean, two: Boolean, start: Boolean): Int {
        var m = 0
        if (one) m = m or bit(B)
        if (two) m = m or bit(A)
        if (start) m = m or bit(START)
        return m
    }

    fun dpadMask(up: Boolean, down: Boolean, left: Boolean, right: Boolean): Int {
        var m = 0
        if (up) m = m or bit(UP)
        if (down) m = m or bit(DOWN)
        if (left) m = m or bit(LEFT)
        if (right) m = m or bit(RIGHT)
        return m
    }
}
