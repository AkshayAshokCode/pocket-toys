package com.akshayashokcode.pockettoys.engine

/**
 * The board's tilt as the physics reads it.
 *
 * Board axes are screen axes: +x is the right edge, +y the bottom edge.
 */
interface Tilt {
    /** Board-plane gravity as sin(angle): +x = right edge down. Zero inside the dead zone. */
    val tiltX: Float
    /** Board-plane gravity as sin(angle): +y = bottom edge down. Zero inside the dead zone. */
    val tiltY: Float
    /** Total tilt away from the neutral pose, in degrees (dead zone not applied). */
    val tiltDeg: Float
    /** Shake strength in m/s² (acceleration beyond gravity). */
    val jolt: Float
}

/** A tilt set by hand: for tests and for the desktop/simulator, which have no sensor. */
class FixedTilt : Tilt {
    override var tiltX = 0f
    override var tiltY = 0f
    override var tiltDeg = 0f
    override var jolt = 0f

    /** Tilts the board [deg] degrees toward [dirDeg] (0 = right edge down, 90 = bottom edge down). */
    fun set(deg: Float, dirDeg: Float = 0f, deadZoneDeg: Float = 0f) {
        tiltDeg = deg
        val s = if (deg <= deadZoneDeg) 0f else sinDeg(deg) - sinDeg(deadZoneDeg)
        tiltX = s * cosDeg(dirDeg)
        tiltY = s * sinDeg(dirDeg)
    }
}
