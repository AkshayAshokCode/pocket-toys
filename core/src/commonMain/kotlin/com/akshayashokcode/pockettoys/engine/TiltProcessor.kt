package com.akshayashokcode.pockettoys.engine

import kotlin.math.asin
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Turns gravity readings into a 2D tilt of the board. Ported from the Godot
 * prototype (scripts/tilt_input.gd).
 *
 * The board counts as level in the "neutral" pose, captured on the first reading and
 * again after [calibrate] (the LEVEL button), so the player can hold the phone at any
 * comfortable angle.
 *
 * Input frame, which each platform's sensor adapter must convert to (all in m/s²):
 * the true pull of gravity in screen axes, +x = toward the right edge,
 * +y = toward the bottom edge, +z = into the screen. A phone flat on a table, screen
 * up, reads (0, 0, +9.8); holding it with the bottom edge down gives +y.
 * - Android TYPE_GRAVITY/ACCELEROMETER report the reaction, in x right / y up /
 *   z out of screen: pass (-x, y, z).
 * - iOS CMDeviceMotion.gravity reports the true pull in g, in the same axes as Android:
 *   pass (x, -y, -z) · 9.80665.
 * Check both on a real device: Godot read the front-back axis inverted on Android.
 */
class TiltProcessor(private val tuning: Tuning) : Tilt {
    override var tiltX = 0f; private set
    override var tiltY = 0f; private set
    override var tiltDeg = 0f; private set
    override var jolt = 0f; private set

    /** Last raw gravity, for an axis-check readout. */
    var rawX = 0f; private set
    var rawY = 0f; private set
    var rawZ = 0f; private set

    private var sx = 0f
    private var sy = 0f
    private var sz = 0f
    private var hasSmoothed = false
    private var pendingCalibration = true

    // Rotation that takes the neutral pose to perfectly flat, as a 3x3 matrix (row-major).
    private val m = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    /** Takes the next reading as the new level pose. */
    fun calibrate() {
        pendingCalibration = true
    }

    /**
     * Feeds one frame of sensor data.
     *
     * @param gx gravity, in the frame described on the class
     * @param accelValid whether ax/ay/az hold a total-acceleration reading (gravity
     *   included, same frame) for jolt detection
     * @param dt seconds since the last call
     */
    fun update(
        gx: Float, gy: Float, gz: Float,
        ax: Float, ay: Float, az: Float, accelValid: Boolean,
        dt: Float,
    ) {
        rawX = gx; rawY = gy; rawZ = gz
        if (gx * gx + gy * gy + gz * gz < 1f) return // no sensor data yet

        if (!hasSmoothed) {
            sx = gx; sy = gy; sz = gz
            hasSmoothed = true
        }
        val tau = tuning.smoothing
        val k = if (tau <= 0.001f) 1f else 1f - exp(-dt / tau)
        sx += (gx - sx) * k
        sy += (gy - sy) * k
        sz += (gz - sz) * k

        if (pendingCalibration) setNeutral()

        // Rotate gravity so the neutral pose reads as perfectly flat.
        val len = sqrt(sx * sx + sy * sy + sz * sz)
        var tx = (m[0] * sx + m[1] * sy + m[2] * sz) / len
        var ty = (m[3] * sx + m[4] * sy + m[5] * sz) / len
        if (tuning.invertX) tx = -tx
        if (tuning.invertY) ty = -ty

        val mag = sqrt(tx * tx + ty * ty)
        tiltDeg = asin(mag.coerceIn(0f, 1f)) / DEG
        val dz = sinDeg(tuning.deadZoneDeg)
        if (mag <= dz) {
            tiltX = 0f; tiltY = 0f
        } else {
            val s = (mag - dz) / mag
            tiltX = tx * s; tiltY = ty * s
        }

        jolt = if (accelValid) {
            val jx = ax - gx
            val jy = ay - gy
            val jz = az - gz
            sqrt(jx * jx + jy * jy + jz * jz)
        } else 0f
    }

    /** Shortest-arc rotation from the smoothed gravity to straight down (±z). */
    private fun setNeutral() {
        val len = sqrt(sx * sx + sy * sy + sz * sz)
        val nx = sx / len
        val ny = sy / len
        val nz = sz / len
        // Rotate to whichever of ±z is nearer: works for either sign convention and
        // avoids the undefined 180° arc.
        val t = if (nz <= 0f) -1f else 1f
        // a = n, b = (0, 0, t): v = a × b, c = a · b, R = I + [v]× + [v]×² / (1 + c)
        val vx = ny * t
        val vy = -nx * t
        val vz = 0f
        val c = nz * t // ≥ 0, so 1 + c ≥ 1
        val f = 1f / (1f + c)
        // [v]× = [[0, -vz, vy], [vz, 0, -vx], [-vy, vx, 0]]
        // [v]×² = v vᵀ - |v|² I
        val vv = vx * vx + vy * vy + vz * vz
        m[0] = 1f + f * (vx * vx - vv); m[1] = -vz + f * vx * vy; m[2] = vy + f * vx * vz
        m[3] = vz + f * vy * vx; m[4] = 1f + f * (vy * vy - vv); m[5] = -vx + f * vy * vz
        m[6] = -vy + f * vz * vx; m[7] = vx + f * vz * vy; m[8] = 1f + f * (vz * vz - vv)
        pendingCalibration = false
    }
}
