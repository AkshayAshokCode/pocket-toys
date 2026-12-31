package com.akshayashokcode.pockettoys.engine.ringtoss

import kotlin.math.sin

/**
 * A peg standing up from the tank floor. [color] -1 takes any ring; otherwise only rings of
 * that colour count. With a [period] it moves: [sway] px either side of [x], and its tip
 * [bob] px either side of [tipY].
 */
class Peg(
    val x: Float, val tipY: Float, val color: Int = -1,
    val sway: Float = 0f, val bob: Float = 0f, val period: Float = 0f, val phase: Float = 0f,
) {
    val moves: Boolean get() = period > 0f
    fun xAt(t: Float): Float = if (sway == 0f || !moves) x else x + sway * sin(TAU * (t / period + phase))
    fun tipAt(t: Float): Float = if (bob == 0f || !moves) tipY else tipY + bob * sin(TAU * (t / period + phase))
}

/**
 * A plastic ledge across the water: rings bump off it and can rest on it. With a [period]
 * it slides [sway] px either side of where it's drawn. Tall and thin, it's a wall.
 */
class Shelf(
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    val sway: Float = 0f, val period: Float = 0f, val phase: Float = 0f,
) {
    fun shiftAt(t: Float): Float = if (period <= 0f) 0f else sway * sin(TAU * (t / period + phase))
}

/**
 * A fish swimming back and forth between [xMin] and [xMax] at depth [y], bobbing a little.
 * It shoves rings out of its way. [size] is its body length.
 */
class Fish(val y: Float, val xMin: Float, val xMax: Float, val speed: Float, val size: Float = 110f, val color: Int = 0)

/**
 * One ring-toss puzzle: the pegs, and the colour of each ring (index into the theme's
 * ring colours). Tank units: (0, 0) top-left to ([RingTank.WIDTH], [RingTank.HEIGHT]).
 */
class RingLevel(
    val name: String,
    val pegs: List<Peg>,
    val rings: IntArray,
    val shelves: List<Shelf> = emptyList(),
    val fish: List<Fish> = emptyList(),
    /** A one-line hint shown under the title. */
    val hint: String = "",
    val currents: List<Current> = emptyList(),
    val whirlpools: List<Whirlpool> = emptyList(),
    val wheels: List<Wheel> = emptyList(),
    val puffers: List<Puffer> = emptyList(),
    val jellies: List<Jelly> = emptyList(),
    val geysers: List<Geyser> = emptyList(),
    val portals: List<Portal> = emptyList(),
    val scene: Scene = Scene.LAGOON,
    /** Rings start on the floor left of here; for tanks with a wall across them. */
    val startMaxX: Float = RingTank.WIDTH,
) {
    /** How many things are in the way, for star times and difficulty. */
    val hazards: Int
        get() = currents.size + whirlpools.size + wheels.size + puffers.size + jellies.size + geysers.size +
            portals.size + pegs.count { it.moves } + shelves.count { it.period > 0f }

    /** True when rings must go on the peg of their own colour. */
    val sorts: Boolean get() = pegs.any { it.color >= 0 }
}

/**
 * The first twelve tanks teach the toy: more rings, then colour sorting, then fish and
 * shelves in the way, then all of it at once. The rest are [Expeditions].
 */
object RingLevels {
    private const val TALL = 820f
    private const val MID = 900f
    private const val SHORT = 980f

    /** Solving a tank opens this many more, so being stuck on one never ends the game. */
    const val OPENS = 2

    val ALL: List<RingLevel> = listOf(
        RingLevel("First Splash", listOf(Peg(500f, TALL)), intArrayOf(0, 1), hint = "tap a button to blow the rings up"),
        RingLevel("Three's a Crowd", listOf(Peg(500f, TALL)), intArrayOf(0, 1, 2), hint = "tilt the phone to steer them down"),
        RingLevel(
            "Twin Pegs", listOf(Peg(330f, TALL), Peg(670f, TALL)), intArrayOf(0, 1, 2, 3),
            hint = "both buttons together lift the middle",
        ),
        RingLevel("Off to the Side", listOf(Peg(730f, SHORT)), intArrayOf(1, 2, 3), hint = "a short peg in the corner"),
        RingLevel(
            "Colour Match", listOf(Peg(330f, TALL, color = 0), Peg(670f, TALL, color = 3)), intArrayOf(0, 0, 3, 3),
            hint = "each ring on its own colour",
        ),
        RingLevel(
            "First Fish", listOf(Peg(330f, TALL), Peg(670f, TALL)), intArrayOf(0, 1, 2, 3),
            fish = listOf(Fish(560f, 120f, 880f, 140f)),
            hint = "mind the fish",
        ),
        RingLevel(
            "Under the Shelf", listOf(Peg(500f, SHORT), Peg(850f, MID)), intArrayOf(0, 1, 2, 4),
            shelves = listOf(Shelf(330f, 640f, 680f, 668f)),
            hint = "slip round the shelf",
        ),
        RingLevel(
            "Tall and Short", listOf(Peg(220f, SHORT), Peg(500f, 720f), Peg(780f, SHORT)), intArrayOf(0, 1, 2, 3, 4),
            fish = listOf(Fish(460f, 150f, 850f, 120f, color = 1)),
        ),
        RingLevel(
            "School of Fish", listOf(Peg(330f, TALL, color = 1), Peg(670f, TALL, color = 2)), intArrayOf(1, 1, 2, 2),
            fish = listOf(Fish(420f, 100f, 900f, 170f), Fish(640f, 100f, 900f, 130f, color = 2)),
        ),
        RingLevel(
            "Rainbow Sort",
            listOf(Peg(220f, TALL, color = 0), Peg(500f, TALL, color = 2), Peg(780f, TALL, color = 3)),
            intArrayOf(0, 0, 2, 2, 3, 3),
            fish = listOf(Fish(520f, 120f, 880f, 150f, size = 90f, color = 3)),
        ),
        RingLevel(
            "Ledges", listOf(Peg(200f, MID, color = 4), Peg(800f, MID, color = 1)), intArrayOf(4, 4, 4, 1, 1, 1),
            shelves = listOf(Shelf(80f, 600f, 380f, 628f), Shelf(620f, 600f, 920f, 628f), Shelf(400f, 380f, 600f, 408f)),
            fish = listOf(Fish(470f, 100f, 900f, 160f)),
            hint = "ledges hold rings you knock up there",
        ),
        RingLevel(
            "Deep Reef",
            listOf(Peg(200f, TALL, color = 0), Peg(500f, SHORT, color = 3), Peg(800f, TALL, color = 1)),
            intArrayOf(0, 0, 3, 3, 1, 1),
            shelves = listOf(Shelf(360f, 700f, 640f, 728f)),
            fish = listOf(Fish(400f, 90f, 910f, 200f, color = 2), Fish(600f, 90f, 910f, 150f, size = 140f)),
        ),
    ) + Expeditions.ALL
}
