package com.akshayashokcode.pockettoys.engine.ringtoss

/**
 * The hard tanks, after the first twelve. Most are built round one new thing in the
 * water; the last few put them together. No two share a layout.
 */
object Expeditions {
    private const val TALL = 820f
    private const val MID = 900f
    private const val SHORT = 980f

    val ALL: List<RingLevel> = listOf(
        RingLevel(
            "Walking Peg", listOf(Peg(500f, TALL, sway = 210f, period = 9f)), intArrayOf(0, 2, 3, 4),
            scene = Scene.SUNSET, hint = "this peg won't stand still",
        ),
        RingLevel(
            "Paddle Wheel", listOf(Peg(500f, SHORT), Peg(760f, MID)), intArrayOf(0, 1, 2, 4),
            wheels = listOf(Wheel(500f, 640f, 170f, 1.5f)),
            scene = Scene.LAGOON, hint = "time it past the paddles",
        ),
        RingLevel(
            "Trampoline", listOf(Peg(320f, MID), Peg(680f, MID)), intArrayOf(0, 1, 3, 4),
            jellies = listOf(Jelly(500f, 620f, 230f, 8f)),
            scene = Scene.NIGHT, hint = "the jellyfish throws rings back up",
        ),
        RingLevel(
            "Cross Current", listOf(Peg(330f, TALL), Peg(690f, MID)), intArrayOf(0, 1, 2, 3),
            currents = listOf(Current(420f, 640f, 330f)),
            scene = Scene.KELP, hint = "the current sweeps rings to the right",
        ),
        RingLevel(
            "The Pipe", listOf(Peg(700f, MID)), intArrayOf(0, 1, 4),
            shelves = listOf(Shelf(500f, 0f, 528f, RingTank.HEIGHT)),
            portals = listOf(Portal(290f, 420f, 700f, 240f)),
            startMaxX = 500f,
            scene = Scene.LAGOON, hint = "the only way across is through the pipe",
        ),
        RingLevel(
            "Jelly Disco", listOf(Peg(500f, TALL, color = 4, sway = 160f, period = 10f), Peg(860f, SHORT, color = 1)),
            intArrayOf(4, 4, 4, 1, 1),
            jellies = listOf(Jelly(330f, 540f, 170f, 7f, radius = 70f), Jelly(700f, 420f, 170f, 9f, radius = 70f, phase = 0.5f)),
            currents = listOf(Current(620f, 740f, 200f, period = 8f)),
            scene = Scene.NIGHT, hint = "everyone here is dancing",
        ),
        RingLevel(
            "Pufferfish", listOf(Peg(250f, MID, color = 1), Peg(500f, SHORT), Peg(750f, MID, color = 4)), intArrayOf(1, 1, 0, 4, 4),
            puffers = listOf(Puffer(375f, 720f, 42f, 120f, 5f), Puffer(625f, 720f, 42f, 120f, 5f, phase = 0.5f)),
            scene = Scene.KELP, hint = "drop in while they breathe out",
        ),
        RingLevel(
            "Old Faithful", listOf(Peg(400f, MID, color = 0), Peg(640f, MID, color = 1)), intArrayOf(0, 0, 1, 1),
            geysers = listOf(Geyser(520f, 6f)),
            scene = Scene.VOLCANO, hint = "bubbles mean the vent is about to blow",
        ),
        RingLevel(
            "Clockwork", listOf(Peg(300f, SHORT, color = 1), Peg(700f, SHORT, color = 3)), intArrayOf(1, 1, 1, 3, 3),
            wheels = listOf(Wheel(300f, 680f, 130f, 1.2f), Wheel(700f, 680f, 130f, -1.2f)),
            shelves = listOf(Shelf(420f, 420f, 580f, 446f, sway = 220f, period = 9f)),
            scene = Scene.SUNSET, hint = "wait for the gap between the paddles",
        ),
        RingLevel(
            "Turning Tide",
            listOf(Peg(220f, MID, color = 0), Peg(500f, TALL, color = 3), Peg(780f, MID, color = 1)), intArrayOf(0, 0, 3, 3, 1),
            currents = listOf(Current(300f, 470f, 300f, period = 10f), Current(560f, 730f, -300f, period = 10f)),
            scene = Scene.ICE, hint = "the tide turns every five seconds",
        ),
        RingLevel(
            "Sliding Lids", listOf(Peg(300f, MID, color = 2), Peg(700f, MID, color = 4)), intArrayOf(2, 2, 4, 4),
            shelves = listOf(
                Shelf(210f, 740f, 390f, 766f, sway = 190f, period = 7f),
                Shelf(610f, 740f, 790f, 766f, sway = 190f, period = 7f, phase = 0.5f),
            ),
            scene = Scene.SUNSET, hint = "each lid slides off its peg, then back",
        ),
        RingLevel(
            "Whirlpool", listOf(Peg(270f, TALL, color = 3), Peg(730f, TALL, color = 1)), intArrayOf(3, 3, 1, 1),
            whirlpools = listOf(Whirlpool(500f, 540f, 200f)),
            scene = Scene.ICE, hint = "stay out of the middle, or it spits you down",
        ),
        RingLevel(
            "Periscopes",
            listOf(
                Peg(230f, 900f, color = 0, bob = 130f, period = 8f), Peg(500f, 900f, color = 1, bob = 130f, period = 8f, phase = 0.33f),
                Peg(770f, 900f, color = 3, bob = 130f, period = 8f, phase = 0.67f),
            ),
            intArrayOf(0, 0, 1, 1, 3, 3),
            fish = listOf(Fish(560f, 110f, 890f, 190f, color = 1), Fish(330f, 110f, 890f, 140f, size = 140f, color = 3)),
            scene = Scene.LAGOON, hint = "up, down, up, down",
        ),
        RingLevel(
            "Eruption",
            listOf(Peg(250f, MID, color = 0), Peg(500f, SHORT, color = 1), Peg(750f, MID, color = 2)), intArrayOf(0, 0, 1, 1, 2, 2),
            geysers = listOf(Geyser(375f, 8f), Geyser(625f, 8f, phase = 0.5f)),
            puffers = listOf(Puffer(500f, 600f, 50f, 125f, 6f, phase = 0.25f)),
            scene = Scene.VOLCANO, hint = "two vents take turns",
        ),
        RingLevel(
            "Maelstrom",
            listOf(Peg(190f, MID, color = 3), Peg(500f, SHORT, color = 0, sway = 90f, period = 8f), Peg(810f, MID, color = 2)),
            intArrayOf(3, 3, 0, 0, 2, 2),
            whirlpools = listOf(Whirlpool(500f, 500f, 190f, clockwise = false)),
            currents = listOf(Current(690f, 820f, 240f, period = 9f)),
            fish = listOf(Fish(200f, 100f, 900f, 200f, size = 130f, color = 2)),
            scene = Scene.ICE, hint = "everything the sea has got",
        ),
    )
}
