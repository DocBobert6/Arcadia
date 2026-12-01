# Arcadia 0.1.8 — Black-screen / no-audio fix (Branch A)

The v0.1.7 content probe pinned it: 99 new 320x224 frames at
~60 fps, every probed frame all-zero pixels, every audio batch
all-zero samples — while the view drew 100 times and the
AudioTrack played. The emulated machine never booted. This build
fixes the cause.

## Root cause

The JNI bridge mis-parsed the core's option registrations. A
libretro v1 option spec reads `"<description>;
<default>|<alternative>|..."` — the default is the FIRST value
AFTER the semicolon. The bridge took the text BEFORE the
semicolon (the human-readable description) as the default, so
every core option Arcadia did not explicitly override was
answered with its description label, and the core ran on
nonsense for ~38 options. Three of them were fatal (verified
against the Genesis Plus GX v1.7.4 upstream source):

- **CPU halt — `genesis_plus_gx_force_dtack`.** The core takes
  `"enabled"` to mean "force DTACK, never halt on an illegal
  access". The bridge answered `"System Lock-Ups"`, so
  force_dtack became 0: any locked or illegal access now halts
  the 68K permanently. Arcadia also sets
  `genesis_plus_gx_bios = "enabled"`, which locks the VDP at
  hard reset until the game writes `"SEGA"` to $A14000 — a
  loaded gun together. (The missing BIOS file itself is NOT the
  cause: with no `bios_MD.bin` present the core simply skips
  the boot ROM and the game boots directly. The BIOS option
  stays `"enabled"`.)
- **Silence — `genesis_plus_gx_fm_preamp` /
  `genesis_plus_gx_psg_preamp`.** The core does `atoi()` on the
  value; `atoi("FM Preamp Level")` is 0, so every FM sample is
  multiplied by 0 and the PSG preamp is 0 too. Same fate for
  CD-DA/PCM volumes, the low-pass range and the EQ bands.
- **Latent wedge — `genesis_plus_gx_overclock`.**
  `atoi("CPU Speed")` is 0, so at frame 100
  `update_overclock()` computes `(100 << 20) / 0`. The v0.1.7
  probe stopped at frame 99 because the capture was paused
  there — one frame short of this second bomb.

One more piece of the evidence fits: the probe's 320x224 (not
the power-on default 256x192) proves the game DID run its VDP
register init before stalling — the machine got partway through
boot and then stopped, exactly as a halted CPU would.

## Fix

`bridge/jni/bridge.cpp` now parses the default as the first
option after the `';'` (new pure-C++ helper
`bridge/jni/var_parse.h`; a spec with no `';'` stores no
default, so the core takes its NULL-safe branch, which IS the
true default). All 44 core options now read their real
defaults; Arcadia's six explicit overrides are unchanged
(including `genesis_plus_gx_bios = "enabled"` and the SMS FM
preservation). The content probes from v0.1.7 stay in the
build, untouched — they are the proof for this fix.

## Proof

- New host-side discrimination test
  (`bridge/jni/tests/var_parse_test.cpp`, run in CI): every
  case fails against the v0.1.7 parsing and passes against the
  fixed one — including the three fatal options above.
- CI cannot run the arm64 core (x86_64 runners), so the
  device proof is still owed: one fresh diagnostics capture on
  Sonic 2 must now show NON-zero pixel mean/max and NON-zero
  audio batches. If it does, the fix is proven; if it does
  not, the probe says so plainly and the investigation
  re-opens from the new capture.

## Unchanged behaviour

- Same Genesis Plus GX v1.7.4 core (same pin and SHA-256),
  same staging, same Velocity Blue UI, same v0.1.2 fold-in
  fixes, same v0.1.6 diagnostics capture and v0.1.7 content
  probes. Library scan, saves and save states, BIOS store,
  overlays, pause — all as v0.1.7.

## Not in this release

Onboarding, full BIOS importer, box art, themes, per-console
overlays, haptics, CRT shaders, BlastEm toggle, UI polish
beyond this fix. Saturn, Dreamcast and 32X are out.

## Notes

- Free and open source (GPL-3.0 frontend; Genesis Plus GX under its
  own non-commercial licence; Barlow under OFL-1.1). Unofficial —
  not affiliated with or endorsed by Sega.
- How to verify it: uninstall the old build first (fresh CI
  debug cert), start a diagnostics capture BEFORE tapping
  Play, play Sonic 2 until the picture shows, pause, "Stop &
  export report". The report header should now read non-zero
  Pixel stats and non-zero Audio batches — and, more plainly,
  the game should be visible and audible.
