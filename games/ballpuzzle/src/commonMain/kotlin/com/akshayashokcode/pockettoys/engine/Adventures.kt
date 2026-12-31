package com.akshayashokcode.pockettoys.engine

/**
 * Boards built round the things in Obstacles.kt. Each obstacle gets a gentle board that
 * introduces it, then comes back in harder company. SolvableTest plays them all.
 */
object Adventures {
    private const val S = DexterityBoard.SIZE

    private fun deep(x: Float, y: Float) = HoleSpec(x, y, Depth.DEEP)
    private fun medium(x: Float, y: Float) = HoleSpec(x, y, Depth.MEDIUM)
    private fun traps(vararg xy: Float) = List(xy.size / 2) { Trap(xy[2 * it], xy[2 * it + 1]) }
    private fun at(vararg xy: Float) = xy

    /** Two walls that make three rows, open at the right and then at the left. */
    private val THREE_ROWS = listOf(Wall(0f, 312f, 760f, 328f), Wall(200f, 632f, S, 648f))

    // ── Rivers ───────────────────────────────────────────────────────────────

    private val firstCrossing = Level(
        "First Crossing",
        listOf(medium(820f, 330f), deep(820f, 700f)),
        starts = at(120f, 180f, 120f, 330f),
        obstacles = Obstacles(rivers = listOf(River(380f, 0f, 580f, S, 0f, 430f))),
        floor = Floor.MEADOW,
        par = 10f,
        hint = "the river carries you downstream, so aim upstream",
    )

    private val twinStreams = Level(
        "Twin Streams",
        listOf(deep(855f, 480f)),
        posts = listOf(Post(310f, 300f, 24f), Post(270f, 620f, 24f), Post(650f, 660f, 24f), Post(690f, 330f, 24f)),
        traps = traps(275f, 905f, 350f, 905f, 610f, 55f, 685f, 55f, 480f, 200f, 480f, 760f),
        starts = at(100f, 480f),
        obstacles = Obstacles(rivers = listOf(River(220f, 0f, 400f, S, 0f, 520f), River(560f, 0f, 740f, S, 0f, -520f))),
        floor = Floor.MEADOW,
        par = 9f,
        hint = "two currents, two ways, and a drop at the end of each",
    )

    private val upstream = Level(
        "Upstream",
        listOf(deep(840f, 850f)),
        walls = listOf(Wall(250f, 252f, S, 268f), Wall(0f, 472f, 700f, 488f), Wall(250f, 692f, S, 708f)),
        posts = listOf(Post(420f, 370f, 22f), Post(610f, 330f, 22f), Post(500f, 600f, 22f)),
        traps = traps(45f, 310f, 45f, 390f, 45f, 560f, 45f, 640f, 560f, 90f, 520f, 890f),
        starts = at(840f, 120f),
        checkpoints = at(840f, 480f),
        obstacles = Obstacles(rivers = listOf(River(0f, 268f, S, 692f, -420f, 0f))),
        floor = Floor.MEADOW,
        par = 18f,
        hint = "climb the river to the flag, then ride it down",
    )

    private val bothBanks = Level(
        "Both Banks",
        listOf(medium(820f, 260f), medium(140f, 700f)),
        traps = traps(480f, 900f, 480f, 60f),
        posts = listOf(Post(480f, 480f, 30f, bumper = true)),
        starts = at(120f, 180f, 120f, 340f),
        obstacles = Obstacles(rivers = listOf(River(360f, 0f, 600f, S, 0f, 460f))),
        floor = Floor.MEADOW,
        par = 14f,
        hint = "one ball crosses, the other stays at home",
    )

    // ── Tornadoes ────────────────────────────────────────────────────────────

    private val dustDevil = Level(
        "Dust Devil",
        listOf(deep(840f, 480f)),
        starts = at(110f, 480f),
        obstacles = Obstacles(tornadoes = listOf(Tornado(at(480f, 145f, 480f, 815f), 6f))),
        floor = Floor.DESERT,
        par = 7f,
        hint = "slip past the tornado, or it throws you back",
    )

