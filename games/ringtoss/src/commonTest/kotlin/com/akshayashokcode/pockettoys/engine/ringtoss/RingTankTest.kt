package com.akshayashokcode.pockettoys.engine.ringtoss

import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.END_R
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.HEIGHT
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.PEG_R
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.SPAN
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.STEP
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.WIDTH
import kotlin.math.abs
import com.akshayashokcode.pockettoys.Days
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RingTankTest {
    private class Log : RingEvents {
        var threaded = 0
        var solved = -1f
        var scored = 0
        override fun threaded() { threaded++ }
        override fun scoredChanged(count: Int, total: Int) { scored = count }
        override fun solved(seconds: Float) { solved = seconds }
    }

    private val log = Log()

    private fun tank(level: RingLevel, seed: Int = 1) = RingTank(log, Random(seed), level)

    private fun RingTank.run(seconds: Float) = repeat((seconds / STEP).toInt()) { step(STEP) }

    /** A level with one peg and [n] rings, for focused tests. */
    private fun onePeg(n: Int = 1, color: Int = -1, rings: IntArray = IntArray(n)) =
        RingLevel("test", listOf(Peg(500f, 820f, color)), rings)

    /** Moves every ring but [keep] out of the way, onto the floor far from the peg. */
    private fun RingTank.parkOthers(keep: Int) {
        var x = 120f
        for (i in rings.indices) if (i != keep) { place(i, x, HEIGHT - END_R - 1f); x += 2 * (SPAN + END_R) + 6f }
    }

    @Test
    fun ringsStartOnTheFloorAwayFromPegsAndInsideTheTank() {
        for (level in RingLevels.ALL) for (seed in 1..10) {
            val t = tank(level, seed)
            assertEquals(0, t.scored, "${level.name}: nothing scored at the start")
            for (r in t.rings) {
                assertEquals(-1, r.peg)
                assertTrue(r.y > HEIGHT - 300f, "${level.name}: ring settled near the floor (y=${r.y})")
                assertTrue(r.x - abs(r.endDx) >= END_R - 1f && r.x + abs(r.endDx) <= WIDTH - END_R + 1f)
            }
        }
    }

    @Test
    fun aRingSinksAtAboutItsTerminalSpeed() {
        val t = tank(onePeg())
        t.place(0, 200f, 200f)
        t.run(1.5f)
        val terminal = RingTank.SINK / RingTank.LINEAR_DRAG
        assertTrue(abs(t.rings[0].vy - terminal) < terminal * 0.15f, "vy=${t.rings[0].vy}")
    }

    @Test
    fun aJetLiftsARingAboveIt() {
        val t = tank(onePeg())
        val r = t.rings[0]
        t.place(0, RingTank.NOZZLE_X[0], HEIGHT - END_R - 1f)
        t.setJet(0, true)
        var top = r.y
        repeat((0.6f / STEP).toInt()) { t.step(STEP); top = minOf(top, r.y) }
        t.setJet(0, false)
        assertTrue(top < HEIGHT - 250f, "ring rose to y=$top")
    }

    @Test
    fun holdingTheJetFadesSoTappingIsStronger() {
        val t = tank(onePeg())
        t.setJet(1, true)
        t.run(0.3f)
        assertTrue(t.jetPower[1] > 0.95f)
        t.run(1f)
        assertTrue(t.jetPower[1] < 0.45f, "pump runs low: ${t.jetPower[1]}")
        t.setJet(1, false)
        t.run(0.5f)
        assertTrue(t.jetPower[1] < 0.05f)
    }

    @Test
    fun aFlatRingDroppedOverAPegThreadsAndScores() {
        val t = tank(onePeg())
        t.place(0, 500f, 600f)
        t.run(7f)
        val r = t.rings[0]
        assertEquals(0, r.peg, "on the peg")
        assertEquals(1, t.scored)
        assertEquals(1, log.threaded)
        assertTrue(r.y > HEIGHT - 3 * END_R, "slid down to the floor: y=${r.y}")
        assertTrue(t.isSolved)
        assertTrue(log.solved > 0f)
    }

    @Test
    fun anOffCentreRingMissesThePeg() {
        val t = tank(onePeg())
        t.place(0, 500f + SPAN + END_R + PEG_R + 20f, 600f)
        t.run(5f)
        assertEquals(-1, t.rings[0].peg)
        assertEquals(0, t.scored)
    }

    @Test
    fun aRingCantSlipOntoThePegSideways() {
        val t = tank(onePeg())
        // Lying on the floor beside the peg, pushed hard toward it by tilting the tank.
        t.place(0, 500f - SPAN - 60f, HEIGHT - END_R - 1f)
        t.setGravity(9.8f, 0.5f)
        t.run(3f)
        assertEquals(-1, t.rings[0].peg, "the peg only threads from above")
        assertTrue(t.rings[0].x < 500f, "still on its side of the peg")
    }

    @Test
    fun threadedRingsStack() {
        val t = tank(onePeg(3))
        t.place(0, 500f, 300f)
        t.place(1, 500f, 450f)
        t.place(2, 500f, 600f)
        t.run(10f)
        assertEquals(3, t.scored)
        val ys = t.rings.map { it.y }.sorted()
        for (k in 1 until ys.size) assertTrue(ys[k] - ys[k - 1] > END_R, "stacked, not overlapping: $ys")
    }

    @Test
    fun aRingCanBeBlownBackOffThePeg() {
        val level = RingLevel("near", listOf(Peg(RingTank.NOZZLE_X[0], 900f)), intArrayOf(0))
        val t = tank(level)
        t.place(0, RingTank.NOZZLE_X[0], 700f)
        t.run(4f)
        assertEquals(1, t.scored)
        repeat(6) { t.setJet(0, true); t.run(0.25f); t.setJet(0, false); t.run(0.1f) }
        assertTrue(t.rings[0].y < 900f || t.scored == 0, "jets push a ring up the peg")
    }

    @Test
    fun colourPegsOnlyCountMatchingRings() {
        val t = tank(onePeg(2, color = 1, rings = intArrayOf(1, 2)))
        t.place(0, 500f, 400f)
        t.place(1, 500f, 600f)
        t.run(10f)
        assertEquals(0, t.rings[0].peg)
        assertEquals(0, t.rings[1].peg)
        assertEquals(1, t.scored, "only the matching colour counts")
        assertTrue(!t.isSolved)
    }

    @Test
    fun tiltingTheTankSteersSinkingRings() {
        val t = tank(onePeg())
        t.place(0, 500f, 100f)
        t.setGravity(4f, 9f) // tipped right, about 24°
        t.run(3f)
        assertTrue(t.rings[0].x > 650f, "drifted right: x=${t.rings[0].x}")
    }

    @Test
    fun flatPhoneFallsBackToStraightDown() {
        val t = tank(onePeg())
        t.setGravity(0.2f, 0.1f)
        assertTrue(t.gravityY > 0.95f)
        t.setGravity(0f, 9.8f)
        assertEquals(1f, t.gravityY)
        t.setGravity(9.8f, 0f)
        assertEquals(1f, t.gravityX)
    }

    @Test
    fun aShelfStopsASinkingRing() {
        val level = RingLevel("shelf", listOf(Peg(900f, 900f)), intArrayOf(0), shelves = listOf(Shelf(300f, 600f, 700f, 628f)))
        val t = tank(level)
        t.place(0, 500f, 400f)
        t.run(4f)
        val r = t.rings[0]
        assertTrue(r.y < 600f && r.y > 540f, "resting on the shelf: y=${r.y}")
    }

    @Test
    fun aRingCantSinkThroughAShelfEvenTippedUp() {
        val level = RingLevel("shelf", listOf(Peg(900f, 900f)), intArrayOf(0), shelves = listOf(Shelf(300f, 600f, 700f, 628f)))
        val t = tank(level)
        t.place(0, 500f, 520f, angle = 1.2f)
        t.run(4f)
        assertTrue(t.rings[0].y < 600f || t.rings[0].x < 300f || t.rings[0].x > 700f, "didn't pass through: ${t.rings[0].x}, ${t.rings[0].y}")
    }

    @Test
    fun aFishShovesARingAside() {
        val level = RingLevel("fish", listOf(Peg(900f, 1000f)), intArrayOf(0), fish = listOf(Fish(500f, 100f, 900f, 200f)))
        val t = tank(level)
        t.place(0, 500f, 380f)
        var events = 0
        t.events = object : RingEvents { override fun fishHit(strength: Float) { events++ } }
        var maxDx = 0f
        repeat((4f / STEP).toInt()) { t.step(STEP); maxDx = maxOf(maxDx, abs(t.rings[0].x - 500f)) }
        assertTrue(events > 0, "the fish hit the ring")
        assertTrue(maxDx > 20f, "and pushed it sideways: $maxDx")
    }

    @Test
    fun fishSwimBetweenTheirEnds() {
        val spec = Fish(500f, 200f, 600f, 200f)
        val t = tank(RingLevel("fish", listOf(Peg(900f, 1000f)), intArrayOf(0), fish = listOf(spec)))
        var minX = 1e9f
        var maxX = -1e9f
        repeat((8f / STEP).toInt()) { t.step(STEP); minX = minOf(minX, t.fish[0].x); maxX = maxOf(maxX, t.fish[0].x) }
        assertTrue(minX >= 200f && maxX <= 600f && maxX - minX > 380f, "$minX..$maxX")
    }

    @Test
    fun dailyTanksAreTheSameForEveryoneAndUseEveryKind() {
        val a = DailyTanks.level(Days.FIRST + 5)
        val b = DailyTanks.level(Days.FIRST + 5)
        assertEquals(a.name, b.name)
        assertEquals(a.pegs.map { it.x }, b.pegs.map { it.x })
        val week = (Days.FIRST until Days.FIRST + 8).map { DailyTanks.level(it).name }.toSet()
        assertEquals(4, week.size, "plain, sorting, fish and shelf days")
        for (d in Days.FIRST until Days.FIRST + 60) {
            val l = DailyTanks.level(d)
            if (l.sorts) for (c in l.rings) assertTrue(l.pegs.any { it.color == c }, "${l.name}: ring colour $c has a peg")
        }
    }

    @Test
    fun starTargetsRiseWithTheLevels() {
        val all = RingLevels.ALL.map { RingTargets.of(it) }
        assertTrue(all.last().three > all.first().three)
        for ((l, t) in RingLevels.ALL.zip(all)) println("TARGET ${l.name}: ${t.three} / ${t.two}")
    }

    @Test
    fun levelsGetHarder() {
        val all = RingLevels.ALL
        assertEquals(27, all.size)
        assertEquals(all.size, all.map { it.name }.toSet().size, "every tank has its own name")
        for (i in 13 until all.size) assertTrue(all[i].scene != all[i - 1].scene, "${all[i].name} looks like the tank before it")
        // A rough difficulty score for the first twelve: rings, sorting, fish and shelves. It
        // never goes down by much and the last third is clearly harder than the first. The
        // expeditions are ordered by how long a simulated player takes; see SolvableTest.
        val basics = all.take(12)
        fun score(l: RingLevel) = l.rings.size + (if (l.sorts) 2 else 0) + 2 * l.fish.size + l.shelves.size
        for (i in 1 until basics.size) assertTrue(score(basics[i]) >= score(basics[i - 1]) - 1, "${basics[i].name} is a step back")
        assertTrue(basics.takeLast(4).minOf { score(it) } > basics.take(4).maxOf { score(it) })
    }

    @Test
    fun everyLevelCanBeSolvedByDroppingRingsOntoTheirPegs() {
        // Plus two months of daily tanks. The expeditions knock rings about, so SolvableTest plays those.
        for (level in RingLevels.ALL.take(12) + (Days.FIRST until Days.FIRST + 60).map { DailyTanks.level(it) }) {
            val t = tank(level)
            // Drop each ring, one at a time, over a peg that counts for it.
            for ((i, r) in t.rings.withIndex()) {
                val peg = level.pegs.first { it.color < 0 || it.color == r.color }
                t.place(i, peg.x, peg.tipY - 100f)
                t.run(6f)
            }
            t.run(3f)
            assertEquals(t.rings.size, t.scored, "${level.name}: every ring landed")
            assertTrue(t.isSolved, "${level.name}: solved")
            for (p in level.pegs) {
                val onIt = t.rings.count { it.peg >= 0 && level.pegs[it.peg] === p }
                assertTrue(HEIGHT - p.tipY > onIt * 2 * END_R + END_R, "${level.name}: peg tall enough for its stack")
            }
        }
    }
}
