# Arcadia — Haptics plan (CORRECTED, per-control model)

Status: plan of record for Phase 3. Haptics are NOT built in Phase 1;
this document exists so Phase 3 builds the right thing.

## Correction (Robert, 2026-11-30 17:39 EST)

The earlier reading — one haptic per console — is WRONG and is not
what gets built. Each CONTROL on each console gets its own distinct
haptic. Two consoles may share a primitive type, but no two controls
that the thumb must tell apart may feel identical.

## Rule

Every control the thumb must tell apart from its neighbours feels
different: D-pad vs buttons, A/B/C vs X/Y/Z, 1 vs 2, Start vs Pause
vs Mode, disc vs button, save vs load vs menu.

## Per-control map

All ms / scale values are PROPOSAL — verify on device at the feel
gate, per console AND per control. The numbers below are the
finalised plan's numbers, now assigned PER CONTROL (not per console).

### D-pad (all consoles)

- Light envelope tick / PRIMITIVE_TICK on direction change ONLY,
  softer than any button, short.
- Silence while held, while sliding; diagonals count as one change,
  not two.

### Action buttons — distinct per button group

- Genesis A/B/C: main Snap click (proposal: Click 12ms 0.80x).
- Genesis 6-button X/Y/Z: shorter Crisp Click — three distinct
  scales (v0.3.2, audit F3: X Click 10ms 0.62x, Y Click 10ms
  0.70x, Z Click 10ms 0.66x), never one shared value, so the
  three buttons are tellable blind and the rows read eyes-free.
- SG-1000 / Master System / Game Gear 1/2: their console's tap/click,
  with primary fire slightly stronger than secondary:
  - SG-1000 Soft Tap (Tick 8ms 0.45x); button 1 marginally stronger
    than button 2.
  - Master System Firm Click (Click 12ms 0.65x); button 1 marginally
    stronger than button 2.
  - Game Gear Quiet Tap (Tick 8ms 0.40x); button 1 marginally stronger
    than button 2.

### Start / Pause / Mode — system keys, never a fire-button feel

- Start: light click, distinct from action buttons.
- Pause (Master System console button): longer, firmer click
  (proposal: 15ms), distinct from Start — metal on the console, not
  rubber on the pad.
- Mode (Genesis 6-button): very light tick ONLY (proposal: tick
  0.40x) — a shift key, never a fire-button feel.

### Sega CD disc events

- Click + PRIMITIVE_THUD, distinct from any button. Disc swap
  confirmed in the pause menu only.

### Save / load / menu — distinct from gameplay buttons

- Save: double tick. Load: single tick. Menu open/close: single tick.
  All three distinct from any gameplay button feel.

### Release

- Releasing any control fires that control's own lighter release
  tick (~0.50× its press, never below 0.15× absolute — v0.3.2,
  audit F11: the old ~0.30× put the D-pad release at 0.09×,
  likely unfelt) — release is never silent and never
  repeats the press effect. Down and up never feel the same.
  Silence is reserved for D-pad hold (no repeat rattle), scrolling,
  fast-forward, and non-control gameplay events.

## Palette — chosen per control, not per console only

The console sets the character (how heavy that machine's controls
feel overall); the control sets the effect.

- Envelope Tick (PRIMITIVE_TICK in a shaped envelope — fast attack,
  fast decay): D-pad direction changes, Mode, button release, menu
  moves.
- Envelope Click (PRIMITIVE_CLICK with an envelope — firmer attack
  than a tick): Start, Pause, secondary action buttons.
- Snap / Crisp Click (PRIMITIVE_CLICK at higher scale, shorter
  envelope): Genesis action-button groups — Snap for A/B/C, Crisp
  for X/Y/Z, so the two rows are tellable blind.
- Thud (PRIMITIVE_THUD): only as the second half of the Sega CD
  disc pair, and as a faint tail on Master System Pause — nowhere
  else in-game.
- Short one-shot vibrate (timed one-shot, 15–20ms): warnings only
  (e.g. BIOS missing), and as the fallback on motors with no
  primitives — never a gameplay press.
- Composed pairs (two palette effects in sequence): Sega CD disc
  events (Click + Thud) and save-state saved (double tick).

## Controls

Master Settings → Controls → Haptics, ON, global strength 0-100
default Light 50, per-console override ON. No achievements haptic in
scope.

## Guards (unchanged from the finalised plan)

- No haptic on hold, scroll, errors, FF/RW, loading. No haptic
  during gameplay itself except the defined discrete actions.
- Fatigue guard 30ms; max effect 25ms except the disc pair.
- Press only main (plus the release tick above); D-pad fires on
  direction change only.

## Device feel gate (extended)

Robert on Pixel 10a, per console AND per control, Light/Medium/Strong,
2-min play per console. Pass only if all rows pass at Light — now
including: can each control be told from its neighbours on the same
pad (A from B from C, the Snap row from the Crisp row, 1 vs 2, Start
vs Pause vs Mode, disc vs button, save vs load vs menu, press from
release)? A profile/control that cannot be told apart
gets retuned (waveform first, amplitude second); failing twice, it is
merged and the table updated.

## Note on the earlier conflict (documented, not silently resolved)

The mockup's haptics numbers (e.g. Master System TICK 12ms scale 0.5,
Genesis 3-button CLICK 18ms scale 0.75) differ from the finalised
plan's numbers. The finalised plan's numbers (above) win, now
re-assigned per control. The mockup discrepancy is recorded here, not
papered over.