    private val twinTwisters = Level(
        "Twin Twisters",
        listOf(deep(480f, 860f)),
        posts = listOf(Post(170f, 480f, 24f), Post(790f, 480f, 24f)),
        traps = traps(480f, 480f, 330f, 480f, 630f, 480f),
        starts = at(480f, 90f),
        obstacles = Obstacles(
            tornadoes = listOf(
                Tornado(at(145f, 300f, 815f, 300f), 5.5f),
                Tornado(at(815f, 660f, 145f, 660f), 4.5f),
            ),
        ),
        floor = Floor.DESERT,
        par = 10f,
        hint = "two of them now, and they don't keep time",
    )

    private val eyeOfTheStorm = Level(
        "Eye of the Storm",
        listOf(deep(480f, 480f)),
        traps = traps(480f, 90f, 90f, 480f, 870f, 480f, 480f, 870f),
        starts = at(90f, 90f),
        obstacles = Obstacles(
            tornadoes = List(2) { k ->
                Tornado(at(480f, 210f, 670f, 290f, 750f, 480f, 670f, 670f, 480f, 750f, 290f, 670f, 210f, 480f, 290f, 290f), 7.6f, phase = 3.8f * k, loop = true, reach = 105f)
            },
        ),
        floor = Floor.DESERT,
        par = 10f,
        hint = "it's calm in the middle",
    )

    private val juggler = Level(
        "The Juggler",
        listOf(deep(160f, 200f), deep(800f, 200f), medium(480f, 830f)),
        posts = listOf(Post(300f, 660f, 30f, bumper = true), Post(660f, 660f, 30f, bumper = true)),
        starts = at(100f, 860f, 860f, 860f, 180f, 860f),
        obstacles = Obstacles(tornadoes = listOf(Tornado(at(140f, 430f, 820f, 430f), 5.6f, reach = 120f))),
        floor = Floor.DESERT,
        par = 20f,
        hint = "three balls, one hungry tornado",
    )

    // ── Machines ─────────────────────────────────────────────────────────────

    private val windmill = Level(
        "Windmill",
        listOf(medium(830f, 200f), deep(830f, 760f)),
        walls = listOf(Wall(472f, 0f, 488f, 170f), Wall(472f, 790f, 488f, S)),
        starts = at(110f, 200f, 110f, 760f),
        obstacles = Obstacles(spinners = listOf(Spinner(480f, 480f, 250f, 70f))),
        floor = Floor.WORKSHOP,
        par = 11f,
        hint = "follow an arm round; don't fight it",
    )

    private val clockwork = Level(
        "Clockwork",
        listOf(deep(860f, 860f)),
        walls = listOf(Wall(0f, 282f, 70f, 298f), Wall(890f, 282f, S, 298f), Wall(0f, 632f, 280f, 648f), Wall(680f, 632f, S, 648f)),
        traps = traps(480f, 330f, 480f, 60f, 90f, 480f, 870f, 480f, 480f, 900f),
        starts = at(80f, 90f),
        obstacles = Obstacles(
            spinners = listOf(
                Spinner(260f, 290f, 155f, 95f),
                Spinner(480f, 640f, 155f, -110f),
                Spinner(700f, 290f, 155f, 95f, phaseDeg = 90f),
            ),
        ),
        floor = Floor.WORKSHOP,
        par = 13f,
        hint = "three wheels, each turning against the next",
    )

    private val rushHour = Level(
        "Rush Hour",
        listOf(deep(480f, 90f)),
        traps = traps(60f, 650f, 900f, 650f, 480f, 640f, 60f, 330f, 900f, 330f, 270f, 320f, 690f, 320f),
        starts = at(480f, 885f),
        obstacles = Obstacles(
            sliders = listOf(
                Slider(250f, 740f, 430f, 784f, 230f, 0f, 4f), Slider(600f, 740f, 780f, 784f, 150f, 0f, 4f),
                Slider(350f, 540f, 610f, 584f, -310f, 0f, 4.4f),
                Slider(180f, 400f, 340f, 444f, 160f, 0f, 3.4f), Slider(600f, 400f, 760f, 444f, 160f, 0f, 3.4f),
                Slider(330f, 200f, 630f, 244f, 300f, 0f, 5f),
            ),
        ),
        floor = Floor.WORKSHOP,
        par = 12f,
        hint = "cross the road between the blocks",
    )

