package app.arcadia

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileInputStream
import java.util.zip.CRC32
import java.util.zip.ZipInputStream

/**
 * Box art (Phase 2, online fetch in v0.2.2).
 *
 * Rule 1 — library first, art second: the library is fully
 * browsable and playable with zero art. Covers fill in
 * asynchronously; a missing cover never blocks, delays, or
 * errors a launch.
 * Rule 2 — local first, then online, then generated: a game
 * matches art from the user's own covers folder by file name /
 * CRC (fully offline); when the source is online (the v0.2.2
 * default) and the folder has nothing, Arcadia fetches the
 * cover from the free libretro-thumbnails collection
 * (GitHub git-trees index + raw.githubusercontent download —
 * the same source Poing and HowlingDog use, no API key, no
 * account) and saves it into the capped art cache, so the next
 * load is local. A failed fetch falls through silently.
 * Rule 3 — every game always has a cover: no match → a generated
 * title cover in the system's shelf style. No blank boxes, no
 * broken-image icons, no reused art from a different game.
 *
 * Matching order: exact CRC match → exact file-name match →
 * cleaned-title match → online fetch → generated cover. The
 * match source is shown on the game page, and a wrong match can
 * be fixed per game (Game → Box art → Choose image / Remove).
 * Remove on a fetched cover deletes it and falls back to the
 * generated cover (and re-fetches only after the removal is
 * cleared by choosing an image).
 *
 * Cache: matched and fetched art is copied into Arcadia's art
 * cache once (capped at [MAX_CACHE_BYTES]), so removing the
 * covers folder later doesn't strip the library. Settings →
 * Library → Clear art cache empties it.
 */
object BoxArtMatcher {

    enum class Source { CRC, FILE_NAME, CLEANED_TITLE, OVERRIDE, ONLINE, GENERATED }

    data class CoverFile(val name: String, val uri: String) {
        val stem: String get() = LibraryScan.fileStem(name)
    }

    data class Match(val cover: CoverFile?, val source: Source)

    /** Normalise a title/file stem for cleaned-title matching:
     *  lowercase, strip region tags like "(USA)", drop every
     *  non-alphanumeric, collapse spaces. */
    fun cleanTitle(raw: String): String {
        var s = LibraryScan.fileStem(raw)
        s = s.replace(Regex("\\([^)]*\\)"), " ")
        s = s.replace(Regex("\\[[^]]*]"), " ")
        s = s.replace('_', ' ').replace('.', ' ').replace('-', ' ')
        return s.lowercase()
            .replace(Regex("[^a-z0-9 ]"), " ")
            .split(' ')
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    fun isImageName(name: String): Boolean {
        val ext = LibraryScan.extensionOf(name)
        return ext == "png" || ext == "jpg" || ext == "jpeg" || ext == "webp"
    }

    /**
     * Match one game against the covers folder listing.
     * [crc32Hex] is the game's CRC-32 as 8 lowercase hex digits,
     * or null when it has not been computed (CRC matching is then
     * skipped — name/title matching still runs).
     */
    fun match(game: GameEntry, covers: List<CoverFile>, crc32Hex: String?): Match {
        if (crc32Hex != null) {
            val byCrc = covers.firstOrNull { it.stem.lowercase() == crc32Hex.lowercase() }
            if (byCrc != null) return Match(byCrc, Source.CRC)
        }
        val gameStem = LibraryScan.fileStem(game.fileName)
        val byName = covers.firstOrNull { it.stem.equals(gameStem, ignoreCase = true) }
        if (byName != null) return Match(byName, Source.FILE_NAME)
        val cleanedGame = cleanTitle(game.fileName)
        val byTitle = covers.firstOrNull { cleanTitle(it.name) == cleanedGame }
        if (byTitle != null) return Match(byTitle, Source.CLEANED_TITLE)
        return Match(null, Source.GENERATED)
    }

    fun sourceLabel(source: Source): String = when (source) {
        Source.CRC -> "Box art: matched by CRC"
        Source.FILE_NAME -> "Box art: matched by file name"
        Source.CLEANED_TITLE -> "Box art: matched by title"
        Source.OVERRIDE -> "Box art: your chosen image"
        Source.ONLINE -> "Box art: fetched online (libretro-thumbnails)"
        Source.GENERATED -> "Box art: generated title cover"
    }
}

/**
 * The art cache + covers-folder access. All file work is plain
 * files under filesDir/art-cache; the covers folder itself is
 * only ever read (SAF), never written.
 */
class BoxArtStore(private val context: Context) {

