package com.akshayashokcode.pockettoys.engine.ringtoss

import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.END_R
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.HEIGHT
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.SPAN
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.STEP
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.WIDTH
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HazardsTest {
    private val farPeg = listOf(Peg(900f, 1000f))

    private fun RingTank.run(seconds: Float, each: () -> Unit = {}) = repeat((seconds / STEP).toInt()) { step(STEP); each() }

    private class Log : RingEvents {
        var bounced = 0; var batted = 0; var whirled = 0; var spat = 0; var piped = 0; var erupted = 0
        override fun bounced(strength: Float) { bounced++ }
        override fun batted(strength: Float) { batted++ }
        override fun whirled() { whirled++ }
        override fun spatOut() { spat++ }
        override fun teleported() { piped++ }
        override fun erupted() { erupted++ }
    }

    private val log = Log()
    private fun tank(level: RingLevel) = RingTank(log, Random(1), level)

    @Test
    fun aCurrentCarriesASinkingRingAlong() {
        val t = tank(RingLevel("t", farPeg, intArrayOf(0), currents = listOf(Current(400f, 620f, 330f))))
        t.place(0, 300f, 300f)
        t.run(3f)
        assertTrue(t.rings[0].x > 420f, "swept right: x=${t.rings[0].x}")
        assertTrue(t.rings[0].y > 620f, "and still sank: y=${t.rings[0].y}")
    }

    @Test
    fun aTideTurns() {
        val c = Current(0f, 100f, 300f, period = 10f)
        assertEquals(300f, c.flowAt(0f))
        assertEquals(-300f, c.flowAt(5f))
        assertEquals(300f, c.flowAt(10f))
    }

    @Test
    fun aWhirlpoolCatchesARingAndSpitsItDown() {
        val t = tank(RingLevel("t", farPeg, intArrayOf(0), whirlpools = listOf(Whirlpool(500f, 560f, 230f))))
        t.place(0, 460f, 420f)
        t.run(8f)
        assertTrue(log.whirled >= 1 && log.spat >= 1, "caught ${log.whirled}, spat ${log.spat}")
        assertTrue(t.rings[0].y > 1000f, "back down: y=${t.rings[0].y}")
    }

    @Test
    fun aPaddleBatsARing() {
        val t = tank(RingLevel("t", farPeg, intArrayOf(0), wheels = listOf(Wheel(500f, 640f, 170f, 1.5f))))
        t.place(0, 580f, 420f)
        t.run(3f)
        assertTrue(log.batted > 0)
    }

    @Test
    fun aPufferfishBlowsUpUnderARingAndThrowsItOff() {
        val p = Puffer(500f, 720f, 42f, 120f, 5f)
        assertEquals(42f, p.radiusAt(0f))
        assertEquals(120f, p.radiusAt(3.5f))
        val t = tank(RingLevel("t", farPeg, intArrayOf(0), puffers = listOf(p)))
        t.run(2.6f)
        t.place(0, 530f, 660f)
        t.run(1f)
        assertTrue(log.batted > 0)
        val r = t.rings[0]
        assertTrue(abs(r.x - 500f) > 40f || r.y < 610f, "shoved away: ${r.x}, ${r.y}")
    }

    @Test
    fun aJellyfishThrowsARingBackUp() {
        val t = tank(RingLevel("t", farPeg, intArrayOf(0), jellies = listOf(Jelly(500f, 700f, 0f, 8f))))
        t.place(0, 500f, 520f)
        var rising = 0f
        t.run(2f) { rising = minOf(rising, t.rings[0].vy) }
        assertTrue(log.bounced > 0)
        assertTrue(rising < -300f, "fastest climb $rising")
    }

    @Test
    fun aGeyserLiftsTheRingOnTopOfIt() {
        val g = Geyser(500f, 6f)
        assertEquals(0f, g.powerAt(1f))
        val t = tank(RingLevel("t", farPeg, intArrayOf(0), geysers = listOf(g)))
        t.place(0, 500f, HEIGHT - END_R - 1f)
        var top = HEIGHT
        t.run(6.5f) { top = minOf(top, t.rings[0].y) }
        assertEquals(1, log.erupted)
        assertTrue(top < HEIGHT - 200f, "rose to $top")
    }

    @Test
    fun aRingGoesThroughThePipeOverTheWall() {
        val t = tank(RingLevels.ALL.first { it.name == "The Pipe" })
        for (r in t.rings) assertTrue(r.x < 500f, "starts on the near side")
        val p = t.level.portals[0]
        t.place(0, p.ax, p.ay - 90f)
        t.run(1.5f)
        assertTrue(log.piped >= 1)
        assertTrue(t.rings[0].x > 528f, "on the far side")
    }

    @Test
    fun aWalkingPegCarriesItsRingAndTheTankStillCountsAsStill() {
        val t = tank(RingLevel("t", listOf(Peg(500f, 820f, sway = 210f, period = 9f)), intArrayOf(0)))
        t.place(0, t.pegX(0) + 120f, 700f) // where the peg will be when the ring gets down there
        t.run(7f)
        assertEquals(0, t.rings[0].peg)
        assertTrue(t.isSolved)
        t.run(5f) { assertEquals(0, t.rings[0].peg, "stays on") }
    }

    @Test
    fun aWalkingPegCantThreadARingFromTheSide() {
        // Rings lying on the floor either side: it sweeps into them, against the glass and all.
        val t = tank(RingLevel("t", listOf(Peg(500f, 820f, sway = 400f, period = 9f)), intArrayOf(0, 1)))
        t.place(0, 90f, HEIGHT - END_R - 1f)
        t.place(1, 900f, HEIGHT - END_R - 1f)
        t.run(30f) { assertEquals(0, t.scored) }
    }

    @Test
    fun bothJetsTogetherLiftARingStrandedBetweenThePegs() {
        // Neither jet reaches here alone.
        fun top(left: Boolean, right: Boolean): Float {
            val t = tank(RingLevels.ALL.first { it.name == "Twin Pegs" })
            for (i in 1 until 4) t.place(i, 90f, 100f + 60f * i)
            t.place(0, 500f, HEIGHT - END_R - 1f)
            var top = HEIGHT
            repeat(6) {
                t.setJet(0, left); t.setJet(1, right)
                t.run(0.45f) { top = minOf(top, t.rings[0].y) }
                t.setJet(0, false); t.setJet(1, false)
                t.run(0.15f) { top = minOf(top, t.rings[0].y) }
            }
            return top
        }
        assertTrue(top(left = true, right = false) > HEIGHT - 60f)
        assertTrue(top(left = false, right = true) > HEIGHT - 60f)
        assertTrue(top(left = true, right = true) < 820f, "over the pegs: ${top(left = true, right = true)}")
    }

    @Test
    fun noRingEscapesHoweverWildThePlay() {
        for (level in Expeditions.ALL) for (seed in 1..3) {
            val random = Random(seed)
            val t = RingTank(random = Random(seed), level = level)
            repeat(180) {
                t.setJet(0, random.nextBoolean()); t.setJet(1, random.nextBoolean())
                t.setGravity((random.nextFloat() - 0.5f) * 20f, (random.nextFloat() - 0.3f) * 14f)
                t.run(0.33f)
                for (r in t.rings) {
                    assertTrue(r.x.isFinite() && r.y.isFinite(), "${level.name}: lost a ring")
                    val m = 45f // a squeezed ring can overlap the glass for a moment
                    assertTrue(r.x - abs(r.endDx) > -m && r.x + abs(r.endDx) < WIDTH + m, "${level.name}: x=${r.x}")
                    assertTrue(r.y - SPAN > -m - SPAN && r.y < HEIGHT + m, "${level.name}: y=${r.y}")
                    if (level.startMaxX < WIDTH && r.x > level.startMaxX) assertTrue(level.portals.isNotEmpty())
                }
            }
        }
    }
}
