package com.akshayashokcode.pockettoys.engine

import kotlin.math.sqrt

/**
 * Hole Maze: the wooden tilt-maze toy. One ball, a painted path from start to goal, and
 * holes all along it. Each level is built from its path: holes go either side of it,
 * [gap] from the line and [spacing] apart, so the levels tighten by changing two numbers.
 * Walls between the rows of a winding path stop short cuts.
 */
object HoleMazes {
    private const val L = 110f
    private const val R = DexterityBoard.SIZE - 110f

    /** A path that winds across the board in [rows] rows, alternating direction. */
    private fun serpentine(rows: Int, top: Float = 120f, bottom: Float = 840f): FloatArray {
        val out = ArrayList<Float>()
        for (r in 0 until rows) {
            val y = top + (bottom - top) * r / (rows - 1)
            if (r % 2 == 0) { out += L; out += y; out += R; out += y } else { out += R; out += y; out += L; out += y }
        }
        return out.toFloatArray()
    }

    /** Walls between the rows of a serpentine, each open at the end where the path turns. */
    private fun rowWalls(rows: Int, top: Float = 120f, bottom: Float = 840f, opening: Float = 200f): List<Wall> {
        val walls = ArrayList<Wall>()
        val step = (bottom - top) / (rows - 1)
        for (r in 0 until rows - 1) {
            val y = top + step * r + step / 2f
            // The path turns at the right after even rows, at the left after odd ones.
            if (r % 2 == 0) walls += Wall(0f, y - 8f, DexterityBoard.SIZE - opening, y + 8f)
            else walls += Wall(opening, y - 8f, DexterityBoard.SIZE, y + 8f)
        }
        return walls
    }

    val ALL: List<Level> = listOf(
        build("Straight Line", floatArrayOf(110f, 480f, 850f, 480f), gap = 165f, spacing = 230f, hint = "roll the ball along the line to the goal"),
        build("Round the Corner", floatArrayOf(110f, 150f, 820f, 150f, 820f, 850f), gap = 150f, spacing = 210f),
        build("Zed", floatArrayOf(110f, 150f, 850f, 150f, 110f, 810f, 850f, 810f), gap = 140f, spacing = 190f),
        build(
            "S-Bend", serpentine(3), gap = 130f, spacing = 175f,
            checkpoints = floatArrayOf(R, 480f), hint = "the flag is a checkpoint: fall in and you restart there",
        ),
        build(
            "Spiral", floatArrayOf(110f, 110f, 850f, 110f, 850f, 850f, 110f, 850f, 110f, 330f, 630f, 330f, 630f, 630f, 330f, 630f, 330f, 480f),
            gap = 105f, spacing = 165f, checkpoints = floatArrayOf(110f, 850f, 630f, 630f),
        ),
        build("Four Rows", serpentine(4), gap = 112f, spacing = 155f, checkpoints = floatArrayOf(L, 360f, R, 600f)),
        build("Narrow S", serpentine(3), gap = 100f, spacing = 135f, walls = rowWalls(3), checkpoints = floatArrayOf(R, 480f)),
        build(
            "Saw Teeth", floatArrayOf(100f, 130f, 290f, 830f, 480f, 130f, 670f, 830f, 860f, 130f),
            gap = 100f, spacing = 140f, checkpoints = floatArrayOf(480f, 130f),
        ),
        build(
            "Tight Spiral", floatArrayOf(110f, 110f, 850f, 110f, 850f, 850f, 110f, 850f, 110f, 330f, 630f, 330f, 630f, 630f, 330f, 630f, 330f, 480f),
            gap = 92f, spacing = 125f, checkpoints = floatArrayOf(110f, 850f),
        ),
        build("Five Rows", serpentine(5), gap = 88f, spacing = 125f, checkpoints = floatArrayOf(L, 300f, L, 660f)),
        build("The Long Way", serpentine(5), gap = 84f, spacing = 112f, checkpoints = floatArrayOf(R, 480f)),
        build("Master Maze", serpentine(5), gap = 80f, spacing = 100f, hint = "no checkpoints. good luck"),
    )