    companion object {
        /** Art cache cap: 64 MiB. Oldest cached art is evicted first. */
        const val MAX_CACHE_BYTES: Long = 64L * 1024 * 1024
        const val OVERRIDE_PREFIX = "override-"
        const val REMOVED_PREFIX = "removed-"
        /** Fetched covers live under their own prefix, so a
         *  covers-folder match always wins over a stale fetch
         *  and "covers folder only" never shows fetched art. */
        const val FETCHED_PREFIX = "fetched-"
    }

    private fun cacheDir(): File {
        val d = File(context.filesDir, "art-cache")
        if (!d.exists()) d.mkdirs()
        return d
    }

    private fun cachedFile(game: GameEntry, ext: String): File =
        File(cacheDir(), "${game.id}.$ext")

    private fun overrideFile(game: GameEntry, ext: String): File =
        File(cacheDir(), "$OVERRIDE_PREFIX${game.id}.$ext")

    private fun removedMarker(game: GameEntry): File =
        File(cacheDir(), "$REMOVED_PREFIX${game.id}")

    fun cacheSizeBytes(): Long =
        cacheDir().listFiles()?.sumOf { it.length() } ?: 0L

    fun cacheCount(): Int = cacheDir().listFiles()?.size ?: 0

    /** Empty the art cache (overrides and removals included).
     *  Returns (files removed, bytes freed). */
    fun clearCache(): Pair<Int, Long> {
        val files = cacheDir().listFiles() ?: return 0 to 0L
        var freed = 0L
        var count = 0
        for (f in files) {
            if (f.isFile) {
                freed += f.length()
                if (f.delete()) count++
            }
        }
        return count to freed
    }

    /** Flat listing of the covers folder (PNG / JPG / WEBP only). */
    fun listCovers(): List<BoxArtMatcher.CoverFile> {
        val folder = AppSettings.coversFolderUri(context) ?: return emptyList()
        val root = DocumentFile.fromTreeUri(context, folder) ?: return emptyList()
        val out = ArrayList<BoxArtMatcher.CoverFile>()
        val kids = try { root.listFiles() } catch (_: Exception) { return emptyList() }
        for (kid in kids) {
            try {
                if (!kid.isFile) continue
                val name = kid.name ?: continue
                if (!BoxArtMatcher.isImageName(name)) continue
                out.add(BoxArtMatcher.CoverFile(name, kid.uri.toString()))
            } catch (_: Exception) {
                /* one unreadable file must not kill the listing */
            }
        }
        return out.sortedBy { it.name.lowercase() }
    }

