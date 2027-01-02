# Pocket Toys

Nostalgic childhood toys for Android and iPhone, in Kotlin and Compose Multiplatform.
Two toys, each its own app: **Ball Puzzle** (tilt steel balls into dimples, past holes)
and **Ring Toss** (the water ring-toss toy). The playground app holds both behind a menu.

Carrom, Marbles, Spinning Top and Copy Me were built and later removed to focus on these
two; they are in the git history (first commit) if ever wanted back.

## Layout

```
core/            shared by every toy: the ui/ kit (title screen, how-to pages, level
                 grid, play bar, level-complete card, settings), progress, sound
                 synthesis, tilt maths,
                 GameHost (audio, back, lifecycle), and the platform glue
                 (sensors, audio, haptics, storage) for Android and iOS
games/
  ballpuzzle/    each game: its physics and rules (engine package, plain Kotlin,
  ringtoss/      no Compose) and its screen. Each exports <Name>App(services) for
                 Android and <Name>ViewController() in an iOS framework
playground/      every toy behind one menu (App.kt), and the render and audio tests
apps/            one thin Android app per toy, plus apps/playground
ios/             one Xcode project per toy, plus ios/playground
docs/            research notes
```

Code that every app uses lives in `core`, so a fix there reaches every app; retest the
published apps after changing it. A game module depends only on `core`, never on another
game.

### Apps

| App | Android | iOS (Xcode project) | App / bundle ID |
|-----|---------|---------------------|-----------------|
| Ball Puzzle | `:apps:ballpuzzle` | `ios/ballpuzzle` | `com.akshayashokcode.pockettoys.ballpuzzle` |
| Ring Toss | `:apps:ringtoss` | `ios/ringtoss` | `com.akshayashokcode.pockettoys.ringtoss` |
| Pocket Toys (playground, dev only) | `:apps:playground` | `ios/playground` | `com.akshayashokcode.pockettoys.playground` |

The iOS bundle IDs get the team ID appended (`Config.xcconfig`) during development.

Each game's icon is drawn in `docs/icons` (the iPhone icon and the Android foreground);
the playground still has the template icon. An app ID can't change after its first store
upload, so settle it before then.

Each Android app is a `GameActivity` subclass (in `core`) with one line of content:

```kotlin
class MainActivity : GameActivity({ services, _ -> RingTossApp(services) })
```

Each iOS project is the same small SwiftUI shell: its build phase runs
`./gradlew :games:<toy>:embedAndSignAppleFrameworkForXcode`, and `ContentView.swift`
shows `<Name>ViewControllerKt.<Name>ViewController()`. Name, bundle ID and team are in
its `Configuration/Config.xcconfig`. To add a toy, copy `ios/ringtoss` and change those.

## Build and test

Use an arm64 JDK. On this Mac the default is an Intel Temurin 17, which runs under
Rosetta and makes Kotlin/Native skip the iOS Simulator tests. Android Studio's JBR works:

    export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
    ./gradlew jvmTest                        # every module's tests; screenshots in playground/build/screenshots
    ./gradlew allTests                       # also on the iOS Simulator
    ./gradlew :apps:ringtoss:installDebug    # one app on the phone
    ./gradlew assembleDebug                  # every app

iOS: open `ios/<app>/iosApp.xcodeproj` in Xcode and run; the team is set in each
project's `Configuration/Config.xcconfig`.

Debug launch extras (every app; a release build ignores them): `--ez unlockAll true` opens every level, `--ei level N`
starts on level N+1, `--ez touchTilt true` tilts by dragging, `--ez logTilt true` logs the
sensors. The playground also takes `--es game RING_TOSS|BALL_PUZZLE`
to open a game straight away. For example:

    adb shell am start -n com.akshayashokcode.pockettoys.ringtoss/.MainActivity --ez unlockAll true

## History

The sections below are notes from the original one-week spike, which asked whether
Compose Multiplatform was good enough for these toys (it was). The project started as a
single app with the codename "tiltspike"; the Ball Puzzle engine was ported from a Godot
prototype. Paths in them have moved: the old `engine` module is now split between
`core/` (tilt maths, `Tuning`) and `games/ballpuzzle/` (board physics), and the old
`shared` module between `core/`, the game modules and `playground/`.

## Ball Puzzle levels

`BallPuzzleLevels` is the running order: dimple puzzles (`Levels`), painted hole mazes
(`HoleMazes`) and obstacle boards (`Adventures`), mixed so neighbours never look alike.
What can stand on a board is in `Obstacles.kt`: rivers, tornadoes, fans, ice, honey,
windmills, sliding blocks, table-football rods, magnets, portals, holes with lids, and doors with buttons.
Some boards borrow another ball game: table football, golf (`Hill`, sand, water), bowling
(`Pin`, gutters), ice hockey (`Keeper`), pool and pinball (`Flipper`).
Everything that moves is a pure function of the board's clock, so the physics and the
picture agree and a restarted level always plays the same.

