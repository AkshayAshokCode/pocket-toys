# Sensor Games: Research & Opportunity Map

Dec 8, 2026 · @Akshay

## Summary

Build a Godot 4 sort-puzzle game where tilt controls how much you pour, and where every pour has physically accurate sound and haptics. Then grow it into a hub of sensor mini-games. Sort is a huge, fast-growing genre with a commodity mechanic, and "satisfying feel" is the one axis where a solo developer can beat the clones.

- **Market:** the Sort puzzle subgenre had about 1B downloads and about $280M revenue in 2025, up 176% year over year. Magic Sort alone made about $50M ([Naavik](https://naavik.co/digest/how-niche-subgenres-are-reshaping-the-mobile-puzzle-market/)). The leaders win through cheap user acquisition and ads, not creativity.
- **Gap:** nobody owns "physical" sort. Every competitor uses tap-to-pour with stock splash sounds. Tilt pouring, procedural pour audio and rich haptics are unclaimed.
- **Sensor lesson:** tilt works when it is the whole game (Doodle Jump, Heads Up!) or a skill layer on top of touch. It fails when it replaces a tap. Microphone (blow) games exist but get bad reviews for unreliable detection.
- **Signature feature:** pour audio whose pitch rises as the bottle fills, which is real physics players recognise instantly, synced to haptics that build as the bottle tops up.
- **First build:** *Tilt Sort*, with classic tap levels plus precision tilt levels. It ships alone first; the mini-game hub comes after it shows retention.

## Sensor and hardware inventory

Every phone has motion sensors, a microphone, cameras and a vibration motor, so these are safe to design around. Barometer, proximity and TrueDepth vary by device and need fallbacks.

| Input | What it gives | Game uses | Availability | Watch out for |
| --- | --- | --- | --- | --- |
| Accelerometer / gravity | Device tilt and linear shake | Pour angle, roll a marble, shake to mix | All phones | Axis sign and units differ: m/s² on Android, g on iOS ([Godot issue](https://github.com/godotengine/godot-docs/issues/9275)) |
| Gyroscope | Rotation rate, precise orientation | Aim, steer, twist to unscrew | Nearly all | Drift; calibrate a neutral pose |
| Magnetometer | Compass heading | Turn-to-face puzzles, treasure hunt | Most | Interference from metal and cases |
| Microphone | Loudness, pitch | Blow to fly, hum to tune, clap | All | Noisy places, permission prompt, unreliable blow detection |
| Front camera + face/hand tracking | Head pose, blinks, smiles, hand pose | Lean to dodge, blink to jump | All (ARKit face tracking needs TrueDepth) | Battery, privacy, lighting |
| Rear camera / AR | World tracking, planes | Pour into real cups, AR table games | ARKit / ARCore devices | Big scope jump |
| Haptics | Taps, rumbles, textures | Pour flow, "bottle full" click, impact | All; rich haptics on iPhone 8+ and newer Android | Not on most iPads; cheap Android motors only do on/off |
| Barometer | Air pressure | Rarely useful in games | Some | Skip |
| Proximity / light | Near/far, ambient light | Wave to pass, "lights out" mode | Most | Low resolution, gimmicky |
| Step counter / GPS | Steps, location | Walk to earn energy, Pokémon GO-style play | All | Different genre; out of scope |

In Godot 4, `Input.get_accelerometer()`, `get_gravity()`, `get_gyroscope()` and `get_magnetometer()` read these directly on Android and iOS ([docs](https://docs.godotengine.org/en/4.4/classes/class_input.html)). On Android, each sensor must first be enabled in Project Settings.

## Market scan

Sensor games that hit share one trait: the sensor is the whole idea and needs zero explanation. The rest are novelty apps with few ratings.

| Game | Sensor | Result | Lesson |
| --- | --- | --- | --- |
| [Doodle Jump](https://apps.apple.com/gb/app/doodle-jump/id307727765) | Tilt | First App Store game past 5M paid sales ([PocketGamer.biz](https://www.pocketgamer.biz/news/21770/doodle-jump-breaks-the-five-million-paid-sales-barrier/)) | Tilt as the only control, tuned to feel precise |
| [Heads Up!](https://appsamurai.com/blog/mobile-app-success-story-heads-up/) | Tilt (phone on forehead) | Major hit; tilt down = correct, up = pass | Turns the phone into a party prop; a gesture is the whole UI |
| Labyrinth | Tilt | Early iPhone classic ([Stuff](https://www.stuff.tv/?p=195556)) | A physical toy translated directly |
| N.O.V.A. 2 / Modern Combat 2 | Gyro aim | Praised as immersive ([AppAdvice](https://appadvice.com/appguides/show/gyroscope-games)) | Gyro works as a fine-tuning layer on top of touch |
| [Flappy Blow](https://apps.apple.com/us/app/flappy-blow/id1214737564), [Breezy Plane](https://apps.apple.com/us/app/breezy-plane/id1639073775) | Mic blow | Few ratings; reviews complain the mic "doesn't even work" | Blow detection is fragile; always offer touch fallback |
| [Tilt it! Kids Motion Games](https://apps.apple.com/us/app/-/id6760417182) | Tilt + gyro | Six mini-games, released 2026 | Direct precedent for a sensor mini-game hub, aimed at kids |
| [FaceJoy](https://apps.apple.com/us/app/id1494657835) | TrueDepth face | Niche | Novel, but few devices and a privacy explanation needed |

### The Sort genre you'd enter

- About 1B downloads and about $280M in 2025, the fifth-largest puzzle subgenre ([Naavik](https://naavik.co/digest/how-niche-subgenres-are-reshaping-the-mobile-puzzle-market/)).
- Magic Sort holds about 18% of that revenue and Hexa Sort about 7%. Over a dozen others make $5–15M per year, so revenue is spread out rather than winner-takes-all.
- Monetisation is hybrid: frictionless early levels, then bottlenecks paid with rewarded ads or IAP.
- US day-30 retention is only about 8%. Long-term engagement is weak, which leaves room for better feel and daily hooks.
- Naavik notes the barrier to entry is creative, not financial, and new twists keep appearing (Sand Loop, Yarn Flow).

### Research on tilt vs touch

A 2017 study found tilt-based movement nearly matched touch, but tilt-based aiming or orientation hurt players ([Teather et al.](https://www.yorku.ca/mack/ec2017.html)). A 2014 study found tilt beat face tracking on performance, though players called face tracking innovative ([Cuaresma & MacKenzie](https://www.yorku.ca/mack/ieeegem2014b.html)). Takeaway: use tilt for one continuous value (pour rate, roll speed), not for pointing.

## Game concepts by sensor

The strongest concepts reuse one physics engine (liquids, marbles) and map a sensor to a single continuous value. Effort assumes a solo developer working in Godot.

| Concept | Sensor | Core mechanic | Why it hooks | Effort | Risk |
| --- | --- | --- | --- | --- | --- |
| **Tilt Sort** | Tilt + haptics | Classic sort; tilt angle sets pour rate for partial pours | Proven genre plus a skill layer | 4–6 weeks | Low |
| **Measure Up** | Tilt | Fill bottles exactly to a line without overflowing | Precision, "one more try" | 1–2 weeks (reuses Tilt Sort) | Low |
| **Marble Maze** | Gyro / tilt | Roll a marble through holes and gates | Labyrinth nostalgia, daily mazes | 2–3 weeks | Low |
| **Steady Hand** | Accelerometer | Carry a full glass through a course without spilling | Tense, funny fails, shareable | 2 weeks | Low |
| **Shake Mixer** | Shake | Shake to blend two colours into a target shade | Physical and satisfying, great sound | 1–2 weeks | Medium (shake fatigue) |
| **Compass Hunt** | Magnetometer | Turn your body to find a hidden "signal" | Moves people, good for kids | 1 week | Medium (calibration) |
| **Blow Boat** | Mic | Blow to sail a paper boat through a stream | Charming, kid-friendly | 1–2 weeks | High (mic reliability) |
| **Hum Tuner** | Mic pitch | Hum a note to fill a bottle to that pitch | Unique; ties to pour audio | 2–3 weeks | High (noisy places) |
| **Head Dodge** | Front camera face tracking | Lean your head to dodge obstacles | Novel, streamable | 3–4 weeks | High (battery, privacy) |
| **Gesture Spells** | Motion + on-device ML (your HAR work) | Swing the phone in shapes to cast spells | Your AI specialisation as gameplay | 4–6 weeks | Medium |
| **Party Pass** | Tilt | Pass-the-phone party games (Heads Up! style) | Social and viral | 2–3 weeks | Medium (crowded) |

### Combined mechanics

- **Tilt + tap:** select bottles by tapping and pour by tilting. This keeps the speed of tap with the skill of tilt.
- **Haptics as information:** a stronger buzz as the bottle nears full lets players pour by feel, an accessibility win too.
- **Audio as information:** pitch rises as the bottle fills, so experts can pour by ear.
- **Daily challenge:** one hand-made precision level per day with a shareable score.

### Dexterity puzzle: tilt-to-sort balls

This is the strongest original concept in the list: a 135-year-old proven toy whose digital versions are all small, dated apps, and whose core is a tilt-only mechanic with no tap equivalent.

**The toy.** A palm-sized case with a clear lid, steel balls and shallow holes; you tilt to seat each ball without jolting the seated ones out. The genre took off with Charles Crandall's Pigs in Clover, patented in 1889, where marbles are guided through rings into a central pen ([Wikipedia](https://en.wikipedia.org/wiki/Ball-in-a-maze_puzzle), [The Strong](https://www.museumofplay.org/?p=7322)). By 1890 its maker reported more than 8,000 orders a day ([Cabinet](https://cabinetmagazine.org/issues/45/levine_helfand.php)), and museums call it "the first mobile game" to go viral.

**Existing digital versions**

| App | Twist | Signal |
| --- | --- | --- |
| [BallPuzzle](https://apps.apple.com/us/app/ballpuzzle/id299132464?uo=4) | Faithful retro copy; balls fall out if tilted too far | iOS 2-era; 2.5 stars from 839 ratings; reviews ask for level flow |
| [Tilt Roll Pets](https://apps.apple.com/kw/app/tilt-roll-pets/id1170592900) | Easy mode keeps balls stuck; hard mode lets them escape | Small, cute-picture variant |
| [Rolling Balls](https://apps.apple.com/in/app/id1281535406) | Coloured balls to matching holes; mistakes spawn extra balls; moving holes | 2.7 stars from 3 ratings |
| [Amazeballz](https://apps.apple.com/py/app/id6759067206) | Felt board; wrong hole holds a ball briefly then shoots it out; flip phone to restart | New, no ads or IAP |
| [Tip & Tumble](https://apps.apple.com/bt/app/tip-tumble/id925694379) | Logic variant: each tip stays until balls stop; 90 hand-made puzzles | Shows a no-dexterity puzzle mode works |

The gap: none of these has modern polish, a level progression players praise, rich audio-haptics or a sort-genre structure. Colour matching (Rolling Balls, Amazeballz) is already validated as the natural "sort" hook.

**Design for a modern version**

- **Two modes from one engine:** *Dexterity* (real-time tilt, protect seated balls) and *Logic* (Tip & Tumble style: each tilt slides all balls until they stop, solve in fewest tilts). Logic mode doubles as the accessible, play-anywhere mode.
- **Hole grip:** each hole has a release angle (shallow about 15°, deep about 40°) plus a jolt threshold from the accelerometer. Show grip with hole depth shading.
- **Colour sort:** balls must reach matching holes; a wrong hole holds the ball until a shake pops it out.
- **Progression twists:** moving holes, magnets, one-way gates, ice (low friction), sand (high friction), a dome lid that limits how far balls bounce.
- **Daily puzzle:** one fixed board per day, scored on time and number of re-escapes.

**Sound and haptics**

- Steel-on-plastic rolling loop, pitch and volume tied to ball speed.
- Distinct click plus sharp haptic transient when a ball seats; a softer rattle when a ball wobbles at a hole edge, warning it is about to pop out.
- Clack and thud haptic when balls collide or hit the case wall.
- Optional retro skins (tin clown face, baseball diamond) for nostalgia, all original art.

**Fit:** same tilt input, ball physics and haptics plugin as Marble Maze, so it adds about 2–3 weeks after Tilt Sort. Consider leading with it: it is more original than water sort, and nostalgia videos ("remember this toy?") are strong organic marketing.

### Water ring toss

The button-and-bubbles toy is TOMY's water game, launched in 1976 and sold under the Waterful name ([SuperJump](https://www.superjumpmagazine.com/tomys-innovation-led-the-early-handheld-gaming-market/)). Pressing a button sent a jet through the water that lifted the rings, and players tried to land them on hooks; tilting the case to steer them was the unofficial trick ([Lite 98.7](https://lite987.com/do-you-remember-tomy-waterful-games/)). Themes ranged from basketball and soccer to fishing ([Do You Remember](https://www.doyouremember.co.uk/memory/waterfuls)).

**It maps to a phone almost perfectly:** tap or hold a button to fire bubbles, tilt to steer the sinking rings. Hold duration can set jet strength, just as the arcade version keeps a pressure-sensitive pump ([Arcade Heroes](https://arcadeheroes.com/2018/05/07/tomy-waterfuls-ring-toss-redemption-game-by-ice-and-toccata-gaming-international-updates/)).

**Existing digital versions** are many but small: [Toss The Ring](https://apps.apple.com/bg/app/toss-the-ring/id1633956747) (button plus tilt, sea-animal shapes), [WaterRing](https://apps.apple.com/lb/app/waterring/id557528888) (gyro or touch, 4 levels), [Water Ring Toss by MesharkGame](https://apps.apple.com/ml/app/water-ring-toss-by-mesharkgame/id6504848126) (ring toss plus match-3), [Water Rings – Toss It!](https://apps.apple.com/dk/app/app/id1523682659) and [Splash! – Waterful Ring Toss](https://apps.apple.com/in/app/id1577849629). Most have too few ratings to show a score. The niche is proven nostalgic but nobody has nailed the physics, sound or progression.

**Modern design**

- **Two thumbs, two jets:** left and right buttons fire from each side, like the two-button originals; tilt steers.
- **Sort twist:** coloured rings onto matching pegs, or rings stacked in colour order on one peg. This ties it to the sort genre.
- **Real water feel:** rings drift and wobble with drag; bubbles rise with sound; muffled underwater audio; a satisfying "clink" plus haptic when a ring seats.
- **Moving targets:** swimming fish, rotating pegs, currents.
- **Daily challenge:** fewest presses to land all rings.

**Trademark note:** TOMY still uses the Waterful name (including a licensed arcade machine), so use a generic name and original look.

### Other childhood toys that map to phone sensors

| Toy | Original input | Phone version | Sensor | Fit |
| --- | --- | --- | --- | --- |
| Water ring toss (1976) | Buttons + tilt | Above | Touch + tilt | High |
| Dexterity puzzle (1889) | Tilt | Above | Tilt | High |
| Etch A Sketch (1960) | Two knobs; turn upside down and shake to erase ([Wikipedia](https://en.wikipedia.org/wiki/Etch_A_Sketch)) | Two-dial drawing puzzles: trace a shape in one line; shake to erase | Touch dials + shake | Medium; over 100M sold ([History](https://www.history.com/articles/etch-a-sketch-toy-history)) |
| Bop It (1996) | Bop, twist, pull on command, speeding up ([Wikipedia](https://en.wikipedia.org/wiki/Bop_It)) | "Tap it, tilt it, shake it, flip it, blow it" reflex game | All motion sensors + mic | High; uses every sensor, great party game |
| Simon (1978) | Repeat light-and-tone sequences ([Wikipedia](<https://en.wikipedia.org/wiki/Simon_(game)>)) | Repeat sequences of gestures (tilt left, shake, flip) | Motion | Medium; easy to build |
| Magic 8 Ball | Shake for an answer | Shake-for-answer toy | Shake | Low; novelty only |
| Snow globe | Shake, watch it settle | Relaxing shake toy with particle physics | Shake + tilt | Low as a game; nice as a calm mode |

**Pattern:** the toys that last pair one physical action with satisfying physics and sound. A *Pocket Toys* collection (dexterity puzzle, ring toss, motion Bop-style reflex game) is a stronger hub identity than generic "sensor games", and nostalgia gives it free marketing. Use generic names: Bop It, Simon and Etch A Sketch are trademarks.

## Sound and haptics design

Make the pour sound rise in pitch as the target bottle fills, because that is what real bottles do and players' ears already know it. As a bottle fills, the air column shortens and the resonant pitch goes up ([Science Friday](https://www.sciencefriday.com/segments/world-sound-bottle-sing/)). The pouring sound behaves like a pipe closed at one end, with pitch set by the remaining air length ([arXiv 2411.11222](https://arxiv.org/pdf/2411.11222)).

### Pour audio recipe

1. **Base layer:** a looping recorded stream of water, volume tied to flow rate from the tilt angle.
2. **Resonance layer:** a band-pass filter or pitch shift whose frequency follows air-column length. For a closed pipe, f ≈ c / (4 × L), with c ≈ 343 m/s and L = empty height, scaled to sound pleasant.
3. **Bubbles ("glug"):** short random blips during fast pours. Higher pitch for smaller bottles.
4. **Events:** a soft cork "pop" plus a chime when a bottle completes, a splash on overflow, a glass clink when bottles touch.
5. **Musical twist:** tune each colour's "full" pitch to a scale so a finished level plays a chord.

### Haptics plan

| Moment | iOS (Core Haptics) | Android | Feel |
| --- | --- | --- | --- |
| Pouring | Continuous event, intensity = flow rate | Waveform with amplitude, or repeated `TICK` primitives | A gentle hum that tracks the pour |
| Bottle near full | Rising sharpness | `SLOW_RISE` primitive | Warning without looking |
| Layer / bottle complete | Sharp transient | `CLICK` primitive | Crisp confirmation |
| Overflow / spill | Heavy transient | `THUD` primitive | Mistake you can feel |
| Level win | Short AHAP pattern synced to the chime | Composed primitives | Reward |

- Android primitives like `SLOW_RISE`, `QUICK_FALL` and `TICK` combine through `VibrationEffect.Composition` ([Android docs](https://developer.android.com/reference/android/os/VibrationEffect.Composition.html)). A composition with even one unsupported primitive fails entirely, so check support and fall back ([Android docs](https://developer.android.com/develop/ui/views/haptics/custom-haptic-effects?authuser=7)).
- Devices without amplitude control round every non-zero amplitude to 100%, so design an on/off fallback ([Android docs](https://developer.android.com/develop/ui/views/haptics/custom-haptic-effects)).
- Core Haptics needs an iPhone 8 or later; most iPads have no haptics, so audio must carry the feedback there.

### Asset sources

- Record your own pours with a phone mic in a quiet room: cheap, unique, and a good build-in-public video.
- Free libraries such as Freesound (check each clip's licence, preferring CC0) for splashes and cork pops.
- Godot's `AudioEffectFilter` and `AudioStreamPlayer.pitch_scale` cover the resonance layer without extra plugins.

## Motion-control UX pitfalls

Most sensor games fail on comfort and reliability, not on the idea. Design every control so it works in bed, on a metro and lying sideways.

| Pitfall | Fix |
| --- | --- |
| Tilting turns the screen away from the eyes | Keep the useful range small (about 10–35°) and add a visual pour meter |
| "Neutral" differs by posture | Recalibrate neutral each time a pour starts, and offer a recalibrate button |
| Tilt is slower than tap over 30–60 moves | Tap stays the default for classic levels; tilt only where it adds skill |
| Jitter and drift | Low-pass filter plus a dead zone; read the gravity vector rather than raw acceleration |
| Screen auto-rotates mid-pour | Lock orientation during play |
| Mic fails in noise | Calibrate the room noise floor first; always offer touch as an alternative |
| Motor or comfort limits | Touch-only mode for every level; respect Reduce Motion |
| Battery and heat (camera, high sensor rate) | Sample sensors only during active play; pause in menus |
| Players don't discover tilt | A 5-second interactive tutorial on first tilt level, not a text screen |

## Tech stack for Android and iOS

Godot 4 is the pick: free, one codebase for both stores, built-in sensor reads and 2D physics. Rich haptics are the one gap, so plan a thin native plugin for them.

| Option | Sensors | Rich haptics | Liquid / physics | Fit for you |
| --- | --- | --- | --- | --- |
| **Godot 4** | Built in: accelerometer, gravity, gyro, magnetometer | Basic `vibrate_handheld(duration, amplitude)`; rich haptics need a native plugin | Good 2D physics, shaders for liquid | Best; you already know it |
| Unity | Input System sensors | Paid assets or native plugins | Strong | Heavier than needed; you know C# |
| KMP + Compose Multiplatform | Write `expect/actual` per platform | Full native access | Weak for physics; draw it yourself | Good for grid puzzles, poor for liquids |
| Native twice (SpriteKit + Android) | Full | Full | Good | Two codebases; too slow solo |

### Godot implementation notes

- Read `Input.get_gravity()` for tilt angle; it is smoother than raw accelerometer data ([Godot PR](https://github.com/godotengine/godot/pull/7127)).
- `vibrate_handheld` now takes an amplitude argument ([commit](https://remotebranch.eu/Stowage/godot/commit/789c6ebdfd72ec9141e04ef162471983e7fdee94)), enough for a first prototype.
- For Core Haptics and Android compositions, write a small plugin in Swift and Kotlin with one API: `play_pour(intensity)`, `play_click()`, `play_thud()`. Your Android expertise makes the Kotlin side easy, and it is a reusable open-source library.
- Liquid look: stacked colour bands in a bottle shader with a sloshing surface driven by the tilt vector. Full fluid simulation isn't needed.
- Level generation: generate from a solved state with reverse random moves, and verify each level is solvable.

## Business: positioning, money, discovery, risks

Compete on feel and organic reach, never on ad spend. Magic Sort's reported $0.50 Android cost per install ([Naavik](https://naavik.co/digest/how-niche-subgenres-are-reshaping-the-mobile-puzzle-market/)) is a paid-acquisition game a solo developer cannot fund.

**Positioning:** "The sort puzzle you can feel and hear." Searchable hooks: *water sort*, *tilt*, *relaxing*, *ASMR*.

**Monetisation**

- Free, with optional rewarded ads for an extra bottle or undo; no forced interstitials mid-level.
- One-time "remove ads" purchase plus cosmetic bottle and liquid packs (glass, lava, potion).
- Later: an optional premium pass for the daily challenge archive.

**Discovery without ad spend**

- ASMR-style short videos of pours with sound, which suit Shorts and Reels.
- Build-in-public posts on the custom pour audio and the haptics plugin.
- Apple and Google editorial: polish, accessibility options and no dark patterns raise featuring chances.
- Cross-promote from your sensor app's existing users.

**Risks**

| Risk | Mitigation |
| --- | --- |
| Seen as "another Water Sort clone" | Lead every screenshot and video with tilt, sound and haptics |
| Tilt feels like a chore | Tilt only on its own level type; tap is the default |
| App Store copycat rejection | Original art, name and mechanics; no Magic Sort look-alikes |
| Low organic installs | Validate with a web demo and social videos before full build |
| Scope creep into a 20-game hub | Hub only after Tilt Sort reaches a set retention target |

## Roadmap

Ship Tilt Sort in about 10 weeks, and expand only when each gate is met. Each phase ends with a go/no-go check, so effort follows evidence.

1. **Feel prototype (weeks 1–2):** one bottle pair, tilt pour, resonance audio, basic haptics, on a real phone.
   - Gate: pouring feels satisfying to 5 testers without explanation.
2. **Core game (weeks 3–6):** level generator, 100 tap levels, 20 tilt precision levels, settings (tap/tilt, haptics, sound).
   - Gate: a closed test shows day-1 retention of 35% or more.
3. **Polish and launch (weeks 7–10):** native haptics plugin, cosmetics, remove-ads IAP, store page with a pour video, launch on both stores.
   - Gate: day-7 retention of 10% or more, and organic installs growing week over week.
4. **Daily challenge plus Measure Up (months 3–4):** adds a habit loop and the second sensor mode inside the same app.
5. **Sensor hub (month 5 on):** add Marble Maze and Steady Hand as modes; spin off whichever mode players use most.

### Launch lineup

- [ ] Tilt Sort: classic tap levels plus tilt precision levels
- [ ] Daily precision challenge with shareable result
- [ ] Pour audio with rising pitch and musical chords
- [ ] Haptics on both platforms with fallbacks
- [ ] Touch-only accessibility mode

## Sources

- [How niche subgenres are reshaping the mobile puzzle market — Naavik](https://naavik.co/digest/how-niche-subgenres-are-reshaping-the-mobile-puzzle-market/)
- [Doodle Jump breaks five million paid sales — PocketGamer.biz](https://www.pocketgamer.biz/news/21770/doodle-jump-breaks-the-five-million-paid-sales-barrier/)
- [Heads Up! success story — AppSamurai](https://appsamurai.com/blog/mobile-app-success-story-heads-up/)
- [Best gyroscope games — AppAdvice](https://appadvice.com/appguides/show/gyroscope-games)
- [15 best motion-control game apps — Stuff](https://www.stuff.tv/?p=195556)
- [Flappy Blow — App Store](https://apps.apple.com/us/app/flappy-blow/id1214737564)
- [Breezy Plane — App Store](https://apps.apple.com/us/app/breezy-plane/id1639073775)
- [Tilt it! Kids Motion Games — App Store](https://apps.apple.com/us/app/-/id6760417182)
- [FaceJoy — App Store](https://apps.apple.com/us/app/id1494657835)
- [Tilt-touch synergy (Teather, Roth, MacKenzie 2017)](https://www.yorku.ca/mack/ec2017.html)
- [Tilt-input vs facial tracking (Cuaresma, MacKenzie 2014)](https://www.yorku.ca/mack/ieeegem2014b.html)
- [When your wine bottle sings — Science Friday](https://www.sciencefriday.com/segments/world-sound-bottle-sing/)
- [The Sound of Water: Inferring Physical Properties from Pouring Liquids — arXiv](https://arxiv.org/pdf/2411.11222)
- [VibrationEffect.Composition — Android Developers](https://developer.android.com/reference/android/os/VibrationEffect.Composition.html)
- [Create custom haptic effects — Android Developers](https://developer.android.com/develop/ui/views/haptics/custom-haptic-effects)
- [Input class — Godot docs](https://docs.godotengine.org/en/4.4/classes/class_input.html)
- [Accelerometer conventions issue — Godot docs GitHub](https://github.com/godotengine/godot-docs/issues/9275)
- [Implement amplitude for vibrate\_handheld — Godot commit](https://remotebranch.eu/Stowage/godot/commit/789c6ebdfd72ec9141e04ef162471983e7fdee94)

* [Ball-in-a-maze puzzle — Wikipedia](https://en.wikipedia.org/wiki/Ball-in-a-maze_puzzle)
* [The first mobile game goes viral: Pigs in Clover — The Strong Museum of Play](https://www.museumofplay.org/?p=7322)
* [In the Palm of Your Hand: a brief history of dexterity games — Cabinet](https://cabinetmagazine.org/issues/45/levine_helfand.php)
* [BallPuzzle — App Store](https://apps.apple.com/us/app/ballpuzzle/id299132464?uo=4)
* [Tilt Roll Pets — App Store](https://apps.apple.com/kw/app/tilt-roll-pets/id1170592900)
* [Rolling Balls — App Store](https://apps.apple.com/in/app/id1281535406)
* [Amazeballz: Tilt Puzzle — App Store](https://apps.apple.com/py/app/id6759067206)
* [Tip & Tumble — App Store](https://apps.apple.com/bt/app/tip-tumble/id925694379)

- [Tomy's innovation led the early handheld gaming market — SuperJump](https://www.superjumpmagazine.com/tomys-innovation-led-the-early-handheld-gaming-market/)
- [Do you remember TOMY Waterful games? — Lite 98.7](https://lite987.com/do-you-remember-tomy-waterful-games/)
- [Waterfuls — Do You Remember](https://www.doyouremember.co.uk/memory/waterfuls)
- [TOMY Waterfuls Ring Toss redemption game — Arcade Heroes](https://arcadeheroes.com/2018/05/07/tomy-waterfuls-ring-toss-redemption-game-by-ice-and-toccata-gaming-international-updates/)
- [Toss The Ring — App Store](https://apps.apple.com/bg/app/toss-the-ring/id1633956747)
- [WaterRing — App Store](https://apps.apple.com/lb/app/waterring/id557528888)
- [Water Ring Toss by MesharkGame — App Store](https://apps.apple.com/ml/app/water-ring-toss-by-mesharkgame/id6504848126)
- [Water Rings – Toss It! — App Store](https://apps.apple.com/dk/app/app/id1523682659)
- [Splash! – Waterful Ring Toss — App Store](https://apps.apple.com/in/app/id1577849629)
- [Etch A Sketch — Wikipedia](https://en.wikipedia.org/wiki/Etch_A_Sketch)
- [How Etch A Sketch became one of the most popular toys — History](https://www.history.com/articles/etch-a-sketch-toy-history)
- [Bop It — Wikipedia](https://en.wikipedia.org/wiki/Bop_It)
- [Simon (game) — Wikipedia](<https://en.wikipedia.org/wiki/Simon_(game)>)