    /**
     * Lines [path] with holes, [gap] either side and [spacing] apart along it, staggered
     * left and right. Holes that would land on the path elsewhere, on a wall, off the
     * board, on top of each other, or by the start or goal are left out.
     */
    fun build(
        name: String,
        path: FloatArray,
        gap: Float,
        spacing: Float,
        walls: List<Wall> = emptyList(),
        checkpoints: FloatArray? = null,
        hint: String = "",
    ): Level {
        val traps = ArrayList<Trap>()
        val sx = path[0]
        val sy = path[1]
        val gx = path[path.size - 2]
        val gy = path[path.size - 1]
        val tr = DexterityBoard.TRAP_RADIUS
        val lo = DexterityBoard.LIP + tr + 6f
        val hi = DexterityBoard.SIZE - lo
        var along = spacing * 0.6f
        var side = 1f
        for (seg in 0 until path.size / 2 - 1) {
            val ax = path[2 * seg]
            val ay = path[2 * seg + 1]
            val bx = path[2 * seg + 2]
            val by = path[2 * seg + 3]
            val len = dist(ax, ay, bx, by)
            val ux = (bx - ax) / len
            val uy = (by - ay) / len
            while (along < len) {
                val px = ax + ux * along
                val py = ay + uy * along
                for (s in 0..1) {
                    val sd = if (s == 0) side else -side
                    // Staggered: this side here, the other side half a step later.
                    val off = if (s == 0) 0f else spacing / 2f
                    if (along + off > len) continue
                    val hx = ax + ux * (along + off) - uy * gap * sd
                    val hy = ay + uy * (along + off) + ux * gap * sd
                    if (hx < lo || hx > hi || hy < lo || hy > hi) continue
                    if (distToPath(hx, hy, path) < gap * 0.92f) continue
                    if (dist(hx, hy, sx, sy) < 150f || dist(hx, hy, gx, gy) < 120f) continue
                    if (walls.any { w -> distToRect(hx, hy, w) < tr + 18f }) continue
                    if (traps.any { dist(it.x, it.y, hx, hy) < 2 * tr + 14f }) continue
                    if (checkpoints != null && (0 until checkpoints.size / 2).any { dist(hx, hy, checkpoints[2 * it], checkpoints[2 * it + 1]) < 100f }) continue
                    traps += Trap(hx, hy)
                }
                along += spacing
            }
            along -= len
            side = -side
        }
        return Level(
            name,
            holes = listOf(HoleSpec(gx, gy, Depth.DEEP)),
            walls = walls,
            traps = traps,
            starts = floatArrayOf(sx, sy),
            guide = path,
            checkpoints = checkpoints,
            hint = hint,
        )
    }

    private fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = ax - bx
        val dy = ay - by
        return sqrt(dx * dx + dy * dy)
    }

    private fun distToRect(x: Float, y: Float, w: Wall): Float =
        dist(x, y, x.coerceIn(w.left, w.right), y.coerceIn(w.top, w.bottom))

    fun distToPath(x: Float, y: Float, path: FloatArray): Float {
        var best = Float.MAX_VALUE
        for (seg in 0 until path.size / 2 - 1) {
            val ax = path[2 * seg]
            val ay = path[2 * seg + 1]
            val bx = path[2 * seg + 2]
            val by = path[2 * seg + 3]
            val dx = bx - ax
            val dy = by - ay
            val t = (((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
            best = minOf(best, dist(x, y, ax + dx * t, ay + dy * t))
        }
        return best
    }
}

/**
 * The Ball Puzzle's level list: the dimple puzzles with the hole mazes mixed in, so
 * difficulty keeps climbing and the two kinds of level take turns. The hardest mazes
 * come last.
 */
object BallPuzzleLevels {
    val ALL: List<Level> = run {
        val balls = Levels.ALL
        val mazes = HoleMazes.ALL
        val out = ArrayList<Level>()
        out += balls[0]
        out += balls[1]
        for (i in 2 until balls.size) {
            out += mazes[i - 2]
            out += balls[i]
        }
        for (i in balls.size - 2 until mazes.size) out += mazes[i]
        out
    }
}
