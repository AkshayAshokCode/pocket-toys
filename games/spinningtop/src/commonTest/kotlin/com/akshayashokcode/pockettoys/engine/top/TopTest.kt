package com.akshayashokcode.pockettoys.engine.top

import kotlin.math.PI
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TopTest {
    private val solo = TopLevel("t", listOf(Rival(500f, 200f, 0.5f, aggression = 0f)))

    @Test
    fun windingCountsFullTurnsUpToFive() {
        val a = TopArena(level = solo, random = Random(1))
        assertFalse(a.throwTop(-PI.toFloat() / 2f, 0.5f), "no string, no throw")
        a.wind(3f)
        assertEquals(0, a.wraps)
        a.wind(3.4f)
        assertEquals(1, a.wraps)
        a.wind(100f)
        assertEquals(TopArena.MAX_WRAPS, a.wraps)
        assertTrue(a.throwTop(-PI.toFloat() / 2f, 0.5f))
        assertTrue(a.spin[0] > 0.9f)
    }

    @Test
    fun aLonelyTopSpinsDownAndTopples() {
        val a = TopArena(level = TopLevel("t", listOf(Rival(150f, 500f, 1f, aggression = 0f))), random = Random(2))
        a.wind(2f * 6.3f)
        a.throwTop(-PI.toFloat() / 2f, 0.3f)
        var t = 0f
        while (a.phase == TopArena.Phase.BATTLE && t < 120f) { a.step(TopArena.STEP); t += TopArena.STEP }
        assertEquals(TopArena.Phase.LOST, a.phase, "two wraps lose to a full-spin rival that never attacks")
        assertTrue(t in 5f..40f, "spun for $t s")
    }

    @Test
    fun clashesDrainTheWeakerTopMore() {
        val a = TopArena(level = TopLevel("t", listOf(Rival(500f, 500f, 0.4f, aggression = 0f))), random = Random(3))
        a.wind(100f)
        a.throwTop(-PI.toFloat() / 2f, 1f)
        val before0 = a.spin[0]
        val before1 = a.spin[1]
        repeat(240) { a.step(TopArena.STEP) }
        val lost0 = before0 - a.spin[0]
        val lost1 = before1 - a.spin[1]
        assertTrue(lost1 > lost0, "rival lost $lost1, you lost $lost0")
    }

    @Test
    fun withoutARimTopsCanBeKnockedOut() {
        val a = TopArena(level = TopLevel("t", listOf(Rival(500f, 120f, 0.9f, aggression = 0f)), walls = false, slope = 0f), random = Random(4))
        a.wind(100f)
        a.throwTop(-PI.toFloat() / 2f, 1f)
        var t = 0
        while (a.phase == TopArena.Phase.BATTLE && t < 240 * 20) { a.step(TopArena.STEP); t++ }
        assertTrue(a.out.any { it }, "something went over the edge")
    }

    /**
     * A test player. Smart: winds fully, holds the middle of the dish and only goes after
     * the nearest rival when it is clearly weaker and that will not take it near an open edge.
     * Passive: winds fully, throws, never steers.
     */
    private fun play(level: TopLevel, seed: Int, smart: Boolean, evade: Boolean = false): Boolean {
        val a = TopArena(level = level, random = Random(seed)).apply { live = false }
        a.wind(100f)
        a.throwTop(-PI.toFloat() / 2f + (Random(seed).nextFloat() - 0.5f) * 0.4f, 0.6f)
        var t = 0
        while (a.phase == TopArena.Phase.BATTLE) {
            if (smart) {
                var best = -1
                var bd = Float.MAX_VALUE
                for (i in 1 until a.count) {
                    if (!a.alive[i]) continue
                    val dx = a.x[i] - a.x[0]
                    val dy = a.y[i] - a.y[0]
                    val d = dx * dx + dy * dy
                    if (d < bd) { bd = d; best = i }
                }
                val cx = a.x[0] - TopArena.CENTER
                val cy = a.y[0] - TopArena.CENTER
                var sx = -cx / (a.level.radius * 0.5f)
                var sy = -cy / (a.level.radius * 0.5f)
                if (best > 0) {
                    val dx = a.x[best] - a.x[0]
                    val dy = a.y[best] - a.y[0]
                    val d = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
                    val weaker = a.spin[best] * sqrt(a.mass[best]) < a.spin[0] * 0.75f
                    val safe = sqrt(cx * cx + cy * cy) < a.level.radius * (if (a.level.walls) 0.7f else 0.45f)
                    if (weaker && safe) {
                        sx += dx / d; sy += dy / d
                    } else if (evade && d < 260f) {
                        // Slip sideways, on the side that leads back toward the middle.
                        var px = -dy / d
                        var py = dx / d
                        if (px * cx + py * cy > 0f) { px = -px; py = -py }
                        sx = px * 1.2f - dx / d * 0.4f
                        sy = py * 1.2f - dy / d * 0.4f
                    } else if (evade) {
                        sx *= 0.3f; sy *= 0.3f
                    }
                }
                val m = sqrt(sx * sx + sy * sy)
                if (m > 1f) { sx /= m; sy /= m }
                a.steer(sx, sy)
            }
            a.step(TopArena.STEP * 2f)
            check(++t < 120 * 200) { "${level.name} never ended" }
        }
        return a.phase == TopArena.Phase.WON
    }

    @Test
    fun levelsGetHarder() {
        val levels = TopLevels.ALL
        val passive = levels.map { l -> (0 until 24).count { play(l, it * 11 + 3, false) } / 24f }
        // A good player picks the best tactic for the dish: hold the middle, slip away, or let it ride.
        val smart = levels.mapIndexed { i, l ->
            maxOf(
                (0 until 24).count { play(l, it * 7 + 1, true) } / 24f,
                (0 until 24).count { play(l, it * 7 + 1, true, evade = true) } / 24f,
                passive[i],
            )
        }
        for ((i, l) in levels.withIndex()) println("${l.name}: steering ${smart[i]}, hands-off ${passive[i]}")
        for ((i, l) in levels.withIndex()) assertTrue(smart[i] >= 0.4f, "${l.name}: a good player wins only ${smart[i]}")
        val d = levels.indices.map { (1f - passive[it]) + 0.5f * (1f - smart[it]) }
        for (i in 1 until d.size) {
            assertTrue(d[i] >= d[i - 1] - 0.12f, "${levels[i].name} (${d[i]}) is easier than ${levels[i - 1].name} (${d[i - 1]})")
        }
        assertTrue(passive[0] > 0.5f, "the first battle is winnable without steering")
    }
}
