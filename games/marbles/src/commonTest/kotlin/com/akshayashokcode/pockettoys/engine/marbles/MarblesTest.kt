package com.akshayashokcode.pockettoys.engine.marbles

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MarblesTest {
    private class Log : MarbleEvents {
        var taken = 0
        var fouls = 0
        var rattles = 0
        override fun taken(gold: Boolean) { taken++ }
        override fun foul() { fouls++ }
        override fun rattle() { rattles++ }
    }

    private fun MarbleField.settle() {
        var t = 0
        while (phase == MarbleField.Phase.ROLLING) { step(MarbleField.STEP); check(++t < 240 * 40) }
    }

    private fun MarbleField.aimAt(tx: Float, ty: Float) = atan2(ty - y[0], tx - x[0])

    @Test
    fun aHardHitKnocksAMarbleOutOfTheRingAndTheShooterStaysWhereItStops() {
        val log = Log()
        val f = MarbleField(log, MarbleLevel("t", Goal.RING, listOf(MarbleSpec(500f, 600f)), take = 1, shots = 3))
        f.placeShooter(500f)
        assertTrue(f.shoot(f.aimAt(500f, 600f), 1f))
        f.settle()
        assertEquals(1, log.taken)
        assertEquals(MarbleField.Phase.SOLVED, f.phase)
        assertFalse(f.onLine)
    }

    @Test
    fun theShooterRollsOnFromWhereItStopped() {
        val f = MarbleField(level = MarbleLevel("t", Goal.RING, listOf(MarbleSpec(100f, 200f)), take = 1, shots = 3))
        f.placeShooter(700f)
        f.shoot(-PI.toFloat() / 2f, 0.3f)
        f.settle()
        val y1 = f.y[0]
        assertTrue(y1 < MarbleField.START_Y - 100f, "rolled up the field to $y1")
        f.placeShooter(200f) // too late: off the line
        assertEquals(700f, f.x[0], 1f)
    }

    @Test
    fun slowMarblesDropIntoThePitAndFastOnesSkip() {
        val level = MarbleLevel("t", Goal.PIT, listOf(MarbleSpec(900f, 100f)), take = 1, shots = 3, pitX = 500f, pitY = 700f)
        val fast = MarbleField(Log(), level)
        fast.placeShooter(500f)
        fast.shoot(-PI.toFloat() / 2f, 1f)
        fast.settle()
        assertTrue(fast.onLine || fast.inPlay[0], "a full-power shot skips the pit")
        // Find a gentle power that stops the shooter in the pit: a foul.
        val log = Log()
        var fouled = false
        for (k in 1..40) {
            val f = MarbleField(log, level)
            f.placeShooter(500f)
            f.shoot(-PI.toFloat() / 2f, k / 40f)
            f.settle()
            if (log.fouls > 0) { fouled = true; assertEquals(1, f.shotsLeft); break }
        }
        assertTrue(fouled, "some soft shot drops the shooter in the pit")
    }

    @Test
    fun sandStopsMarblesFast() {
        fun distance(sand: List<Sand>): Float {
            val f = MarbleField(level = MarbleLevel("t", Goal.RING, listOf(MarbleSpec(50f, 50f)), 1, 3, sand = sand))
            f.placeShooter(500f)
            f.shoot(-PI.toFloat() / 2f, 0.5f)
            f.settle()
            return MarbleField.START_Y - f.y[0]
        }
        val plain = distance(emptyList())
        val sandy = distance(listOf(Sand(500f, 1000f, 150f)))
        assertTrue(sandy < plain * 0.6f, "sand: $sandy vs $plain")
    }

    @Test
    fun levelsAreLaidOutCleanly() {
        for (level in MarbleLevels.ALL) {
            val ms = level.marbles
            for (i in ms.indices) for (j in i + 1 until ms.size) {
                val dx = ms[i].x - ms[j].x
                val dy = ms[i].y - ms[j].y
                assertTrue(sqrt(dx * dx + dy * dy) >= 2 * MarbleField.MARBLE_R, "${level.name}: marbles $i and $j overlap")
            }
            if (level.goal == Goal.RING) for (mm in ms) {
                val dx = mm.x - level.ringX
                val dy = mm.y - level.ringY
                assertTrue(sqrt(dx * dx + dy * dy) < level.ringR - 30f, "${level.name}: marbles start inside the ring")
            }
            assertTrue(ms.size >= level.take, level.name)
            if (level.goldNeeded) assertTrue(ms.any { it.gold }, level.name)
        }
    }

    private fun score(f: MarbleField, before: MarbleField): Float {
        var s = 10f * (f.taken - before.taken)
        if (f.level.goldNeeded && f.goldTaken && !before.goldTaken) s += 12f
        if (f.shotsLeft < before.shotsLeft - 1) s -= 14f
        if (f.phase == MarbleField.Phase.SOLVED) s += 1000f
        for (i in 1 until f.count) {
            if (!f.inPlay[i]) continue
            val w = if (f.gold[i] && f.level.goldNeeded) 2f else 1f
            s += w * if (f.level.goal == Goal.RING) {
                val dx = f.x[i] - f.level.ringX
                val dy = f.y[i] - f.level.ringY
                sqrt(dx * dx + dy * dy) / f.level.ringR
            } else {
                val dx = f.x[i] - f.level.pitX
                val dy = f.y[i] - f.level.pitY
                -sqrt(dx * dx + dy * dy) / 400f
            }
        }
        return s
    }

    /** Tries [tries] shots ahead on a copy and plays the best; half aimed at a marble, half anywhere. */
    private fun play(level: MarbleLevel, seed: Int, tries: Int): Boolean {
        val random = Random(seed)
        val f = MarbleField(level = level).apply { live = false }
        val scratch = MarbleField(level = level).apply { live = false }
        while (f.phase == MarbleField.Phase.AIM) {
            var best = -1e9f
            var bx = 500f
            var ba = 0f
            var bp = 0f
            repeat(tries) {
                scratch.copyFrom(f)
                val sx = MarbleField.LINE_MIN + random.nextFloat() * (MarbleField.LINE_MAX - MarbleField.LINE_MIN)
                scratch.placeShooter(sx)
                val a = if (random.nextBoolean()) {
                    var t = 1 + random.nextInt(scratch.count - 1)
                    while (!scratch.inPlay[t]) t = 1 + random.nextInt(scratch.count - 1)
                    scratch.aimAt(scratch.x[t], scratch.y[t]) + (random.nextFloat() - 0.5f) * 0.12f
                } else random.nextFloat() * 2f * PI.toFloat()
                val p = 0.1f + random.nextFloat() * 0.9f
                if (!scratch.shoot(a, p)) return@repeat
                scratch.runToRest()
                val s = score(scratch, f)
                if (s > best) { best = s; bx = sx; ba = a; bp = p }
            }
            f.placeShooter(bx)
            f.shoot(ba, bp)
            f.runToRest(40f)
        }
        return f.phase == MarbleField.Phase.SOLVED
    }

    @Test
    fun levelsGetHarder() {
        val levels = MarbleLevels.ALL
        val careful = levels.map { l -> (0 until 6).count { play(l, it * 7 + 1, 60) } / 6f }
        val careless = levels.map { l -> (0 until 16).count { play(l, it * 11 + 3, 5) } / 16f }
        for ((i, l) in levels.withIndex()) println("${l.name}: careful ${careful[i]}, careless ${careless[i]}")
        for ((i, l) in levels.withIndex()) assertTrue(careful[i] >= 0.5f, "${l.name}: a careful player wins only ${careful[i]}")
        val d = levels.indices.map { (1f - careless[it]) + 0.5f * (1f - careful[it]) }
        for (i in 1 until d.size) {
            assertTrue(d[i] >= d[i - 1] - 0.13f, "${levels[i].name} (${d[i]}) is easier than ${levels[i - 1].name} (${d[i - 1]})")
        }
    }
}
