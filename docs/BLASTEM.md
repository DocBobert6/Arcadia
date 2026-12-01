# BlastEm — Phase 3 option, bundled since v0.3.0

## Status

- Android arm64 build confirmed live on the libretro buildbot
  (2026-11-30): `blastem_libretro_android.so.zip` in the nightly
  android arm64-v8a listing, built 2026-11-30 08:28.
- Bundled since v0.3.0 (nightly 2026-12-01, SHA-256 in
  core/CORE-PIN.md): `core/libblastem_libretro_android.so`,
  Genesis-only accuracy option, Phase 3, behind an On/Off toggle:
  Settings → Cores → BlastEm for Genesis: On / Off. Default Off —
  Genesis Plus GX stays the default for compatibility and speed.
- Toggle On: BlastEm appears as a per-game core choice (Game → Core:
  Genesis Plus GX / BlastEm), labelled as the accuracy option,
  remembered per game. Toggle Off: BlastEm is hidden and every
  Genesis game uses Genesis Plus GX; a game set to BlastEm falls
  back to Genesis Plus GX while the toggle is off and picks its
  choice back up if the toggle returns.
- Keep both cores vs. choose one: decided later, after real use.
  No code is written that assumes either outcome.
- GPGX-only fallback: if BlastEm fails on a device, the toggle greys
  out with a plain reason ("Not available on this device / build")
  rather than crashing or disappearing. The fallback is for a
  device-gate failure (Pixel 10a performance/accuracy check in
  Phase 3), not a build failure — the build question is answered.

## Never extend BlastEm to Sega CD in v1

BlastEm 1.0.0's Sega CD / 32X support is new and the libretro core's
CD/32X coverage is partial (substantially broken audio noted by the
maintainer). Genesis Plus GX stays the Sega CD engine.

## Licence

BlastEm is GPL-3.0-or-later. Its source (and any modification) must
be available under GPL-3.0+; satisfied by linking the upstream source
and publishing any Arcadia-side changes in the repo.
