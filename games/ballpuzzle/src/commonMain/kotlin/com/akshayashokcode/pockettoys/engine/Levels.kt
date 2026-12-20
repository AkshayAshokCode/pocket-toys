package com.akshayashokcode.pockettoys.engine

/**
 * The puzzles, easiest first. Level 2 is the Godot prototype's board, unchanged.
 *
 * Mazes are drawn as text on a 6 × 6 grid of 160-unit cells (see [maze]); every level
 * is checked by LevelsTest: dimples reachable, corridors wide enough, starts clear.
 */
object Levels {
    private const val C = DexterityBoard.CENTER

    /** The prototype's board: five dimples in an X. */
    val CLASSIC = Level(
        "Five in an X",
        DexterityBoard.LAYOUT.map { (dx, dy, depth) -> HoleSpec(C + dx, C + dy, depth) },
    )

    val ALL: List<Level> = listOf(
        Level(
            "Warm-up",
            listOf(
                HoleSpec(480f, 330f, Depth.DEEP),
                HoleSpec(330f, 630f, Depth.MEDIUM),
                HoleSpec(630f, 630f, Depth.MEDIUM),
            ),
        ),
        CLASSIC,
        Level(
            "Pegs",
            listOf(
                HoleSpec(240f, 240f, Depth.SHALLOW), HoleSpec(720f, 240f, Depth.SHALLOW),
                HoleSpec(240f, 720f, Depth.MEDIUM), HoleSpec(720f, 720f, Depth.MEDIUM),
            ),
            posts = listOf(
                Post(480f, 300f), Post(480f, 660f), Post(300f, 480f), Post(660f, 480f), Post(480f, 480f),
                Post(130f, 480f), Post(830f, 480f), Post(480f, 130f), Post(480f, 830f),
            ),
        ),
        Level(
            "The Divide",
            listOf(
                HoleSpec(240f, 300f, Depth.MEDIUM), HoleSpec(240f, 700f, Depth.DEEP),
                HoleSpec(720f, 300f, Depth.MEDIUM), HoleSpec(720f, 700f, Depth.SHALLOW),
            ),
            walls = listOf(Wall(472f, 0f, 488f, 380f), Wall(472f, 580f, 488f, 960f)),
        ),
        Level(
            "Bumpers",
            listOf(
                HoleSpec(480f, 480f, Depth.DEEP),
                HoleSpec(150f, 480f, Depth.MEDIUM), HoleSpec(810f, 480f, Depth.MEDIUM),
                HoleSpec(480f, 150f, Depth.SHALLOW), HoleSpec(480f, 810f, Depth.SHALLOW),
            ),
            posts = listOf(
                Post(320f, 320f, 30f, bumper = true), Post(640f, 320f, 30f, bumper = true),
                Post(320f, 640f, 30f, bumper = true), Post(640f, 640f, 30f, bumper = true),
            ),
        ),
        Level(
            "Fortress",
            listOf(
                HoleSpec(480f, 480f, Depth.DEEP),
                HoleSpec(160f, 160f, Depth.MEDIUM), HoleSpec(800f, 800f, Depth.MEDIUM),
                HoleSpec(800f, 160f, Depth.SHALLOW), HoleSpec(160f, 800f, Depth.SHALLOW),
            ),
            walls = listOf(
                // A walled keep around the deep dimple, one gate at the top.
                Wall(330f, 330f, 420f, 346f), Wall(540f, 330f, 630f, 346f),
                Wall(330f, 330f, 346f, 630f), Wall(614f, 330f, 630f, 630f),
                Wall(330f, 614f, 630f, 630f),
            ),
        ),
        Level(
            "Trapdoors",
            listOf(
                HoleSpec(480f, 180f, Depth.DEEP),
                HoleSpec(190f, 770f, Depth.MEDIUM), HoleSpec(770f, 770f, Depth.MEDIUM),
            ),
            traps = listOf(Trap(480f, 480f), Trap(250f, 430f), Trap(710f, 430f), Trap(480f, 760f)),
        ),
        Level(
            "Switchback",
            listOf(HoleSpec(300f, 820f, Depth.MEDIUM), HoleSpec(700f, 820f, Depth.DEEP)),
            walls = listOf(Wall(0f, 300f, 760f, 316f), Wall(200f, 620f, 960f, 636f)),
            traps = listOf(Trap(480f, 468f)),
            starts = floatArrayOf(100f, 120f, 220f, 120f),
        ),
        maze(
            "Labyrinth",
            """
            +--+--+--+--+--+--+
            |S    |     |     |
            +--+  +  +  +  +--+
            |     |  |  |     |
            +  +--+  +  +  +  +
            |  |T    |     |  |
            +  +  +--+--+  +  +
            |     |     |T |  |
            +--+  +  +  +  +  +
            |     |  |  |  |  |
            +  +--+  +  +  +  +
            |        |     | D|
            +--+--+--+--+--+--+
            """,
        ),
        maze(
            "Gauntlet",
            """
            +--+--+--+--+--+--+
            |SS SS|   m     m |
            +  +  +  +--+--+  +
            |     |     |T    |
            +--+  +--+  +  +  +
            |T          |     |
            +  +--+--+--+  +--+
            |     |T    |     |
            +--+  +  +  +--+  +
            |  |     |        |
            +  +  +--+--+--+  +
            |d    |T     D    |
            +--+--+--+--+--+--+
            """,
        ),
    )

