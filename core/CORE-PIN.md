# Genesis Plus GX — pinned prebuilt core

Phase 1 does NOT build the core from source. Arcadia vendors the
pinned prebuilt .so from the libretro buildbot and verifies it in CI.

- Source URL (buildbot nightly listing):
  https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/
- Zip downloaded 2026-11-30:
  genesis_plus_gx_libretro_android.so.zip
  - size: 1,134,059 bytes
  - SHA-256: 6c4f495482af0c8d79d46d93625f9c8a9d9d49caf4fa803f9ea1213a8fdda4a2
- Core .so in this repo (core/libgenesis_plus_gx_libretro_android.so):
  - Renamed 2026-11-30 (v0.1.2) with a "lib" prefix: AOSP's
    NativeLibrariesIterator only extracts an APK .so entry whose
    filename starts with "lib", so the unprefixed name was skipped
    at install and dlopen failed on device even with
    extractNativeLibs=true. Content/SHA unchanged by the rename.
  - size: 11,071,592 bytes
  - SHA-256: 20723c106d23177dc38f69b1415021ed7acec0ac54927dca3cbb0e20937692e1
  - `file`: ELF 64-bit LSB shared object, ARM aarch64, stripped
  - Upstream version: v1.7.4 (retro_get_system_info)
  - Valid extensions: m3u|mdx|md|smd|gen|bin|cue|iso|chd|bms|sms|gg|sg|68k|sgd
  - need_fullpath: true (this is why Arcadia stages games to a real
    path on launch — see GameStaging.kt)
  - Dynamic deps: libc.so, libm.so, libdl.so only
  - All retro_* exports present (verified with nm -D)

## Why vendored instead of downloaded in CI

The buildbot "latest" listing is a moving target: it is rebuilt
nightly, so a SHA-256 pin against it would break CI on the next
rebuild. Vendoring the .so makes the pin real and CI hermetic — CI
verifies the vendored file's SHA-256 against the value above, its
ARM64 arch, and its retro_* exports. To update the core, download
the new nightly, verify it the same way, replace this file, and
update the SHA-256 here and in CoreOptions.kt in the same commit.

## Licence

Custom non-commercial licence, full text in
core/LICENSE-genesis-plus-gx.txt. Arcadia distributes free of charge
only — see THIRD_PARTY_NOTICES.md.
