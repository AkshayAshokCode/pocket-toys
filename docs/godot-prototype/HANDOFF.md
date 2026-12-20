# Handoff: nostalgic tilt-toys game

Written 2026-12-18 at the end of a planning session that started in the AndroidSensors
repo. Read this first in a new session; it replaces that conversation.

## The plan (decided)

- Build a **separate app** of nostalgic childhood toys played with phone sensors.
  **No changes to AndroidSensors.** (An earlier idea, a 1–2 level demo inside
  AndroidSensors linking to the game, was dropped.)
- **First toy:** tilt ball dexterity puzzle: steel balls on a board with shallow dimples,
  tilt to seat every ball, too much tilt or a jolt pops them out.
- **Second toy (candidate):** water ring toss (buttons + tilt) or a Bop-style reflex game.
  Launch with 2 toys, add more based on which ones people play.
- **Themes come later.** Build the mechanics first with a neutral look; themes are data
  (colours, textures, sounds), not code. Theme directions from reference photos: workshop
  wood (cheapest, best with sound), printed card under glass (collectible boards),
  embossed enamel tin. Shared across all: glass lid with tilt-reactive glare, mirror
  balls, soft dimple shadows.
- **Names and art:** generic toy names and original art. The toy types are free to use,
  but don't copy products: TOMY Waterful, Bop It, Simon and Etch A Sketch are trademarks.

## Tech direction (leaning, not final)

- **Kotlin, not Godot**, for the real app: the user is an Android expert, a Godot APK was
  28 MB, and native haptics (`VibrationEffect.Composition`, Core Haptics) are better
  than Godot's.
- **Compose Multiplatform preferred**, Android first, iPhone soon. The user is also fine
  with two separate codebases if CMP can't give good game quality.
- **Low-risk split:** physics and toy rules in shared pure Kotlin no matter what. Only
  the drawing layer on iOS is the open question (CMP Canvas vs SwiftUI/SpriteKit).
- Planned layout: `commonMain` (engine, toys, Canvas drawing, UI, sound synthesis),
  `androidMain` (SensorManager gravity, low-latency AudioTrack, VibrationEffect),
  `iosMain` (CoreMotion, AVAudioEngine, Core Haptics), behind `TiltSource`, `SoundOut`
  and `HapticsOut` interfaces.
- Engine rules: no allocations per frame (GC hitches, especially Kotlin/Native on iOS);
  one Canvas redrawn per frame with state read only in the draw phase; fixed-step
  physics at 240 Hz; avoid `SoundPool` for timing-critical clicks.

## Next step (agreed, not started)

A **one-week spike**: port the dexterity puzzle to Compose Multiplatform and run it on
the user's Galaxy M21 and an iPhone, side by side with the Godot version. Compare frame
smoothness (frame times), click-sound timing and haptics. Pass → build the collection
on CMP. iOS falls short → native drawing on iOS, shared engine.

**Open before starting:** a working app name (for package and folder), and whether an
iPhone is available for testing. Suggested location: `~/AndroidStudioProjects/<name>`.

## The Godot feel prototype (this folder)

Godot 4.7 at `~/Downloads/Godot.app`, Android export set up (templates installed, Java
from Android Studio's JBR). Installed and working on the Galaxy M21 (Android 12). See
`README.md` for controls, rules and how to run it.

What it settled, to port as-is:
- **Physics** (`scripts/board.gd`): hand-written, rolling accel = 5/7·g·sinθ, board
  960 px = 9.6 cm, ball radius 26 px, hole radius 34 px, 240 Hz steps. Five dimples in an
  X layout (shallow, medium, deep in the centre, medium, shallow).
- **Dimple rules:**

  | Depth | Releases past | Jolt limit | Captures below | Knocked out above |
  |---|---|---|---|---|
  | Shallow | 5° | 5 m/s² | 240 px/s | 230 px/s |
  | Medium | 9° | 9 m/s² | 400 px/s | 430 px/s |
  | Deep | 15° | 14 m/s² | 620 px/s | 760 px/s |

  Seated balls lean, tremble, tick and buzz past 70% of their release angle.
- **Tuning defaults** (`scripts/tuning.gd`): tilt strength 0.35, smoothing 0.05 s, dead
  zone 0.4°, rolling friction 220 px/s², drag 0.5, wall bounce 0.45, ball bounce 0.6.
  The user hasn't tuned on the phone yet; these may change.
- **Tilt input** (`scripts/tilt_input.gd`): the start pose counts as level (LEVEL button
  resets it); tilt = gravity rotated by the neutral pose. **On Android, Godot reported
  the front-back axis inverted**; fixed with a y flip. Check axes again in Kotlin.
- **Sound** (`scripts/sound_synth.gd`, `scripts/audio_fx.gd`): the first version was
  "very disturbing, a lot of noise". The fix the user liked: pure decaying sine tones,
  1 ms attack, 400 Hz–4 kHz (phone speakers can't play below ~300 Hz), no noise
  bursts; rolling = quiet brown-noise rumble (450–1300 Hz) silent for slow drifts;
  volume on a square curve; small bumps silent; per-sound minimum gaps. Real
  recordings of steel balls are the planned upgrade.
- **Look:** procedural steel ball (sharp horizon reflection), dimples lit top-left,
  glass glare whose offset follows the tilt (strength 0.18; stronger washed out the board).

Nothing in this folder is committed to git yet.

## Background material

- `docs/sensor-games-research.md`: the user's research doc (market, sensor lessons,
  concepts, sound and haptics design). Earlier review conclusions: lead with the
  dexterity puzzle, not Tilt Sort; the 35% day-1 retention gate needs a behavioural
  gate instead; 10 weeks is optimistic.
- Reference photos (Wikimedia Commons):
  [Katch the Kaiser](https://commons.wikimedia.org/wiki/File:World_War_I_%22Katch_the_Kaiser,_Win_the_War%22_Puzzle.jpg),
  [Iron Cross ball puzzle](https://commons.wikimedia.org/wiki/File:World_War_I_%22The_Iron_Cross%22_Ball_Puzzle.jpg),
  [Puzzle of dexterity](https://commons.wikimedia.org/wiki/File:PuzzleOfDexterity.jpg),
  [Round maze](https://commons.wikimedia.org/wiki/File:Round_maze.jpg),
  [Auckland Museum lidded puzzle](https://commons.wikimedia.org/wiki/File:Puzzle_(AM_2005.87.12-1).jpg).
- About the user: Android developer with iOS experience; existing apps include
  AndroidSensors (~5k installs, ~500 monthly users as of Dec 2026).
