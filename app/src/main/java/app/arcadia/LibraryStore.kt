package app.arcadia

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

/**
 * The library's folder grant + scan. Persists the picked folder URI
 * in SharedPreferences; scanning walks the tree with DocumentFile.
 * No file is copied or moved; Arcadia remembers the folder grant.
 */
object LibraryStore {
    private const val PREFS = "arcadia-library"
    private const val KEY_FOLDER = "games-folder-uri"

    fun savedFolderUri(context: Context): Uri? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_FOLDER, null) ?: return null
        return try { Uri.parse(raw) } catch (_: Exception) { null }
    }

    fun saveFolderUri(context: Context, uri: Uri) {
        context.contentResolver.takePersistableUriPermission(
            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_FOLDER, uri.toString()).apply()
    }

    fun clearFolderUri(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_FOLDER).apply()
    }

    /** Walk the picked tree (depth-limited) and return flat file rows. */
    fun scanFolder(context: Context, folderUri: Uri): List<LibraryScan.FoundFile> {
        val out = ArrayList<LibraryScan.FoundFile>()
        val root = DocumentFile.fromTreeUri(context, folderUri) ?: return out
        walk(root, 0, out)
        return out
    }

    private fun walk(
        dir: DocumentFile,
        depth: Int,
        out: MutableList<LibraryScan.FoundFile>,
    ) {
        if (depth > 4) return
        val kids = try { dir.listFiles() } catch (_: Exception) { return }
        for (kid in kids) {
            try {
                when {
                    kid.isDirectory -> walk(kid, depth + 1, out)
                    kid.isFile -> {
                        val name = kid.name ?: continue
                        out.add(LibraryScan.FoundFile(name, kid.length(), kid.uri.toString()))
                    }
                }
            } catch (_: Exception) {
                /* a single unreadable file must not kill the scan */
            }
        }
    }
}
