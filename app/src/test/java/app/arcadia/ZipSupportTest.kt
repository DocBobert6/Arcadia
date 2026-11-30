package app.arcadia

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZipSupportTest {

    private fun zipBytes(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            for ((name, data) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun listsMembersSkippingDirectoriesAndTraversal() {
        val bytes = zipBytes(
            "Sonic.md" to "rom".toByteArray(),
            "sub/" to ByteArray(0),
            "../evil.md" to "x".toByteArray(),
            "/abs.md" to "x".toByteArray(),
            "readme.txt" to "x".toByteArray(),
        )
        val members = ZipSupport.listMembers(ByteArrayInputStream(bytes))
        assertEquals(listOf("Sonic.md", "readme.txt"), members.map { it.name })
    }

    @Test
    fun extractsMemberByName() {
        val bytes = zipBytes(
            "Sonic.md" to "rom-data".toByteArray(),
            "Other.sms" to "other".toByteArray(),
        )
        val out = ByteArrayOutputStream()
        assertTrue(
            ZipSupport.extractMember(ByteArrayInputStream(bytes), "Sonic.md", out)
        )
        assertEquals("rom-data", out.toString(Charsets.UTF_8.name()))
    }

    @Test
    fun extractMissingMemberReturnsFalse() {
        val bytes = zipBytes("Sonic.md" to "rom".toByteArray())
        assertFalse(
            ZipSupport.extractMember(
                ByteArrayInputStream(bytes), "Nope.md", ByteArrayOutputStream()
            )
        )
    }

    @Test
    fun extractRefusesTraversalName() {
        val bytes = zipBytes("Sonic.md" to "rom".toByteArray())
        assertFalse(
            ZipSupport.extractMember(
                ByteArrayInputStream(bytes), "../Sonic.md", ByteArrayOutputStream()
            )
        )
    }

    @Test
    fun extractEnforcesSizeCap() {
        // A member that grows past the cap while reading fails
        // rather than staging an absurd file.
        val big = ByteArray(1024) { 1 }
        val bytes = zipBytes("Big.bin" to big)
        val out = ByteArrayOutputStream()
        assertFalse(
            ZipSupport.extractMember(
                ByteArrayInputStream(bytes), "Big.bin", out, maxBytes = 10
            )
        )
    }
}
