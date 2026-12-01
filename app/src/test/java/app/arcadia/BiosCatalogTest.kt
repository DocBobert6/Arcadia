package app.arcadia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BIOS catalogue tests (Phase 2): identification by canonical
 * name, and validation that rejects the wrong file with a reason
 * instead of silently accepting it.
 */
class BiosCatalogTest {

    @Test
    fun identifiesSegaCdBiosByRegion() {
        val us = BiosCatalog.identify("bios_CD_U.bin")
        assertNotNull(us)
        assertEquals(GameSystem.SEGA_CD, us!!.system)
        assertEquals("US", us.region)
        assertTrue(us.needsRegionBios)
        assertEquals("bios_CD_E.bin", BiosCatalog.identify("BIOS_CD_E.BIN")!!.canonicalName)
        assertEquals("JP", BiosCatalog.identify("bios_CD_J.bin")!!.region)
    }

    @Test
    fun identifiesOptionalBootBios() {
        val md = BiosCatalog.identify("bios_MD.bin")
        assertNotNull(md)
        assertEquals(GameSystem.GENESIS, md!!.system)
        assertTrue(!md.needsRegionBios)
        assertNull(md.exactSizeBytes)
    }

    @Test
    fun sg1000HasNoBiosSlot() {
        // The plan says SG-1000 needs no BIOS: it must not appear
        // in the catalogue at all, not even as "Optional".
        assertNull(BiosCatalog.identify("bios_SG.bin"))
        assertTrue(BiosCatalog.SLOTS.none { it.system == GameSystem.SG1000 })
        assertEquals(6, BiosCatalog.SLOTS.size)
    }

    @Test
    fun slotLabelsNameTheRegionNeeded() {
        val us = BiosCatalog.identify("bios_CD_U.bin")!!
        assertEquals("Needed for US games", BiosCatalog.slotLabel(us))
        assertEquals("Needed for JP games", BiosCatalog.slotLabel(BiosCatalog.identify("bios_CD_J.bin")!!))
        assertEquals("Optional boot BIOS", BiosCatalog.slotLabel(BiosCatalog.identify("bios_MD.bin")!!))
    }

    @Test
    fun needsSummarySaysOnlyTheMatchingRegionIsNeeded() {
        val summary = BiosCatalog.needsSummary()
        assertTrue(summary.contains("only the BIOS for the region your games are from"))
        assertTrue(summary.contains("SG-1000 needs no BIOS"))
        assertTrue(!summary.contains("BIOS required"))
    }

    @Test
    fun unknownFileIsNotIdentified() {
        assertNull(BiosCatalog.identify("sonic.md"))
        assertNull(BiosCatalog.identify("bios.bin"))
        assertNull(BiosCatalog.identify("bios_CD_X.bin"))
    }

    @Test
    fun segaCdBiosMustBeExactly128KiB() {
        val slot = BiosCatalog.identify("bios_CD_U.bin")!!
        assertNull(BiosCatalog.validate(slot, "bios_CD_U.bin", 131072L, false))
        val reason = BiosCatalog.validate(slot, "bios_CD_U.bin", 1048576L, false)
        assertNotNull(reason)
        assertTrue(reason!!.contains("131072").not() || reason.contains("128"))
        assertTrue(reason.contains("not imported"))
    }

    @Test
    fun unknownFileIsRejectedWithTheExpectedNames() {
        val reason = BiosCatalog.validate(null, "random.bin", 1024L, false)
        assertNotNull(reason)
        assertTrue(reason!!.contains("bios_CD_U.bin"))
    }

    @Test
    fun blankFileIsRejected() {
        val slot = BiosCatalog.identify("bios_CD_U.bin")!!
        assertNotNull(BiosCatalog.validate(slot, "bios_CD_U.bin", 131072L, true))
    }

    @Test
    fun emptyFileIsRejected() {
        val slot = BiosCatalog.identify("bios_MD.bin")!!
        assertNotNull(BiosCatalog.validate(slot, "bios_MD.bin", 0L, false))
    }

    @Test
    fun optionalBiosAcceptsPlausibleSizes() {
        val slot = BiosCatalog.identify("bios_MD.bin")!!
        assertNull(BiosCatalog.validate(slot, "bios_MD.bin", 2048L, false))
        assertNotNull(BiosCatalog.validate(slot, "bios_MD.bin", 100L, false))
    }

    @Test
    fun everySlotHasAUniqueCanonicalName() {
        val names = BiosCatalog.SLOTS.map { it.canonicalName.lowercase() }
        assertEquals(names.size, names.toSet().size)
        assertEquals(6, names.size)
    }
}