To add a level, put it in `Adventures` and its name in `BallPuzzleLevels`. `SolvableTest`
then has a simulated player (`AutoPlayer`) solve it, and prints how often an unsteady
player is thrown back, which is the yardstick for where it goes in the order. When the
order changes, add the old list to `BallPuzzleLevels.carryOver` so best times move with
their levels.

## Golden tests

`GoldenPhysicsTest` replays scenarios recorded once from the Godot prototype's
physics and checks the port matches: rule events (seat, release, solve) on the
same physics step, ball paths within 1 px (currently ≤ 0.24 px), impacts within
one step. The recordings live in `GoldenData.kt`. Godot and the prototype have since
been removed, so they can't be re-recorded: they pin down the original feel of the
Classic board, and new physics gets its own tests (e.g. `LevelsTest`).

The prototype's handoff notes and the sensor-games research are kept in `docs/`.

## Spike plan

1. ✅ Shared engine: physics, dimple rules, tuning, tilt maths, tests.
2. ✅ One Canvas board (ball, dimples, glass glare), no per-frame allocations, frame-time overlay.
3. ✅ Platform I/O behind `TiltSource`, `AudioOut`, `HapticsOut`, plus the TUNE panel.
   Still to check by hand: tilt axes on both phones, sound and haptics by ear and hand,
   and anything at all on a real iPhone.
4. Side by side with the Godot build on the Galaxy M21 and the iPhone; pass/fail note.

## Drawing notes

- Static layers (frame, shadow, board, grain, dimples) are rendered once per screen
  size into a cached image; a frame draws that, the balls and the glare.
- Images are painted as rectangles filled with prebuilt image brushes. Compose's
  `drawImage` allocates ~112 bytes a call on Skia (iOS, desktop); Android doesn't.
  Compose's `ImageShader` samples nearest-neighbour on Skia, so `smoothImageBrush`
  builds a bilinear Skia shader instead.
- The glare streaks don't fade near the frame as in Godot (would need a mask layer
  every frame).

## Galaxy M21 measurements (2026-12-18, drag-to-tilt, balls moving)

Debug layer switches: `adb shell am start -n com.akshayashokcode.pockettoys.ballpuzzle/.MainActivity --ez sheen false`
(keys: background, balls, streaks, sheen, edge, perfGraph).

- Smoothness: every frame presented on its vsync at 60 Hz (SurfaceFlinger), 0–2 of ~125
  skipped in any configuration; the Godot build also skipped 0.
- Android's "GPU 13 ms" is the GPU running slowly, not overloaded: the Mali-G72 sits at its
  minimum 260 MHz (max 1053) almost all the time, ~48 % busy with every layer, ~12 % with
  none. A near-empty screen still reads 8–9 ms for the same reason.
- Per-layer GPU cost at that clock (1 ms resolution, noisy): background cache ~2–3 ms,
  the glass (streaks + sheen + edge) ~2–3 ms, balls and the perf graph within noise.
- Start of frame to finished: median ~36 ms with everything, ~20–27 ms bare: about two
  frames of pipeline latency. That, not frame rate, is what to compare with Godot once real
  sensors drive the tilt (step 3).

## Platform I/O (step 3)

| | Android | iOS |
|---|---|---|
| Tilt | SensorManager gravity + accelerometer, 100 Hz, newest read each frame | CoreMotion device motion, 120 Hz, polled each frame |
| Sound | float AudioTrack, fast path, 2 bursts queued, urgent-audio thread | AVAudioEngine source node, 5 ms IO buffer, ambient session |
| Haptics | composition primitives if supported, else one-shots | Core Haptics transients |
| Settings | SharedPreferences | NSUserDefaults |

Without sensor data (simulator, `--ez touchTilt true`), dragging tilts the board.
TUNE shows raw gravity and the computed tilt: flat on a table, gravity reads ≈ (0, 0, +9.8);
tipping the right edge down must give +x, the bottom edge down +y (use Invert X/Y if not).
Checked on the Galaxy M21 (2026-12-18): both axes correct with the documented conversion,
no inversion needed (the Godot build had the front-back axis flipped). The start pose counts
as level: launched lying flat and then picked up, the board reads as tilted until LEVEL.
Debug log: `adb shell am start -n com.akshayashokcode.pockettoys.ballpuzzle/.MainActivity --ez logTilt true`,
then `adb logcat -s System.out | grep TILT`.

### Lag, Galaxy M21 vs the Godot build (2026-12-18)

