package app.arcadia

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Online box art (v0.2.2) — the same free source Poing and
 * HowlingDog use: the libretro-thumbnails collection on GitHub.
 * No API key, no account, no new CDN: the index is the
 * Named_Boxarts subtree listing from the GitHub git-trees API,
 * and each cover downloads from raw.githubusercontent.com.
 *
 * Matching order for a game (see BoxArtStore): the user's own
 * covers folder first, then this fetch, then a generated title
 * cover. Fetched art is saved into the capped art cache, so a
 * later load is local and the library never waits on the
 * network: a fetch that fails, times out, or finds no match
 * just falls through to the generated cover, silently.
 *
 * The pure parts (repo mapping, URL building, tree parsing,
 * title normalising, match ranking, image-magic check) are
 * plain Kotlin with no Android calls, so the unit tests run
 * them on the JVM against canned JSON.
 *
 * Index cache: one JSON file per system under
 * filesDir/art-index, 7-day TTL — the unauthenticated GitHub
 * API limit is 60/hr, and the index only ever needs fetching
 * once per system per week. The subtree SHA is always fetched
 * fresh from the top-level tree, never hardcoded.
 */
object OnlineArt {

    /** The libretro-thumbnails repo per system. Sega CD's repo
     *  name carries both spellings ("Mega-CD_-_Sega_CD") — it
     *  is the real repo name, verified against GitHub. */
    fun repoFor(system: GameSystem): String = when (system) {
        GameSystem.SG1000 -> "Sega_-_SG-1000"
        GameSystem.MASTER_SYSTEM -> "Sega_-_Master_System_-_Mark_III"
        GameSystem.GAME_GEAR -> "Sega_-_Game_Gear"
        GameSystem.GENESIS -> "Sega_-_Mega_Drive_-_Genesis"
        GameSystem.SEGA_CD -> "Sega_-_Mega-CD_-_Sega_CD"
    }

    /** Step (a): the top-level tree, non-recursive (~2 KB). Its
     *  Named_Boxarts entry carries the subtree SHA step (b)
     *  fetches. */
    fun topTreeUrl(system: GameSystem): String =
        "https://api.github.com/repos/libretro-thumbnails/${repoFor(system)}/git/trees/master"

    /** Step (b): the Named_Boxarts subtree itself. The SHA comes
     *  fresh from the top-level tree on every index load. */
    fun subtreeUrl(system: GameSystem, sha: String): String =
        "https://api.github.com/repos/libretro-thumbnails/${repoFor(system)}/git/trees/$sha"

    /** The download URL for one box-art filename. */
    fun artUrl(system: GameSystem, fileName: String): String {
        val encoded = java.net.URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
        return "https://raw.githubusercontent.com/libretro-thumbnails/${repoFor(system)}/master/Named_Boxarts/$encoded"
    }

