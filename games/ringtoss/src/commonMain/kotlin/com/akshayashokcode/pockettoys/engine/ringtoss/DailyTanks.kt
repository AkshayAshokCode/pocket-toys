package com.akshayashokcode.pockettoys.engine.ringtoss

import com.akshayashokcode.pockettoys.Targets
import kotlin.random.Random

/** Star times for a tank, from what's in it. A first guess; tune from real play. */
object RingTargets {
    fun of(level: RingLevel): Targets = Targets.around(
        5f + 5f * level.rings.size + (if (level.sorts) 5f else 0f) + 4f * level.fish.size + 3f * level.shelves.size +
            7f * level.hazards,
    )
}

/**
 * A new tank every day, the same for everyone on that day: built from the day number.
 * The days take turns: plain pegs, colour sorting, fish, then a shelf.
 */
object DailyTanks {
    private const val TALL = 820f
    private const val MID = 900f
    private const val SHORT = 980f

    fun level(day: Int): RingLevel {
        val r = Random(day * 104_729 + 3)
        return when (day.mod(4)) {
            0 -> plain(r)
            1 -> sorting(r)
            2 -> fishy(r)
            else -> shelf(r)
        }
    }

    private fun height(r: Random) = listOf(TALL, MID, SHORT)[r.nextInt(3)]
    private fun jitter(r: Random, by: Float) = (r.nextFloat() - 0.5f) * 2f * by

    /** Peg positions across the tank for [n] pegs, nudged a little. */
    private fun xs(r: Random, n: Int): List<Float> = when (n) {
        1 -> listOf(500f + jitter(r, 200f))
        2 -> listOf(330f + jitter(r, 50f), 670f + jitter(r, 50f))
        else -> listOf(220f + jitter(r, 30f), 500f + jitter(r, 40f), 780f + jitter(r, 30f))
    }

    private fun rings(r: Random, n: Int) = IntArray(n) { r.nextInt(5) }

    private fun fish(r: Random, y: Float) = Fish(
        y, 90f + r.nextFloat() * 60f, 850f + r.nextFloat() * 60f, 120f + r.nextFloat() * 60f,
        size = 90f + r.nextFloat() * 50f, color = r.nextInt(4),
    )

    private fun plain(r: Random): RingLevel {
        val n = 1 + r.nextInt(2)
        return RingLevel("Calm Waters", xs(r, n).map { Peg(it, height(r)) }, rings(r, 3 + r.nextInt(3)))
    }

    private fun sorting(r: Random): RingLevel {
        val n = 2 + r.nextInt(2)
        val colours = (0 until 5).shuffled(r).take(n)
        val pegs = xs(r, n).mapIndexed { i, x -> Peg(x, if (r.nextBoolean()) TALL else MID, color = colours[i]) }
        val rings = colours.flatMap { c -> listOf(c, c) }.shuffled(r).toIntArray()
        return RingLevel("Sorting Day", pegs, rings, hint = "each ring on its own colour")
    }

    private fun fishy(r: Random): RingLevel {
        val pegs = xs(r, 2).map { Peg(it, height(r)) }
        val shoal = List(1 + r.nextInt(2)) { k -> fish(r, 400f + k * 200f + jitter(r, 40f)) }
        return RingLevel("Fish Market", pegs, rings(r, 4 + r.nextInt(2)), fish = shoal, hint = "mind the fish")
    }

    private fun shelf(r: Random): RingLevel {
        val n = 2 + r.nextInt(2)
        val pegs = xs(r, n).map { Peg(it, height(r)) }
        val w = 260f + r.nextFloat() * 100f
        val left = 120f + r.nextFloat() * (760f - w)
        val y = 400f + r.nextFloat() * 160f
        val shelves = listOf(Shelf(left, y, left + w, y + 28f))
        val shoal = if (r.nextBoolean()) listOf(fish(r, 640f + jitter(r, 30f))) else emptyList()
        return RingLevel("Ledge Day", pegs, rings(r, 4 + r.nextInt(2)), shelves = shelves, fish = shoal)
    }
}