| | Compose | Godot |
|---|---|---|
| Sensor rate | 100 Hz (gravity's maximum on this phone) | 50 Hz (SENSOR_DELAY_GAME) |
| Sensor reading age when used | ~5 ms average | up to 20 ms (not measured inside Godot) |
| Tilt smoothing (both) | 50 ms time constant (Tuning.smoothing) | same |
| Frame start to finished | ~36 ms median | not measurable from outside |
| Audio output latency | 16 ms (fast track, 2 × 192 frames) | 98 ms (normal mixer, 44.1 kHz) |

Notes: Android 12 treats 200 Hz as a "high sampling rate" needing a permission; without it
the accelerometer registration was refused, so 100 Hz is used. The M21's vibrator reports
no amplitude control or primitives, so it gets plain on/off pulses. The audio track had
one 192-frame underrun at start-up and none after over a minute.

## Levels

Ten puzzles in `engine/.../Levels.kt`, easiest first. Level 2 is the prototype's board.

| # | Name | What's new |
|---|------|------------|
| 1 | Warm-up | 3 dimples |
| 2 | Five in an X | the prototype board |
| 3 | Pegs | 9 brass pegs |
| 4 | The Divide | a wall with one gap |
| 5 | Bumpers | 4 rubber bumpers that kick back |
| 6 | Fortress | the deep dimple inside a walled keep |
| 7 | Trapdoors | holes through the board: the ball drops and returns to its start |
| 8 | Switchback | zig-zag walls and a trap, fixed starts |
| 9 | Labyrinth | 6 × 6 maze, one ball |
| 10 | Gauntlet | maze, 4 balls, 3 traps |

- Mazes are written as ASCII grids (`Levels.maze`); touching wall pieces are merged into one wall.
- `LevelsTest` flood-fills every level to check that each dimple can be reached from each start
  with clearance, and that starts and dimples stand clear of obstacles. It also tests that a ball
  can't tunnel through a wall (speed is capped at 6000 px/s, 25 px a step), and checks pegs,
  bumpers, and trap drop and respawn.
- Solving a level opens the next two (`OPENS` in `BallPuzzleLevels` and `RingLevels`), and the clock stands
  still while the level list is open. Best times are kept in prefs (`progress.unlocked`,
  `progress.current`, `best.N`).
- Debug launch: `adb shell am start -n com.akshayashokcode.pockettoys.ballpuzzle/.MainActivity --ez unlockAll true --ei level 9`
  (opens every level and starts on level 10).
- Measured on the M21: Classic and Gauntlet cost the same (median GPU 10–12 ms, 1–3 slow frames
  in 240). Switching levels redraws only the level layer, about 17 ms.

## Games

Each game is a full screen with its own loop. In the playground, system back returns to
the menu; in a single-game app there's no menu, so back closes the app.

### Liquid glass

Buttons and the level-complete card are glass: they blur and bend what's behind them. It is
our own small kit in `core`'s `ui/glass`, no library. A screen is a `GlassScene` with a
`behind` and a `front`; in front, `IconChip`, `PillButton` and `GlassButton` turn to glass by
themselves, and `Modifier.glass` does it to anything else. Each game sets how clear its glass
is in its look file (`AppStyle.glass`).

| Where | What draws it |
|-------|---------------|
| iOS 26 and later | buttons: Apple's own Liquid Glass (`UIGlassEffect`); cards and the star count: our shader |
| Older iOS, Android 13 and later | our shader (`LensShader.kt`) |
| Android 12 | blur, with the lens drawn in steps |
| Android 8 to 11 | the lens drawn in steps, no blur; cards are nearly solid |

- Apple's glass is made in Swift (`ios/shared/LiquidGlass.swift`, shared by every Xcode
  project) and needs Xcode 26 or later to build in; an older Xcode falls back to our shader.
- Its buttons are real UIKit views above everything Compose draws, so a scene's `covered`
  flag swaps them for our glass while a card or the level list is in front.
- Keep glass to controls. Level tiles and how-to pages stay solid, and buttons on a glass
  card are solid too (`NoGlass`): glass on glass is hard to read.

### App flow

A single-game app runs through `ui/GameShell.kt`:

