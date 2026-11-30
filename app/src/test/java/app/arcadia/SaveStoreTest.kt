package app.arcadia

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SaveStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun writeReadRoundTrip() {
        val root = File(temp.root, "saves")
        val data = byteArrayOf(1, 2, 3, 4)
        assertTrue(SaveStore.write(root, "abc123", SaveStore.SRAM_FILE, data))
        assertTrue(SaveStore.exists(root, "abc123", SaveStore.SRAM_FILE))
        assertEquals(data.toList(), SaveStore.read(root, "abc123", SaveStore.SRAM_FILE)?.toList())
    }

    @Test
    fun missingFileReadsNull() {
        val root = File(temp.root, "saves")
        assertNull(SaveStore.read(root, "nope", SaveStore.STATE_FILE))
        assertFalse(SaveStore.exists(root, "nope", SaveStore.STATE_FILE))
    }

    @Test
    fun fileNamesAreStable() {
        assertEquals("state0.bin", SaveStore.STATE_FILE)
        assertEquals("sram.bin", SaveStore.SRAM_FILE)
        assertEquals("bram.bin", SaveStore.BRAM_FILE)
        assertEquals("rtc.bin", SaveStore.RTC_FILE)
        // Each game gets its own folder; two games never share files.
        val root = File(temp.root, "saves")
        SaveStore.write(root, "game-a", SaveStore.SRAM_FILE, byteArrayOf(1))
        SaveStore.write(root, "game-b", SaveStore.SRAM_FILE, byteArrayOf(2))
        assertEquals(listOf<Byte>(1), SaveStore.read(root, "game-a", SaveStore.SRAM_FILE)?.toList())
        assertEquals(listOf<Byte>(2), SaveStore.read(root, "game-b", SaveStore.SRAM_FILE)?.toList())
    }
}
