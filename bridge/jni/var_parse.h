// Arcadia — parsing libretro v1 core-option specs.
//
// The core registers its options with the frontend via
// RETRO_ENVIRONMENT_SET_VARIABLES. The value strings have the form
//     "<description>; <default>|<alternative>|..."
// i.e. a human-readable description, then "; ", then the DEFAULT
// value FIRST, then the remaining values separated by '|'. That is
// what the core's own helper builds (libretro_set_core_options in
// the core's libretro_core_options.h: it copies the description,
// appends "; ", then "Default value goes first", then the rest).
// The libretro API documents the same layout: the first value
// after the semicolon is the default.
//
// v0.1.7 got this backwards: bridge.cpp stored the text BEFORE
// the ';' (the description, e.g. "System Lock-Ups") as the
// default. GET_VARIABLE then answered every option Arcadia did
// not explicitly override with its description label, and the
// core read nonsense for ~38 options. Three of them were fatal
// on device (Genesis Plus GX v1.7.4, verified against the
// upstream source at libretro/Genesis-Plus-GX, master):
//   - genesis_plus_gx_force_dtack: the core takes "enabled" to
//     mean "force DTACK, never halt on an illegal access"
//     (config.force_dtack = 1). "System Lock-Ups" is not
//     "enabled", so force_dtack became 0: every locked or
//     illegal access now halts the 68K for good
//     (m68k_pulse_halt, core/mem68k.c). Arcadia also sets
//     genesis_plus_gx_bios = "enabled", which locks the VDP at
//     hard reset until the game writes "SEGA" to $A14000
//     (core/genesis.c, gen_reset) — a loaded gun together.
//   - genesis_plus_gx_fm_preamp / genesis_plus_gx_psg_preamp:
//     the core does atoi() on the value. atoi("FM Preamp Level")
//     is 0, so every FM sample is multiplied by 0
//     (core/sound/sound.c: l = (*ptr++ * preamp) / 100) and the
//     PSG preamp is 0 too — total silence whatever the machine
//     does. Same atoi() fate for CD-DA/PCM volumes, the low-pass
//     range and the EQ bands (all 0).
//   - genesis_plus_gx_overclock: atoi("CPU Speed") is 0, so at
//     frame 100 update_overclock() computes
//     (100 << 20) / config.overclock — a divide by zero, which
//     on ARM yields cycle_ratio 0 and wedges the CPU loop.
//     (The v0.1.7 probe stopped at frame 99 because Robert
//     paused there — one frame short of this second bomb.)
// The v0.1.7 probe is consistent with all of it: 99 new 320x224
// frames (the game DID run its VDP init — power-on defaults are
// 256x192, so 320x224 means the VDP registers were programmed),
// all-zero pixels and all-zero audio after it.
//
// The fix is this function: the default is the FIRST option
// AFTER the ';', trimmed of surrounding spaces/tabs. A spec
// with no ';' carries no knowable default, so it yields "" and
// the caller must store NO default for that key — GET_VARIABLE
// then answers false, and the core takes its NULL-safe branch
// (which for every option above IS the true default), instead
// of a bogus string.
//
// Pure C++ (no JNI, no Android headers) so the host compiler can
// test it: bridge/jni/tests/var_parse_test.cpp, run in CI.
#pragma once

#include <string>

inline std::string var_default_from_spec(const std::string& spec) {
    size_t semi = spec.find(';');
    if (semi == std::string::npos) return "";
    size_t start = semi + 1;
    size_t pipe = spec.find('|', start);
    size_t end = (pipe == std::string::npos) ? spec.size() : pipe;
    while (start < end && (spec[start] == ' ' || spec[start] == '\t')) start++;
    while (end > start && (spec[end - 1] == ' ' || spec[end - 1] == '\t')) end--;
    return spec.substr(start, end - start);
}
