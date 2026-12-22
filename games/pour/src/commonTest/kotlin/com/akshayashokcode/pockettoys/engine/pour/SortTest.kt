package com.akshayashokcode.pockettoys.engine.pour

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SortTest {
    private var phi = 0f

    private fun SortTable.frame() {
        val a = phi * PI.toFloat() / 180f
        update(1f / 60f, sin(a) * 9.80665f, cos(a) * 9.80665f)
    }

    private fun SortTable.wait(seconds: Float) = repeat((seconds * 60).toInt()) { frame() }

    private fun SortTable.count(tube: Int, colour: Int) = counts[tube * Fluid.MAX_KINDS + colour]

    /** Drag [from] onto [to], tilt until [colour] has gone across, tip back, put it home. */
    private fun SortTable.pour(from: Int, to: Int, colour: Int, amount: Int) {
        val t = tubes[from]
        press(t.x, t.y + 200f)
        wait(0.2f)
        drag(tubes[to].homeX)
        wait(0.4f)
        release()
        wait(0.4f)
        val before = count(to, colour)
        val had = count(from, colour)
        val dir = side
        var frames = 0
        // Tip slowly until it pours, hold while the stream runs, ease off near the end.
        // A player watches the lip: once that colour has left the tube, stop.
        while (had - count(from, colour) < amount * 0.9f && frames < 60 * 10) {
            val step = when {
                airborne < 6 -> 10f / 60f // not flowing: tip further
                airborne > 30 -> -4f / 60f // gushing: ease back
                else -> 0f
            }
            phi = (phi + dir * step).coerceIn(-45f, 45f)
            frame(); frames++
            if (count(from, colour) + 0 < 3) break
        }
        while (phi != 0f) {
            phi = if (phi > 0) max(0f, phi - 1.5f) else min(0f, phi + 1.5f)
            frame()
        }
        wait(0.6f)
        press(0f, 0f)
        var guard = 0
        while (hold != Hold.NONE && guard++ < 180) frame()
        wait(0.3f)
        println("SORT pour $from->$to colour $colour: moved ${count(to, colour) - before}/$amount spilled=$spilled " +
            tubes.indices.joinToString(" ") { i -> "[${count(i, 0)}r ${count(i, 1)}b]" })
    }

    @Test
    fun layersStayApartAtRest() {
        val t = SortTable(SortLevels.FIRST)
        t.wait(3f)
        assertEquals(0, t.spilled)
        // The red at the bottom of tube 0 stays below its blue: no mixing.
        val f = t.fluid
        val tube = t.tubes[0]
        val redYs = (0 until f.count).filter { f.kind[it] == 0 && tube.contains(f.x[it], f.y[it], 0f) }.map { f.y[it] }
        val blueYs = (0 until f.count).filter { f.kind[it] == 1 && tube.contains(f.x[it], f.y[it], 0f) }.map { f.y[it] }
        println("SORT tube0 red ${redYs.size} blue ${blueYs.size}")
        assertEquals(120, redYs.size)
        assertEquals(60, blueYs.size)
    }

    @Test
    fun aSloshDoesNotMixTheLayers() {
        val t = SortTable(SortLevels.FIRST)
        t.wait(1f)
        for (k in 0 until 4) {
            phi = if (k % 2 == 0) 25f else -25f
            t.wait(0.5f)
        }
        phi = 0f
        t.wait(3f)
        // Middle blue layer of tube 0 still sits between the reds: its drops are in a band.
        val f = t.fluid
        val tube = t.tubes[0]
        val blue = (0 until f.count).filter { f.kind[it] == 1 && tube.contains(f.x[it], f.y[it], 0f) }.map { f.y[it] }.sorted()
        val spread = blue[blue.size * 9 / 10] - blue[blue.size / 10]
        println("SORT blue band spread $spread")
        assertTrue(spread < 140f, "blue layer smeared over $spread units")
    }

    /** Whatever the tilt, the hand keeps the stream landing in the target. */
    @Test
    fun theStreamLandsInTheTarget() {
        for (hold in listOf(10f, 14f, 18f, 24f)) {
            val t = SortTable(SortLevels.FIRST)
            phi = 0f
            t.wait(1f)
            t.press(t.tubes[0].x, t.tubes[0].y + 200f); t.wait(0.3f)
            t.drag(t.tubes[2].homeX); t.wait(0.4f)
            t.release(); t.wait(0.4f)
            for (i in 0 until 60) { phi = hold * i / 60f; t.frame() }
            val tt = t.tubes[2]
            val f = t.fluid
            val prevY = FloatArray(f.capacity)
            val xs = ArrayList<Float>()
            repeat(90) {
                for (k in 0 until f.count) prevY[k] = f.y[k]
                t.frame()
                for (k in 0 until f.count) if (prevY[k] < tt.homeY && f.y[k] >= tt.homeY) xs += f.x[k] - tt.homeX
            }
            val mid = xs.sorted()[xs.size / 2]
            println("SORT aim at $hold°: ${xs.size} drops, middle lands ${mid.toInt()} from centre")
            assertTrue(abs(mid) < 40f, "at $hold° the stream lands ${mid.toInt()} from the target's centre")
        }
    }

    @Test
    fun aTubeCanBeSortedByPouring() {
        val lv = SortLevels.FIRST
        val t = SortTable(lv)
        t.wait(1f)
        val n = lv.layer
        // Tube 0: red, blue, red. Tube 1: blue, red, blue. Tube 2: empty.
        t.pour(0, 2, 0, n)       // red off 0 into 2
        t.pour(1, 0, 1, n)       // blue off 1 onto 0's blue
        t.pour(1, 2, 0, n)       // red off 1 into 2
        t.pour(0, 1, 1, 2 * n)   // both blues off 0 onto 1's blue
        t.pour(0, 2, 0, n)       // last red into 2
        t.wait(1f)
        assertTrue(!t.solved, "solved before any lid went on")
        for (i in t.tubes.indices) if (t.readyToCap(i)) t.tap(i)
        t.wait(1f)
        println("SORT solved=${t.solved} pours=${t.pours} spilled=${t.spilled} stars=${t.stars()}")
        assertTrue(t.solved, "not sorted")
        assertTrue(t.stars() >= 2, "spilled ${t.spilled}")
        assertEquals(0, t.pops)
    }

    private fun SortTable.tap(i: Int) {
        press(tubes[i].x, tubes[i].y + 200f)
        frame()
        release()
        frame()
    }

    @Test
    fun aLidOnlyFitsASortedTube() {
        val t = SortTable(SortLevel("t", "", listOf(listOf(0, 0, 0), listOf(1, 2), emptyList()), colours = 3))
        t.wait(1f)
        t.tap(1) // mixed
        assertTrue(!t.capped[1], "a mixed tube took a lid")
        t.tap(2) // empty
        assertTrue(!t.capped[2], "an empty tube took a lid")
        assertEquals(2, t.pops)
        t.tap(0) // all red
        assertTrue(t.capped[0], "a sorted tube did not take its lid")
        assertEquals(1, t.caps)
        assertEquals(Hold.NONE, t.hold, "a tap picked the tube up")
        // A capped tube stays on the shelf.
        t.press(t.tubes[0].x, t.tubes[0].y + 200f); t.drag(t.tubes[2].homeX); t.wait(0.5f); t.release()
        assertEquals(Hold.NONE, t.hold, "a capped tube was picked up")
    }

    @Test
    fun aDragOrHoldStillPicksATubeUp() {
        val t = SortTable(SortLevels.FIRST)
        t.wait(0.5f)
        t.press(t.tubes[0].x, t.tubes[0].y + 200f)
        t.drag(t.tubes[0].x + 60f)
        assertEquals(Hold.CARRY, t.hold)
        t.release(); t.wait(1.5f)
        t.press(t.tubes[1].x, t.tubes[1].y + 200f)
        t.wait(0.4f)
        assertEquals(Hold.CARRY, t.hold, "a long press did not pick it up")
        assertEquals(0, t.pops + t.caps)
    }

    @Test
    fun aCappedTubeDoesNotSpill() {
        // A red tube and a blue one; cap one, then tip the phone right over.
        val lv = SortLevel("t", "", listOf(listOf(0, 0, 0), listOf(1, 1, 1)), colours = 2)
        val t = SortTable(lv)
        t.wait(1f)
        t.tap(0)
        assertTrue(t.capped[0])
        t.wait(0.3f)
        val before = t.count(0, 0)
        val open = t.count(1, 1)
        for (i in 0 until 60) { phi = -100f * i / 60f; t.frame() }
        t.wait(2f)
        for (i in 0 until 60) { phi = -100f + 100f * i / 60f; t.frame() }
        phi = 0f
        t.wait(1.5f)
        println("SORT lid: capped ${t.count(0, 0)}/$before, open ${t.count(1, 1)}/$open")
        assertTrue(t.count(0, 0) >= before - 2, "the capped tube lost ${before - t.count(0, 0)}")
        assertTrue(t.count(1, 1) < open - 20, "the open tube did not spill: the test tips too little")
    }
}
