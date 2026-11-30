package app.arcadia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryScanTest {

    private fun found(vararg names: String) =
        names.map { LibraryScan.FoundFile(it, 1024, "content://x/$it") }

    @Test
    fun extensionsMapToSystems() {
        val entries = LibraryScan.scan(
            found(
                "Alex Kidd.sg", "Sonic.sms", "Columns.gg",
                "Streets of Rage 2.md", "Sonic 3.gen", "Shinobi.smd",
            )
        )
        val byName = entries.associateBy { it.fileName }
        assertEquals(GameSystem.SG1000, byName["Alex Kidd.sg"]?.system)
        assertEquals(GameSystem.MASTER_SYSTEM, byName["Sonic.sms"]?.system)
        assertEquals(GameSystem.GAME_GEAR, byName["Columns.gg"]?.system)
        assertEquals(GameSystem.GENESIS, byName["Streets of Rage 2.md"]?.system)
        assertEquals(GameSystem.GENESIS, byName["Sonic 3.gen"]?.system)
        assertEquals(GameSystem.GENESIS, byName["Shinobi.smd"]?.system)
    }

    @Test
    fun cdExtensionsAreSegaCd() {
        val entries = LibraryScan.scan(found("Lunar.cue", "Lunar.bin", "Snatcher.chd", "Final Fight.iso"))
        val byName = entries.associateBy { it.fileName }
        assertEquals(GameSystem.SEGA_CD, byName["Lunar.cue"]?.system)
        assertEquals(GameSystem.SEGA_CD, byName["Lunar.bin"]?.system)
        assertEquals(GameSystem.SEGA_CD, byName["Snatcher.chd"]?.system)
        assertEquals(GameSystem.SEGA_CD, byName["Final Fight.iso"]?.system)
    }

    @Test
    fun standaloneBinIsGenesisNotCd() {
        // A .bin with no matching .cue is a Genesis ROM dump.
        val entries = LibraryScan.scan(found("Gunstar Heroes.bin"))
        assertEquals(1, entries.size)
        assertEquals(GameSystem.GENESIS, entries[0].system)
    }

    @Test
    fun unknownExtensionsIgnored() {
        val entries = LibraryScan.scan(found("readme.txt", "cover.png", "game.zip"))
        assertTrue(entries.isEmpty())
    }

    @Test
    fun titleCleanup() {
        assertEquals("Sonic The Hedgehog", LibraryScan.titleFromFileName("Sonic_The-Hedgehog.md"))
        assertEquals("Alex Kidd", LibraryScan.titleFromFileName("Alex Kidd.sms"))
    }

    @Test
    fun groupingAndCounts() {
        val entries = LibraryScan.scan(found("A.md", "B.md", "C.sms", "D.gg"))
        val grouped = LibraryScan.groupBySystem(entries)
        assertEquals(2, grouped[GameSystem.GENESIS]?.size)
        assertEquals(1, grouped[GameSystem.MASTER_SYSTEM]?.size)
        assertEquals(1, grouped[GameSystem.GAME_GEAR]?.size)
        assertEquals(null, grouped[GameSystem.SEGA_CD])
        val counts = LibraryScan.counts(entries)
        assertEquals(2, counts[GameSystem.GENESIS])
        assertEquals(0, counts[GameSystem.SEGA_CD])
    }

    @Test
    fun idIsStable() {
        assertEquals(LibraryScan.idFor("Sonic.md"), LibraryScan.idFor("Sonic.md"))
    }
}
