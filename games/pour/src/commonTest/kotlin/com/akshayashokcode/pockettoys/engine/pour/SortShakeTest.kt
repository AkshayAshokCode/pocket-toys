package com.akshayashokcode.pockettoys.engine.pour

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

class SortShakeTest {
    @Test
    fun aShakyHandDoesNotJitterTheTube() {
        val rnd = Random(3)
        val t = SortTable(SortLevels.FIRST)
        var phi = 0f
        fun frame() {
            val p = phi + (rnd.nextFloat() - 0.5f) * 1.2f
            val a = p * PI.toFloat() / 180f
            t.update(1f / 60f, sin(a) * 9.80665f, cos(a) * 9.80665f)
        }
        repeat(60) { frame() }
        t.press(t.tubes[0].x, t.tubes[0].y + 200f); repeat(20) { frame() }
        t.drag(t.tubes[2].homeX); repeat(25) { frame() }
        t.release(); repeat(25) { frame() }
        for (i in 0 until 60) { phi = 13f * i / 60f; frame() }
        val tube = t.tubes[0]
        var lastA = tube.angle; var lastX = tube.x
        var turn = 0f; var slide = 0f
        repeat(120) {
            frame()
            turn += abs(tube.angle - lastA) * 57.3f; slide += abs(tube.x - lastX)
            lastA = tube.angle; lastX = tube.x
        }
        println("SHAKE per frame: turn ${turn / 120}° slide ${slide / 120} units; spilled=${t.spilled}")
        assertTrue(turn / 120 < 0.3f, "tube turns too much per frame")
        assertTrue(slide / 120 < 2.5f, "tube slides too much per frame")
    }
}
