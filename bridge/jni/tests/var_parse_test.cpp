// Host-side test for var_parse.h — the v0.1.8 SET_VARIABLES fix.
//
// Compiled with the system C++ compiler in CI (pure C++, no JNI
// or Android headers):
//   g++ -std=c++17 -Wall -Wextra -I bridge/jni bridge/jni/tests/var_parse_test.cpp -o /tmp/var_parse_test
//
// DISCRIMINATION: every case below FAILS against the v0.1.7
// parsing (which returned the text BEFORE the ';' — the
// description) and passes against the fixed parsing (first
// option AFTER the ';').
//
// The specs are the exact v1 strings the Genesis Plus GX v1.7.4
// core builds for these options ("<description>; <default>|..."
// with the default first — see var_parse.h), taken from the
// upstream option definitions (libretro_core_options.h) and the
// NULL-branch defaults in check_variables (libretro.c). For the
// numeric options the tail after the first '|' is abbreviated —
// the parse only ever reads up to the first '|', so the tail
// cannot affect the result.
#include "../var_parse.h"

#include <cstdio>
#include <string>

namespace {

int failures = 0;

void check(const char* spec, const char* expected) {
    std::string got = var_default_from_spec(spec);
    if (got != expected) {
        std::printf("FAIL: spec [%s] -> got [%s], want [%s]\n",
                    spec, got.c_str(), expected);
        failures++;
    }
}

}  // namespace

int main() {
    // Options Arcadia does NOT override: these are the ones the
    // v0.1.7 parser answered with their description label.
    //
    // The three fatal ones (see var_parse.h):
    // force_dtack "System Lock-Ups" -> 68K halts on a locked access
    check("System Lock-Ups; enabled|disabled", "enabled");
    // fm/psg preamp: atoi("FM Preamp Level") = 0 -> total silence
    check("FM Preamp Level; 100", "100");
    check("PSG Preamp Level; 150", "150");
    // overclock: atoi("CPU Speed") = 0 -> divide by zero at frame 100
    check("CPU Speed; 100|125", "100");
    // Same atoi() fate: volumes / EQ / low-pass, all read as 0.
    check("CD-DA Volume; 100", "100");
    check("PCM Volume; 100", "100");
    check("Low-Pass Filter %; 60", "60");
    check("EQ Low; 100", "100");
    check("EQ Mid; 100", "100");
    check("EQ High; 100", "100");
    // addr_error: label is not "enabled" -> address errors off.
    check("68K Address Error; enabled|disabled", "enabled");

    // Options Arcadia DOES override (sanity: the parser must agree
    // with the values GameSession sets explicitly).
    check("System Hardware; auto|sg-1000|sg-1000 II|sg-1000 II + ram ext.|mark-III|master system|master system II|game gear|mega drive / genesis",
          "auto");
    check("System Region; auto|ntsc-u|pal|ntsc-j", "auto");
    check("Force VDP Mode; auto|60hz|50hz", "auto");
    check("System Boot ROM; disabled|enabled", "disabled");
    check("CD add-on (MD mode) (Requires Restart); auto|sega/mega cd|megasd|none",
          "auto");
    check("Master System FM (YM2413); enabled|disabled", "enabled");
    check("Sound Output; stereo|mono", "stereo");

    // Shape edge cases: no space after ';', spaces around the
    // default, a single value with no '|', and specs with no ';'
    // (no knowable default -> "").
    check("System Lock-Ups;enabled|disabled", "enabled");
    check("System Boot ROM;  disabled  |enabled", "disabled");
    check("CPU Speed; 100", "100");
    check("System Lock-Ups", "");
    check("", "");

    if (failures != 0) {
        std::printf("%d check(s) FAILED\n", failures);
        return 1;
    }
    std::printf("var_parse: all checks passed\n");
    return 0;
}
