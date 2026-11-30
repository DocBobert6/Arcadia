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

    @Test
    fun nestedSubfolderGameIsFound() {
        // v0.1.1: the walk carries the relative path through, so a
        // game nested several folders deep is found from the top.
        val entries = LibraryScan.scan(
            listOf(
                LibraryScan.FoundFile(
                    "Sonic.md", 1024, "content://x/sub/deep/Sonic.md",
                    relativePath = "sub/deep/Sonic.md",
                )
            )
        )
        assertEquals(1, entries.size)
        assertEquals("Sonic The Hedgehog 2", LibraryScan.titleFromFileName("Sonic The Hedgehog 2.md"))
        assertEquals(GameSystem.GENESIS, entries[0].system)
        assertEquals(LibraryScan.idFor("sub/deep/Sonic.md"), entries[0].id)
    }

    @Test
    fun sameNameInTwoSubfoldersAreDistinctEntries() {
        // v0.1.1: ids come from the relative path, not the bare name,
        // so same-name games in different subfolders no longer collide.
        val entries = LibraryScan.scan(
            listOf(
                LibraryScan.FoundFile(
                    "Sonic.md", 1024, "content://x/a/Sonic.md",
                    relativePath = "a/Sonic.md",
                ),
                LibraryScan.FoundFile(
                    "Sonic.md", 2048, "content://x/b/Sonic.md",
                    relativePath = "b/Sonic.md",
                ),
            )
        )
        assertEquals(2, entries.size)
        assertEquals(2, entries.map { it.id }.toSet().size)
        assertEquals(2, entries.map { it.uri }.toSet().size)
    }

    @Test
    fun zipMemberIsListedAsGame() {
        // v0.1.1: a game inside a .zip is listed from its inner name,
        // referencing the zip URI + inner entry name.
        val entries = LibraryScan.scan(
            listOf(
                LibraryScan.FoundFile(
                    "Sonic.md", 1024, "content://x/games.zip",
                    relativePath = "games.zip!Sonic.md",
                    zipUri = "content://x/games.zip",
                    zipEntryName = "Sonic.md",
                ),
                LibraryScan.FoundFile(
                    "games.zip", 4096, "content://x/games.zip",
                    relativePath = "games.zip",
                ),
            )
        )
        assertEquals(1, entries.size)
        assertEquals(GameSystem.GENESIS, entries[0].system)
        assertEquals("Sonic.md", entries[0].fileName)
        assertEquals("content://x/games.zip", entries[0].zipUri)
        assertEquals("Sonic.md", entries[0].zipEntryName)
    }

    @Test
    fun zipMemberBinMatchesCueInSameZipOnly() {
        // .bin/.cue stem matching is scoped per container: a cue in
        // the same zip makes the .bin Sega CD; a cue in a different
        // zip must not reclassify it.
        val sameZip = LibraryScan.scan(
            listOf(
                LibraryScan.FoundFile(
                    "Lunar.bin", 1024, "content://x/a.zip",
                    relativePath = "a.zip!Lunar.bin",
                    zipUri = "content://x/a.zip", zipEntryName = "Lunar.bin",
                ),
                LibraryScan.FoundFile(
                    "Lunar.cue", 128, "content://x/a.zip",
                    relativePath = "a.zip!Lunar.cue",
                    zipUri = "content://x/a.zip", zipEntryName = "Lunar.cue",
                ),
            )
        )
        assertEquals(GameSystem.SEGA_CD, sameZip.first { it.fileName == "Lunar.bin" }.system)

        val otherZip = LibraryScan.scan(
            listOf(
                LibraryScan.FoundFile(
                    "Lunar.bin", 1024, "content://x/a.zip",
                    relativePath = "a.zip!Lunar.bin",
                    zipUri = "content://x/a.zip", zipEntryName = "Lunar.bin",
                ),
                LibraryScan.FoundFile(
                    "Lunar.cue", 128, "content://x/b.zip",
                    relativePath = "b.zip!Lunar.cue",
                    zipUri = "content://x/b.zip", zipEntryName = "Lunar.cue",
                ),
            )
        )
        assertEquals(GameSystem.GENESIS, otherZip.first { it.fileName == "Lunar.bin" }.system)
    }
}
