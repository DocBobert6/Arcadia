# Arcadia UI Audit — Phase 1.5 (v0.1.5)

The plan's acceptance test for "unique": a component audit lists
every Phase 1 UI component as removed / replaced / justified as
invisible plumbing, and no Atomic layout file survives into this
release. This document is that audit, plus the token
reconciliation and the blind-screenshot comparison.

## 1. Unified token set (single source of truth: ArcadiaUI.kt)

Plan tokens take precedence over the mockup's slightly different
values. Chosen values, all in `ArcadiaTokens`:

| Token | Chosen | Plan (v2) | Mockup (superseded) |
|---|---|---|---|
| Sega blue (primary) | `#0060D0` | `#0060D0` | `#0089CF` |
| Deep blue (headers, depth) | `#003A8C` | `#003A8C` | `#003A70` |
| Ink navy | `#0B1526` | `#0B1526` | — (hardware black `#0B0E13`) |
| Genesis red (live/selected/disc only) | `#C00010` | `#C00010` | `#E60012` |
| OLED black | `#000000` | `#000000` | `#000000` |
| Box white | `#FFFFFF` | `#FFFFFF` | `#FFFFFF` |
| Dark panel (lifted from black) | `#05080F` | plan dark `#05080F` | — |
| Dark panel 2 | `#0D1828` | plan dark `#0D1828` | — |
| Ice blue (spec/divider) | `#D6E9FF` | — (derived tint) | — |
| Slate (secondary text, light) | `#5A6B80` | — (derived tint) | — |
| Mist blue (secondary text, dark) | `#9FD4F2` | — (derived tint) | — |

Reconciliation note: the mockup's `#0089CF` / `#003A70` /
`#0B0E13` / `#E60012` are close cousins of the plan values, not
different colours — the plan's values are the ones in code, and
the mockup values appear nowhere in the app. The derived tints
(Ice blue, Slate, Mist blue) are neutral blue-greys used only for
secondary text and dividers; they introduce no new hue family.
No purple exists in the palette: verified by
`ArcadiaUiTest.paletteHasNoPurple` (every chromatic token's hue
is outside 250–300) and by the CI guard that greps UI sources
for purple hexes (`6200EE`, `6750A4`, `BB86FC`, `7C4DFF`,
`9C27B0`).

Fonts: Barlow Condensed bold italic headlines, Barlow body —
bundled OFL files from the Google Fonts source
(github.com/google/fonts, `ofl/barlowcondensed` and `ofl/barlow`),
verified as TrueType font data on download:

| File | SHA-256 |
|---|---|
| `barlow_condensed_bold_italic.ttf` | `d8694f65cd70c3e5e600ead37657aab0adb5f63b275d0c1f6f4a7046de222145` |
| `barlow_condensed_bold.ttf` | `e476562ec9c1e16cf16475895b511f08c804f438cc9a9f80a44ea50a0eeb5b65` |
| `barlow_condensed_regular.ttf` | `583cec5da3b84bc4dc7c9c72e2a565c94d34e431518b19d7e250b7830ad5f996` |
| `barlow_regular.ttf` | `95aa02c7c43096e0dd44d787ba6216864a67157e402adab59b35572e0c1577ea` |

Licence text in `docs/fonts/OFL.txt`; notice added to
`THIRD_PARTY_NOTICES.md` and the in-app copy `res/raw/notice.txt`
(kept identical — CI diffs them).

## 2. Component audit — every Phase 1 UI component

| Phase 1 component (file) | Verdict | What happened in 0.1.5 |
|---|---|---|
| White page + blue "ARCADIA" header, M3 `Button` pills "Change folder" / "Settings" (`LibraryScreen.kt`) | **Removed** | Header is now a condensed-italic headline over a white shelf; folder action is a slanted `BladeButton`; Settings lives on the left blade rail. No M3 `Button` remains. |
| Generic rounded-card game grid, dark rectangle tiles with centred text (`LibraryScreen.kt` `GameCard`) | **Removed** | Replaced by `CartTile`: blade-clipped cartridge with top label stripe, grip ridges, spine label, generated title cover, ZIP tag. |
| Plain white list / per-system `LazyColumn` sections (`LibraryScreen.kt`) | **Removed** | Replaced by the five-blade system rail + one full-bleed horizontal shelf for the selected system. |
| Purple M3 pill buttons (all screens) | **Removed** | `androidx.compose.material3` dependency deleted from `app/build.gradle.kts`; CI guard fails the build on any `material3` import in UI sources. |
| Centred pause dialog with stacked M3 buttons (`GameScreen.kt` `PauseMenu`) | **Removed** | Replaced by `PauseBlade`: a deep-blue blade sliding in from the left over the dimmed game (180 ms wipe), blade buttons stacked full-width. |
| Circular overlay pad buttons (`GameScreen.kt` `PadButton`, `CircleShape`) | **Removed** | Blade-shaped buttons (`ArcadiaBladeShape`, 45° cut): dark glass idle, solid Sega blue pressed. Input masks, labels and positions unchanged. |
| Centred error column with M3 button (`GameScreen.kt`) | **Removed** | Black error screen with a red blade accent, condensed-italic headline, `BladeButton` back to library. Same error text, same path. |
| White settings list with M3 buttons (`SettingsScreen.kt`) | **Removed** | Full-width striped rows under huge condensed headings (About / BIOS — Sega CD / Diagnostics), `BladeSwitch` for the Licences toggle, left blade rail. Same content, same BIOS behaviour. |
| Generic top app bar / back button (`SettingsScreen.kt`, `MainActivity.kt`) | **Removed** | Navigation is the left blade rail on every screen. No top app bar, no bottom nav, no FAB anywhere. |
| Boot screen (wordmark on black, `MainActivity.kt`) | **Kept, unchanged** | The approved just-ARCADIA boot. Only change: the transition out of it is now a stripe-wipe slide. |
| `GameView.kt` (integer-scaled frame view) | **Justified — invisible plumbing** | No visible chrome of its own; the game image is never tinted. Untouched. |
| `GameSystem.kt` (`LibraryScan`, `GameEntry`) | **Justified — invisible plumbing** | Scan/grouping logic and data types. Untouched. (Note: `GameSystem.colorHex` is legacy and unused by the new UI — the UI takes its colours from `ArcadiaTokens` only. Left untouched; removing it is a cleanup, not a UI decision.) |
| `LibraryStore.kt`, `ZipSupport.kt`, `GameStaging.kt`, `GameSession.kt`, `SaveStore.kt`, `BiosStore.kt`, `Bridge.kt`, `CoreOptions.kt`, `InputMap.kt` | **Justified — invisible plumbing** | Scan (recursive + zip), staging, session, saves, BIOS store, core bridge, input mapping. Untouched; behaviour must not change in Phase 1.5. |
| `themes.xml` | **Kept** | Already plain black Material (no M3 theme); unchanged. |
| `AndroidManifest.xml` | **Untouched** | Landscape lock, `extractNativeLibs=true`, no INTERNET. Unchanged. |

