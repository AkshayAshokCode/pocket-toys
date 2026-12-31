package com.akshayashokcode.pockettoys.engine

import com.akshayashokcode.pockettoys.Targets
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.BALL_RADIUS
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.TRAP_RADIUS
import kotlin.math.sqrt
import kotlin.random.Random

/** Star times for a level, from what's on it. A first guess; tune from real play. */
object BallTargets {
    fun of(level: Level): Targets {
        if (level.par > 0f) return Targets.around(level.par, level.canFall)
        val guide = level.guide
        if (guide != null) {
            // Hole mazes: the length of the path, taken carefully, and a little per hole passed.
            var len = 0f
            for (i in 0 until guide.size / 2 - 1) len += dist(guide[2 * i], guide[2 * i + 1], guide[2 * i + 2], guide[2 * i + 3])
            return Targets.around(3f + len / 110f + level.traps.size * 0.1f, level.canFall)
        }
        val bumpers = level.posts.count { it.bumper }
        return Targets.around(
            4f + 3f * level.ballCount + 0.3f * level.walls.size + 0.25f * (level.posts.size - bumpers) +
                0.6f * bumpers + 1.2f * level.traps.size + 4f * level.obstacles.kinds,
            level.canFall,
        )
    }
}

/**
 * A new board every day, the same for everyone on that day: built from the day number.
 * Every third day is a hole maze; the others are dimple boards with pegs, bumpers,
 * trapdoors, a dividing wall, or one of the moving obstacles.
 */
object DailyBoards {
    fun level(day: Int): Level {
        val r = Random(day * 7919 + 17)
        return if (day % 3 == 0) maze(r) else board(r)
    }

    private const val L = 110f
    private const val R = DexterityBoard.SIZE - 110f

    private fun maze(r: Random): Level {
        val paths = listOf(
            "Corner Run" to floatArrayOf(L, 150f, 820f, 150f, 820f, 850f),
            "Zigzag" to floatArrayOf(L, 150f, 850f, 150f, L, 810f, 850f, 810f),
            "Switchback" to floatArrayOf(L, 140f, R, 140f, R, 480f, L, 480f, L, 820f, R, 820f),
            "Saw Blade" to floatArrayOf(100f, 130f, 290f, 830f, 480f, 130f, 670f, 830f, 860f, 130f),
            "Coil" to floatArrayOf(110f, 110f, 850f, 110f, 850f, 850f, 110f, 850f, 110f, 330f, 630f, 330f, 630f, 630f, 330f, 630f, 330f, 480f),
            "Hook" to floatArrayOf(850f, 130f, 130f, 130f, 130f, 830f, 700f, 830f, 700f, 480f),
        )
        val (name, path0) = paths[r.nextInt(paths.size)]
        // Mirror half the time, so one path gives two boards.
        val path = if (r.nextBoolean()) FloatArray(path0.size) { if (it % 2 == 0) DexterityBoard.SIZE - path0[it] else path0[it] } else path0
        val gap = 100f + r.nextFloat() * 35f
        val spacing = 140f + r.nextFloat() * 45f
        // build() puts a checkpoint at every turn.
        return HoleMazes.build(name, path, gap, spacing)
    }

    private fun board(r: Random): Level {
        if (r.nextInt(3) > 0) {
            // Two in three have something that moves. Deal again until nothing crowds a dimple.
            val kind = r.nextInt(8)
            repeat(200) {
                val level = moving(r, kind)
                val b = DexterityBoard(Tuning(), FixedTilt(), random = Random(1), level = level)
                if (level.holes.all { b.isClearOfObstacles(it.x, it.y) }) return level
            }
        }
        return still(r)
    }

