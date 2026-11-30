package app.arcadia

import android.content.ContentResolver
import android.net.Uri
import java.io.File

/**
 * Minimal BIOS store (Phase 1 exception to make the Sega CD exit gate
 * testable). File picker -> copy into app-private storage -> status
 * shown. The full validated importer with a per-system status list
 * is Phase 2 — this is deliberately minimal.
 *
 * Sega CD BIOS files are looked up by the core in the system
 * directory (this store) by their standard names:
 * bios_CD_U.bin (US), bios_CD_E.bin (EU), bios_CD_J.bin (JP).
 */
class BiosStore(private val root: File) {

    data class BiosFile(val name: String, val sizeBytes: Long, val status: String)

    fun dir(): File {
        if (!root.exists()) root.mkdirs()
        return root
    }

    fun list(): List<BiosFile> {
        val d = dir()
        val files = d.listFiles() ?: return emptyList()
        return files.filter { it.isFile }
            .sortedBy { it.name.lowercase() }
            .map { BiosFile(it.name, it.length(), "Ready") }
    }

    /** Copy a picked file into the store under its original name. */
    fun import(resolver: ContentResolver, uri: Uri, name: String): Boolean {
        return try {
            val out = File(dir(), name)
            resolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            } ?: return false
            out.exists() && out.length() > 0
        } catch (_: Exception) {
            false
        }
    }

    fun remove(name: String): Boolean {
        return try {
            File(dir(), name).delete()
        } catch (_: Exception) {
            false
        }
    }

    fun hasSegaCdBios(): Boolean {
        val names = list().map { it.name }
        return names.any { it.startsWith("bios_CD_", ignoreCase = true) }
    }
}
