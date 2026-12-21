package com.akshayashokcode.pockettoys.engine

import kotlin.math.asin
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Turns gravity readings into a 2D tilt of the board. Ported from the Godot
 * prototype (scripts/tilt_input.gd).
 *
 * The board is level when the phone lies flat, parallel to the ground. That reference
 * never moves: how the phone is held when a level starts makes no difference, so
 * the same tilt always rolls the balls the same way.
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

        // The share of gravity along the screen is the tilt away from flat.
        val len = sqrt(sx * sx + sy * sy + sz * sz)
        var tx = sx / len
        var ty = sy / len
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
}