1. **Title screen**: the game's name, a tagline and a moving picture of the toy. It also has
   PLAY (or CONTINUE, showing the level you're on), LEVELS, sound and vibration toggles,
   and a help button.
2. **How to play**: a few illustrated pages. They show the first time PLAY is pressed,
   and again from the help button. The seen flag is the store key `seen.<prefix>howto`.
3. **Game**: a play bar at the top (home, level number and name, restart, levels), the
   timer, and a dot per ball or ring done.
4. **Level complete**: a card with confetti, stars, the time, a NEW BEST badge, what earns
   the next star, anything just unlocked, retry and NEXT.

### Stars, daily puzzle, collection

These keep players coming back. The logic is plain Kotlin in `core` (`Stars.kt`, `Daily.kt`,
`Unlocks.kt`); the screens are in `ui/Meta.kt`.

- **Stars.** Every level has time targets (`Targets`): solving it earns 1 star, finishing
  within the two-star time earns 2, and within the three-star time earns 3. The two-star
  time is twice the three-star one. The targets are first guesses worked out from what's on
  the level: `BallTargets.of` and `RingTargets.of`. Tune them once there are real play
  times. While playing, a badge shows the stars still in reach and the time to beat.
- **Daily puzzle.** Each day brings a new board (`DailyBoards`) or tank (`DailyTanks`),
  built from the day number, so everyone gets the same one. The day turns at the player's
  local midnight; #1 was 21 December 2026.
  - The daily screen shows the streak, the last seven days, today's stars, and how long
    until the next puzzle.
  - Missing one day doesn't break a streak, once a week. Daily stars add to the total.
- **Collection.** Total stars unlock looks:
  - **Ball Puzzle:** ball finishes (brass, copper, gold and more) and frame colours.
  - **Ring Toss:** ring sets and toy colours.

  The game reads the choice when it starts. The COLLECT tile shows a dot when something new
  has opened.

The store keys sit under each game's prefix (`ball.`, `rings.`):

| Keys | Holds |
|------|-------|
| `daily.best.<day>`, `daily.stars.<day>` | Each daily's best time and stars |
| `daily.streak`, `daily.last`, `daily.grace`, `daily.bestStreak` | The streak |
| `daily.stars` | All stars from dailies |
| `skin.<set>` | The item chosen from each set |
| `skin.seenStars` | The star total at the last visit to the collection |

For testing, `--ei dayShift N` (Android) pretends it is N days later.

System back steps back one screen at a time; on the title screen it closes the app.
Each game's look lives in one file: `BallPuzzleLook.kt` (a toy on a wooden desk) and
`RingTossLook.kt` (a toy at the seaside). Each holds the backdrop, colours, hero picture
and how-to pages. The render test writes every screen of the flow to
`playground/build/screenshots`.

| Game | Module | Engine |
|------|--------|--------|
| Ball Puzzle | `games/ballpuzzle` | `engine/DexterityBoard.kt`, `Levels.kt`, `HoleMazes.kt` |
| Ring Toss | `games/ringtoss` | `engine/ringtoss/RingTank.kt`, `RingLevel.kt`, `Hazards.kt`, `Expeditions.kt` |

Ring Toss has 27 levels and Ball Puzzle 22, each harder than the last. Each game's
test suite has a `levelsGetHarder` test that scores difficulty and fails if a level is
easier than the one before it. Progress is saved per game under a key prefix:

| Game | Prefix |
|------|--------|
| Ball Puzzle | `ball.` |
| Ring Toss | `rings.` |

### Ring Toss

A water ring-toss toy, played with the phone held upright. Two buttons fire water jets.
Tipping the phone moves the tank's "down", which steers the sinking rings.

- Rings are simulated in cross-section: a rigid bar with a solid end each side and an open
  middle. A peg can only get between the ends from above, over its tip, so threading,
  sliding down and stacking all come from plain collisions. Against each other, rings are
  solid end to end, since only a thin peg fits through a hole.
- Each jet runs at full power for 0.5 s, then drops to 35% while held, so tapping works
  better than holding.
- Neither jet reaches the middle of the floor alone. Both buttons together well water up
  there, so a ring that lands between two pegs isn't stuck.
- The first 12 levels have taller, shorter and offset pegs, colour sorts, shelves, and fish
  that swim across as moving obstacles. The jets stream bubbles.
- The 15 after them (`Expeditions`) are the hard ones: currents and tides, whirlpools,
  paddle wheels, pufferfish, jellyfish, vents that blow by themselves, pipes, sliding
  ledges, and pegs that walk or bob. All of it is in `Hazards.kt`, as pure functions of the
  tank's clock. Each level names a `Scene`, which only changes the colours.
- Solving a level opens the next two, so being stuck on one doesn't end the game.
- To add a level, put it in `Expeditions`. `SolvableTest` has a simulated player
  (`RingPlayer`) win it with only the two buttons and up to 40° of tilt, and prints how
  long it took: the yardstick for where it goes in the order.
- Debug launch: `adb shell am start -n com.akshayashokcode.pockettoys.ringtoss/.MainActivity`.

### Hole Maze levels (inside Ball Puzzle)

Ball Puzzle's level list (`BallPuzzleLevels`) alternates the dimple puzzles with hole
mazes. A hole maze is a tilt maze: one ball, a painted path, and holes either side of it. Levels are
built from the path's waypoints (`HoleMazes.build`). Holes sit a set distance from the
line at a set spacing, so the levels get harder by tightening those two numbers.

Red flags are checkpoints. Roll over one and falling in a hole restarts you there. The
last level has no checkpoints.

