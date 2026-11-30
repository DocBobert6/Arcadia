package app.arcadia

/** The five in-scope systems. Saturn, Dreamcast and 32X are out of v1
 *  by decision — they are not listed here, not even behind flags. */
enum class GameSystem(val label: String, val colorHex: Long) {
    SG1000("SG-1000", 0xFF1B83C4),
    MASTER_SYSTEM("Master System", 0xFFE4002B),
    GAME_GEAR("Game Gear", 0xFF1B83C4),
    GENESIS("Genesis / Mega Drive", 0xFF1B83C4),
    SEGA_CD("Sega CD", 0xFF1B83C4),
}

/** A single game file found in the user's games folder. */
data class GameEntry(
    val id: String,
    val fileName: String,
    val title: String,
    val system: GameSystem,
    val sizeBytes: Long,
    /** Content URI (SAF) of the file, as a string. For a game inside
     *  a .zip this is the zip file's URI — see [zipEntryName]. */
    val uri: String,
    /** SAF URI of the containing .zip, when this game is a zip member. */
    val zipUri: String? = null,
    /** Entry name inside the zip, when this game is a zip member. */
    val zipEntryName: String? = null,
)

/**
 * Pure scan/grouping logic, testable without Android storage APIs.
 *
 * Input: flat list of (fileName, sizeBytes, uri) found by walking the
 * picked folder tree. Output: entries grouped by system.
 *
 * Extension rules (Genesis Plus GX v1.7.4 valid_extensions, from the
 * upstream libretro.c — need_fullpath=true):
 *  - sg -> SG-1000; sms -> Master System; gg -> Game Gear
 *  - md, gen, smd, 68k, sgd, mdx, bms -> Genesis
 *  - cue, chd, iso, m3u -> Sega CD
 *  - bin -> Sega CD only when a .cue with the same stem exists in
 *    the same folder (or the same zip for zip members); a standalone
 *    .bin is a Genesis ROM.
 *  - zip -> never a game itself; its members arrive as separate
 *    rows (zipUri/zipEntryName) and are classified by their own
 *    inner extension, so zipped games play without unzipping.
 *  - anything else is ignored (not a game file).
 */
object LibraryScan {

    private val GENESIS_EXTS = setOf("md", "gen", "smd", "68k", "sgd", "mdx", "bms")

    fun fileStem(name: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot > 0) name.substring(0, dot) else name
    }

    fun extensionOf(name: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot >= 0 && dot < name.length - 1) name.substring(dot + 1).lowercase() else ""
    }

    /** True when the extension is one scan() classifies as a game. */
    fun isGameExtension(ext: String): Boolean =
        ext == "sg" || ext == "sms" || ext == "gg" || ext in GENESIS_EXTS ||
            ext == "cue" || ext == "chd" || ext == "iso" || ext == "m3u" || ext == "bin"

    /** Human title from a file name: strip extension, underscores/dots to spaces. */
    fun titleFromFileName(name: String): String {
        return fileStem(name)
            .replace('_', ' ')
            .replace('.', ' ')
            .replace('-', ' ')
            .split(' ')
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    /** Stable per-game id from the file's path within the games folder. */
    fun idFor(relativePath: String): String {
        // Simple stable hash; not a security hash, just an id.
        var h = 1125899906842597L
        for (c in relativePath) {
            h = 31 * h + c.code
        }
        return h.toString(16)
    }

    /**
     * One file found by walking the games folder. [relativePath] is
     * the path inside the picked folder (e.g. "sub/deep/Sonic.md");
     * it is what the entry id is built from, so same-name games in
     * different subfolders never collide. For a game inside a .zip,
     * [relativePath] is "<zip path>!<inner path>" and [zipUri] /
     * [zipEntryName] name the container and the member to extract.
     */
    data class FoundFile(
        val name: String,
        val sizeBytes: Long,
        val uri: String,
        val relativePath: String = name,
        val zipUri: String? = null,
        val zipEntryName: String? = null,
    )

    /** Container a file lives in, for .bin/.cue stem matching: plain
     *  files match only cues in the same folder, zip members only
     *  cues in the same zip (and same inner folder). */
    private fun containerKey(f: FoundFile): String {
        if (f.zipUri != null) {
            val innerDir = f.zipEntryName?.substringBeforeLast('/', "") ?: ""
            return "zip:${f.zipUri}!$innerDir"
        }
        return "dir:" + f.relativePath.substringBeforeLast('/', "")
    }

    fun scan(files: List<FoundFile>): List<GameEntry> {
        // .cue stems, scoped per container — a .bin is Sega CD only
        // when a .cue with the same stem sits in the same folder
        // (or the same zip). A cue in another folder/zip must not
        // reclassify an unrelated .bin.
        val cueStems = files
            .filter { extensionOf(it.name) == "cue" }
            .map { containerKey(it) to fileStem(it.name).lowercase() }
            .toSet()
        val entries = ArrayList<GameEntry>()
        for (f in files) {
            val ext = extensionOf(f.name)
            // A .zip itself is never a game; its members arrive as
            // separate FoundFiles (zipUri/zipEntryName set) and are
            // classified by their own inner extension.
            if (ext == "zip") continue
            val system = when (ext) {
                "sg" -> GameSystem.SG1000
                "sms" -> GameSystem.MASTER_SYSTEM
                "gg" -> GameSystem.GAME_GEAR
                in GENESIS_EXTS -> GameSystem.GENESIS
                "cue", "chd", "iso", "m3u" -> GameSystem.SEGA_CD
                "bin" -> if ((containerKey(f) to fileStem(f.name).lowercase()) in cueStems) {
                    GameSystem.SEGA_CD
                } else {
                    GameSystem.GENESIS
                }
                else -> null
            } ?: continue
            entries.add(
                GameEntry(
                    id = idFor(f.relativePath),
                    fileName = f.name,
                    title = titleFromFileName(f.name),
                    system = system,
                    sizeBytes = f.sizeBytes,
                    uri = f.uri,
                    zipUri = f.zipUri,
                    zipEntryName = f.zipEntryName,
                )
            )
        }
        return entries.sortedWith(compareBy({ it.system.ordinal }, { it.title.lowercase() }))
    }

    fun groupBySystem(entries: List<GameEntry>): Map<GameSystem, List<GameEntry>> {
        val out = LinkedHashMap<GameSystem, List<GameEntry>>()
        for (system in GameSystem.entries) {
            val list = entries.filter { it.system == system }
            if (list.isNotEmpty()) out[system] = list
        }
        return out
    }

    fun counts(entries: List<GameEntry>): Map<GameSystem, Int> =
        GameSystem.entries.associateWith { s -> entries.count { it.system == s } }
}
