package app.arcadia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreOptionsTest {

    @Test
    fun smsFmPreserved() {
        // The plan requires the SMS FM (YM2413) option to be preserved.
        assertEquals("enabled", CoreOptions.DEFAULTS["genesis_plus_gx_ym2413"])
    }

    @Test
    fun defaultsAreSane() {
        assertEquals("auto", CoreOptions.DEFAULTS["genesis_plus_gx_system_hw"])
        assertEquals("auto", CoreOptions.DEFAULTS["genesis_plus_gx_region_detect"])
        assertEquals("enabled", CoreOptions.DEFAULTS["genesis_plus_gx_bios"])
        assertEquals("auto", CoreOptions.DEFAULTS["genesis_plus_gx_add_on"])
        for ((key, value) in CoreOptions.DEFAULTS) {
            assertTrue(key.startsWith("genesis_plus_gx_"))
            assertTrue(value.isNotEmpty())
        }
    }

    @Test
    fun corePinRecorded() {
        assertEquals("Genesis Plus GX", CoreOptions.CORE_NAME)
        assertEquals("v1.7.4", CoreOptions.CORE_VERSION)
        assertTrue(CoreOptions.CORE_SO_SHA256.length == 64)
    }
}

class InputMapTest {

    @Test
    fun genesisButtonsMatchGpgxSource() {
        // Verified against Genesis Plus GX libretro.c: A=Y, B=B, C=A.
        val mask = InputMap.genesisMask(a = true, b = false, c = false, start = false)
        assertEquals(InputMap.bit(InputMap.Y), mask)
        val maskB = InputMap.genesisMask(a = false, b = true, c = false, start = false)
        assertEquals(InputMap.bit(InputMap.B), maskB)
        val maskC = InputMap.genesisMask(a = false, b = false, c = true, start = false)
        assertEquals(InputMap.bit(InputMap.A), maskC)
    }

    @Test
    fun genesis6ExtraMatchesGpgxSource() {
        // X=L, Y=X, Z=R, Mode=SELECT in the upstream source.
        val mask = InputMap.genesis6Extra(x = true, y = true, z = true, mode = true)
        assertEquals(
            InputMap.bit(InputMap.L) or InputMap.bit(InputMap.X) or
                InputMap.bit(InputMap.R) or InputMap.bit(InputMap.SELECT),
            mask,
        )
    }

    @Test
    fun twoButtonPadMatchesGpgxSource() {
        // SMS/GG: button 1 = B, button 2 = A.
        val mask = InputMap.twoButtonMask(one = true, two = true, start = true)
        assertEquals(
            InputMap.bit(InputMap.B) or InputMap.bit(InputMap.A) or InputMap.bit(InputMap.START),
            mask,
        )
    }

    @Test
    fun dpadBits() {
        val mask = InputMap.dpadMask(up = true, down = false, left = true, right = false)
        assertEquals(InputMap.bit(InputMap.UP) or InputMap.bit(InputMap.LEFT), mask)
    }
}

class GameStagingTest {

    @Test
    fun cueReferencesParsed() {
        val cue = "FILE \"Lunar.bin\" BINARY\n  TRACK 1 MODE1/2352\nFILE \"Lunar Track 02.bin\" BINARY\n"
        assertEquals(
            listOf("Lunar.bin", "Lunar Track 02.bin"),
            GameStaging.cueReferencedFiles(cue),
        )
    }

    @Test
    fun m3uListedFilesParsed() {
        val m3u = "#EXTM3U\nDisc 1.cue\nDisc 2.cue\n"
        assertEquals(listOf("Disc 1.cue", "Disc 2.cue"), GameStaging.m3uListedFiles(m3u))
    }
}