    private val magnetRow = Level(
        "Magnet Row",
        listOf(deep(860f, 480f)),
        walls = listOf(Wall(312f, 0f, 328f, 310f), Wall(312f, 650f, 328f, S), Wall(632f, 0f, 648f, 310f), Wall(632f, 650f, 648f, S)),
        traps = traps(480f, 480f, 480f, 130f, 480f, 830f),
        starts = at(90f, 480f),
        obstacles = Obstacles(
            magnets = listOf(
                Magnet(320f, 480f, period = 3.2f, onSeconds = 1.7f),
                Magnet(640f, 480f, period = 3.2f, onSeconds = 1.7f, phase = 1.6f),
            ),
        ),
        floor = Floor.WORKSHOP,
        par = 10f,
        hint = "steel sticks to a magnet until it switches off",
    )

    private val openSesame = Level(
        "Open Sesame",
        listOf(deep(830f, 480f)),
        walls = listOf(Wall(632f, 0f, 648f, 400f), Wall(632f, 560f, 648f, S)),
        traps = traps(360f, 480f, 240f, 520f, 480f, 700f, 330f, 850f, 100f, 540f),
        starts = at(120f, 130f),
        obstacles = Obstacles(doors = listOf(Door(Wall(632f, 400f, 648f, 560f), 160f, 800f))),
        floor = Floor.WORKSHOP,
        par = 12f,
        hint = "roll over the button to open the door",
    )

    private val factory = Level(
        "The Factory",
        listOf(deep(860f, 850f)),
        walls = THREE_ROWS,
        traps = traps(470f, 60f, 470f, 250f, 330f, 385f, 330f, 575f, 610f, 385f, 610f, 575f, 270f, 720f, 270f, 890f),
        starts = at(90f, 155f),
        checkpoints = at(870f, 320f, 90f, 640f),
        obstacles = Obstacles(
            sliders = listOf(
                Slider(290f, 60f, 330f, 250f, 0f, 75f, 2.6f),
                Slider(610f, 60f, 650f, 250f, 0f, 75f, 2.6f, phase = 1.3f),
            ),
            magnets = listOf(Magnet(470f, 480f, reach = 190f, period = 2.8f, onSeconds = 1.5f)),
            spinners = listOf(Spinner(530f, 805f, 110f, 120f)),
        ),
        floor = Floor.WORKSHOP,
        par = 22f,
        hint = "every machine at once, one after another",
    )

    // ── Ice, honey and wind ──────────────────────────────────────────────────

    private val blackIce = Level(
        "Black Ice",
        listOf(deep(850f, 850f)),
        traps = traps(480f, 260f, 260f, 480f, 700f, 480f, 480f, 700f, 850f, 200f, 200f, 850f),
        starts = at(90f, 90f),
        obstacles = Obstacles(patches = listOf(Patch(Ground.ICE, 170f, 0f, S, 170f), Patch(Ground.ICE, 0f, 170f, S, 790f), Patch(Ground.ICE, 0f, 790f, 790f, S))),
        floor = Floor.SNOW,
        par = 9f,
        hint = "on ice you keep going: brake early",
    )

    private val frozenLake = Level(
        "Frozen Lake",
        listOf(deep(860f, 110f)),
        traps = traps(300f, 640f, 480f, 890f, 480f, 420f, 300f, 200f, 660f, 230f, 660f, 640f, 870f, 420f),
        starts = at(100f, 860f),
        obstacles = Obstacles(
            patches = listOf(Patch(Ground.ICE, 180f, 0f, 780f, S)),
            fans = listOf(Fan(390f, 0f, 570f, S, 0f, 620f, period = 3.4f, blowSeconds = 1.7f)),
        ),
        floor = Floor.SNOW,
        par = 11f,
        hint = "ice underfoot and a wind across it",
    )

