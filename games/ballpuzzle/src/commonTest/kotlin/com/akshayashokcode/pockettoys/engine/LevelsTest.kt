package com.akshayashokcode.pockettoys.engine

import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.BALL_RADIUS
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.LIP
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.SIZE
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.STEP
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.TRAP_RADIUS
import com.akshayashokcode.pockettoys.Days
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

class LevelsTest {
    private val tilt = FixedTilt()
    private val log = EventLog()

    private fun board(level: Level, seed: Int = 1) = DexterityBoard(Tuning(), tilt, log, Random(seed), level)

    private fun DexterityBoard.simulate(seconds: Float) {
        repeat((seconds * DexterityBoard.PHYSICS_HZ).toInt()) { step(STEP); log.step++ }
    }

    // ── Level layouts ────────────────────────────────────────────────────────

    /** Grid of spots a ball's centre can be, with a little clearance, flood-filled from a start. */
    private class Reach(val level: Level) {
        val n = ((SIZE - 2 * (LIP + BALL_RADIUS)) / G).toInt() + 1
        val free = BooleanArray(n * n)
        val seen = BooleanArray(n * n)

        init {
            for (j in 0 until n) for (i in 0 until n) free[j * n + i] = isFree(pos(i), pos(j))
        }

        fun pos(i: Int) = LIP + BALL_RADIUS + i * G
        fun index(v: Float) = ((v - LIP - BALL_RADIUS) / G + 0.5f).toInt().coerceIn(0, n - 1)

        fun isFree(x: Float, y: Float): Boolean {
            val c = BALL_RADIUS + 2f
            for (w in level.walls) {
                val dx = x - x.coerceIn(w.left, w.right)
                val dy = y - y.coerceIn(w.top, w.bottom)
                if (sqrt(dx * dx + dy * dy) < c) return false
            }
            for (p in level.posts) if (dist(x, y, p.x, p.y) < p.radius + c) return false
            for (t in level.traps) if (dist(x, y, t.x, t.y) < TRAP_RADIUS + 2f) return false
            return true
        }

        fun flood(x: Float, y: Float) {
            val start = index(y) * n + index(x)
            check(free[start]) { "${level.name}: start ($x, $y) is blocked" }
            val queue = ArrayDeque<Int>()
            queue += start
            seen[start] = true
            while (queue.isNotEmpty()) {
                val k = queue.removeFirst()
                val i = k % n
                val j = k / n
                for ((di, dj) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                    val a = i + di
                    val b = j + dj
                    if (a !in 0 until n || b !in 0 until n) continue
                    val m = b * n + a
                    if (free[m] && !seen[m]) { seen[m] = true; queue += m }
                }
            }
        }

        fun reached(x: Float, y: Float) = seen[index(y) * n + index(x)]

        companion object { const val G = 4f }
    }

    private fun starts(level: Level, seed: Int): FloatArray {
        val b = board(level, seed)
        return FloatArray(b.balls.size * 2) { i -> b.balls[i / 2].let { if (i % 2 == 0) it.x else it.y } }
    }

    @Test
    fun thereAreTenLevelsAndTheClassicBoardIsSecond() {
        assertEquals(10, Levels.ALL.size)
        assertEquals(Levels.CLASSIC, Levels.ALL[1])
        assertEquals(Levels.ALL.size, Levels.ALL.map { it.name }.toSet().size, "names are unique")
        assertTrue(Levels.ALL.count { it.walls.size > 8 } >= 2, "at least two mazes")
        assertTrue(Levels.ALL.count { it.posts.isNotEmpty() || it.traps.isNotEmpty() } >= 3, "obstacle levels")
    }

    /** A season of daily boards, checked like the hand-made levels. */
    private val dailies = (Days.FIRST until Days.FIRST + 120).map { DailyBoards.level(it) }

    @Test
    fun everyDimpleIsReachableFromEveryStart() {
        for (level in Levels.ALL + HoleMazes.ALL + dailies) {
            for (seed in 1..(if (level.starts != null) 1 else if (level in dailies) 4 else 20)) {
                val s = starts(level, seed)
                for (bi in 0 until level.ballCount) {
                    val reach = Reach(level)
                    reach.flood(s[2 * bi], s[2 * bi + 1])
                    for (h in level.holes) {
                        assertTrue(reach.reached(h.x, h.y), "${level.name}: ball $bi (seed $seed) can't reach dimple at (${h.x}, ${h.y})")
                    }
                }
            }
        }
    }

