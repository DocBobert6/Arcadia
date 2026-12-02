package app.arcadia

/**
 * CRT / LCD presets (Phase 3). One preset per console, OFF by
 * default everywhere — sharp integer-scaled pixels are the
 * reference image, and a preset is an opt-in authenticity layer.
 * Never one generic "retro" filter: each preset models the set a
 * player actually had that year, in the HowlingDog spirit
 * (console output → cable → decoding → phosphor mask → tube).
 *
 * The presets are parameter sets over ONE AGSL shader (see
 * [CrtShaderSource]): the signal chain is the same code, the
 * era is in the numbers — mask type, colour bleed, scanline
 * strength, curvature, white point. Game Gear gets an LCD
 * simulation, not a CRT preset: offering a "CRT" for it would
 * be historically wrong, so the UI labels it Frost (v0.3.3)
 * and keeps it in the same menu for convenience.
 *
 * Rendering: [GameView] applies the preset as a
 * [android.graphics.RenderEffect] (AGSL RuntimeShader) on
 * API 33+, guarded — if the device cannot compile it, or the
 * API is too old, the view falls back to sharp pixels and the
 * failure is silent by design (a cosmetic layer must never
 * break play). The accuracy rules from the plan that the
 * shader honours: signal before cosmetics (chroma is blurred
 * while luma stays sharp), mask at native scale (mask pitch in
 * screen pixels, so it cannot shimmer on resize), and
 * brightness-dependent scanlines (bright pixels bloom and
 * fill the line; dark pixels stay thin).
 */
enum class CrtPreset(val label: String) {
    OFF("Off — sharp pixels"),
    /** v0.3.3: renamed Ember (was "Consumer TV ’86"). */
    CONSUMER_TV_86("Ember"),
    /** v0.3.3: renamed Beacon (was "Trinitron ’91"). */
    TRINITRON_91("Beacon"),
    /** v0.3.3: renamed Matinee (was "Composite ’93"). */
    COMPOSITE_93("Matinee"),
    /** v0.3.3: renamed Frost (was "LCD (Game Gear)"). */
    LCD("Frost"),
}

/**
 * One preset's researched parameters. [mask]: 0 = none,
 * 1 = aperture grille (vertical stripes, Trinitron), 2 = slot /
 * dot-trio shadow mask (consumer set), 3 = LCD pixel grid.
 * [scanline]: 0 = no scanlines (LCD) to 1 = full beam gap.
 * [bleed]: 0 = RGB-clean to 1 = heavy composite colour bleed.
 * [curve]: barrel distortion, 0 = flat. [tint]: white-point
 * multiplier (warm > 1 red, cool > 1 blue). [contrast]: 1 =
 * reference; the LCD's lower contrast is 0.85. [noise]: film /
 * FMV grain. [banding]: LCD vertical banding.
 */
data class CrtParams(
    val mask: Int,
    val scanline: Float,
    val bleed: Float,
    val curve: Float,
    val vignette: Float,
    val tintR: Float,
    val tintG: Float,
    val tintB: Float,
    val contrast: Float,
    val noise: Float,
    val banding: Float,
)

object CrtPresets {
    /** The preset each console offers, besides Off. */
    fun presetFor(system: GameSystem): CrtPreset = when (system) {
        GameSystem.SG1000, GameSystem.MASTER_SYSTEM -> CrtPreset.CONSUMER_TV_86
        GameSystem.GENESIS -> CrtPreset.TRINITRON_91
        GameSystem.SEGA_CD -> CrtPreset.COMPOSITE_93
        GameSystem.GAME_GEAR -> CrtPreset.LCD
    }

    /** The era display each preset models, for the Settings copy.
     *  v0.3.3: the names are Ember / Beacon / Matinee / Frost —
     *  labels only, no shader change (the presets are already
     *  device-proven). */
    fun description(preset: CrtPreset): String = when (preset) {
        CrtPreset.OFF -> "Sharp integer-scaled pixels — Arcadia's reference image."
        CrtPreset.CONSUMER_TV_86 -> "Ember — mid-80s consumer set, ~13–19″, low TVL. " +
            "RF → composite, slot / dot-trio shadow mask, soft phosphors, " +
            "stronger colour bleed. SMS checkerboard dither blends — that is the test."
        CrtPreset.TRINITRON_91 -> "Beacon — late-80s / early-90s Trinitron-style set. " +
            "Composite (dither-blending) + aperture grille, brightness-dependent scanlines."
        CrtPreset.COMPOSITE_93 -> "Matinee — the same TV as your Genesis — because it was. " +
            "Shares the Genesis preset, plus a softer-chroma FMV sub-preset."
        CrtPreset.LCD -> "Frost — 1990 CSTN colour LCD in the handheld itself. " +
            "Visible pixel grid, lower contrast, slight vertical banding, cooler backlight tint. " +
            "Not a CRT — labelled Frost on purpose."
    }

