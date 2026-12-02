package app.arcadia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CRT / LCD presets (Phase 3): one preset per console, OFF by
 * default, each modelling the set a player actually had that
 * year — never one generic filter. Game Gear gets an LCD
 * simulation, not a CRT preset.
 */
class CrtPresetTest {

    @Test
    fun presetForEachConsole() {
        assertEquals(CrtPreset.CONSUMER_TV_86, CrtPresets.presetFor(GameSystem.SG1000))
        assertEquals(CrtPreset.CONSUMER_TV_86, CrtPresets.presetFor(GameSystem.MASTER_SYSTEM))
        assertEquals(CrtPreset.TRINITRON_91, CrtPresets.presetFor(GameSystem.GENESIS))
        assertEquals(CrtPreset.COMPOSITE_93, CrtPresets.presetFor(GameSystem.SEGA_CD))
        assertEquals(CrtPreset.LCD, CrtPresets.presetFor(GameSystem.GAME_GEAR))
    }

    @Test
    fun labelsAreEmberBeaconMatineeFrost() {
        // v0.3.3 rename — labels only, the shader params
        // underneath are unchanged (device-proven).
        assertEquals("Ember", CrtPreset.CONSUMER_TV_86.label)
        assertEquals("Beacon", CrtPreset.TRINITRON_91.label)
        assertEquals("Matinee", CrtPreset.COMPOSITE_93.label)
        assertEquals("Frost", CrtPreset.LCD.label)
        assertTrue(CrtPresets.description(CrtPreset.CONSUMER_TV_86).startsWith("Ember"))
        assertTrue(CrtPresets.description(CrtPreset.TRINITRON_91).startsWith("Beacon"))
        assertTrue(CrtPresets.description(CrtPreset.COMPOSITE_93).startsWith("Matinee"))
        assertTrue(CrtPresets.description(CrtPreset.LCD).startsWith("Frost"))
    }

    @Test
    fun offPresetIsAllZero() {
        val p = CrtPresets.params(CrtPreset.OFF)
        assertEquals(0, p.mask)
        assertEquals(0f, p.scanline, 0f)
        assertEquals(0f, p.bleed, 0f)
        assertEquals(0f, p.curve, 0f)
        assertEquals(1f, p.contrast, 0f)
    }

    @Test
    fun trinitronIsApertureGrilleNotSlotMask() {
        // Aperture grille: vertical stripes only (mask 1). The
        // consumer set is the slot / dot-trio shadow mask (2).
        assertEquals(1, CrtPresets.params(CrtPreset.TRINITRON_91).mask)
        assertEquals(2, CrtPresets.params(CrtPreset.CONSUMER_TV_86).mask)
    }

    @Test
    fun segaCdSharesGenesisTvWithSofterChroma() {
        val genesis = CrtPresets.params(CrtPreset.TRINITRON_91)
        val cd = CrtPresets.params(CrtPreset.COMPOSITE_93)
        // Same mask, same tube — because it was the same TV.
        assertEquals(genesis.mask, cd.mask)
        assertEquals(genesis.curve, cd.curve, 0f)
        // Softer chroma for FMV dither, a touch more grain.
        assertTrue(cd.bleed > genesis.bleed)
        assertTrue(cd.noise > genesis.noise)
    }

    @Test
    fun lcdHasNoScanlinesAndLowerContrast() {
        val lcd = CrtPresets.params(CrtPreset.LCD)
        assertEquals(3, lcd.mask)
        assertEquals(0f, lcd.scanline, 0f)
        assertTrue("LCD contrast must be below reference", lcd.contrast < 1f)
        assertTrue("LCD must be cooler (blue tint above 1)", lcd.tintB > 1f)
        // And no CRT preset uses the LCD grid.
        for (preset in listOf(
            CrtPreset.CONSUMER_TV_86, CrtPreset.TRINITRON_91, CrtPreset.COMPOSITE_93,
        )) {
            assertTrue(CrtPresets.params(preset).mask != 3)
        }
    }

    @Test
    fun consumerTvBleedsMoreThanTrinitron() {
        // RF → composite on a mid-80s set smears colour harder
        // than the Trinitron's composite.
        assertTrue(
            CrtPresets.params(CrtPreset.CONSUMER_TV_86).bleed >
                CrtPresets.params(CrtPreset.TRINITRON_91).bleed,
        )
    }

    @Test
    fun shaderBindsTheViewContent() {
        // The AGSL program must sample the view's own rendering
        // through the uniform RenderEffect binds ("compositor"),
        // and honour every per-preset uniform.
        val src = CrtShaderSource.SOURCE
        assertTrue(src.contains("uniform shader compositor"))
        for (uniform in listOf(
            "uSize", "uLinePx", "uMask", "uScanline", "uBleed",
            "uCurve", "uVignette", "uTint", "uContrast", "uNoise", "uBanding",
        )) {
            assertTrue("shader missing uniform $uniform", src.contains(uniform))
        }
        assertTrue(src.contains("compositor.eval"))
    }

    @Test
    fun everyPresetHasADescription() {
        for (preset in CrtPreset.entries) {
            assertTrue(CrtPresets.description(preset).isNotBlank())
        }
    }
}
