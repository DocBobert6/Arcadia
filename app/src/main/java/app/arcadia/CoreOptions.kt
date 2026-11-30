package app.arcadia

/**
 * Genesis Plus GX core options Arcadia sets. Keys verified against the
 * upstream libretro.c (v1.7.4). Unknown keys are ignored by the core,
 * so this list stays deliberately small — only options whose keys and
 * values were confirmed in the upstream source.
 *
 * SMS FM (YM2413) is preserved: genesis_plus_gx_ym2413 = enabled.
 */
object CoreOptions {

    val DEFAULTS: Map<String, String> = linkedMapOf(
        "genesis_plus_gx_system_hw" to "auto",
        "genesis_plus_gx_region_detect" to "auto",
        "genesis_plus_gx_vdp_mode" to "auto",
        "genesis_plus_gx_bios" to "enabled",
        "genesis_plus_gx_add_on" to "auto",
        "genesis_plus_gx_ym2413" to "enabled",
    )

    /** The pinned core this build ships, for the About screen. */
    const val CORE_NAME = "Genesis Plus GX"
    const val CORE_VERSION = "v1.7.4"
    const val CORE_PIN = "libretro buildbot nightly android arm64-v8a, 2026-11-30"
    const val CORE_SO_SHA256 = "20723c106d23177dc38f69b1415021ed7acec0ac54927dca3cbb0e20937692e1"
}