    /**
     * Resolve a game's cover to a cached local file, or null for
     * a generated cover. Order: override → covers-folder match
     * (copied into the cache once, cap enforced) → online fetch
     * (only when the art source is online; saved into the cache
     * under the fetched- prefix, so a later load is local) →
     * nothing. A cached fetched copy is reused without touching
     * the network again, and only when the source is still
     * online — switching to "covers folder only" never shows
     * fetched art. A fetch that fails or finds no match returns
     * null, never an error.
     */
    fun resolve(game: GameEntry): Pair<File, BoxArtMatcher.Source>? {
        if (removedMarker(game).exists()) return null
        val override = cacheDir().listFiles()
            ?.firstOrNull { it.name.startsWith("$OVERRIDE_PREFIX${game.id}.") }
        if (override != null) return override to BoxArtMatcher.Source.OVERRIDE
        val covers = listCovers()
        val crc = crcHexOf(game)
        val match = BoxArtMatcher.match(game, covers, crc)
        val cover = match.cover
        if (cover != null) {
            val ext = LibraryScan.extensionOf(cover.name).ifEmpty { "png" }
            val cached = cachedFile(game, ext)
            if (cached.exists() && cached.length() > 0) return cached to match.source
            return try {
                context.contentResolver.openInputStream(Uri.parse(cover.uri))?.use { input ->
                    cached.outputStream().use { output -> input.copyTo(output) }
                }
                if (cached.exists() && cached.length() > 0) {
                    enforceCap()
                    cached to match.source
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }
        if (AppSettings.artSource(context) != AppSettings.ART_ONLINE) return null
        val fetched = fetchedFile(game)
        if (fetched.exists() && fetched.length() > 0) {
            return fetched to BoxArtMatcher.Source.ONLINE
        }
        val bytes = OnlineArt.fetchCoverBytes(context, game) ?: return null
        return try {
            fetched.outputStream().use { it.write(bytes) }
            if (fetched.exists() && fetched.length() > 0) {
                enforceCap()
                fetched to BoxArtMatcher.Source.ONLINE
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchedFile(game: GameEntry): File =
        File(cacheDir(), "$FETCHED_PREFIX${game.id}.png")

    /** Decode the resolved cover, downsampled to at most ~400 px
     *  wide so the shelf never holds full-size images in memory. */
    fun loadBitmap(game: GameEntry): Pair<Bitmap, BoxArtMatcher.Source>? {
        val (file, source) = resolve(game) ?: return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            FileInputStream(file).use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / sample > 400) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = FileInputStream(file).use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return null
            bitmap to source
        } catch (_: Exception) {
            null
        }
    }

    /** Per-game fix: use a picked image as this game's cover. */
    fun setOverride(game: GameEntry, imageUri: Uri, name: String): Boolean {
        val ext = LibraryScan.extensionOf(name).ifEmpty { "png" }
        if (!BoxArtMatcher.isImageName(name)) return false
        return try {
            removedMarker(game).delete()
            cacheDir().listFiles()
                ?.filter { it.name.startsWith("$OVERRIDE_PREFIX${game.id}.") }
                ?.forEach { it.delete() }
            val out = overrideFile(game, ext)
            context.contentResolver.openInputStream(imageUri)?.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            } ?: return false
            enforceCap()
            out.exists() && out.length() > 0
        } catch (_: Exception) {
            false
        }
    }

    /** Per-game fix: forget this game's art — generated cover only. */
    fun removeArt(game: GameEntry) {
        try {
            cacheDir().listFiles()
                ?.filter {
                    it.name.startsWith("${game.id}.") ||
                        it.name.startsWith("$OVERRIDE_PREFIX${game.id}.") ||
                        it.name.startsWith("$FETCHED_PREFIX${game.id}.")
                }
                ?.forEach { it.delete() }
            removedMarker(game).createNewFile()
        } catch (_: Exception) {
            /* best effort */
        }
    }

    fun hasRemovedOverride(game: GameEntry): Boolean = removedMarker(game).exists()

    /** CRC-32 of the game file as 8 lowercase hex digits, or null
     *  when the file cannot be read. Plain files stream straight
     *  from the SAF tree; zip members are CRC'd from their member
     *  bytes. Read failures return null — CRC is only one matcher,
     *  never a gate. */
    fun crcHexOf(game: GameEntry): String? {
        return try {
            val crc = CRC32()
            val buf = ByteArray(64 * 1024)
            if (game.zipUri != null && game.zipEntryName != null) {
                context.contentResolver.openInputStream(Uri.parse(game.zipUri))?.use { stream ->
                    ZipInputStream(stream).use { zin ->
                        var entry = zin.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory && entry.name == game.zipEntryName) {
                                var n: Int
                                while (zin.read(buf).also { n = it } >= 0) crc.update(buf, 0, n)
                                break
                            }
                            zin.closeEntry()
                            entry = zin.nextEntry
                        }
                    }
                } ?: return null
            } else {
                context.contentResolver.openInputStream(Uri.parse(game.uri))?.use { input ->
                    var n: Int
                    while (input.read(buf).also { n = it } >= 0) crc.update(buf, 0, n)
                } ?: return null
            }
            "%08x".format(crc.value)
        } catch (_: Exception) {
            null
        }
    }

    private fun enforceCap() {
        val dir = cacheDir()
        var total = dir.listFiles()?.sumOf { it.length() } ?: 0L
        if (total <= MAX_CACHE_BYTES) return
        val files = dir.listFiles()
            ?.filter { it.isFile }
            ?.sortedBy { it.lastModified() }
            ?: return
        for (f in files) {
            if (total <= MAX_CACHE_BYTES) break
            total -= f.length()
            f.delete()
        }
    }
}
