# Arcadia 0.1.1 — device-proven fixes

Fixes three failures Robert found on his Pixel 10a in v0.1.0-phase1.
No UI redesign in this release — the UI is unchanged; that work is
separate, in the plan/mockup.

## Fixed

- **Games now launch.** v0.1.0-phase1 failed every launch with
  `Core failed to start: dlopen failed: library
  "libgenesis_plus_gx_libretro_android.so" not found`, even though
  the core was in the APK. Root cause: the built manifest had
  `android:extractNativeLibs=false` (the AGP default — it was set
  nowhere in source), so the .so was never extracted at install,
  and the bridge dlopened a bare file name the Android linker never
  searches for inside the APK. Fixed both ways: the manifest now
  sets `extractNativeLibs="true"`, and the bridge dlopens the core
  by absolute path under the app's native library directory (bare
  name kept only as a fallback), with every path tried reported in
  the error message. A permanent CI gate now proves the .so loads:
  manifest check + core present in the APK + the bridge binary
  containing the absolute-path dlopen, plus an instrumented load
  test to run on an arm64 device.
- **Zipped games play without unzipping.** `.zip` files are now
  scanned: each inner game file is listed as its own game, and on
  launch the member is extracted on demand into the staging dir
  (a `.cue` inside a zip pulls its referenced files from the same
  zip). Unsafe entry names and entries over 512 MB are skipped.
- **Games in subfolders are found.** The scan no longer stops at
  depth 4 — it walks to depth 16 with cycle protection — and entry
  ids now come from the relative path, so same-name games in
  different subfolders no longer collide. Settings now shows a scan
  diagnostic (folders visited, files seen, zips, games found).

## Not in this release

Onboarding, full BIOS importer, box art, themes, per-console
overlays, haptics, CRT shaders, BlastEm toggle, UI redesign.
Saturn, Dreamcast and 32X are out.

## Notes

- Free and open source (GPL-3.0 frontend; Genesis Plus GX under its
  non-commercial licence — free distribution only). No games, BIOS files
  or keys are shipped; bring your own dumps.
- Debug-signed APK (CI debug key). Uninstall any previous Arcadia debug
  build first if the signature differs.
- Arcadia is unofficial and is not affiliated with or endorsed by Sega.