    @Test
    fun dimplesAndStartsStandClearOfObstacles() {
        for (level in Levels.ALL + HoleMazes.ALL + dailies) {
            val b = board(level)
            for (h in level.holes) {
                assertTrue(b.isClearOfObstacles(h.x, h.y), "${level.name}: dimple (${h.x}, ${h.y}) too close to an obstacle")
            }
            for (seed in 1..(if (level in dailies) 4 else 20)) {
                val bb = board(level, seed)
                for (ball in bb.balls) {
                    assertTrue(Reach(level).isFree(ball.x, ball.y), "${level.name}: ball starts in an obstacle (seed $seed)")
                    assertTrue(ball.x in LIP + BALL_RADIUS..SIZE - LIP - BALL_RADIUS)
                    assertTrue(ball.y in LIP + BALL_RADIUS..SIZE - LIP - BALL_RADIUS)
                }
                for (i in bb.balls.indices) for (j in i + 1 until bb.balls.size) {
                    val a = bb.balls[i]
                    val c = bb.balls[j]
                    assertTrue(dist(a.x, a.y, c.x, c.y) >= BALL_RADIUS * 2f, "${level.name}: balls $i and $j overlap at start")
                }
                if (level.starts != null) break
            }
        }
    }

    @Test
    fun dailyBoardsAreTheSameForEveryoneAndVary() {
        val a = DailyBoards.level(Days.FIRST + 3)
        val b = DailyBoards.level(Days.FIRST + 3)
        assertEquals(a.name, b.name)
        assertEquals(a.holes.map { it.x to it.y }, b.holes.map { it.x to it.y })
        assertTrue(dailies.map { it.name }.toSet().size >= 5, "a mix of kinds")
        assertTrue(dailies.all { it.holes.isNotEmpty() })
        assertTrue(dailies.count { it.guide != null } in 30..50, "every third day a maze")
    }

    @Test
    fun starTargetsRiseWithTheLevels() {
        val all = BallPuzzleLevels.ALL.map { BallTargets.of(it) }
        for (t in all) assertTrue(t.three >= 3f && t.two > t.three)
        assertTrue(all.last().three > all.first().three)
        for ((l, t) in BallPuzzleLevels.ALL.zip(all)) println("TARGET ${l.name}: ${t.three} / ${t.two}")
    }

    @Test
    fun holeMazesFollowTheirPathAndGetHarder() {
        val all = HoleMazes.ALL
        assertEquals(12, all.size)
        for (level in all) {
            val guide = level.guide!!
            assertEquals(1, level.ballCount)
            // The goal is at the end of the painted line, the ball at its start.
            assertEquals(guide[guide.size - 2], level.holes[0].x)
            assertEquals(guide[0], level.starts!![0])
            assertTrue(level.traps.size >= 4, "${level.name} has holes: ${level.traps.size}")
            // Every checkpoint is reachable from the start, and the goal from every checkpoint.
            val cp = level.checkpoints ?: FloatArray(0)
            for (k in 0 until cp.size / 2) {
                val r = Reach(level)
                r.flood(cp[2 * k], cp[2 * k + 1])
                assertTrue(r.reached(level.holes[0].x, level.holes[0].y), "${level.name}: goal from checkpoint $k")
                assertTrue(HoleMazes.distToPath(cp[2 * k], cp[2 * k + 1], guide) < 1f, "${level.name}: checkpoint on the line")
            }
        }
        // More holes as the levels go on: the last four average far more than the first four.
        val early = all.take(4).map { it.traps.size }.average()
        val late = all.takeLast(4).map { it.traps.size }.average()
        assertTrue(late > early * 2, "holes: early $early, late $late")
        // A checkpoint on every turn, none elsewhere.
        for (level in all + dailies.filter { it.guide != null }) {
            val g = level.guide!!
            val turns = g.copyOfRange(2, g.size - 2)
            assertEquals(turns.toList(), (level.checkpoints ?: FloatArray(0)).toList(), "${level.name}: a flag at every turn")
        }
    }

