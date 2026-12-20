package com.akshayashokcode.pockettoys.engine

import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals

class TiltProcessorTest {
    private val g = 9.80665f
    private val tuning = Tuning().apply { smoothing = 0f; deadZoneDeg = 0f }
    private val p = TiltProcessor(tuning)

    /** Gravity for a phone tipped [deg] about one axis from flat, screen up. */
    private fun feed(xDeg: Float = 0f, yDeg: Float = 0f, flatSign: Float = 1f, dt: Float = 1f / 60f) {
        val ax = xDeg * DEG
        val ay = yDeg * DEG
        val gx = sin(ax) * cos(ay) * g
        val gy = sin(ay) * g
        val gz = flatSign * cos(ax) * cos(ay) * g
        p.update(gx, gy, gz, 0f, 0f, 0f, false, dt)
    }

    @Test
    fun firstReadingIsLevel() {
        feed(xDeg = 25f, yDeg = 10f)
        assertEquals(0f, p.tiltX, 1e-5f)
        assertEquals(0f, p.tiltY, 1e-5f)
        assertEquals(0f, p.tiltDeg, 0.01f)
    }

    @Test
    fun rightEdgeDownIsPositiveX() {
        feed()
        feed(xDeg = 10f)
        assertEquals(sin(10f * DEG), p.tiltX, 1e-4f)
        assertEquals(0f, p.tiltY, 1e-4f)
        assertEquals(10f, p.tiltDeg, 0.01f)
    }

    @Test
    fun bottomEdgeDownIsPositiveY() {
        feed()
        feed(yDeg = 7f)
        assertEquals(0f, p.tiltX, 1e-4f)
        assertEquals(sin(7f * DEG), p.tiltY, 1e-4f)
    }

    @Test
    fun worksWithEitherFlatSign() {
        feed(flatSign = -1f)
        feed(xDeg = 10f, flatSign = -1f)
        assertEquals(10f, p.tiltDeg, 0.01f)
    }

    @Test
    fun neutralPoseHeldAtAnAngleCountsAsLevel() {
        feed(yDeg = 35f)
        feed(yDeg = 35f)
        assertEquals(0f, p.tiltDeg, 0.01f)
        feed(yDeg = 45f)
        assertEquals(10f, p.tiltDeg, 0.05f)
        assertEquals(1f, p.tiltY / kotlin.math.abs(p.tiltY))
    }

    @Test
    fun calibrateTakesTheNextReadingAsLevel() {
        feed()
        feed(xDeg = 12f)
        assertEquals(12f, p.tiltDeg, 0.01f)
        p.calibrate()
        feed(xDeg = 12f)
        assertEquals(0f, p.tiltDeg, 0.01f)
    }

    @Test
    fun deadZoneHidesTremorAndShrinksTilt() {
        tuning.deadZoneDeg = 0.4f
        feed()
        feed(xDeg = 0.3f)
        assertEquals(0f, p.tiltX)
        assertEquals(0.3f, p.tiltDeg, 0.01f, "tiltDeg ignores the dead zone")
        feed(xDeg = 5f)
        assertEquals(sin(5f * DEG) - sin(0.4f * DEG), p.tiltX, 1e-4f)
    }

    @Test
    fun invertFlipsAnAxis() {
        tuning.invertX = true
        feed()
        feed(xDeg = 10f)
        assertEquals(-sin(10f * DEG), p.tiltX, 1e-4f)
    }

    @Test
    fun smoothingLagsBehindAStep() {
        tuning.smoothing = 0.05f
        feed()
        feed(xDeg = 10f, dt = 0.05f) // one time constant: 1 - 1/e of the way
        assertEquals(sin(10f * DEG) * 0.632f, p.tiltX, 0.01f)
        repeat(30) { feed(xDeg = 10f, dt = 0.05f) }
        assertEquals(10f, p.tiltDeg, 0.05f)
    }

    @Test
    fun joltIsAccelerationBeyondGravity() {
        p.update(0f, 0f, g, 3f, 4f, g, true, 1f / 60f)
        assertEquals(5f, p.jolt, 1e-4f)
        p.update(0f, 0f, g, 3f, 4f, g, false, 1f / 60f)
        assertEquals(0f, p.jolt)
    }

    @Test
    fun ignoresEmptyReadings() {
        p.update(0f, 0f, 0f, 0f, 0f, 0f, false, 1f / 60f)
        feed(xDeg = 20f)
        assertEquals(0f, p.tiltDeg, 0.01f, "first real reading becomes level")
    }
}
