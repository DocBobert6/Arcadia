package app.arcadia

/**
 * The BIOS catalogue (Phase 2): every BIOS file Arcadia knows,
 * by its canonical file name — the name Genesis Plus GX looks for
 * in its system directory. Identification is by file name, so a
 * file picked from anywhere is recognised the same way.
 *
 * Sega CD BIOS files are 128 KiB each (131,072 bytes); that size
 * is part of the validation — a file of any other size under a
 * Sega CD name is rejected, not silently stored.
 *
 * Optional boot-logo BIOS files (Genesis / Master System /
 * Game Gear) have no single canonical size across dumps, so they
 * are validated by a size range plus a non-empty, non-blank
 * sanity check instead of an exact size. They are used for the
 * boot animation only; every one of those systems plays without
 * them.
 *
 * Checksums: no known-good hash list is shipped in the app.
 * Sega CD BIOS dumps exist in more than one legitimate revision,
 * so a hard-coded hash would reject real dumps of the user's own
 * hardware. Validation is therefore name + size + sanity, and
 * the SHA-256 of every imported file is recorded in the status
 * list so a bad dump can be told apart from a good one.
 * (Do not add a hash here from memory — a wrong "known-good"
 * hash is worse than none.)
 */
object BiosCatalog {

    data class Slot(
        val system: GameSystem,
        val systemLabel: String,
        val region: String?, // US / EU / JP for Sega CD, null otherwise
        val canonicalName: String,
        val required: Boolean,
        /** Exact expected size in bytes, or null when only a range applies. */
        val exactSizeBytes: Long?,
    )

    const val SEGA_CD_BIOS_SIZE: Long = 131072L
    const val OPTIONAL_BIOS_MIN_SIZE: Long = 512L
    const val OPTIONAL_BIOS_MAX_SIZE: Long = 524288L

    val SLOTS: List<Slot> = listOf(
        Slot(GameSystem.SEGA_CD, "Sega CD", "US", "bios_CD_U.bin", true, SEGA_CD_BIOS_SIZE),
        Slot(GameSystem.SEGA_CD, "Sega CD", "EU", "bios_CD_E.bin", true, SEGA_CD_BIOS_SIZE),
        Slot(GameSystem.SEGA_CD, "Sega CD", "JP", "bios_CD_J.bin", true, SEGA_CD_BIOS_SIZE),
        Slot(GameSystem.GENESIS, "Genesis / Mega Drive", null, "bios_MD.bin", false, null),
        Slot(GameSystem.MASTER_SYSTEM, "Master System", null, "bios_SMS.bin", false, null),
        Slot(GameSystem.GAME_GEAR, "Game Gear", null, "bios_GG.bin", false, null),
        Slot(GameSystem.SG1000, "SG-1000", null, "bios_SG.bin", false, null),
    )

    /** Identify a picked file by its name (case-insensitive). */
    fun identify(fileName: String): Slot? =
        SLOTS.firstOrNull { it.canonicalName.equals(fileName, ignoreCase = true) }

    /**
     * Validate a picked file before it is stored. Returns null
     * when the file is acceptable, or the reason it is rejected.
     * [sizeBytes] is the picked file's size; [allZero] is true
     * when a sampled read found nothing but zero bytes.
     */
    fun validate(slot: Slot?, fileName: String, sizeBytes: Long, allZero: Boolean): String? {
        if (slot == null) {
            val known = SLOTS.joinToString(", ") { it.canonicalName }
            return "Not a recognised BIOS file. Arcadia expects one of: $known."
        }
        if (sizeBytes <= 0) return "“$fileName” is empty — nothing to import."
        if (allZero) return "“$fileName” looks blank (all zero bytes) — not a real BIOS dump."
        val exact = slot.exactSizeBytes
        if (exact != null && sizeBytes != exact) {
            return "“$fileName” is ${formatSize(sizeBytes)} but a ${slot.systemLabel}" +
                (if (slot.region != null) " ${slot.region}" else "") +
                " BIOS must be exactly ${formatSize(exact)}. " +
                "This file is not that BIOS — it was not imported."
        }
        if (exact == null &&
            (sizeBytes < OPTIONAL_BIOS_MIN_SIZE || sizeBytes > OPTIONAL_BIOS_MAX_SIZE)
        ) {
            return "“$fileName” is ${formatSize(sizeBytes)} — outside the " +
                "${formatSize(OPTIONAL_BIOS_MIN_SIZE)}–${formatSize(OPTIONAL_BIOS_MAX_SIZE)} " +
                "range for an optional boot BIOS. It was not imported."
        }
        return null
    }

    /** Human summary of who needs what, for the importer UI. */
    fun needsSummary(): String =
        "Sega CD — BIOS required, one per region (US / EU / JP): import the ones " +
            "for your games. Genesis, Master System, Game Gear and SG-1000 need no " +
            "BIOS; an optional boot-logo BIOS, if you supply one, is used for the " +
            "boot animation only."
}