    @Test
    fun checkpointsCountOnlyInOrderAndOpenTheGoal() {
        val level = HoleMazes.ALL.first { (it.checkpoints?.size ?: 0) >= 4 }
        val cp = level.checkpoints!!
        val b = board(level)
        val ball = b.balls[0]
        tilt.set(0f)
        fun putAt(x: Float, y: Float) { ball.x = x; ball.y = y; ball.vx = 0f; ball.vy = 0f; b.step(STEP) }
        // A short cut to the second flag doesn't count, and leaves the first red.
        putAt(cp[2], cp[3])
        assertFalse(b.checkpointReached[1])
        assertEquals(0, b.nextCheckpoint)
        // The goal is shut: a ball resting on it isn't seated.
        val goal = level.holes[0]
        assertFalse(b.goalOpen)
        putAt(goal.x, goal.y)
        repeat(240) { b.step(STEP) }
        assertEquals(0, b.seatedCount, "goal shut until every flag is green")
        // In order, each one turns green and becomes the restart.
        for (k in 0 until cp.size / 2) {
            putAt(cp[2 * k], cp[2 * k + 1])
            assertTrue(b.checkpointReached[k], "flag $k")
            assertEquals(cp[2 * k], ball.startX)
        }
        assertTrue(b.goalOpen)
        putAt(goal.x, goal.y)
        repeat(240) { b.step(STEP) }
        assertEquals(1, b.seatedCount, "goal open once every flag is green")
        // Starting over turns them all red again.
        b.restart()
        assertFalse(b.goalOpen)
        assertTrue(b.checkpointReached.none { it })
    }

    @Test
    fun rollingOverACheckpointMovesTheRestartThere() {
        val level = HoleMazes.ALL.first { it.checkpoints != null }
        val b = board(level)
        val cp = level.checkpoints!!
        b.balls[0].let { it.x = cp[0]; it.y = cp[1] }
        tilt.set(0f)
        b.step(STEP)
        assertEquals(cp[0], b.balls[0].startX)
        assertEquals(cp[1], b.balls[0].startY)
        assertTrue(b.checkpointReached[0])
        assertEquals(1, log.of("checkpoint").size)
    }

    @Test
    fun mazeTextBuildsWallsOnTheGrid() {
        val maze = Levels.ALL.first { it.name == "Labyrinth" }
        assertEquals(1, maze.ballCount)
        for (w in maze.walls) {
            val horizontal = w.right - w.left > w.bottom - w.top
            val line = if (horizontal) (w.top + w.bottom) / 2 else (w.left + w.right) / 2
            assertEquals(0f, line % 160f, "wall on a grid line")
            assertTrue(line > 0f && line < SIZE, "outer border is the frame, not a wall")
        }
    }

    @Test
    fun loadSwitchesLevelAndBallCount() {
        val b = board(Levels.CLASSIC)
        assertEquals(5, b.balls.size)
        b.load(Levels.ALL[0])
        assertEquals(3, b.balls.size)
        assertEquals(3, b.holes.size)
        assertEquals(0, b.seatedCount)
        assertFalse(b.isSolved)
    }

    // ── Obstacle physics ─────────────────────────────────────────────────────

    private val divide = Levels.ALL.first { it.name == "The Divide" }

    @Test
    fun aFastBallNeverPassesThroughAWall() {
        val b = board(divide)
        // Full 90° tilt toward the divider, from far away: as fast as anything gets.
        b.placeBalls(floatArrayOf(40f, 200f, 40f, 760f, 900f, 120f, 900f, 840f))
        tilt.set(90f, 0f)
        var maxX = 0f
        repeat(2 * 240) {
            b.step(STEP)
            maxX = maxOf(maxX, b.balls[0].x)
        }
        assertTrue(maxX <= 472f - BALL_RADIUS + 0.01f, "ball 0 crossed the wall: x = $maxX")
        assertTrue(b.balls.all { abs(it.vx) <= DexterityBoard.MAX_SPEED && abs(it.vy) <= DexterityBoard.MAX_SPEED })
        assertTrue(log.of("wall").isNotEmpty())
    }

