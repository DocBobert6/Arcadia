# Arcadia

Arcadia is a free, open-source Android frontend for 2D Sega systems —
SG-1000, Master System, Game Gear, Genesis / Mega Drive, and Sega CD —
built on the Genesis Plus GX libretro core. Landscape locked, offline-first,
bring your own dumps.

Arcadia is unofficial and is not affiliated with or endorsed by Sega.
Sega, Genesis, Mega Drive, Master System, Game Gear, Sega CD and SG-1000
are trademarks of Sega, used here only to name the systems a user's own
games run on.

## Status — Phase 0 + 1 (v0.1.0-phase1)

- Public repo, GPL-3.0-only frontend (see LICENSE).
- Boot screen (just ARCADIA on black), app icon (just the A), landscape shell.
- Genesis Plus GX core (pinned prebuilt, see core/CORE-PIN.md) with a fresh
  JNI bridge — all five systems playable end-to-end.
- SAF games-folder scan, library grouped by system with counts, title
  placeholders (no box art in Phase 1 — the library is fully usable with
  zero art), horizontal shelves in landscape.
- Launch into game view (integer scaling, 4:3 pillarboxed in the landscape
  frame), pause via device back, save/load states, SRAM / Sega CD backup-RAM
  persistence per game.
- Minimal Settings BIOS file picker (pick file → store in app-private
  storage → status shown). The full validated importer with a per-system
  status list is Phase 2.

## Not in v1 yet

Onboarding, full BIOS importer, box art, themes, per-console overlays,
haptics (plan in docs/HAPTICS-PLAN.md), CRT shaders, BlastEm toggle
(docs/BLASTEM.md). Saturn, Dreamcast and 32X are out — not behind flags,
simply absent.

## Licensing

- Arcadia frontend: GPL-3.0-only (LICENSE).
- Genesis Plus GX: custom non-commercial licence (core/LICENSE-genesis-plus-gx.txt).
  Arcadia is distributed free of charge only — no paid version, no paid
  unlock, no ads. See THIRD_PARTY_NOTICES.md.

## Build

CI builds the debug APK on every push to main (see .github/workflows/android.yml):
pinned-core verification (SHA-256 + ARM64 + retro_* exports), JNI bridge
build, unit tests including the Robolectric startup gate, 255-register dex
guard, manifest-to-dex verification, landscape-lock check. Tags v* get a
GitHub release with the APK attached by the release job.

Local Gradle builds are not supported in the sandbox used to develop this
(Java TCP is denied there); CI is the build route.

## No ROMs, no BIOS

Arcadia ships no games, BIOS files, or keys, and downloads none. Users
supply dumps of games they own, and import their own BIOS in Settings.