    /**
     * Builds a maze level from a text grid: 6 rows of cells, each cell 2 characters
     * wide with a wall character between ('|' or ' '), and wall rows of "--" or "  "
     * between '+' corners. The outer border is the board's own frame.
     *
     * In a cell: S = a ball's start, s/m/d = shallow/medium/deep dimple (D = deep too),
     * T = trap.
     */
    fun maze(name: String, text: String): Level {
        val lines = text.trimIndent().lines().filter { it.isNotBlank() }
        require(lines.size == 2 * GRID + 1) { "$name: need ${2 * GRID + 1} lines" }
        val walls = mutableListOf<Wall>()
        val holes = mutableListOf<HoleSpec>()
        val traps = mutableListOf<Trap>()
        val starts = mutableListOf<Float>()
        val half = WALL / 2f
        for ((li, line) in lines.withIndex()) {
            val row = line.padEnd(3 * GRID + 1)
            if (li % 2 == 0) {
                // Wall row: horizontal walls on grid line li / 2, skipping the outer border.
                val gy = li / 2
                if (gy == 0 || gy == GRID) continue
                for (col in 0 until GRID) {
                    if (row[3 * col + 1] == '-') {
                        walls += Wall(col * CELL - half, gy * CELL - half, (col + 1) * CELL + half, gy * CELL + half)
                    }
                }
            } else {
                val r = li / 2
                for (col in 0 until GRID) {
                    val cx = col * CELL + CELL / 2
                    val cy = r * CELL + CELL / 2
                    val content = row.substring(3 * col + 1, 3 * col + 3)
                    var x = cx
                    for ((k, ch) in content.withIndex()) {
                        // Two markers in one cell sit side by side.
                        if (content.trim().length == 2) x = cx + (k - 0.5f) * 60f
                        when (ch) {
                            'S' -> { starts += x; starts += cy }
                            's' -> holes += HoleSpec(x, cy, Depth.SHALLOW)
                            'm' -> holes += HoleSpec(x, cy, Depth.MEDIUM)
                            'd', 'D' -> holes += HoleSpec(x, cy, Depth.DEEP)
                            'T' -> traps += Trap(x, cy)
                        }
                    }
                    // Vertical wall to the right of this cell, skipping the outer border.
                    if (col < GRID - 1 && row[3 * col + 3] == '|') {
                        walls += Wall((col + 1) * CELL - half, r * CELL - half, (col + 1) * CELL + half, (r + 1) * CELL + half)
                    }
                }
            }
        }
        return Level(name, holes, merged(walls), traps = traps, starts = if (starts.isEmpty()) null else starts.toFloatArray())
    }

    /** Joins walls that continue each other in a straight line, so each run is one piece. */
    private fun merged(walls: List<Wall>): List<Wall> {
        val out = mutableListOf<Wall>()
        val (horizontal, vertical) = walls.partition { it.right - it.left > it.bottom - it.top }
        for (w in horizontal.sortedWith(compareBy({ it.top }, { it.left }))) {
            val last = out.lastOrNull()
            if (last != null && last.top == w.top && last.bottom == w.bottom && w.left <= last.right) {
                out[out.lastIndex] = Wall(last.left, last.top, maxOf(last.right, w.right), last.bottom)
            } else {
                out += w
            }
        }
        val firstVertical = out.size
        for (w in vertical.sortedWith(compareBy({ it.left }, { it.top }))) {
            val last = if (out.size > firstVertical) out.last() else null
            if (last != null && last.left == w.left && last.right == w.right && w.top <= last.bottom) {
                out[out.lastIndex] = Wall(last.left, last.top, last.right, maxOf(last.bottom, w.bottom))
            } else {
                out += w
            }
        }
        return out
    }

    private const val GRID = 6
    private const val CELL = DexterityBoard.SIZE / GRID
    private const val WALL = 16f
}
