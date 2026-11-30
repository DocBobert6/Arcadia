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
    /** Content URI (SAF) of the file, as a string. */
    val uri: String,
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
 *  - bin -> Sega CD only when a .cue with the same stem exists in the
 *    same scan (a CD data track); a standalone .bin is a Genesis ROM.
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

    data class FoundFile(val name: String, val sizeBytes: Long, val uri: String)

    fun scan(files: List<FoundFile>): List<GameEntry> {
        val cueStems = files
            .filter { extensionOf(it.name) == "cue" }
            .map { fileStem(it.name).lowercase() }
            .toSet()
        val entries = ArrayList<GameEntry>()
        for (f in files) {
            val ext = extensionOf(f.name)
            val system = when (ext) {
                "sg" -> GameSystem.SG1000
                "sms" -> GameSystem.MASTER_SYSTEM
                "gg" -> GameSystem.GAME_GEAR
                in GENESIS_EXTS -> GameSystem.GENESIS
                "cue", "chd", "iso", "m3u" -> GameSystem.SEGA_CD
                "bin" -> if (fileStem(f.name).lowercase() in cueStems) {
                    GameSystem.SEGA_CD
                } else {
                    GameSystem.GENESIS
                }
                else -> null
            } ?: continue
            entries.add(
                GameEntry(
                    id = idFor(f.name),
                    fileName = f.name,
                    title = titleFromFileName(f.name),
                    system = system,
                    sizeBytes = f.sizeBytes,
                    uri = f.uri,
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
