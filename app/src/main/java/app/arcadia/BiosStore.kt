package app.arcadia

import android.content.ContentResolver
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * The BIOS store (Phase 2 — full validated importer).
 *
 * Files live in Arcadia's private storage under their canonical
 * names (bios_CD_U.bin, bios_CD_E.bin, bios_CD_J.bin, bios_MD.bin,
 * bios_SMS.bin, bios_GG.bin, bios_SG.bin) — the names Genesis Plus
 * GX looks for in its system directory, which is this store
 * (GameSession passes it as the core's system dir). Import once,
 * either in onboarding or in Settings → BIOS; both show the same
 * live status from the same store.
 *
 * Validation (see BiosCatalog): the file is identified by name,
 * checked for size (Sega CD BIOS must be exactly 128 KiB) and
 * for blank content, and only then copied in. A wrong or corrupt
 * file is rejected with the reason, never silently accepted.
 * Re-import replaces; remove deletes.
 *
 * A picked .zip is handled the Poing way: a folder (or zip) may
 * hold extra files alongside BIOS files, so a zip is opened and
 * every recognised BIOS member inside it is imported, the rest
 * ignored — never rejected as a whole for one bad member.
 */
class BiosStore(private val root: File) {

    data class BiosFile(val name: String, val sizeBytes: Long, val status: String)

    /** One row of the per-system status list. */
    data class BiosStatus(
        val slot: BiosCatalog.Slot,
        val fileName: String?,
        val sizeBytes: Long?,
        val sha256Short: String?,
        val ready: Boolean,
    )

    sealed interface ImportOutcome {
        data class Imported(val imported: List<String>) : ImportOutcome
        data class Rejected(val reason: String) : ImportOutcome
        data class Partial(val imported: List<String>, val rejected: List<String>) : ImportOutcome
    }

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

    /** The full per-system status list: every slot, Ready or Missing. */
    fun statusList(): List<BiosStatus> {
        val present = list().associateBy { it.name.lowercase() }
        return BiosCatalog.SLOTS.map { slot ->
            val file = present[slot.canonicalName.lowercase()]
            if (file == null) {
                BiosStatus(slot, null, null, null, ready = false)
            } else {
                val f = File(dir(), file.name)
                BiosStatus(slot, file.name, file.sizeBytes, sha256Short(f), ready = true)
            }
        }
    }

    /** Copy a picked file into the store under its original name.
     *  Kept for compatibility; prefer [importValidated]. */
    fun import(resolver: ContentResolver, uri: Uri, name: String): Boolean {
        return when (val r = importValidated(resolver, uri, name)) {
            is ImportOutcome.Imported -> r.imported.isNotEmpty()
            else -> false
        }
    }

    /**
     * Validate and import a picked file (or every recognised BIOS
     * member of a picked .zip). [onProgress] reports bytes copied
     * so far and the total, for large files. The store is only
     * written after validation passes.
     */
    fun importValidated(
        resolver: ContentResolver,
        uri: Uri,
        name: String,
        onProgress: ((copied: Long, total: Long) -> Unit)? = null,
    ): ImportOutcome {
        return try {
            if (name.lowercase().endsWith(".zip")) {
                importZip(resolver, uri, onProgress)
            } else {
                importOne(resolver, uri, name, onProgress)
            }
        } catch (e: Exception) {
            ImportOutcome.Rejected("Import failed: ${e.message ?: "unknown error"}.")
        }
    }

    private fun importOne(
        resolver: ContentResolver,
        uri: Uri,
        name: String,
        onProgress: ((Long, Long) -> Unit)?,
    ): ImportOutcome {
        val slot = BiosCatalog.identify(name)
        // Size check first: anything over the largest plausible
        // BIOS is rejected without being read in full.
        val total = contentSize(resolver, uri)
        if (total != null && total > BiosCatalog.OPTIONAL_BIOS_MAX_SIZE) {
            val reason = BiosCatalog.validate(slot, name, total, false)
                ?: "“$name” is ${formatSize(total)} — too large for a BIOS file."
            return ImportOutcome.Rejected(reason)
        }
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return ImportOutcome.Rejected("Could not read “$name”.")
        val allZero = bytes.isNotEmpty() && bytes.all { it == 0.toByte() }
        val reason = BiosCatalog.validate(slot, name, bytes.size.toLong(), allZero)
        if (reason != null) return ImportOutcome.Rejected(reason)
        val out = File(dir(), slot!!.canonicalName)
        out.outputStream().use { output ->
            output.write(bytes)
            onProgress?.invoke(bytes.size.toLong(), bytes.size.toLong())
        }
        return ImportOutcome.Imported(listOf(slot.canonicalName))
    }

    private fun importZip(
        resolver: ContentResolver,
        uri: Uri,
        onProgress: ((Long, Long) -> Unit)?,
    ): ImportOutcome {
        val imported = ArrayList<String>()
        val rejected = ArrayList<String>()
        val stream = resolver.openInputStream(uri)
            ?: return ImportOutcome.Rejected("Could not read the zip file.")
        ZipInputStream(stream).use { zin ->
            var entry = zin.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val memberName = entry.name.substringAfterLast('/')
                    val slot = BiosCatalog.identify(memberName)
                    if (slot != null) {
                        val bytes = zin.readBytes()
                        val allZero = bytes.isNotEmpty() && bytes.all { it == 0.toByte() }
                        val reason = BiosCatalog.validate(
                            slot, memberName, bytes.size.toLong(), allZero,
                        )
                        if (reason != null) {
                            rejected.add(reason)
                        } else {
                            File(dir(), slot.canonicalName).outputStream().use {
                                it.write(bytes)
                            }
                            imported.add(slot.canonicalName)
                            onProgress?.invoke(bytes.size.toLong(), bytes.size.toLong())
                        }
                    }
                }
                zin.closeEntry()
                entry = zin.nextEntry
            }
        }
        return when {
            imported.isNotEmpty() && rejected.isEmpty() -> ImportOutcome.Imported(imported)
            imported.isNotEmpty() -> ImportOutcome.Partial(imported, rejected)
            rejected.isNotEmpty() -> ImportOutcome.Rejected(rejected.joinToString(" "))
            else -> ImportOutcome.Rejected(
                "No recognised BIOS file was found in that zip. Arcadia expects one of: " +
                    BiosCatalog.SLOTS.joinToString(", ") { it.canonicalName } + ".",
            )
        }
    }

    private fun contentSize(resolver: ContentResolver, uri: Uri): Long? {
        return try {
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    if (idx >= 0) cursor.getLong(idx).takeIf { it >= 0 } else null
                } else null
            }
        } catch (_: Exception) {
            null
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
        val names = list().map { it.name.lowercase() }
        return BiosCatalog.SLOTS.any {
            it.system == GameSystem.SEGA_CD && it.canonicalName.lowercase() in names
        }
    }

    private fun sha256Short(file: File): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buf = ByteArray(64 * 1024)
                var n: Int
                while (input.read(buf).also { n = it } >= 0) digest.update(buf, 0, n)
            }
            digest.digest().joinToString("") { "%02x".format(it) }.take(12)
        } catch (_: Exception) {
            null
        }
    }
}
