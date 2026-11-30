package app.arcadia

import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * Zip handling for games stored inside .zip files — pure, testable
 * without Android storage APIs. Genesis Plus GX does not load zips
 * itself (valid_extensions has no zip; need_fullpath=true), so
 * Arcadia lists zip members as games and extracts the member on
 * demand at launch (see GameStaging).
 *
 * Guards: directory-traversal entry names ("../", absolute paths)
 * are skipped, nested zips are not expanded, and no single entry
 * over [MAX_ENTRY_BYTES] (512 MiB) is listed or extracted.
 */
object ZipSupport {

    const val MAX_ENTRY_BYTES: Long = 512L * 1024 * 1024

    data class Member(val name: String, val sizeBytes: Long)

    /** True for entry names that are safe to list/extract. */
    fun isSafeEntryName(name: String): Boolean {
        if (name.isEmpty()) return false
        if (name.startsWith("/") || name.startsWith("\\")) return false
        // Any ".." path segment is a traversal attempt.
        val parts = name.replace('\\', '/').split('/')
        if (parts.any { it == ".." }) return false
        return true
    }

    /** Inner entries of a zip stream, directories and unsafe names skipped. */
    fun listMembers(stream: InputStream): List<Member> {
        val out = ArrayList<Member>()
        ZipInputStream(stream).use { zin ->
            var entry: ZipEntry? = zin.nextEntry
            while (entry != null) {
                val name = entry.name
                if (!entry.isDirectory && isSafeEntryName(name) &&
                    entry.size >= 0 && entry.size > MAX_ENTRY_BYTES
                ) {
                    // Absurdly large entry: skipped, never listed.
                } else if (!entry.isDirectory && isSafeEntryName(name)) {
                    out.add(Member(name, entry.size.coerceAtLeast(0)))
                }
                zin.closeEntry()
                entry = zin.nextEntry
            }
        }
        return out
    }

    /**
     * Copy one member out of a zip stream. Returns false when the
     * member is absent, unsafe, or grows past [MAX_ENTRY_BYTES]
     * while reading (declared sizes are untrusted — the cap is
     * enforced on bytes actually read).
     */
    fun extractMember(
        stream: InputStream,
        wantedName: String,
        out: OutputStream,
        maxBytes: Long = MAX_ENTRY_BYTES,
    ): Boolean {
        if (!isSafeEntryName(wantedName)) return false
        ZipInputStream(stream).use { zin ->
            var entry: ZipEntry? = zin.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name == wantedName) {
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = zin.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) return false
                        out.write(buf, 0, n)
                    }
                    out.flush()
                    return true
                }
                zin.closeEntry()
                entry = zin.nextEntry
            }
        }
        return false
    }
}
