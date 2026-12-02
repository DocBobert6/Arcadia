package app.arcadia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Core selection (Phase 3, v0.3.3): BlastEm IS the Genesis
 * engine — device-proven on Robert's Pixel 10a, so the old
 * toggle and per-game choice are gone. Genesis resolves to
 * BlastEm, always; every other system is Genesis Plus GX.
 */
class CoresTest {

    @Test
    fun genesisIsAlwaysBlastem() {
        assertEquals(Cores.BLASTEM_ID, Cores.effectiveCoreId(GameSystem.GENESIS))
    }

    @Test
    fun segaCdNeverGetsBlastem() {
        // Sega CD stays on Genesis Plus GX — the libretro CD
        // coverage is partial with broken audio.
        assertEquals(Cores.GPGX_ID, Cores.effectiveCoreId(GameSystem.SEGA_CD))
    }

    @Test
    fun otherSystemsNeverGetBlastem() {
        for (system in listOf(
            GameSystem.SG1000, GameSystem.MASTER_SYSTEM, GameSystem.GAME_GEAR,
        )) {
            assertEquals(
                "system $system must never resolve to BlastEm",
                Cores.GPGX_ID,
                Cores.effectiveCoreId(system),
            )
        }
    }

    @Test
    fun fileNamesAreLibPrefixed() {
        // The v0.1.2 root cause: AOSP only extracts an APK .so
        // whose filename starts with "lib".
        assertTrue(Cores.GPGX_FILE.startsWith("lib"))
        assertTrue(Cores.BLASTEM_FILE.startsWith("lib"))
        assertEquals(Cores.BLASTEM_FILE, Cores.fileFor(Cores.BLASTEM_ID))
        assertEquals(Cores.GPGX_FILE, Cores.fileFor(Cores.GPGX_ID))
        // An unknown stored choice resolves to GPGX, never to
        // a filename the bridge cannot load.
        assertEquals(Cores.GPGX_FILE, Cores.fileFor("something-else"))
    }

    @Test
    fun blastemPinMatchesVendoredCore() {
        assertEquals(
            "185e60334544f17096a2489042521e1d08907277887288a2428177277295bb4d",
            Cores.BLASTEM_SO_SHA256,
        )
        assertEquals(31034672L, Cores.BLASTEM_SO_SIZE)
    }
}
