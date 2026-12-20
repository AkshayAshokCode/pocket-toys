package com.akshayashokcode.pockettoys.engine.marbles

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Twelve playground games, from knocking one marble out of the ring to clearing a big
 * ring round stones and sand. Pit levels need soft shots: a fast marble skips over.
 */
object MarbleLevels {
    private fun m(x: Float, y: Float) = MarbleSpec(x, y)
    private fun gold(x: Float, y: Float) = MarbleSpec(x, y, gold = true)

    /** Marbles in a circle of [n] round ([cx], [cy]). */
    private fun circle(cx: Float, cy: Float, r: Float, n: Int, start: Float = 0f) =
        (0 until n).map { k ->
            val a = start + 2f * PI.toFloat() * k / n
            m(cx + r * cos(a), cy + r * sin(a))
        }

    /** A plus sign of marbles, [arm] each way from the centre, [gap] apart. */
    private fun cross(cx: Float, cy: Float, arm: Int, gap: Float): List<MarbleSpec> {
        val out = arrayListOf(m(cx, cy))
        for (k in 1..arm) {
            out += m(cx + k * gap, cy); out += m(cx - k * gap, cy)
            out += m(cx, cy + k * gap); out += m(cx, cy - k * gap)
        }
        return out
    }

    val ALL: List<MarbleLevel> = listOf(
        MarbleLevel(
            "First Shot", Goal.RING, listOf(m(500f, 600f), m(462f, 555f), m(538f, 555f)), take = 1, shots = 3,
            hint = "drag the big marble along the line. pull back to aim, let go to shoot. knock one out of the ring",
        ),
        MarbleLevel("Clear Three", Goal.RING, listOf(m(500f, 600f), m(462f, 555f), m(538f, 555f)), take = 3, shots = 5,
            hint = "you shoot again from wherever your marble stops"),
        MarbleLevel("Cross", Goal.RING, cross(500f, 600f, 1, 52f), take = 4, shots = 5),
        MarbleLevel(
            "Gold Marble", Goal.RING, listOf(gold(500f, 600f)) + circle(500f, 600f, 52f, 6), take = 3, shots = 4, goldNeeded = true,
            hint = "the gold marble must be one of them",
        ),
        MarbleLevel(
            "The Pit", Goal.PIT, listOf(m(500f, 640f), m(420f, 600f), m(580f, 600f)), take = 1, shots = 4,
            hint = "knock one into the pit. too fast and it skips over",
        ),
        MarbleLevel(
            "Stones", Goal.RING, circle(500f, 580f, 70f, 6), take = 5, shots = 6,
            stones = listOf(Stone(400f, 800f, 34f), Stone(600f, 800f, 34f), Stone(500f, 860f, 28f)),
            hint = "stones are in the way: go round or bank off the wall",
        ),
        MarbleLevel("Big Ring", Goal.RING, cross(500f, 600f, 3, 50f), take = 11, shots = 10, ringR = 440f),
        MarbleLevel(
            "Golden Pit", Goal.PIT, listOf(gold(500f, 660f), m(452f, 600f), m(548f, 600f), m(500f, 740f)), take = 2, shots = 6,
            goldNeeded = true, stones = listOf(Stone(380f, 470f, 30f), Stone(620f, 470f, 30f)),
        ),
        MarbleLevel(
            "Sandy Ring", Goal.RING, circle(500f, 600f, 64f, 8, 0.4f), take = 7, shots = 7,
            sand = listOf(Sand(300f, 600f, 80f), Sand(700f, 600f, 80f), Sand(500f, 380f, 80f), Sand(500f, 820f, 80f)),
            hint = "marbles stop dead in sand",
        ),
        MarbleLevel(
            "Pit Pair", Goal.PIT, listOf(m(450f, 640f), m(550f, 640f), m(380f, 520f), m(620f, 520f)), take = 2, shots = 7,
            sand = listOf(Sand(500f, 380f, 110f)),
        ),
        MarbleLevel(
            "Guarded Pit", Goal.PIT, listOf(m(500f, 700f), m(430f, 660f), m(570f, 660f), m(380f, 760f), m(620f, 760f)),
            take = 3, shots = 7,
            stones = listOf(Stone(440f, 470f, 28f), Stone(560f, 470f, 28f), Stone(500f, 440f, 24f)),
            sand = listOf(Sand(250f, 520f, 90f), Sand(750f, 520f, 90f)),
        ),
        MarbleLevel(
            "Champion", Goal.RING, listOf(gold(500f, 600f)) + circle(500f, 600f, 52f, 6) + circle(500f, 600f, 104f, 6, PI.toFloat() / 6f),
            take = 12, shots = 10, goldNeeded = true, ringR = 440f,
            stones = listOf(Stone(320f, 880f, 32f), Stone(680f, 880f, 32f)),
            sand = listOf(Sand(500f, 360f, 90f)),
            hint = "twelve out, the gold among them",
        ),
    )
}