    /** Two or three dimples round one of the obstacles. */
    private fun moving(r: Random, kind: Int): Level {
        val holes = (0 until 16).shuffled(r).take(2 + r.nextInt(2)).mapIndexed { k, c -> HoleSpec(GRID[c % 4] + jitter(r), GRID[c / 4] + jitter(r), if (k == 0) Depth.DEEP else Depth.MEDIUM) }
        val mid = 400f + r.nextFloat() * 160f
        val way = if (r.nextBoolean()) 1f else -1f
        return when (kind) {
            0 -> Level("River Day", holes, floor = Floor.MEADOW, obstacles = Obstacles(rivers = listOf(
                if (r.nextBoolean()) River(mid - 90f, 0f, mid + 90f, DexterityBoard.SIZE, 0f, 430f * way) else River(0f, mid - 90f, DexterityBoard.SIZE, mid + 90f, 430f * way, 0f),
            )))
            1 -> Level("Twister Day", holes, floor = Floor.DESERT, obstacles = Obstacles(tornadoes = listOf(
                Tornado(floatArrayOf(mid, 260f, DexterityBoard.SIZE - mid, 700f), 5f + r.nextFloat() * 2f, reach = 115f),
            )))
            2 -> Level("Mill Day", holes, floor = Floor.WORKSHOP, obstacles = Obstacles(spinners = listOf(
                Spinner(mid, 480f, 200f, 80f * way, arms = 2 + r.nextInt(2)),
            )))
            3 -> Level("Windy Day", holes, floor = Floor.SNOW, obstacles = Obstacles(fans = listOf(
                Fan(mid - 90f, 0f, mid + 90f, DexterityBoard.SIZE, 0f, 1900f * way),
            )))
            4 -> Level("Magnet Day", holes, floor = Floor.WORKSHOP, obstacles = Obstacles(magnets = listOf(
                Magnet(mid, 300f + r.nextFloat() * 60f, period = 3.4f), Magnet(DexterityBoard.SIZE - mid, 620f + r.nextFloat() * 60f, period = 3.4f, phase = 1.7f),
            )))
            5 -> Level("Match Day", holes, floor = Floor.PITCH, obstacles = Obstacles(rods = listOf(
                FoosballRod(mid, men = 4, spacing = 220f, slide = 100f, period = 4f + r.nextFloat(), facing = way),
            )))
            6 -> Level("Golf Day", holes, floor = Floor.GOLF, obstacles = Obstacles(hills = listOf(
                Hill(mid, 330f, 190f, steep = 1200f * way), Hill(DexterityBoard.SIZE - mid, 650f, 170f, steep = -1200f * way),
            )))
            else -> Level("Lid Day", holes, floor = Floor.CARD, obstacles = Obstacles(blinkers = List(4) { k ->
                Blinker(260f + 440f * (k % 2) + jitter(r), 260f + 440f * (k / 2) + jitter(r), phase = 0.75f * k)
            }))
        }
    }

    private val GRID = floatArrayOf(150f, 370f, 590f, 810f)

    private fun still(r: Random): Level {
        val n = 3 + r.nextInt(3)
        val cells = (0 until 16).shuffled(r).take(n)
        val holes = cells.mapIndexed { k, c ->
            val depth = if (k == 0) Depth.DEEP else if (r.nextBoolean()) Depth.MEDIUM else Depth.SHALLOW
            HoleSpec(GRID[c % 4] + jitter(r), GRID[c / 4] + jitter(r), depth)
        }
        val lattice = floatArrayOf(260f, 480f, 700f)
        val spots = (0 until 9).shuffled(r).map { lattice[it % 3] to lattice[it / 3] }
        var posts = emptyList<Post>()
        var traps = emptyList<Trap>()
        var walls = emptyList<Wall>()
        val name: String
        when (r.nextInt(4)) {
            0 -> { name = "Peg Garden"; posts = spots.take(4 + r.nextInt(4)).map { Post(it.first, it.second) } }
            1 -> { name = "Bumper Bash"; posts = spots.take(2 + r.nextInt(3)).map { Post(it.first, it.second, 30f, bumper = true) } }
            2 -> { name = "Trapdoors"; traps = spots.take(2 + r.nextInt(3)).map { Trap(it.first, it.second) } }
            else -> {
                name = "The Gate"
                val y = 300f + r.nextFloat() * 360f
                walls = listOf(Wall(472f, 0f, 488f, y - 100f), Wall(472f, y + 100f, 488f, DexterityBoard.SIZE))
            }
        }
        // Drop anything crowding a dimple (the same distances DexterityBoard checks).
        posts = posts.filter { p -> holes.all { h -> dist(h.x, h.y, p.x, p.y) >= p.radius + BALL_RADIUS * 2f + 4f } }
        traps = traps.filter { t -> holes.all { h -> dist(h.x, h.y, t.x, t.y) >= TRAP_RADIUS + BALL_RADIUS * 2.5f + 4f } }
        return Level(name, holes, walls = walls, posts = posts, traps = traps)
    }

    private fun jitter(r: Random) = (r.nextFloat() - 0.5f) * 80f
}

private fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = ax - bx
    val dy = ay - by
    return sqrt(dx * dx + dy * dy)
}
