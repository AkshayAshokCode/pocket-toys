package com.akshayashokcode.pockettoys

import com.akshayashokcode.pockettoys.engine.FixedTilt
import com.akshayashokcode.pockettoys.engine.Tuning
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Tilt by dragging, until the sensors are wired in (step 3), and on simulators.
 * Same feel as the Godot prototype's desktop mode: 14 design px of drag = 1°, up to
 * 30°, eased at 80°/s; letting go levels the board.
 */
class TouchTilt(private val tuning: Tuning) {
    val tilt = FixedTilt()

    private var targetX = 0f
    private var targetY = 0f
    private var degX = 0f
    private var degY = 0f
    private var dragX = 0f
    private var dragY = 0f

    /** [dx], [dy] in design px (the 1080-wide layout the prototype used). */
    fun dragBy(dx: Float, dy: Float) {
        dragX += dx; dragY += dy
        targetX = dragX / 14f; targetY = dragY / 14f
        val len = sqrt(targetX * targetX + targetY * targetY)
        if (len > 30f) { targetX *= 30f / len; targetY *= 30f / len }
    }

    fun release() {
        dragX = 0f; dragY = 0f; targetX = 0f; targetY = 0f
    }

    fun update(frameSeconds: Float) {
        val maxStep = 80f * frameSeconds
        val ex = targetX - degX
        val ey = targetY - degY
        val e = sqrt(ex * ex + ey * ey)
        if (e <= maxStep) { degX = targetX; degY = targetY } else { degX += ex / e * maxStep; degY += ey / e * maxStep }
        val deg = sqrt(degX * degX + degY * degY)
        val dir = if (deg > 0f) atan2(degY, degX) * 57.29578f else 0f
        tilt.set(deg, dir, tuning.deadZoneDeg)
    }
}