No Atomic layout file survives: there were no XML layouts in
Phase 1 (all Compose), and every Phase 1 Compose UI file
(`LibraryScreen.kt`, `GameScreen.kt`, `SettingsScreen.kt`,
`MainActivity.kt`) was rewritten in ArcadiaUI. The only files
carried over untouched are the plumbing files listed above.

## 3. What the new screens share (the "same app" test)

Every screen — Library, Game page, Pause, Settings — carries:
Sega blue / deep blue / ink navy / Genesis-red-only-for-selected
tokens, Barlow Condensed bold italic headlines, 45° blade cuts,
the left blade rail, and the checker strip rationed to at most
once per screen (Library: under the system rail; Settings: under
the SETTINGS heading; Game page and Pause: no checker — the spec
strip and the red blade edge carry the identity instead).
Motion is a 180 ms diagonal wipe on every transition, instant
under reduced motion.

## 4. Blind-screenshot comparison — honest result

**No real screenshots were rendered in CI, and none are claimed
here.** Robolectric (the only renderer available in CI — local
Gradle builds are impossible in this sandbox, and the core is
arm64-only so no emulator runs in CI) cannot produce faithful
device screenshots of Compose screens; a `captureToImage` in
that harness would be a JVM-rendered approximation, not a
screenshot. Fabricating "screenshots" from it would fail the
plan's own honesty rule, so the comparison was done the way the
task allows: from the mockup + code audit.

Comparison, titles hidden, new screens vs Atomic equivalents:

| Screen | Distinguishable from Atomic? | Basis |
|---|---|---|
| Library | Yes — unmistakably. Five angled system blades + full-bleed cartridge shelf + left blade rail + checker strip vs Atomic's purple pill buttons and white list / generic grid. No shared component, no shared colour, no shared shape. | Code audit (§2) + mockup |
| Game page | Yes — new screen; Atomic has no equivalent layout. Slanted blue art panel + huge italic title + striped spec strip + one dominant PLAY blade vs Atomic's stacked info cards. | Code audit + mockup |
| Pause | Yes — left-sliding deep-blue blade over dimmed game vs Atomic's centred dialog. Different geometry, different entry motion. | Code audit |
| Settings | Yes — striped rows under huge condensed headings + blade switches + left rail vs Atomic's M3 settings list. | Code audit |

The comparison is therefore **passed on audit, unproven on
pixels**: the decisive check is Robert's on-device look gate
(Phase 1.5 exit gate), which is the only place real screenshots
exist. Nothing in this document should be read as a rendered
screenshot verdict.

## 5. What was NOT done (and why)

- **No haptics** — Phase 3. No vibration code was added; the
  overlay buttons do not vibrate.
- **No CRT shaders** — Phase 3. Shaders stay off; the game image
  is never tinted and no shader code was added.
- **No onboarding** — Phase 2. First launch still goes
  boot → library; no setup flow was added.
- **No themes** — Phase 2. Light shelf is the only library
  theme in this build; no Light/Dark/System switcher was added.
  (Dark panels exist in the token set for cart faces and the
  pause blade, which sit on black by design.)
- **No box art** — Phase 2. Tiles and the game page use the
  generated title cover specified by the plan; no art pipeline,
  no network, no scraping.
- **No BlastEm toggle** — Phase 3. Core choice is unchanged.
- **No new systems** — Saturn, Dreamcast, 32X stay out.
- **No behaviour change — except the four v0.1.2 diagnosis
  fixes folded in by Robert's word (2026-11-30 19:37):** scan,
  launch, saves, BIOS store, overlays and pause actions are the
  v0.1.2 logic, restyled only — plus the single shared GameView,
  status-bar insets, the quit-crash dlclose fix, and the wedge
  instrumentation. See `docs/V012-FIXES.md` for the four fixes
  in full.
- **Search is shelf filtering only** — the rail's Search opens a
  title filter on the library shelf. It is navigation chrome the
  plan mandates (rail holds Library / Search / Settings), not a
  new search backend; no index or history was built.