    /**
     * The Named_Boxarts subtree SHA from a top-level tree
     * response: the entry whose path is exactly "Named_Boxarts"
     * and whose type is "tree". Null when absent — the caller
     * fails the index with the reason instead of guessing a SHA.
     */
    fun parseBoxartsTreeSha(json: String): String? {
        val pathAt = Regex(""""path"\s*:\s*"Named_Boxarts"""").find(json) ?: return null
        val end = json.indexOf('}', pathAt.range.first).takeIf { it >= 0 } ?: return null
        val entry = json.substring(pathAt.range.first, end)
        if (!Regex(""""type"\s*:\s*"tree"""").containsMatchIn(entry)) return null
        return Regex(""""sha"\s*:\s*"([0-9a-fA-F]{40})"""")
            .find(entry)?.groupValues?.get(1)
    }

    /**
     * The filenames under Named_Boxarts/ in a git-trees
     * response — in either form: the whole-repo tree lists
     * "Named_Boxarts/<name>.png" (prefix stripped), and the
     * subtree lists bare "<name>.png" (kept as-is). Anything
     * else is not a boxart.
     */
    fun parseTreeJson(json: String): List<String> {
        val pattern = Regex(""""path"\s*:\s*"((?:[^"\\]|\\.)*)"""")
        return pattern.findAll(json).mapNotNull { m ->
            val path = m.groupValues[1]
                .replace("\\\"", "\"").replace("\\\\", "\\")
            when {
                path.startsWith("Named_Boxarts/") &&
                    path.endsWith(".png", ignoreCase = true) ->
                    path.removePrefix("Named_Boxarts/")
                !path.contains('/') && path.endsWith(".png", ignoreCase = true) -> path
                else -> null
            }
        }.toList()
    }

    /** One art filename with its match key, computed once per index load. */
    data class IndexedArt(val fileName: String, val normalized: String)

    /** The index with match keys, computed once per index load. */
    fun normalizeIndex(index: List<String>): List<IndexedArt> =
        index.mapNotNull { name ->
            val base = name.removeSuffix(".png")
            val norm = normalizeTitle(base)
            if (norm.isEmpty()) null else IndexedArt(name, norm)
        }

    /**
     * The box-art filename for a game, from the folder index, or
     * null when nothing matches. The filename stem is tried
     * first (usually the full No-Intro name), then the cleaned
     * title. Matches are RANKED, never first-alphabetical: the
     * rank is (re-release variant?, normalized-title length,
     * USA/World first, parenthetical-group count, filename
     * length) — title length first keeps a game ahead of its
     * sequel, and variants rank last.
     */
    fun resolveArtFile(
        fileNameStem: String?,
        title: String?,
        index: List<IndexedArt>,
    ): String? {
        for (candidate in listOfNotNull(fileNameStem, title)) {
            matchArtFile(candidate, index)?.let { return it }
        }
        return null
    }

    /** The box-art filename for one title, from the folder index, or null. */
    fun matchArtFile(title: String, index: List<IndexedArt>): String? {
        val want = normalizeTitle(title)
        if (want.isEmpty()) return null
        // 1. Exact title.
        rank(index.filter { it.normalized == want })?.let { return it.fileName }
        // 2. Title prefix ("Sonic 2" -> "Sonic The Hedgehog 2").
        // A real title only (>= 2 words): a bare series name must
        // never prefix-match a different game in the series.
        if (want.split(' ').size >= 2) {
            rank(index.filter { it.normalized.startsWith("$want ") })?.let { return it.fileName }
        }
        // 3. Bare prefix (truncated titles). The art must continue
        // the SAME word: a new word after the match is a different game.
        rank(index.filter {
            it.normalized.startsWith(want) &&
                it.normalized.length > want.length &&
                it.normalized[want.length] != ' '
        })?.let { return it.fileName }
        // 4. Reverse prefix: the title starts with the art title.
        index.filter { want.startsWith("${it.normalized} ") }
            .maxByOrNull { it.normalized.length }?.let { return it.fileName }
        // 5. Contiguous phrase (both >= 2 words, so a bare word
        // never matches the wrong game).
        if (want.split(' ').size >= 2) {
            index.filter {
                it.normalized.split(' ').size >= 2 &&
                    (want == it.normalized || want.startsWith("${it.normalized} ") ||
                        want.endsWith(" ${it.normalized}") ||
                        " $want ".contains(" ${it.normalized} "))
            }.maxByOrNull { it.normalized.length }?.let { return it.fileName }
        }
        return null
    }

    private fun rank(candidates: List<IndexedArt>): IndexedArt? =
        candidates.sortedWith(
            compareBy(
                { isVariantFile(it.fileName) },
                { it.normalized.length },
                { regionScore(it.fileName) },
                { groupCount(it.fileName) },
                { it.fileName.length },
            ),
        ).firstOrNull()

    private val COMMA_THE = Regex(",\\s*the\\b", RegexOption.IGNORE_CASE)
    private val PARENS = Regex("\\([^)]*\\)")
    private val BRACKETS = Regex("\\[[^\\]]*\\]")

    /**
     * A title ready for art matching: parenthetical/bracket
     * groups stripped (edition/region tags, never the title),
     * ", The" dropped, "$" read as "s" (a libretro quirk),
     * lower-cased on words, leading "the" dropped, trailing
     * region/language/edition tags stripped.
     */
    fun normalizeTitle(title: String): String {
        var s = title.replace('$', 's')
        s = s.replace(COMMA_THE, "")
        s = s.replace(PARENS, " ")
        s = s.replace(BRACKETS, " ")
        val words = s.lowercase()
            .map { c -> if (c.isLetterOrDigit()) c else ' ' }
            .joinToString("")
            .split(' ').filter { it.isNotEmpty() }.toMutableList()
        if (words.size > 1 && words.first() == "the") words.removeAt(0)
        while (words.size > 1 && isRegionOrLangTag(words.last())) {
            words.removeAt(words.lastIndex)
        }
        return words.joinToString(" ")
    }

    private val REGION_WORDS = setOf(
        "japan", "usa", "us", "europe", "eu", "world", "asia",
        "korea", "brazil", "france", "germany", "spain", "italy",
        "uk", "australia", "canada", "netherlands", "china",
        "taiwan", "mexico", "argentina", "portugal",
    )

    private val TAG_CODES = setOf(
        "en", "ja", "fr", "de", "es", "it", "pt", "nl", "ko", "zh",
        "ru", "sv", "da", "fi", "no", "pl", "tr", "ar", "he", "cs",
        "hu", "el", "id", "ms", "th", "vi",
        "jp", "kr", "cn", "tw", "au", "ca", "mx", "br", "us", "uk", "eu",
    )

    private val EDITION_WORDS = setOf(
        "rev", "beta", "proto", "prototype", "demo", "kiosk", "sample",
    )

    private fun isRegionOrLangTag(word: String): Boolean {
        if (word in REGION_WORDS || word in EDITION_WORDS) return true
        return word.length in setOf(2, 4, 6) &&
            word.chunked(2).all { it in TAG_CODES }
    }

    private fun isVariantFile(fileName: String): Boolean {
        val low = fileName.lowercase()
        return "(beta)" in low || "(proto" in low || "(bootleg" in low ||
            "(demo" in low || "(kiosk" in low || "(sample" in low ||
            "(virtual console" in low || "collection" in low
    }

    private fun groupCount(fileName: String): Int = fileName.count { it == '(' }

    private fun regionScore(fileName: String): Int {
        val low = fileName.lowercase()
        return when {
            "(usa" in low || "(world" in low -> 0
            "(europe" in low -> 1
            else -> 2
        }
    }

    /** PNG magic (8 bytes) or JPEG SOI (2 bytes). The art is
     *  always PNG from libretro; JPEG is accepted because a
     *  fetched file must be a real image either way — a HTML
     *  error page or JSON stub must never be saved as art. */
    fun isImageBytes(bytes: ByteArray): Boolean {
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() && bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() && bytes[7] == 0x0A.toByte()
        ) return true
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) return true
        return false
    }

    // ------------------------------------------------------------ network

    /** One cover download, capped: libretro boxarts are small
     *  PNGs; anything over the cap is not a cover. */
    const val MAX_ART_BYTES: Int = 2 * 1024 * 1024

    /** One index listing, capped: the largest Sega subtree
     *  (Genesis) is well under this. */
    const val MAX_INDEX_BYTES: Int = 8 * 1024 * 1024

    /** Index cache TTL: 7 days, the Poing figure. */
    const val INDEX_TTL_MS: Long = 7L * 24 * 60 * 60 * 1000

    /** True when a cached index written at [savedAtMs] is still
     *  fresh at [nowMs]. Pure, for the tests. */
    fun isIndexFresh(savedAtMs: Long, nowMs: Long): Boolean =
        savedAtMs > 0 && nowMs - savedAtMs < INDEX_TTL_MS

    /** The real network layer: one GET with bounded timeouts,
     *  capped at [maxBytes] (null when the cap is exceeded, the
     *  status is not 200, or anything fails). Never throws. */
    fun httpGet(url: String, maxBytes: Int): ByteArray? {
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 15000
                setRequestProperty("User-Agent", "Arcadia/0.2.3 (Android)")
                instanceFollowRedirects = true
            }
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
                val out = conn.inputStream.readNBytesCapped(maxBytes)
                out
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Read at most [maxBytes] bytes; null when the stream holds
     *  more (the cap is exceeded). */
    private fun java.io.InputStream.readNBytesCapped(maxBytes: Int): ByteArray? {
        val buf = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val n = read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun indexDir(context: Context): File {
        val d = File(context.filesDir, "art-index")
        if (!d.exists()) d.mkdirs()
        return d
    }

    private fun indexFile(context: Context, system: GameSystem): File =
        File(indexDir(context), "${repoFor(system)}.json")

    /**
     * The indexed art for one system: the disk cache when fresh,
     * else the two-step network load (top tree → subtree SHA →
     * subtree listing), cached to disk on success. Null when the
     * index cannot be loaded at all — the caller falls through
     * to the generated cover. [httpGet] is injectable for tests.
     */
    fun loadIndex(
        context: Context,
        system: GameSystem,
        httpGet: (String, Int) -> ByteArray? = ::httpGet,
    ): List<IndexedArt>? {
        val file = indexFile(context, system)
        try {
            if (file.exists() && isIndexFresh(file.lastModified(), System.currentTimeMillis())) {
                val names = parseTreeJson(file.readText())
                if (names.isNotEmpty()) return normalizeIndex(names)
            }
        } catch (_: Exception) {
            /* a corrupt cache falls through to the network */
        }
        return try {
            val top = httpGet(topTreeUrl(system), MAX_INDEX_BYTES)
                ?.toString(Charsets.UTF_8) ?: return null
            val sha = parseBoxartsTreeSha(top) ?: return null
            val sub = httpGet(subtreeUrl(system, sha), MAX_INDEX_BYTES)
                ?.toString(Charsets.UTF_8) ?: return null
            val names = parseTreeJson(sub)
            if (names.isEmpty()) return null
            try {
                file.writeText(sub)
            } catch (_: Exception) {
                /* the index still works uncached */
            }
            normalizeIndex(names)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Fetch one game's cover bytes, or null when there is no
     * match, no network, or the download is not a real image.
     * Runs on the caller's thread — callers already run on
     * Dispatchers.IO (BoxArtStore), never the main thread.
     * Never throws.
     */
    fun fetchCoverBytes(
        context: Context,
        game: GameEntry,
        httpGet: (String, Int) -> ByteArray? = ::httpGet,
    ): ByteArray? {
        return try {
            val index = loadIndex(context, game.system, httpGet) ?: return null
            val fileName = resolveArtFile(
                LibraryScan.fileStem(game.fileName),
                game.title,
                index,
            ) ?: return null
            val bytes = httpGet(artUrl(game.system, fileName), MAX_ART_BYTES) ?: return null
            if (!isImageBytes(bytes)) return null
            bytes
        } catch (_: Exception) {
            null
        }
    }
}