    private val crosswind = Level(
        "Crosswind",
        listOf(deep(860f, 480f)),
        traps = traps(290f, 800f, 370f, 800f, 590f, 160f, 670f, 160f, 480f, 330f, 480f, 630f, 330f, 200f, 630f, 760f),
        starts = at(100f, 480f),
        obstacles = Obstacles(
            fans = listOf(
                Fan(240f, 0f, 420f, S, 0f, 2100f, period = 3f, blowSeconds = 1.5f),
                Fan(540f, 0f, 720f, S, 0f, -2100f, period = 3f, blowSeconds = 1.5f, phase = 1.5f),
            ),
        ),
        floor = Floor.SNOW,
        par = 8f,
        hint = "wait for the gust to drop, or lean into it",
    )

    private val stickySituation = Level(
        "Sticky Situation",
        listOf(deep(860f, 480f)),
        walls = listOf(Wall(472f, 0f, 488f, 250f), Wall(472f, 710f, 488f, S)),
        traps = traps(200f, 200f, 200f, 760f, 760f, 200f, 760f, 760f),
        starts = at(90f, 480f),
        obstacles = Obstacles(
            patches = listOf(Patch(Ground.HONEY, 290f, 250f, 670f, 710f)),
            tornadoes = listOf(Tornado(at(480f, 330f, 480f, 630f), 6.5f, reach = 115f)),
        ),
        floor = Floor.DESERT,
        par = 10f,
        hint = "honey is slow, and the tornado isn't",
    )

    // ── Holes with tricks ────────────────────────────────────────────────────

    private fun lids(x: Float, top: Float, phase: Float) =
        List(3) { Blinker(x, top + 68f + 92f * it, period = 3f, openSeconds = 1.5f, phase = phase) }

    private val peekaboo = Level(
        "Peekaboo",
        listOf(deep(860f, 805f)),
        walls = THREE_ROWS,
        starts = at(90f, 155f),
        checkpoints = at(870f, 320f, 90f, 640f),
        obstacles = Obstacles(
            blinkers = lids(330f, 0f, 0f) + lids(590f, 0f, 1.5f) + lids(640f, 328f, 0f) + lids(480f, 328f, 1f) + lids(320f, 328f, 2f) +
                lids(330f, 648f, 0f) + lids(500f, 648f, 1.5f) + lids(670f, 648f, 0f),
        ),
        floor = Floor.CARD,
        par = 18f,
        hint = "the lids open and shut: cross while they're shut",
    )

    private val wormhole = Level(
        "Wormhole",
        listOf(deep(130f, 850f)),
        walls = listOf(Wall(472f, 0f, 488f, S), Wall(0f, 472f, S, 488f)),
        traps = traps(250f, 240f, 720f, 720f, 720f, 240f, 600f, 330f, 240f, 700f, 110f, 370f, 850f, 600f),
        starts = at(100f, 100f),
        obstacles = Obstacles(portals = listOf(Portal(380f, 380f, 580f, 580f), Portal(860f, 860f, 860f, 100f), Portal(570f, 110f, 390f, 580f))),
        floor = Floor.NIGHT,
        par = 14f,
        hint = "in one portal, out of its twin at the same speed",
    )

    private val airlock = Level(
        "Airlock",
        listOf(deep(820f, 860f)),
        walls = listOf(Wall(312f, 0f, 328f, 700f), Wall(312f, 860f, 328f, S), Wall(632f, 0f, 648f, 700f), Wall(632f, 860f, 648f, S), Wall(640f, 472f, S, 488f)),
        traps = traps(100f, 330f, 220f, 560f, 720f, 250f, 850f, 330f, 480f, 480f, 400f, 280f, 560f, 280f, 760f, 640f),
        starts = at(90f, 90f),
        obstacles = Obstacles(
            portals = listOf(Portal(230f, 230f, 870f, 90f)),
            doors = listOf(
                Door(Wall(312f, 700f, 328f, 860f), 730f, 400f),
                Door(Wall(632f, 700f, 648f, 860f), 480f, 110f),
            ),
        ),
        floor = Floor.NIGHT,
        par = 22f,
        hint = "find the button behind the portal",
    )

    // ── Table football ───────────────────────────────────────────────────────

