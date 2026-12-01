# Arcadia 0.2.0 — Phase 2: onboarding, BIOS importer, box art, Settings

Phase 2 is the full front door: a proper 6-step first-run
onboarding, the validated BIOS importer (in onboarding and in
Settings, same code), local-first box art, and the full Settings
pages — all in ArcadiaUI / Velocity Blue.

## What is new

- **Onboarding (6 steps, landscape).** Welcome (the approved
  ARCADIA wordmark + the honest line: free and open source,
  unofficial, no games or BIOS included — you add your own
  dumps) → Games folder (SAF picker, scan, count per system,
  skippable) → BIOS import (live status, skippable) → Box art
  (covers folder / generated / both) → Display & theme (Light /
  Dark OLED true #000000 / System, CRT shown Off, integer
  scaling on) → Controls (gamepad / touch / both, haptics on).
  Finish drops into the library with the first shelf built.
  Interrupt-safe: closing mid-flow resumes at the first
  unfinished step. Settings → Help → Run setup again replays
  the whole flow without wiping library, BIOS, saves, or
  settings.
- **BIOS importer, like Poing.** File picker → Arcadia
  identifies the file by name (bios_CD_U/E/J.bin, bios_MD.bin,
  bios_SMS.bin, bios_GG.bin, bios_SG.bin), validates it (Sega CD
  BIOS must be exactly 128 KiB; optional boot BIOS by size
  range; blank files rejected), copies it into Arcadia's private
  BIOS store, and marks that system Ready. A wrong or corrupt
  file is rejected with the reason, never silently accepted. A
  picked .zip is opened and every recognised BIOS member inside
  it is imported, the rest ignored. The per-system status list
  (system, region, file name, size, SHA-256, status) is always
  visible; re-import replaces, Remove deletes. Launching a Sega
  CD game with no matching BIOS opens the importer directly
  instead of failing with an error code. No BIOS files ship and
  none are downloaded.
- **Box art, local-first.** The library is fully browsable and
  playable with zero art; covers fill in asynchronously and a
  missing cover never blocks a launch. Matching is offline from
  your own covers folder (PNG / JPG / WEBP) in order: exact CRC
  → exact file name → cleaned title. No match → a generated
  title cover in the system's shelf style — no blank boxes, no
  broken-image icons, no reused art. The match source is shown
  on the game page, and a wrong match can be fixed per game
  (Choose image / Remove). Matched art is copied once into a
  capped 64 MiB cache, so removing the covers folder later
  doesn't strip the library; Settings → Library → Clear art
  cache empties it and says what it freed.
- **Full Settings pages.** Appearance (theme, integer scaling,
  CRT Off), Library (games folder, covers folder, art source,
  Clear art cache), BIOS (the importer), Controls (primary
  input, overlay note, haptics master toggle), Cores (Genesis
  Plus GX info), Backup (what is kept, export settings),
  About (licences, trademark line, version), Diagnostics and
  Developer (scan report, diagnostics capture), Help (Run setup
  again). Every screen reachable, no dead ends.

## Decisions and divergences from the plan

- **No known-good BIOS checksum list is shipped.** Sega CD
  BIOS dumps exist in more than one legitimate revision, so a
  hard-coded hash would reject real dumps of the user's own
  hardware. Validation is name + exact size (128 KiB for Sega
  CD) + blank-content check, and the SHA-256 of every imported
  file is recorded in the status list.
- **Dark theme** applies to the library, game page, onboarding
  and Settings (true #000000 backgrounds); the cartridge tiles
  and game view were already dark.
- **Integer scaling** is a real setting now: on (default) the
  game view uses the largest whole-number scale that fits;
  off it fits the frame fractionally. The game view already
  scaled by integers — the setting wires the choice through.

## Unchanged behaviour

- Same Genesis Plus GX v1.7.4 core (same pin and SHA-256), same
  var_parse bridge fix from v0.1.8 (device-proven: Sonic 2
  plays), same staging, same v0.1.2 fold-in fixes, same v0.1.6
  diagnostics capture and v0.1.7 content probes. Library scan,
  saves and save states, overlays, pause — all as v0.1.8.

## Not in this release

CRT presets, BlastEm toggle, per-control haptics feel, audio
filter / DSP work, stable release keystore — all later phases.
No online box-art lookup. No Saturn / Dreamcast / 32X, no
portrait mode, no shipped or downloaded games or BIOS, no
accounts, no ads, no INTERNET permission.

## Notes

- Free and open source (GPL-3.0 frontend; Genesis Plus GX under its
  own non-commercial licence; Barlow under OFL-1.1). Unofficial —
  not affiliated with or endorsed by Sega.
- How to verify it: uninstall the old build first (fresh CI
  debug cert), then walk the fresh-install onboarding step by
  step, import a BIOS in onboarding and in Settings, launch a
  Sega CD game with no BIOS and check the importer opens,
  point a covers folder at the library and check covers fill in
  (and generated covers where there is no match), and open each
  Settings page.
