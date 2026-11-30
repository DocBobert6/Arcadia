package app.arcadia

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile

/**
 * The library's folder grant + scan. Persists the picked folder URI
 * in SharedPreferences; scanning walks the tree with DocumentFile.
 * No file is copied or moved; Arcadia remembers the folder grant.
 *
 * Recursion (v0.1.1): the old walk stopped at depth 4 and built
 * entry ids from the file name alone, so games in deeper subfolders
 * were missed and same-name games in different subfolders collided.
 * The walk now carries the relative path through, caps depth at 16
 * (generous, not arbitrary-tight), and tracks visited directory
 * URIs against cycles. Zips are expanded here: each inner entry
 * with a recognised game extension becomes its own FoundFile, so
 * zipped games are found — and played, via GameStaging — without
 * manual unzipping. Part of the original "subfolders not found"
 * report was in fact the zip finding: zipped games in subfolders
 * were dropped as unrecognised, which the expanded scan now covers.
 */
object LibraryStore {
    private const val PREFS = "arcadia-library"
    private const val KEY_FOLDER = "games-folder-uri"
    private const val TAG = "ArcadiaLibrary"
    const val MAX_SCAN_DEPTH = 16

    /** One scan's diagnostics, for Settings/Diagnostics and logcat. */
    data class ScanReport(
        val directoriesVisited: Int,
        val filesSeen: Int,
        val zipFilesSeen: Int,
        val zipMembersListed: Int,
        val gamesFound: Int,
    )

    /** The most recent scan's report, or null before any scan. */
    @Volatile
    var lastReport: ScanReport? = null
        private set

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

    /** Walk the picked tree and return flat file rows. */
    fun scanFolder(context: Context, folderUri: Uri): List<LibraryScan.FoundFile> {
        val out = ArrayList<LibraryScan.FoundFile>()
        val root = DocumentFile.fromTreeUri(context, folderUri) ?: return out
        var directoriesVisited = 0
        var filesSeen = 0
        val visited = HashSet<String>()
        walk(root, "", 0, visited, out) { isDir ->
            if (isDir) directoriesVisited++ else filesSeen++
        }
        // Expand .zip files into one row per inner game file.
        var zipFilesSeen = 0
        var zipMembersListed = 0
        val expanded = ArrayList<LibraryScan.FoundFile>(out.size)
        for (f in out) {
            expanded.add(f)
            if (LibraryScan.extensionOf(f.name) != "zip") continue
            zipFilesSeen++
            val members = try {
                context.contentResolver.openInputStream(Uri.parse(f.uri))?.use { stream ->
                    ZipSupport.listMembers(stream)
                } ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
            for (m in members) {
                val innerName = m.name.substringAfterLast('/')
                if (!LibraryScan.isGameExtension(LibraryScan.extensionOf(innerName))) continue
                expanded.add(
                    LibraryScan.FoundFile(
                        name = innerName,
                        sizeBytes = m.sizeBytes,
                        uri = f.uri,
                        relativePath = f.relativePath + "!" + m.name,
                        zipUri = f.uri,
                        zipEntryName = m.name,
                    )
                )
                zipMembersListed++
            }
        }
        val gamesFound = LibraryScan.scan(expanded).size
        val report = ScanReport(
            directoriesVisited = directoriesVisited,
            filesSeen = filesSeen,
            zipFilesSeen = zipFilesSeen,
            zipMembersListed = zipMembersListed,
            gamesFound = gamesFound,
        )
        lastReport = report
        Log.i(
            TAG,
            "scan: ${report.directoriesVisited} dirs, ${report.filesSeen} files, " +
                "${report.zipFilesSeen} zips (${report.zipMembersListed} members), " +
                "${report.gamesFound} games"
        )
        return expanded
    }

    private fun walk(
        dir: DocumentFile,
        relativePrefix: String,
        depth: Int,
        visited: MutableSet<String>,
        out: MutableList<LibraryScan.FoundFile>,
        onVisit: (Boolean) -> Unit,
    ) {
        if (depth > MAX_SCAN_DEPTH) return
        // Cycles (a tree that links back on itself) must not loop
        // the walk forever; the URI set stops a revisit.
        if (!visited.add(dir.uri.toString())) return
        onVisit(true)
        val kids = try { dir.listFiles() } catch (_: Exception) { return }
        for (kid in kids) {
            try {
                when {
                    kid.isDirectory -> walk(
                        kid, relativePrefix + (kid.name ?: "") + "/",
                        depth + 1, visited, out, onVisit
                    )
                    kid.isFile -> {
                        val name = kid.name ?: continue
                        onVisit(false)
                        out.add(
                            LibraryScan.FoundFile(
                                name = name,
                                sizeBytes = kid.length(),
                                uri = kid.uri.toString(),
                                relativePath = relativePrefix + name,
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                /* a single unreadable file must not kill the scan */
            }
        }
    }
}
