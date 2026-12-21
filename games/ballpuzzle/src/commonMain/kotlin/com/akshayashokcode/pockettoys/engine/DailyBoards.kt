package com.akshayashokcode.pockettoys.engine

import com.akshayashokcode.pockettoys.Targets
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.BALL_RADIUS
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.TRAP_RADIUS
import kotlin.math.sqrt
import kotlin.random.Random

/** Star times for a level, from what's on it. A first guess; tune from real play. */
object BallTargets {
    fun of(level: Level): Targets {
        val guide = level.guide
        if (guide != null) {
            // Hole mazes: the length of the path, taken carefully, and a little per hole passed.
            var len = 0f
            for (i in 0 until guide.size / 2 - 1) len += dist(guide[2 * i], guide[2 * i + 1], guide[2 * i + 2], guide[2 * i + 3])
            return Targets.around(3f + len / 110f + level.traps.size * 0.1f)
        }
        val bumpers = level.posts.count { it.bumper }
        return Targets.around(
            4f + 3f * level.ballCount + 0.3f * level.walls.size + 0.25f * (level.posts.size - bumpers) +
                0.6f * bumpers + 1.2f * level.traps.size,
        )
    }
}

/**
 * A new board every day, the same for everyone on that day: built from the day number.
 * Every third day is a hole maze; the others are dimple boards with pegs, bumpers,
 * trapdoors or a dividing wall.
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
        // A checkpoint at a corner half-way along the long paths.
        val corners = path.size / 2
        val checkpoints = if (corners >= 5) floatArrayOf(path[2 * (corners / 2)], path[2 * (corners / 2) + 1]) else null
        return HoleMazes.build(name, path, gap, spacing, checkpoints = checkpoints)
    }

    private fun board(r: Random): Level {
        val n = 3 + r.nextInt(3)
        val cells = (0 until 16).shuffled(r).take(n)
        val grid = floatArrayOf(150f, 370f, 590f, 810f)
        val holes = cells.mapIndexed { k, c ->
            val depth = if (k == 0) Depth.DEEP else if (r.nextBoolean()) Depth.MEDIUM else Depth.SHALLOW
            HoleSpec(grid[c % 4] + jitter(r), grid[c / 4] + jitter(r), depth)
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
