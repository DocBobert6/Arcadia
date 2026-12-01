# Arcadia

Arcadia is a free, open-source Android frontend for 2D Sega systems —
SG-1000, Master System, Game Gear, Genesis / Mega Drive, and Sega CD —
built on the Genesis Plus GX libretro core. Landscape locked,
bring your own dumps. Local-first: games, BIOS and saves never
leave the device — the only network use is box-art fetch from
the free libretro-thumbnails collection (v0.2.2, on by default,
off in Settings → Library). An Android app, like Poing.

Arcadia is unofficial and is not affiliated with or endorsed by Sega.
Sega, Genesis, Mega Drive, Master System, Game Gear, Sega CD and SG-1000
are trademarks of Sega, used here only to name the systems a user's own
games run on. There is no Sega in the name, no Sega logo, and no claim
to be an official Sega product.

## Scope — 2D Sega only

In: SG-1000, Master System / Mark III, Game Gear, Genesis / Mega Drive,
Sega CD / Mega-CD. Out for now: Saturn, Dreamcast, 32X (deferred, not
ruled out forever) — not behind flags, simply absent. No system is
added quietly.

## Platform

Android phone or Android handheld, landscape locked — library, game
view, settings and onboarding are all designed once, for landscape.
No portrait mode, ever. Free forever: no paid tier, no ads, no account,
no store.

## Cores

- Genesis Plus GX is the v1 engine for all five systems — one proven,
  highly accurate core, so v1 does not wait on five separate integrations.
  SMS FM (YM2413) option preserved. Sega CD: Model 1/2 + CDX behaviour,
  Redbook audio, .cue/.bin/.chd.
- BlastEm (Phase 3): toggleable On/Off for Genesis only
  (Settings → Cores → BlastEm for Genesis, default Off — Genesis Plus GX
  stays the default). Toggle On: BlastEm appears as a per-game core choice,
  remembered per game. Toggle Off: it is hidden and every Genesis game uses
  Genesis Plus GX. Keep both cores vs. choose one is decided later, after
  real use. BlastEm is never extended to Sega CD in v1. See docs/BLASTEM.md.

## What Arcadia does

- Library: SAF games-folder scan, grouped by system with counts,
  horizontal shelves in landscape. Fully usable with zero box art.
- Game view: integer scaling, 4:3 pillarboxed in the landscape frame,
  pause via device back, save states, SRAM / CD backup-RAM persistence.
- BIOS import — in onboarding AND in Settings, same screen, same code
  (Phase 2; a minimal picker ships in Phase 1 so Sega CD is testable).
  Only Sega CD truly needs one; everything else plays without.
- Box art (Phase 2): local first, network optional and opt-in later.
  Library first, art second — a missing cover never blocks a launch.
- CRT shaders (Phase 3): optional, per-console, OFF by default. Sharp
  integer-scaled pixels are the reference image. Game Gear gets an LCD
  simulation, not a CRT preset.
- Per-console touch overlays (Phase 3): each console's own controller —
  Master System 1/2, Game Gear 1/2 + Start, Genesis 3- and 6-button.
- Haptics (Phase 3, plan in docs/HAPTICS-PLAN.md): per CONTROL, not per
  console — every control on every console gets its own distinct haptic
  from the tick / click / snap / crisp / thud / vibrate palette, and
  release fires that control's own lighter release tick (~0.30× its
  press), never silent, never repeating the press effect. Verified by
  feel on device, per control and per console.
- Theme (Phase 2): Light / Dark / System. Dark means true OLED black
  (#000000 backgrounds).

## Licensing

- Arcadia frontend: GPL-3.0-only (LICENSE).
- Genesis Plus GX: custom non-commercial licence
  (core/LICENSE-genesis-plus-gx.txt). Arcadia is distributed free of
  charge only — no paid version, no paid unlock, no ads. See
  THIRD_PARTY_NOTICES.md.
- BlastEm: GPL-3.0-or-later (Phase 3).

## No ROMs, no BIOS

Arcadia ships no games, BIOS files, or keys, and downloads none. Users
supply dumps of games they own, and import their own BIOS in onboarding
or Settings.

## Status — Phase 0 + 1 (v0.1.2, shipped)

v0.1.2 fixes the one failure v0.1.1 did not: games still would not
launch on Robert's phone. v0.1.1 had fixed extractNativeLibs and
the absolute-path dlopen, but the core file itself was
genesis_plus_gx_libretro_android.so — no "lib" filename prefix —
and AOSP's NativeLibrariesIterator only extracts an APK .so entry
whose filename starts with "lib", so the installer skipped it on
clean install and update alike and even the absolute-path dlopen
found nothing. The core is now renamed
libgenesis_plus_gx_libretro_android.so everywhere (same bytes, same
SHA-256 pin), and CI now fails the build if any .so under lib/
lacks the "lib" prefix. The launcher icon is also fixed: the A was
slightly too zoomed in, so it is now scaled inside the adaptive-icon
safe zone (260 px in the 432 px foreground) with proper padding.

- Public repo, GPL-3.0-only frontend.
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

## Planned (not shipped yet)

- Phase 2: onboarding (all 6 steps), full BIOS importer in onboarding +
  Settings, local box art, light + OLED dark themes.
- Phase 3: per-console overlays + per-control haptics, CRT/LCD presets,
  BlastEm behind its On/Off toggle, opt-in online art lookup (if approved).
- Phase 4: notices audit, CI release, verified APK.

## Build

CI builds the debug APK on every push to main (see .github/workflows/android.yml):
pinned-core verification (SHA-256 + ARM64 + retro_* exports), JNI bridge
build, unit tests including the Robolectric startup gate, 255-register dex
guard, manifest-to-dex verification, landscape-lock check, and the v0.1.1
core-load gates (extractNativeLibs=true, core in APK under a
lib-prefixed name, no unprefixed .so under lib/, absolute-path dlopen
in the bridge binary; the instrumented CoreLoadTest runs on an arm64 device). Tags v* get a
GitHub release with the APK attached by the release job.

Local Gradle builds are not supported in the sandbox used to develop this
(Java TCP is denied there); CI is the build route.
