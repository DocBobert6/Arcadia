# Arcadia 0.2.1 — Audio: core low-pass, Nuked FM, Butterworth

All three audio steps from the research, each behind its own
toggle in Settings → Audio. Nothing else changes: same Genesis
Plus GX v1.7.4 core (same pin and SHA-256), same Phase 2
onboarding / BIOS / box art / Settings, same v0.1.8 var_parse
bridge fix.

## What is new

- **Core low-pass filter (on by default, 40%).** The Genesis
  Plus GX one-pole low-pass (6 dB/octave) on the mixed output,
  wired up as `genesis_plus_gx_audio_filter = "low-pass"` with a
  strength slider (`genesis_plus_gx_lowpass_range`, 5–95).
  Default 40% ≈ 6.9 kHz — the measured Model 1 VA1 match.
  Higher % = duller; 60% (≈ 3.7 kHz) is genuinely muffled.
  Applies to Genesis / Mega Drive, Master System and Game Gear.
  Sega CD games always play unfiltered — CD-DA is mastered
  recorded audio, and the same filter would dull real music.
- **Nuked YM3438 FM (off by default).** The cycle-accurate FM
  chip (`genesis_plus_gx_ym2612 = "nuked (ym3438)"`) instead of
  the MAME YM2612. It was already compiled into the shipped
  core binary — this is a wire-up, not a new core. Off until it
  proves itself at full speed on the Pixel 10a; the device gate
  is your ear. It combines freely with either filter (different
  stages — Nuked is the FM emulation, the filter shapes the
  mixed output).
- **Butterworth low-pass (off by default).** A 2nd-order RBJ
  Butterworth in Arcadia's audio bridge, proved on the host
  before shipping (1 kHz passes at full level, 15 kHz cut to
  ~0.22 at a 10 kHz cutoff). It is an ALTERNATIVE to the core
  one-pole, never stacked: turning it on turns the core
  low-pass off, and vice versa. The strength slider becomes its
  cutoff (40 → 10.0 kHz).
- **One shared strength slider** (5–95) with − / + step buttons.
  It drives the core low-pass range when that filter is active,
  the Butterworth cutoff when that one is, and sits idle when
  both are off. The screen always says which filter is active.
- **Audio settings export.** Settings → Backup → Export
  settings now includes the four audio values.

Changes take effect the next time you launch a game — Settings
is not reachable while a game is running. The bridge already
signals GET_VARIABLE_UPDATE on every option change, so a live
re-apply would reach the core on the next frame; there is
simply no UI path for it mid-game yet.

## Not in this release

De-mud (GBA-specific — it would thin Genesis bass), the EQ
(the shipped core carries no EQ filter value and HAVE_EQ is
defined nowhere — it is not wired up without a runtime check
proving it live), per-channel volumes, raised preamps
(clipping risk). Preamp defaults stay balanced (FM 100,
PSG 150). CRT presets, BlastEm toggle, per-control haptics
feel, stable release keystore — all later phases.

## Unchanged behaviour

Same core, same staging, same v0.1.2 fold-in fixes, same
v0.1.6 diagnostics capture and v0.1.7 content probes, same
Phase 2 onboarding / BIOS importer / box art / Settings.
Library scan, saves and save states, overlays, pause — all as
v0.2.0. The audio path is otherwise untouched: core audio
batch → ring buffer → AudioTrack at 44,100 Hz stereo PCM
16-bit, USAGE_GAME.

## Notes

- Free and open source (GPL-3.0 frontend; Genesis Plus GX under its
  own non-commercial licence; Barlow under OFL-1.1). Unofficial —
  not affiliated with or endorsed by Sega.
- How to verify it: uninstall the old build first (fresh CI
  debug cert), then open Settings → Audio and check the three
  toggles and the slider. Launch a harsh Genesis track (Sonic 2,
  Streets of Rage 2): low-pass on at 40% vs off — the harsh top
  end should soften without muffling; slide to 60% and it should
  go plainly dull. Turn the Butterworth on (core low-pass goes
  off by itself) and compare the same track at 10 kHz. Turn
  Nuked on and check the game still runs at full speed. Launch
  a Sega CD game and confirm the music plays full and
  unfiltered either way.
