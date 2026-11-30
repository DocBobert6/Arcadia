# Arcadia 0.1.0-phase1 — Phase 0 + Phase 1

First playable Arcadia: the shell and the core, end to end.

## New in this release

- Boot screen: just ARCADIA, full wordmark on black. App icon: just the A.
- Landscape-locked shell; library, game view and settings all landscape.
- Genesis Plus GX v1.7.4 (pinned prebuilt, libretro buildbot 2026-11-30)
  with a fresh JNI bridge — SG-1000, Master System, Game Gear, Genesis
  and Sega CD all playable.
- SAF games-folder scan: games grouped by system with counts, horizontal
  shelves in landscape, title placeholders (no box art in Phase 1).
- Game view: integer scaling, 4:3 pillarboxed in the landscape frame.
  Touch overlay: D-pad + the console's action buttons + Start. Pause
  via device back, with save/load state.
- Saves: save states (slot 0) plus SRAM / Sega CD backup-RAM persistence
  per game, stored in Arcadia's private folder.
- Minimal Settings BIOS picker (Sega CD BIOS per region). Full validated
  importer with a per-system status list is Phase 2.

## Not in this release

Onboarding, full BIOS importer, box art, themes, per-console overlays,
haptics, CRT shaders, BlastEm toggle. Saturn, Dreamcast and 32X are out.

## Notes

- Free and open source (GPL-3.0 frontend; Genesis Plus GX under its
  non-commercial licence — free distribution only). No games, BIOS files
  or keys are shipped; bring your own dumps.
- Debug-signed APK (CI debug key). Uninstall any previous Arcadia debug
  build first if the signature differs.
- Arcadia is unofficial and is not affiliated with or endorsed by Sega.
