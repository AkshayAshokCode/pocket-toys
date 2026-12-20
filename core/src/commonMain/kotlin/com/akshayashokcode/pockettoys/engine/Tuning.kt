package com.akshayashokcode.pockettoys.engine

/**
 * Live-tunable feel parameters. Defaults are the Godot prototype's (scripts/tuning.gd).
 * They haven't been tuned on a phone yet, so expect them to change.
 */
class Tuning {
    /** Scales the real rolling-ball acceleration (5/7 · g · sin θ). 1.0 = a real 10 cm board. */
    var gravityGain = 0.35f
    /** Low-pass time constant for the gravity vector, in seconds. Higher = smoother but laggier. */
    var smoothing = 0.05f
    /** Tilt below this angle counts as level. Hides hand tremor. */
    var deadZoneDeg = 0.4f
    /** Rolling resistance in px/s². Also static friction: a resting ball stays put until the tilt beats it. */
    var rollingFriction = 220f
    /** Extra velocity decay per second (air and surface drag). */
    var damping = 0.5f
    /** Fraction of speed kept after hitting the frame. */
    var wallBounce = 0.45f
    /** Fraction of speed kept in ball-to-ball hits. */
    var ballBounce = 0.6f
    /** Multiplies every dimple's grip (release angle, capture speed, jolt and knock limits). */
    var gripScale = 1f
    var haptics = true
    /** Overall sound volume, 0 = muted. */
    var sfxVolume = 0.8f
    /** Rolling sound volume, on top of the overall volume. */
    var rollVolume = 0.7f
    /** Flip an axis if the ball rolls the wrong way on a device. */
    var invertX = false
    var invertY = false

    fun resetDefaults() = copyFrom(Tuning())

    fun copyFrom(o: Tuning) {
        gravityGain = o.gravityGain; smoothing = o.smoothing; deadZoneDeg = o.deadZoneDeg
        rollingFriction = o.rollingFriction; damping = o.damping; wallBounce = o.wallBounce
        ballBounce = o.ballBounce; gripScale = o.gripScale; haptics = o.haptics
        sfxVolume = o.sfxVolume; rollVolume = o.rollVolume; invertX = o.invertX; invertY = o.invertY
    }
}
