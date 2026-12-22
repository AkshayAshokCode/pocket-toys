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

    /** A steady hand: tip until it pours, ease back as the glass nears the line. */
    @Test
    fun aCarefulPourFillsToTheLine() {
        val lv = PourLevels.FIRST
        val t = PourTable(lv)
        t.tilt(0f, 1f)
        var angle = 0f
        var frames = 0
        while (t.state == PourState.POURING && frames < 60 * 30) {
            val coming = t.inGlass + t.airborne
            angle = when {
                coming >= lv.target - 16 -> max(angle - 1.5f, 0f) // nearly there: tip back
                t.airborne < 10 -> min(angle + 0.15f, 60f) // not pouring yet: tip a little more
                t.airborne > 25 -> angle - 0.1f // pouring hard: ease off a touch
                else -> angle // a steady stream: hold
            }
            t.tilt(angle)
            frames++
        }
        println("POUR solved=${t.state} in ${frames / 60f}s glass=${t.inGlass} spilled=${t.spilled} stars=${t.stars()}")
        assertEquals(PourState.SOLVED, t.state)
        assertTrue(t.stars() >= 2, "spilled ${t.spilled}")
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
