package com.akshayashokcode.pockettoys.engine

import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.BALL_RADIUS
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * On every obstacle board the ball has to deal with the obstacles: there is no way from
 * start to goal, or from flag to flag, that keeps out of reach of them all.
 */
class NoShortCutsTest {
    @Test
    fun noBoardLetsTheBallGoRoundItsObstacles() {
        for (level in Adventures.ALL) {
            // Pool has nothing in the way but the other balls; bowling's goal opens only once the pins are down.
            if (level.floor == Floor.BAIZE || level.obstacles.pins.isNotEmpty()) continue
            val starts = level.starts!!.toList().chunked(2)
            val flags = level.checkpoints?.toList().orEmpty().chunked(2)
            val goals = level.holes.map { listOf(it.x, it.y) }
            if (flags.isEmpty()) {
                // With several balls, at least one goal must take some getting to.
                assertFalse(goals.all { g -> starts.any { s -> canSkip(level, s, g) } }, "${level.name}: the goal can be reached round the obstacles")
            } else {
                for ((a, b) in (starts + flags + goals).zipWithNext()) assertFalse(canSkip(level, a, b), "${level.name}: nothing between $a and $b")
            }
        }
    }

    @Test
    fun theCheckItselfFindsAShortCut() {
        val open = Level("open", listOf(HoleSpec(800f, 480f, Depth.DEEP)), starts = floatArrayOf(100f, 480f), obstacles = Obstacles(spinners = listOf(Spinner(480f, 480f, 150f, 90f))))
        assertTrue(canSkip(open, listOf(100f, 480f), listOf(800f, 480f)))
    }

    /** Whether a ball could roll from [from] to [to] with everything in reach of an obstacle fenced off. */
    private fun canSkip(level: Level, from: List<Float>, to: List<Float>): Boolean {
        val free = BooleanArray(N * N) { !isBlocked(level, LO + it % N * G, LO + it / N * G) }
        fun index(v: Float) = ((v - LO) / G).roundToInt().coerceIn(0, N - 1)
        val first = index(from[1]) * N + index(from[0])
        val seen = BooleanArray(N * N).also { it[first] = true }
        val queue = ArrayDeque(listOf(first))
        while (queue.isNotEmpty()) {
            val k = queue.removeFirst()
            if (hypot(LO + k % N * G - to[0], LO + k / N * G - to[1]) < DexterityBoard.HOLE_RADIUS) return true
            fun go(m: Int) { if (free[m] && !seen[m]) { seen[m] = true; queue += m } }
            if (k % N > 0) go(k - 1)
            if (k % N < N - 1) go(k + 1)
            if (k >= N) go(k - N)
            if (k < N * (N - 1)) go(k + N)
        }
        return false
    }

    private fun isBlocked(level: Level, x: Float, y: Float): Boolean {
        val o = level.obstacles
        val r = BALL_RADIUS
        fun near(ax: Float, ay: Float, d: Float) = hypot(x - ax, y - ay) < d
        fun rect(l: Float, t: Float, rt: Float, b: Float) = hypot(x - x.coerceIn(l, rt), y - y.coerceIn(t, b)) < r
        fun wall(w: Wall) = rect(w.left, w.top, w.right, w.bottom)
        return level.walls.any(::wall) || o.doors.any { wall(it.wall) } ||
            level.traps.any { near(it.x, it.y, DexterityBoard.TRAP_RADIUS) } ||
            // Squeezing between two bumpers, or two lids, counts as dealing with them.
            level.posts.any { near(it.x, it.y, it.radius + r + if (it.bumper) 40f else 0f) } ||
            o.blinkers.any { near(it.x, it.y, DexterityBoard.TRAP_RADIUS + 15f) } ||
            o.pits.any { it.depth(x, y) > DexterityBoard.PIT_EDGE } ||
            o.rivers.any { it.contains(x, y) } || o.fans.any { it.contains(x, y) } || o.patches.any { it.contains(x, y) } ||
            o.tornadoes.any { t -> (0 until 96).any { near(t.x(t.period * it / 96), t.y(t.period * it / 96), t.reach) } } ||
            o.spinners.any { near(it.x, it.y, it.length + Spinner.HALF + r) } ||
            o.sliders.any { rect(it.left - abs(it.dx), it.top - abs(it.dy), it.right + abs(it.dx), it.bottom + abs(it.dy)) } ||
            o.magnets.any { near(it.x, it.y, it.reach) } ||
            o.rods.any { abs(x - it.x) < r } ||
            o.hills.any { hypot(x - it.x, y - it.y) in it.flat..it.radius } ||
            o.keepers.any { rect(it.x - Keeper.HALF_X, it.top - it.half, it.x + Keeper.HALF_X, it.bottom + it.half) } ||
            o.flippers.any { f ->
                (0..8).any { s ->
                    val a = (f.restDeg + f.swingDeg * s / 8f) * DEG
                    (0..10).any { near(f.x + cos(a) * f.length * it / 10f, f.y + sin(a) * f.length * it / 10f, Flipper.HALF + r + 15f) }
                }
            }
    }

    private companion object {
        const val LO = 31f
        const val G = 8f
        const val N = 113
    }
}
