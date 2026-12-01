package app.arcadia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Box-art matcher tests (Phase 2): the matching order is CRC,
 * then exact file name, then cleaned title — and a game with no
 * match always falls back to a generated cover, never to another
 * game's art or a blank box.
 */
class BoxArtMatcherTest {

    private fun game(fileName: String) = GameEntry(
        id = "g1",
        fileName = fileName,
        title = LibraryScan.titleFromFileName(fileName),
        system = GameSystem.GENESIS,
        sizeBytes = 1024,
        uri = "content://x/$fileName",
    )

    private fun covers(vararg names: String) =
        names.map { BoxArtMatcher.CoverFile(it, "content://covers/$it") }

    @Test
    fun crcMatchBeatsFileNameMatch() {
        val match = BoxArtMatcher.match(
            game("Sonic The Hedgehog 2.md"),
            covers("Sonic The Hedgehog 2.png", "1a2b3c4d.png"),
            crc32Hex = "1a2b3c4d",
        )
        assertEquals(BoxArtMatcher.Source.CRC, match.source)
        assertEquals("1a2b3c4d.png", match.cover!!.name)
    }

    @Test
    fun exactFileNameMatch() {
        val match = BoxArtMatcher.match(
            game("Sonic The Hedgehog 2.md"),
            covers("Sonic The Hedgehog 2.jpg", "Streets of Rage 2.png"),
            crc32Hex = null,
        )
        assertEquals(BoxArtMatcher.Source.FILE_NAME, match.source)
        assertEquals("Sonic The Hedgehog 2.jpg", match.cover!!.name)
    }

    @Test
    fun cleanedTitleMatchIgnoresRegionTagsAndPunctuation() {
        val match = BoxArtMatcher.match(
            game("Sonic The Hedgehog 2 (USA).md"),
            covers("sonic-the-hedgehog-2.png"),
            crc32Hex = null,
        )
        assertEquals(BoxArtMatcher.Source.CLEANED_TITLE, match.source)
    }

    @Test
    fun noMatchFallsBackToGeneratedCover() {
        val match = BoxArtMatcher.match(
            game("Streets of Rage 2.md"),
            covers("Sonic The Hedgehog 2.png"),
            crc32Hex = "deadbeef",
        )
        assertNull(match.cover)
        assertEquals(BoxArtMatcher.Source.GENERATED, match.source)
    }

    @Test
    fun cleanTitleStripsTags() {
        assertEquals(
            "sonic the hedgehog 2",
            BoxArtMatcher.cleanTitle("Sonic_The-Hedgehog 2 (USA) [!].md"),
        )
    }

    @Test
    fun imageExtensionsRecognised() {
        assertTrue(BoxArtMatcher.isImageName("cover.png"))
        assertTrue(BoxArtMatcher.isImageName("cover.JPG"))
        assertTrue(BoxArtMatcher.isImageName("cover.webp"))
        assertTrue(!BoxArtMatcher.isImageName("cover.txt"))
        assertTrue(!BoxArtMatcher.isImageName("cover.zip"))
    }

    @Test
    fun sourceLabelsSayWhatMatched() {
        assertTrue(BoxArtMatcher.sourceLabel(BoxArtMatcher.Source.CRC).contains("CRC"))
        assertTrue(
            BoxArtMatcher.sourceLabel(BoxArtMatcher.Source.GENERATED).contains("generated"),
        )
    }
}
