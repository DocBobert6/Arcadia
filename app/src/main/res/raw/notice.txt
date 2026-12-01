# Third-party notices — Arcadia

Arcadia's own code (UI, library, onboarding, importer, shader glue,
overlays, JNI bridge) is GPL-3.0-only — see LICENSE at the repo root.
The bundled core below stays under its own licence, reproduced here
and in the app under Settings → About → Licences. This file must
stay byte-identical to app/src/main/res/raw/notice.txt (CI checks).

## Genesis Plus GX — libretro core (bundled .so)

- Source: https://github.com/ekeeke/Genesis-Plus-GX
- Version: v1.7.4, prebuilt by the libretro buildbot (nightly,
  android arm64-v8a, 2026-11-30). Bundled binary:
  libgenesis_plus_gx_libretro_android.so — see core/CORE-PIN.md for
  the pinned SHA-256.
- Licence: custom non-commercial licence — full text in
  core/LICENSE-genesis-plus-gx.txt. Summary of its conditions:
  redistributions may not be sold, nor used in a commercial product
  or activity; modified redistributions must include the complete
  source code; redistributions must reproduce the copyright notice,
  the list of conditions and the disclaimer. Arcadia is distributed
  free of charge, with no paid version, no paid unlock and no ads,
  which is what makes bundling this core lawful.
- Copyright (c) 1998-2003 Charles MacDonald; (c) 2007-2026 Eke-Eke;
  some portions copyright Nicola Salmoria and the MAME team.
- No modifications: the bundled .so is the stock buildbot build,
  unpatched. Any future patch would be kept in the repo, named, and
  listed here.

## BlastEm — bundled since v0.3.0 (Genesis only)

BlastEm (GPL-3.0-or-later) is the Phase 3 Genesis accuracy option,
behind an On/Off toggle in Settings → Cores (default Off). On, a
Genesis game offers a per-game core choice on its game page,
remembered per game. It is Genesis-only — never Sega CD in v1
(partial CD/32X coverage, substantially broken audio; Genesis
Plus GX stays the Sega CD engine). See docs/BLASTEM.md.

- Source: https://github.com/libretro/blastem (libretro port) and
  https://www.retrodev.com/blastem/ (upstream)
- Version: libretro buildbot nightly, android arm64-v8a,
  2026-12-01. Bundled binary: libblastem_libretro_android.so —
  see core/CORE-PIN.md for the pinned SHA-256.
- Licence: GNU General Public License v3.0 or later — full text
  in core/LICENSE-blastem.txt.
- No modifications: the bundled .so is the stock buildbot build,
  unpatched. Any future patch would be kept in the repo, named,
  and listed here.

## Barlow / Barlow Condensed — bundled fonts (OFL-1.1)

Barlow and Barlow Condensed, copyright 2017 The Barlow Project
Authors (https://github.com/jpt/barlow), licensed under the SIL
Open Font License, Version 1.1. Bundled files in
app/src/main/res/font/ (barlow_regular, barlow_condensed_regular,
barlow_condensed_bold, barlow_condensed_bold_italic), verbatim
from the Google Fonts source (github.com/google/fonts, ofl/barlow
and ofl/barlowcondensed). Full licence text in docs/fonts/OFL.txt.
