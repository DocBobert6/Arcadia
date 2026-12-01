package app.arcadia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Online box art tests (v0.2.2): the libretro-thumbnails source
 * mapping, the two-step git-trees index parsing, title matching
 * and image validation. Pure Kotlin, no Android, no network —
 * the HTTP layer is injected, and the canned JSON below is the
 * shape the real endpoints return.
 */
class OnlineArtTest {

    @Test
    fun reposAreTheLibretroThumbnailsSegaRepos() {
        assertEquals("Sega_-_Mega_Drive_-_Genesis", OnlineArt.repoFor(GameSystem.GENESIS))
        assertEquals("Sega_-_Master_System_-_Mark_III", OnlineArt.repoFor(GameSystem.MASTER_SYSTEM))
        assertEquals("Sega_-_Game_Gear", OnlineArt.repoFor(GameSystem.GAME_GEAR))
        assertEquals("Sega_-_SG-1000", OnlineArt.repoFor(GameSystem.SG1000))
        assertEquals("Sega_-_Mega-CD_-_Sega_CD", OnlineArt.repoFor(GameSystem.SEGA_CD))
    }

    @Test
    fun urlsPointAtLibretroThumbnailsOnly() {
        val top = OnlineArt.topTreeUrl(GameSystem.GENESIS)
        assertEquals(
            "https://api.github.com/repos/libretro-thumbnails/Sega_-_Mega_Drive_-_Genesis/git/trees/master",
            top,
        )
        assertEquals(
            "https://api.github.com/repos/libretro-thumbnails/Sega_-_Mega_Drive_-_Genesis/git/trees/0123456789abcdef0123456789abcdef01234567",
            OnlineArt.subtreeUrl(GameSystem.GENESIS, "0123456789abcdef0123456789abcdef01234567"),
        )
        assertEquals(
            "https://raw.githubusercontent.com/libretro-thumbnails/Sega_-_Mega_Drive_-_Genesis/master/Named_Boxarts/Sonic%20The%20Hedgehog%202%20%28USA%29.png",
            OnlineArt.artUrl(GameSystem.GENESIS, "Sonic The Hedgehog 2 (USA).png"),
        )
    }

    @Test
    fun parseBoxartsTreeShaFindsTheSubtreeEntry() {
        val json = """{"sha":"aaa","tree":[
            {"path":"Named_Boxarts","mode":"040000","type":"tree","sha":"0123456789abcdef0123456789abcdef01234567","url":"https://example.invalid/x"},
            {"path":"Named_Snaps","mode":"040000","type":"tree","sha":"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb","url":"https://example.invalid/y"}
        ],"truncated":false}"""
        assertEquals(
            "0123456789abcdef0123456789abcdef01234567",
            OnlineArt.parseBoxartsTreeSha(json),
        )
        // No Named_Boxarts entry: null, never a guessed SHA.
        assertNull(OnlineArt.parseBoxartsTreeSha("""{"tree":[{"path":"Named_Snaps","type":"tree","sha":"0123456789abcdef0123456789abcdef01234567"}]}"""))
        // A blob named Named_Boxarts is not the subtree.
        assertNull(OnlineArt.parseBoxartsTreeSha("""{"tree":[{"path":"Named_Boxarts","type":"blob","sha":"0123456789abcdef0123456789abcdef01234567"}]}"""))
    }

    @Test
    fun parseTreeJsonAcceptsBothTreeForms() {
        val wholeRepo = """{"tree":[
            {"path":"Named_Boxarts/Sonic The Hedgehog 2 (USA).png","type":"blob"},
            {"path":"Named_Boxarts/Streets of Rage 2 (USA).png","type":"blob"},
            {"path":"Named_Snaps/Sonic.png","type":"blob"},
            {"path":"README.md","type":"blob"}
        ]}"""
        assertEquals(
            listOf("Sonic The Hedgehog 2 (USA).png", "Streets of Rage 2 (USA).png"),
            OnlineArt.parseTreeJson(wholeRepo),
        )
        val subtree = """{"tree":[
            {"path":"Sonic The Hedgehog 2 (USA).png","type":"blob"},
            {"path":"Streets of Rage 2 (USA).png","type":"blob"}
        ]}"""
        assertEquals(
            listOf("Sonic The Hedgehog 2 (USA).png", "Streets of Rage 2 (USA).png"),
            OnlineArt.parseTreeJson(subtree),
        )
    }

    private fun index() = OnlineArt.normalizeIndex(
        listOf(
            "Sonic The Hedgehog 2 (USA).png",
            "Sonic The Hedgehog (USA).png",
            "Sonic The Hedgehog 3 (USA).png",
            "Sonic The Hedgehog 2 (Beta).png",
            "Streets of Rage 2 (USA).png",
            "Streets of Rage 2 (Europe).png",
            "Legend of Zelda, The - Link's Awakening (USA).png",
        ),
    )

    @Test
    fun normalizeTitleStripsRegionsAndArticles() {
        assertEquals("sonic the hedgehog 2", OnlineArt.normalizeTitle("Sonic The Hedgehog 2 (USA)"))
        assertEquals("sonic the hedgehog 2", OnlineArt.normalizeTitle("Sonic The Hedgehog 2 (USA, Europe)"))
        assertEquals("streets of rage 2", OnlineArt.normalizeTitle("Streets of Rage 2 (Europe)"))
        assertEquals("legend of zelda link s awakening", OnlineArt.normalizeTitle("Legend of Zelda, The - Link's Awakening (USA)"))
        assertEquals("alex kidd", OnlineArt.normalizeTitle("Alex Kidd [BIOS]"))
    }

    @Test
    fun exactMatchWinsOverSequelAndBeta() {
        // "Sonic The Hedgehog 2" must land on 2, not 1, 3, or the beta.
        assertEquals(
            "Sonic The Hedgehog 2 (USA).png",
            OnlineArt.matchArtFile("Sonic The Hedgehog 2 (USA)", index()),
        )
        assertEquals(
            "Sonic The Hedgehog 2 (USA).png",
            OnlineArt.matchArtFile("Sonic The Hedgehog 2.md", index()),
        )
    }

    @Test
    fun usaBeatsEuropeOnTheSameTitle() {
        assertEquals(
            "Streets of Rage 2 (USA).png",
            OnlineArt.matchArtFile("Streets of Rage 2", index()),
        )
    }

    @Test
    fun noMatchReturnsNull() {
        assertNull(OnlineArt.matchArtFile("A Game That Does Not Exist", index()))
        assertNull(OnlineArt.matchArtFile("", index()))
    }

    @Test
    fun imageMagicAcceptsPngAndJpegOnly() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)
        assertTrue(OnlineArt.isImageBytes(png))
        assertTrue(OnlineArt.isImageBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2)))
        // An HTML error page or JSON stub is not an image.
        assertFalse(OnlineArt.isImageBytes("<!DOCTYPE html>".toByteArray()))
        assertFalse(OnlineArt.isImageBytes("""{"message":"Not Found"}""".toByteArray()))
        assertFalse(OnlineArt.isImageBytes(byteArrayOf()))
    }

    @Test
    fun indexFreshnessIsSevenDays() {
        val now = 10_000_000_000L
        assertTrue(OnlineArt.isIndexFresh(now - 1000, now))
        assertTrue(OnlineArt.isIndexFresh(now - 6L * 24 * 60 * 60 * 1000, now))
        assertFalse(OnlineArt.isIndexFresh(now - 8L * 24 * 60 * 60 * 1000, now))
        assertFalse(OnlineArt.isIndexFresh(0, now))
    }
}
