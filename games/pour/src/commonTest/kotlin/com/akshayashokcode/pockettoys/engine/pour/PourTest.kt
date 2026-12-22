package com.akshayashokcode.pockettoys.engine.pour

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PourTest {
    private fun PourTable.tilt(deg: Float, seconds: Float = 1f / 60f) {
        val a = deg * PI.toFloat() / 180f
        repeat(max(1, (seconds * 60).toInt())) { update(1f / 60f, sin(a) * 9.80665f, cos(a) * 9.80665f) }
    }

    @Test
    fun liquidRestsInTheJugWhenUpright() {
        val t = PourTable(PourLevels.FIRST)
        t.tilt(0f, 3f)
        assertEquals(PourLevels.FIRST.drops, t.inJug)
        assertEquals(0, t.spilled)
        // Calm: no boiling.
        val f = t.fluid
        val mean = (0 until f.count).map { sqrt(f.vx[it] * f.vx[it] + f.vy[it] * f.vy[it]) }.average()
        assertTrue(mean < 60.0, "liquid at rest moves at $mean units/s")
    }

    @Test
    fun aSmallTiltDoesNotPour() {
        val t = PourTable(PourLevels.FIRST)
        t.tilt(0f, 1f)
        t.tilt(8f, 3f)
        assertEquals(0, t.inGlass)
        assertEquals(0, t.spilled)
    }

    @Test
    fun tippingTheOtherWaySpillsOverTheBack() {
        val t = PourTable(PourLevels.FIRST)
        t.tilt(0f, 1f)
        for (i in 0 until 60) t.tilt(-i * 1f)
        t.tilt(-60f, 2f)
        assertTrue(t.spilled > 50, "spilled ${t.spilled}")
        assertEquals(0, t.inGlass)
    }

    /** Water poured down the outside of the jug runs off; it doesn't stay stuck to the wall. */
    @Test
    fun waterDoesNotClingToTheOutside() {
        val lv = PourLevels.FIRST
        val t = PourTable(lv)
        t.tilt(0f, 1f)
        for (i in 1..45) t.tilt(-45f * i / 45f)
        var worst = 0
        repeat(70) {
            t.tilt(-45f)
            // Drops outside the jug, hugging its left wall, barely moving.
            val f = t.fluid
            var stuck = 0
            for (k in 0 until f.count) {
                val v2 = f.vx[k] * f.vx[k] + f.vy[k] * f.vy[k]
                if (!lv.jug.contains(f.x[k], f.y[k]) && f.x[k] < 50f && f.y[k] > 520f && v2 < 200f * 200f) stuck++
            }
            worst = max(worst, stuck)
        }
        assertTrue(worst <= 3, "$worst drops stuck to the jug's outside")
    }

    /**
     * A steady hand: tip to a comfortable angle and hold it; tip a little further when the
     * flow dries up; tip back as the glass nears the line.
     */
    @Test
    fun aCarefulPourFillsToTheLine() {
        val lv = PourLevels.FIRST
        val t = PourTable(lv)
        t.tilt(0f, 1f)
        var angle = 0f
        var aim = 18f
        var held = 18f
        var lastGlass = 0
        var still = 0
        var frames = 0
        while (t.state == PourState.POURING && frames < 60 * 30) {
            if (t.inGlass + t.airborne >= lv.target - 12) {
                if (aim > 0f) held = aim
                aim = 0f
            } else if (aim == 0f && t.airborne == 0 && t.inGlass < lv.target - lv.tolerance) {
                aim = held - 2f // a little short: top it up, gently
            } else if (aim > 0f) {
                if (t.inGlass == lastGlass && t.airborne == 0) still++ else still = 0
                if (still > 45) { aim = min(aim + 3f, 45f); still = 0 }
            }
            lastGlass = t.inGlass
            // A hand tips forward at about 25 degrees a second and back at 60.
            angle += (aim - angle).coerceIn(-60f / 60f, 25f / 60f)
            t.tilt(angle)
            frames++
        }
        println("POUR solved=${t.state} in ${frames / 60f}s glass=${t.inGlass} spilled=${t.spilled} stars=${t.stars()}")
        assertEquals(PourState.SOLVED, t.state)
        assertTrue(t.stars() >= 2, "spilled ${t.spilled}")
    }

    /** Held at a comfortable angle, the stream lands in the glass, not past it. */
    @Test
    fun aSteadyTiltPoursIntoTheGlass() {
        for (deg in listOf(18f, 22f)) {
            val t = PourTable(PourLevels.FIRST)
            t.tilt(0f, 1f)
            for (i in 1..60) t.tilt(deg * i / 60f)
            t.tilt(deg, 1.5f)
            for (i in 59 downTo 0) t.tilt(deg * i / 60f)
            t.tilt(0f, 2f)
            println("STEADY $deg: glass=${t.inGlass} spilled=${t.spilled}")
            assertTrue(t.inGlass > 20, "$deg°: only ${t.inGlass} reached the glass")
            assertTrue(t.spilled * 4 < t.inGlass, "$deg°: spilled ${t.spilled}, glass ${t.inGlass}")
        }
    }

    @Test
    fun theLineMatchesWhereTheTargetSettles() {
        // Pour by hand-placing drops straight into the glass, let them settle, and find the surface.
        val lv = PourLevels.FIRST
        val t = PourTable(lv)
        t.tilt(0f, 0.1f)
        val f = t.fluid
        f.clear()
        var y = 1400f - 20f
        var placed = 0
        while (placed < lv.target) {
            var x = 590f
            while (x < 800f && placed < lv.target) { f.add(x, y); x += Fluid.SPACING; placed++ }
            y -= Fluid.SPACING * 0.87f
        }
        t.tilt(0f, 3f)
        val ys = (0 until f.count).map { f.y[it] }.sorted()
        val surface = ys[ys.size / 40]
        println("LINE line=${t.lineY} surface=$surface glass=${t.inGlass}")
        assertTrue(kotlin.math.abs(surface - t.lineY) < 20f, "line ${t.lineY} vs surface $surface")
    }
}
