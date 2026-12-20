# Tilt Puzzle: feel prototype

Week 1–2 prototype for the dexterity puzzle. One board, five steel balls, five
dimples of three depths. Tilt to seat every ball. The question it answers: **does
tilting balls into dimples feel good enough that people replay it without being asked?**

Godot 4.7, GL Compatibility renderer, portrait. No art or sound files: textures and
sounds are generated in code as placeholders.

## Controls

| Phone | Desktop |
|---|---|
| Tilt the phone | Drag with the mouse, or arrow keys / WASD (Shift = small tilt) |
| Shake | Space |
| **LEVEL**: the current pose becomes "flat" | L |
| **RESTART** | R |
| **TUNE**: live feel sliders, saved on the device | |

The pose at start counts as level, so hold the phone comfortably. Press LEVEL after
changing position.

## The rules being tested

| Dimple | Pips | Releases past | Jolt limit | Captures below | Knocked out by a hit over |
|---|---|---|---|---|---|
| Shallow | 1 | 5° | 5 m/s² | 240 px/s | 230 px/s |
| Medium | 2 | 9° | 9 m/s² | 400 px/s | 430 px/s |
| Deep | 3 | 15° | 14 m/s² | 620 px/s | 760 px/s |

All of these are scaled by the **Hole grip** slider. Seated balls lean and tremble,
with a ticking sound and buzz, once tilt passes 70% of their limit.

## Run

- Desktop: open the folder in Godot and press Play, or
  `~/Downloads/Godot.app/Contents/MacOS/Godot --path .`
- Rule checks: `~/Downloads/Godot.app/Contents/MacOS/Godot --headless --path . -s res://tests/selftest.gd`
- Screenshot: `… --path . -- --shot=/tmp/a.png --tilt=6,8 --frames=200`

## On a phone (one-time setup)

1. Godot → Editor → Manage Export Templates → Download and Install (4.7).
2. Godot → Editor Settings → Export → Android → Java SDK Path:
   `/Applications/Android Studio.app/Contents/jbr/Contents/Home`
3. Connect the phone with USB debugging on, then use the Android icon at the top right
   of the editor (Remote Debug → one-click deploy), or
   Project → Export → Android → Export Project.

First run on a new phone: open TUNE and tilt the right edge down. If the ball rolls
left, switch on **Invert X**; same for **Invert Y** with the bottom edge.

## Feel test (the phase 1 gate)

Hand the phone to 5+ people and say nothing except "try this". Note:
- Do they replay without being asked? How many runs?
- Do they describe it to someone else?
- Where do they struggle: the first seat, keeping balls in, or the last ball?
- Sound on: do they react to the seat click?

Tuning values that felt best go in `scripts/tuning.gd` as new defaults.

## Structure

- `scripts/board.gd`: physics and dimple rules, drawing
- `scripts/tilt_input.gd`: gravity → tilt relative to the neutral pose, jolt, desktop simulation
- `scripts/board_theme.gd` + `themes/placeholder.tres`: colours and sounds as data;
  a new theme is a new `.tres`
- `scripts/audio_fx.gd`, `scripts/sound_synth.gd`: one-shot sounds and live rolling noise
- `scripts/haptics.gd`: rate-limited `Input.vibrate_handheld`
- `shaders/glass_glare.gdshader`: glass reflections that slide with tilt
- `scripts/tuning.gd`: feel parameters behind the TUNE panel