    private val kickOff = Level(
        "Kick-Off",
        listOf(deep(880f, 480f)),
        starts = at(90f, 480f),
        obstacles = Obstacles(
            rods = listOf(
                FoosballRod(330f, men = 3, spacing = 280f, slide = 150f, period = 5f, kickEvery = 3f),
                FoosballRod(630f, men = 4, spacing = 220f, slide = 100f, period = 4.2f, kickEvery = 2.6f, kickPhase = 1.2f),
            ),
        ),
        floor = Floor.PITCH,
        par = 9f,
        hint = "slip between the players before they kick you back",
    )

    private val cupFinal = Level(
        "Cup Final",
        listOf(deep(885f, 480f)),
        traps = traps(65f, 250f, 65f, 710f, 310f, 60f, 310f, 300f, 310f, 660f, 310f, 900f, 490f, 160f, 490f, 480f, 490f, 800f, 670f, 60f, 670f, 330f, 670f, 630f, 670f, 900f),
        starts = at(75f, 480f),
        obstacles = Obstacles(
            rods = listOf(
                FoosballRod(220f, men = 4, spacing = 220f, slide = 100f, period = 3.6f, kickEvery = 2.4f),
                FoosballRod(400f, men = 5, spacing = 170f, slide = 100f, period = 4.4f, phase = 1f, facing = 1f, kickEvery = 2f),
                FoosballRod(580f, men = 5, spacing = 170f, slide = 100f, period = 3.8f, phase = 2f, kickEvery = 2.2f, kickPhase = 0.7f),
                FoosballRod(755f, men = 4, spacing = 220f, slide = 100f, period = 3f, kickEvery = 2f, kickPhase = 1.3f),
            ),
        ),
        floor = Floor.PITCH,
        par = 18f,
        hint = "blue kicks you on, red kicks you back",
    )

    // ── Other games with a ball and a goal ───────────────────────────────────

    private val fairway = Level(
        "Fairway",
        listOf(deep(785f, 185f)),
        starts = at(90f, 860f),
        obstacles = Obstacles(
            hills = listOf(
                Hill(785f, 185f, 240f, steep = 750f, flat = 115f),
                Hill(630f, 640f, 190f, steep = 1400f),
                Hill(215f, 170f, 165f, steep = -1200f),
            ),
            patches = listOf(Patch(Ground.SAND, 760f, 440f, 930f, 560f), Patch(Ground.SAND, 360f, 90f, 510f, 230f)),
            pits = listOf(Pit(200f, 370f, 480f, 560f, water = true)),
        ),
        floor = Floor.GOLF,
        par = 9f,
        hint = "roll with the slopes, then climb onto the green",
    )

    private val crazyGolf = Level(
        "Crazy Golf",
        listOf(deep(845f, 805f)),
        walls = THREE_ROWS,
        starts = at(80f, 155f),
        checkpoints = at(870f, 320f, 90f, 640f),
        obstacles = Obstacles(
            hills = listOf(
                Hill(300f, 110f, 150f, steep = 1500f), Hill(570f, 200f, 150f, steep = 1500f),
                Hill(330f, 480f, 135f, steep = -1700f),
                Hill(845f, 805f, 145f, steep = 1000f, flat = 55f),
            ),
            pits = listOf(Pit(380f, 745f, 560f, 865f, water = true), Pit(255f, 440f, 405f, 520f, water = true)),
            spinners = listOf(Spinner(620f, 480f, 125f, 75f, arms = 4)),
        ),
        floor = Floor.GOLF,
        par = 22f,
        hint = "humps push you off, hollows pull you in",
    )

    /** Ten pins in a triangle pointing down the lane at the ball. */
    private val RACK = listOf(
        Pin(480f, 445f), Pin(425f, 365f), Pin(535f, 365f), Pin(370f, 285f), Pin(480f, 285f), Pin(590f, 285f),
        Pin(315f, 205f), Pin(425f, 205f), Pin(535f, 205f), Pin(645f, 205f),
    )

