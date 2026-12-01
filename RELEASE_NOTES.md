# Arcadia 0.2.2 — Video-audit fix batch + online box art

Every finding from the v0.2.0 / v0.2.1 device video audit, fixed —
plus the box-art online fetch, now approved.

## What is new

- **No-scroll onboarding.** All five steps fit the landscape screen
  with their action button visible on arrival — no scrolling to
  reach Continue. Welcome wordmark shrunk, BIOS rows in a compact
  two-column grid, box-art and display steps tightened, Back moved
  into the header row. There is deliberately no scroll container
  left in onboarding: if a step ever outgrew the screen again, it
  would show, not hide behind a scroll.
- **No-scroll game page.** PLAY is visible on arrival. Title,
  spec strip, box-art row and Back to shelf all fit; the page no
  longer scrolls (so the title can no longer clip at the top).
- **Theme live preview.** On the Display & theme step, tapping
  LIGHT turns the onboarding page light immediately (and DARK
  turns it dark). The choice is saved the moment it is tapped.
- **Controls step removed.** Onboarding is now 5 steps. Touch
  overlay is the default — no choice is asked. Gamepad setup moved
  to Settings → Controls: gamepads pair in Android Settings →
  Bluetooth (or USB) and are picked up automatically; the page
  explains that and keeps the Gamepad / Touch / Both choice.
- **Box art online fetch (new permission: INTERNET).** Arcadia now
  fetches covers from the free libretro-thumbnails collection —
  the same source Poing and HowlingDog use (GitHub git-trees
  index + raw.githubusercontent download, no API key, no account).
  Matching order is now: your covers folder first, then online
  fetch, then a generated title cover. Fetched art is saved into
  the capped 64 MiB art cache, so later loads are local; the
  library never waits for the network, and a failed fetch just
  falls through to the generated cover. INTERNET is the only
  permission added, and it is used for nothing else — no account,
  no analytics, no game or BIOS downloads. Turn it off in
  Settings → Library ("Covers folder only" / "Generated title
  covers only"); the old "covers + generated" choice reads as the
  new online default. Per-game Choose image / Remove still work;
  Remove on a fetched cover deletes it and falls back to
  generated. Clear art cache still reports what it freed.
- **SIZE label fixed.** The game-page spec strip gives every fact
  an equal weighted column, so "SIZE 1.0 MB" reads horizontally;
  long file names truncate with an ellipsis instead of squeezing
  the size column to one character per line.
- **B button clear of the picture.** The touch overlay's action
  buttons now stand in a vertical column in the right black
  pillar and the D-pad sits bottom-left (56 dp buttons, 12 dp
  edge padding). The audit measured the old row's B button ~227 px
  onto the picture's bottom-right corner; a unit test now proves
  every button rect disjoint from the game frame at the audit
  geometry (2424x1080, integer scale 4) and with integer scaling
  off. C / A / Start stay in the black bars.
- **Diagnostics capture moved off the game page.** It pushed PLAY
  below the fold. Arm it before launching in Settings →
  Diagnostics and Developer, or start it from the pause menu —
  the capture itself (arm before launch, export to Downloads,
  share) works exactly as in v0.1.6.
- **BIOS region wording.** Sega CD rows no longer all say
  REQUIRED — each says which games it is needed for ("Needed for
  US games", etc.): one region's BIOS plays that region's games,
  and no region is required on its own. The SG-1000 row is gone:
  the plan says SG-1000 needs no BIOS, so it no longer appears
  even as "Optional".
- **Integer-scaling toggle.** Verified against the frames: the
  toggle was never clipped — the cut at its corner is the blade
  shape's own 45° cut. It now sits inside a panel with clear
  margins (as in Settings), so that can no longer be misread.

## Unchanged behaviour

Same Genesis Plus GX v1.7.4 core (same pin and SHA-256), same
v0.2.1 audio (core low-pass, Nuked FM, Butterworth — all three
toggles in Settings → Audio), same zip/recursive scan, same
Velocity Blue UI, same DiagnosticsCapture + content probe,
same onboarding / BIOS / Settings otherwise. No new permissions
besides INTERNET. No CRT presets, no BlastEm toggle, no haptics
changes, no keystore.

## Not in this release

Overlay editor (move/resize/opacity per console, like
HowlingDog) — Phase 3, alongside the per-control haptics feel
gate. CRT presets, BlastEm toggle, per-control haptics feel,
stable release keystore — all later phases.
