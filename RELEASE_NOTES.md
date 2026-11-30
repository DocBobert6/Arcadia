# Arcadia 0.1.2 — core actually launches now + icon fix

Fixes the one failure v0.1.1 did not: on Robert's Pixel 10a, games
still would not launch — the v0.1.1 absolute-path dlopen was tried
and the file was still not there, on a clean install ("I uninstalled
old first"). No UI redesign in this release — that work is separate,
in the plan/mockup (Phase 1.5).

## Fixed

- **Games now launch.** v0.1.1 fixed `extractNativeLibs` and the
  absolute-path dlopen, but the core file itself was
  `genesis_plus_gx_libretro_android.so` — no "lib" filename prefix.
  AOSP's NativeLibrariesIterator only extracts an APK entry if it
  ends `.so` AND its filename starts with "lib", so the installer
  skipped the core on clean install and update alike, and even the
  absolute-path dlopen under `nativeLibraryDir` found nothing.
  The core is now renamed `libgenesis_plus_gx_libretro_android.so`
  everywhere it matters — in `core/`, in the bridge dlopen path,
  in `core/CORE-PIN.md` and the CI gates — same bytes, same SHA-256
  pin. `extractNativeLibs=true` is kept. A permanent CI gate now
  fails the build if any `.so` under `lib/` in the APK lacks the
  "lib" prefix, so this can never ship again.
- **Launcher icon no longer zoomed in.** The A occupied 338x333 px
  of the 432x432 foreground (78% wide) — outside the adaptive-icon
  safe zone (61%, ~264 px) — so it looked cropped in the launcher
  and install dialog. It is now scaled to 260 px inside the safe
  zone with proper padding, verified from a rendered icon, and the
  legacy launcher sizes are regenerated from the corrected
  foreground.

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
