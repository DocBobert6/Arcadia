package app.arcadia

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File

/**
 * Game launch staging. The core needs a real file path
 * (need_fullpath=true in Genesis Plus GX), but games live behind a
 * SAF tree with no filesystem path — so on launch Arcadia copies the
 * game into its private cache, preserving the file names the core
 * needs to resolve siblings:
 *  - cartridge (.md/.sms/.gg/.sg/…) — the file itself.
 *  - .cue — the cue plus every FILE it references, same names.
 *  - .m3u — the playlist plus every file it lists.
 *  - .chd/.iso — the file itself.
 *  - a game inside a .zip — the member is extracted on demand
 *    from its zip (same rules above, siblings from the same zip).
 * Nothing is copied out of the games folder permanently; the staging
 * dir is per-game cache and can be cleared any time.
 */
object GameStaging {

    fun stageDir(context: Context, gameId: String): File =
        File(File(context.cacheDir, "games"), gameId)

    /** File names a .cue references, in order. */
    fun cueReferencedFiles(cueText: String): List<String> {
        val out = ArrayList<String>()
        val re = Regex("""FILE\s+"([^"]+)"""", RegexOption.IGNORE_CASE)
        for (m in re.findAll(cueText)) out.add(m.groupValues[1])
        return out
    }

    /** File names a .m3u lists (non-comment lines). */
    fun m3uListedFiles(m3uText: String): List<String> =
        m3uText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }

    /**
     * Copy [entry]'s file (plus CD siblings) from the SAF tree into
     * the staging dir. Returns the staged file to hand to the core,
     * or null on failure.
     *
     * Zip members (entry.zipUri/zipEntryName set) are extracted on
     * demand from their zip — the core never sees a zip, only the
     * extracted real file. A .cue inside a zip pulls its referenced
     * files from the same zip; a plain .cue pulls siblings from the
     * folder tree as before.
     */
    fun stage(context: Context, entry: GameEntry, folderUri: Uri?): File? {
        val dir = stageDir(context, entry.id)
        if (!dir.exists()) dir.mkdirs()
        return try {
            val resolver: ContentResolver = context.contentResolver
            val target = File(dir, entry.fileName)
            val ext = LibraryScan.extensionOf(entry.fileName)
            if (entry.zipUri != null && entry.zipEntryName != null) {
                val zipUri = Uri.parse(entry.zipUri)
                if (!extractZipMember(resolver, zipUri, entry.zipEntryName, target)) return null
                if (ext == "cue" || ext == "m3u") {
                    val text = target.readText()
                    val siblings = if (ext == "cue") cueReferencedFiles(text)
                    else m3uListedFiles(text)
                    for (name in siblings) {
                        if (!ZipSupport.isSafeEntryName(name)) continue
                        // Stage under the bare name: the core resolves
                        // siblings by name in the staging dir, and a
                        // "disc/game.bin" reference must not demand
                        // a subfolder that does not exist there.
                        extractZipMember(
                            resolver, zipUri, name,
                            File(dir, name.substringAfterLast('/')),
                        )
                    }
                }
                return target
            }
            val uri = Uri.parse(entry.uri)
            resolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (ext == "cue" || ext == "m3u") {
                val text = target.readText()
                val siblings = if (ext == "cue") cueReferencedFiles(text)
                else m3uListedFiles(text)
                if (folderUri != null) {
                    val folder = DocumentFile.fromTreeUri(context, folderUri)
                    for (name in siblings) {
                        val sibling = findInTree(folder, name) ?: continue
                        resolver.openInputStream(sibling.uri)?.use { input ->
                            File(dir, name).outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                    }
                }
            }
            target
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Extract one member of a SAF zip into [target]. A .cue's
     * sibling may live in a subfolder of the zip while the cue names
     * only the bare file name, so an exact-name miss retries with a
     * basename match against the zip's member list.
     */
    private fun extractZipMember(
        resolver: ContentResolver,
        zipUri: Uri,
        entryName: String,
        target: File,
    ): Boolean {
        if (!ZipSupport.isSafeEntryName(entryName)) return false
        val direct = resolver.openInputStream(zipUri)?.use { input ->
            target.outputStream().use { out ->
                ZipSupport.extractMember(input, entryName, out)
            }
        } ?: false
        if (direct) return true
        // Retry: the cue names "game.bin" but the zip stores it as
        // "disc/game.bin" — match on the bare name, first hit wins.
        val wantedBase = entryName.substringAfterLast('/')
        val match = resolver.openInputStream(zipUri)?.use { input ->
            ZipSupport.listMembers(input).firstOrNull {
                it.name.substringAfterLast('/') == wantedBase
            }?.name
        }
        if (match == null || match == entryName) return false
        return resolver.openInputStream(zipUri)?.use { input ->
            target.outputStream().use { out ->
                ZipSupport.extractMember(input, match, out)
            }
        } ?: false
    }

    private fun findInTree(folder: DocumentFile?, name: String): DocumentFile? {
        if (folder == null) return null
        if (folder.isFile) return if (folder.name == name) folder else null
        val kids = folder.listFiles()
        for (kid in kids) {
            if (kid.isFile && kid.name == name) return kid
            if (kid.isDirectory) {
                val found = findInTree(kid, name)
                if (found != null) return found
            }
        }
        return null
    }
}