    private val tenPins = Level(
        "Ten Pins",
        listOf(deep(480f, 85f)),
        starts = at(480f, 860f),
        obstacles = Obstacles(
            pins = RACK,
            pits = listOf(Pit(0f, 0f, 160f, S, water = false), Pit(800f, 0f, S, S, water = false)),
        ),
        floor = Floor.LANE,
        par = 18f,
        hint = "knock down all ten to open the goal, and mind the gutters",
    )

    private val powerPlay = Level(
        "Power Play",
        listOf(deep(885f, 480f)),
        walls = listOf(Wall(800f, 290f, S, 306f), Wall(800f, 654f, S, 670f)),
        traps = traps(420f, 480f, 300f, 200f, 300f, 760f),
        starts = at(90f, 480f),
        obstacles = Obstacles(
            patches = listOf(Patch(Ground.ICE, 0f, 0f, S, S)),
            keepers = listOf(Keeper(560f, 150f, 810f, speed = 120f), Keeper(775f, 352f, 608f, speed = 120f, goalie = true)),
        ),
        floor = Floor.RINK,
        par = 16f,
        hint = "they follow the ball: go one way, then shoot the other",
    )

    private val cornerPocket = Level(
        "Corner Pocket",
        listOf(deep(52f, 52f), deep(908f, 52f), deep(52f, 908f), deep(908f, 908f)),
        traps = traps(480f, 45f, 480f, 915f),
        starts = at(480f, 400f, 415f, 510f, 545f, 510f, 480f, 620f),
        floor = Floor.BAIZE,
        par = 20f,
        hint = "one ball in each corner; the side pockets don't count",
    )

    /** The goal is where a pinball table has its drain: under the bumpers and between the flippers. */
    private val tilt = Level(
        "Tilt!",
        listOf(deep(421f, 880f)),
        walls = listOf(Wall(842f, 230f, 858f, S), Wall(0f, 692f, 230f, 708f), Wall(612f, 692f, 842f, 708f)),
        posts = listOf(110f, 316f, 522f, 728f).map { Post(it, 290f, 40f, bumper = true) } +
            listOf(213f, 419f, 625f).map { Post(it, 440f, 40f, bumper = true) },
        traps = traps(230f, 880f, 612f, 880f),
        starts = at(912f, 900f),
        obstacles = Obstacles(
            flippers = listOf(
                Flipper(235f, 700f, 150f, restDeg = 25f, swingDeg = -55f),
                Flipper(607f, 700f, 150f, restDeg = 155f, swingDeg = 55f),
            ),
        ),
        floor = Floor.ARCADE,
        par = 16f,
        hint = "through the bumpers, then slip between the flippers",
    )

    // ── Everything ───────────────────────────────────────────────────────────

    private val grandTour = Level(
        "Grand Tour",
        listOf(deep(870f, 805f)),
        walls = THREE_ROWS,
        traps = traps(300f, 270f, 370f, 270f, 580f, 50f, 650f, 50f, 300f, 890f),
        starts = at(90f, 155f),
        checkpoints = at(870f, 320f, 90f, 640f),
        obstacles = Obstacles(
            rivers = listOf(River(250f, 0f, 420f, 312f, 0f, 420f), River(530f, 0f, 700f, 312f, 0f, -420f)),
            tornadoes = listOf(Tornado(at(610f, 400f, 610f, 560f), 3.6f, reach = 100f), Tornado(at(330f, 560f, 330f, 400f), 3.2f, reach = 100f)),
            spinners = listOf(Spinner(370f, 805f, 105f, 100f)),
            blinkers = lids(640f, 648f, 0f),
        ),
        floor = Floor.NIGHT,
        par = 24f,
        hint = "river, storm, windmill, lids: everything you've learned",
    )

    val ALL: List<Level> = listOf(
        firstCrossing, dustDevil, windmill, blackIce, openSesame, crosswind, twinStreams, bothBanks, twinTwisters,
        wormhole, magnetRow, peekaboo, stickySituation, rushHour, juggler, upstream, clockwork, frozenLake, airlock,
        eyeOfTheStorm, factory, grandTour, kickOff, cupFinal,
        fairway, tenPins, cornerPocket, powerPlay, tilt, crazyGolf,
    )
}