    @Test
    fun aBallRollsThroughAGap() {
        val b = board(divide)
        b.placeBalls(floatArrayOf(300f, 480f, 40f, 860f, 900f, 120f, 900f, 860f))
        tilt.set(6f, 0f)
        b.simulate(1.5f)
        assertTrue(b.balls[0].x > 520f, "ball went through the gap: x = ${b.balls[0].x}")
    }

    @Test
    fun ballSlidesAlongAWallAndRoundItsEnd() {
        val b = board(divide)
        // Pressed against the upper wall, tilted down and toward it: slides down to the gap and through.
        b.placeBalls(floatArrayOf(400f, 150f, 40f, 860f, 900f, 120f, 900f, 860f))
        tilt.set(8f, 30f)
        b.simulate(2f)
        assertTrue(b.balls[0].x > 488f + BALL_RADIUS, "ball rounded the wall end")
    }

    @Test
    fun aPostStopsABallAndABumperKicksIt() {
        val pegs = Level("posts", listOf(HoleSpec(900f, 900f, Depth.DEEP)), posts = listOf(Post(480f, 480f)))
        val b = board(pegs)
        b.placeBalls(floatArrayOf(300f, 480f))
        tilt.set(5f, 0f)
        b.simulate(1f)
        assertTrue(b.balls[0].x <= 480f - 18f - BALL_RADIUS + 0.5f, "rests against the post")
        assertTrue(log.of("post").isNotEmpty())

        val bump = Level("bump", listOf(HoleSpec(900f, 900f, Depth.DEEP)), posts = listOf(Post(480f, 480f, 30f, bumper = true)))
        val c = board(bump)
        c.placeBalls(floatArrayOf(380f, 480f))
        tilt.set(0f)
        c.balls[0].let { it.vx = 300f }
        c.step(STEP)
        repeat(60) { c.step(STEP) }
        assertTrue(c.balls[0].vx < -250f * 0.9f, "bumper sent it back fast: vx = ${c.balls[0].vx}")
        assertTrue(log.of("bumper").isNotEmpty())
    }

    @Test
    fun aTrapSwallowsABallAndItComesBackAtItsStart() {
        val level = Level(
            "trap",
            listOf(HoleSpec(860f, 860f, Depth.DEEP)),
            traps = listOf(Trap(480f, 200f)),
            starts = floatArrayOf(200f, 200f),
        )
        val b = board(level)
        tilt.set(4f, 0f)
        var steps = 0
        while (!b.balls[0].isFalling && steps < 3 * 240) { b.step(STEP); steps++ }
        assertTrue(b.balls[0].isFalling, "ball dropped through the trap")
        assertEquals(1, log.of("trapped").size)
        tilt.set(0f)
        b.simulate(0.5f)
        assertFalse(b.balls[0].isFalling)
        assertEquals(200f, b.balls[0].x)
        assertEquals(200f, b.balls[0].y)
    }

    @Test
    fun aTrappedBallWaitsWhileItsStartIsTaken() {
        val level = Level(
            "trap",
            listOf(HoleSpec(860f, 860f, Depth.DEEP), HoleSpec(860f, 100f, Depth.DEEP)),
            traps = listOf(Trap(480f, 480f)),
            starts = floatArrayOf(200f, 480f, 200f, 800f),
        )
        val b = board(level)
        b.placeBalls(floatArrayOf(480f, 480f, 200f, 480f)) // ball 0 on the trap, ball 1 on its start
        b.balls[0].let { it.startX = 200f; it.startY = 480f }
        tilt.set(0f)
        b.simulate(1f)
        assertTrue(b.balls[0].isFalling, "still waiting for room")
        b.balls[1].x = 600f
        b.simulate(0.1f)
        assertFalse(b.balls[0].isFalling)
        assertEquals(200f, b.balls[0].x)
    }
    companion object {
        fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float {
            val dx = ax - bx
            val dy = ay - by
            return sqrt(dx * dx + dy * dy)
        }
    }
}
