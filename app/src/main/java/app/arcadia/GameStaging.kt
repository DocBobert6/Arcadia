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
     */
    fun stage(context: Context, entry: GameEntry, folderUri: Uri?): File? {
        val dir = stageDir(context, entry.id)
        if (!dir.exists()) dir.mkdirs()
        return try {
            val resolver: ContentResolver = context.contentResolver
            val uri = Uri.parse(entry.uri)
            val target = File(dir, entry.fileName)
            resolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            val ext = LibraryScan.extensionOf(entry.fileName)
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