    fun params(preset: CrtPreset): CrtParams = when (preset) {
        CrtPreset.OFF -> CrtParams(0, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f, 0f, 0f)
        // Consumer TV '86: slot mask, strong bleed, gentle bloom,
        // rounded corners, slight barrel, warm white point.
        CrtPreset.CONSUMER_TV_86 -> CrtParams(
            mask = 2, scanline = 0.55f, bleed = 0.70f, curve = 0.06f,
            vignette = 0.35f, tintR = 1.03f, tintG = 0.98f, tintB = 0.92f,
            contrast = 1.0f, noise = 0.02f, banding = 0f,
        )
        // Trinitron '91: aperture grille (vertical stripes only),
        // composite dither-blending, beam-width scanlines.
        CrtPreset.TRINITRON_91 -> CrtParams(
            mask = 1, scanline = 0.50f, bleed = 0.45f, curve = 0.03f,
            vignette = 0.25f, tintR = 1.02f, tintG = 1.0f, tintB = 0.97f,
            contrast = 1.02f, noise = 0.01f, banding = 0f,
        )
        // Composite '93: the Genesis TV with softer chroma for
        // Cinepak / TruVideo FMV dither, a touch more grain.
        CrtPreset.COMPOSITE_93 -> CrtParams(
            mask = 1, scanline = 0.45f, bleed = 0.75f, curve = 0.03f,
            vignette = 0.25f, tintR = 1.02f, tintG = 1.0f, tintB = 0.97f,
            contrast = 0.98f, noise = 0.03f, banding = 0f,
        )
        // LCD: pixel grid, lower contrast, cooler backlight,
        // vertical banding — and no scanlines at all.
        CrtPreset.LCD -> CrtParams(
            mask = 3, scanline = 0f, bleed = 0.15f, curve = 0f,
            vignette = 0.10f, tintR = 0.96f, tintG = 0.99f, tintB = 1.05f,
            contrast = 0.85f, noise = 0f, banding = 0.04f,
        )
    }
}

/**
 * The AGSL shader. One program, per-preset uniforms: the mask,
 * the bleed and the scanlines are parameters, not separate
 * shaders. `compositor` is the view's own rendering (bound by
 * RenderEffect.createRuntimeShaderEffect); `uSize` is the view
 * size in pixels and `uLinePx` the height of one emulated line
 * in screen pixels (the integer scale factor), so the mask and
 * the scanlines are calculated at native scale and cannot
 * shimmer when the window resizes.
 */
object CrtShaderSource {
    const val SOURCE = """
        uniform shader compositor;
        uniform vec2 uSize;
        uniform float uLinePx;
        uniform float uMask;
        uniform float uScanline;
        uniform float uBleed;
        uniform float uCurve;
        uniform float uVignette;
        uniform vec3 uTint;
        uniform float uContrast;
        uniform float uNoise;
        uniform float uBanding;

        float hash(vec2 p) {
            return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
        }

        vec4 main(vec2 p) {
            vec2 uv = p / uSize;
            vec2 cc = uv - 0.5;
            float r2 = dot(cc, cc);
            // Barrel: straight lines bow outwards, corners pull in.
            // Outside the frame samples black (rounded-tube feel).
            vec2 duv = uv + cc * r2 * uCurve;
            if (duv.x < 0.0 || duv.x > 1.0 || duv.y < 0.0 || duv.y > 1.0) {
                return vec4(0.0, 0.0, 0.0, 1.0);
            }
            vec2 sp = duv * uSize;
            vec3 c = compositor.eval(sp).rgb;
            // Chroma bleed (signal before cosmetics): luma stays
            // sharp, chroma is the average of the neighbours — the
            // composite smear that blends SMS checkerboard dither.
            vec3 cl = compositor.eval(sp - vec2(1.5, 0.0)).rgb;
            vec3 cr = compositor.eval(sp + vec2(1.5, 0.0)).rgb;
            float luma = dot(c, vec3(0.299, 0.587, 0.114));
            vec3 chroma = (cl + cr) * 0.5;
            float chromaLuma = dot(chroma, vec3(0.299, 0.587, 0.114));
            vec3 bled = vec3(luma) + (chroma - vec3(chromaLuma));
            vec3 col = mix(c, bled, uBleed);
            // Brightness-dependent scanlines: bright pixels bloom
            // and fill the line, dark pixels stay thin. The period
            // is one emulated line in screen pixels.
            float linePx = max(uLinePx, 1.0);
            float beam = 0.5 + 0.5 * sin(6.28318 * (sp.y + linePx * 0.5) / linePx);
            float beamWidth = mix(0.35, 0.85, clamp(luma, 0.0, 1.0));
            float scan = 1.0 - uScanline * (1.0 - beamWidth) * beam;
            col *= scan;
            // Phosphor mask at native scale.
            float mask = 1.0;
            if (uMask > 0.5 && uMask < 1.5) {
                // Aperture grille: vertical stripes, no horizontal lines.
                mask = 0.92 + 0.08 * cos(6.28318 * sp.x / 3.0);
            } else if (uMask > 1.5 && uMask < 2.5) {
                // Slot / dot-trio shadow mask: offset rows of dots.
                float row = floor(sp.y / linePx);
                float ox = mod(row, 2.0) * 1.5;
                mask = 0.88 + 0.12 * cos(6.28318 * (sp.x + ox) / 3.0)
                    * cos(6.28318 * sp.y / (linePx * 2.0));
            } else if (uMask > 2.5) {
                // LCD pixel grid: dark lines on both axes, plus a
                // faint subpixel shimmer down each cell.
                float gx = step(0.75, fract(sp.x / linePx));
                float gy = step(0.75, fract(sp.y / linePx));
                mask = 1.0 - 0.28 * max(gx, gy);
                mask *= 1.0 + uBanding * sin(6.28318 * sp.x / (linePx * 7.0));
            }
            col *= mask;
            // White point, contrast, vignette, grain.
            col *= uTint;
            col = (col - 0.5) * uContrast + 0.5;
            col *= 1.0 - uVignette * r2 * 1.6;
            col += (hash(p) - 0.5) * uNoise;
            return vec4(clamp(col, 0.0, 1.0), 1.0);
        }
    """
}
