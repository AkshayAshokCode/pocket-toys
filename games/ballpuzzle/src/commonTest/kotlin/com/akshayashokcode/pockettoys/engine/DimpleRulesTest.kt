package com.akshayashokcode.pockettoys.engine

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DimpleRulesTest {
    private val tilt = FixedTilt()
    private val log = EventLog()
    private val board = DexterityBoard(Tuning(), tilt, log, Random(1))

    /** Puts every ball on its own dimple's centre and lets them settle. */
    private fun seatAll() {
        board.placeBalls(FloatArray(10) { i -> board.holes[i / 2].let { if (i % 2 == 0) it.x else it.y } })
        tilt.set(0f)
        repeat(10) { board.step(DexterityBoard.STEP) }
        assertEquals(5, board.seatedCount)
    }

    private fun simulate(seconds: Float) {
        repeat((seconds * DexterityBoard.PHYSICS_HZ).toInt()) { board.step(DexterityBoard.STEP) }
    }

    private fun seatedDepths() = board.balls.filter { it.isSeated }.map { board.holes[it.hole].depth }.sorted()

    @Test
    fun restingBallStaysPutOnALevelBoard() {
        board.placeBalls(floatArrayOf(100f, 100f, 860f, 100f, 100f, 860f, 860f, 860f, 480f, 860f))
        tilt.set(0f)
        simulate(2f)
        assertEquals(100f, board.balls[0].x)
        assertEquals(100f, board.balls[0].y)
    }

    @Test
    fun staticFrictionHoldsBelowItsTilt() {
        // sin(0.5°) · rolling accel · gain ≈ 214 px/s², under the 220 px/s² friction.
        board.placeBalls(floatArrayOf(100f, 100f, 860f, 100f, 100f, 860f, 860f, 860f, 480f, 860f))
        tilt.set(0.5f)
        simulate(1f)
        assertEquals(100f, board.balls[0].x)
        tilt.set(1f)
        simulate(0.5f)
        assertTrue(board.balls[0].x > 110f, "1° should beat friction")
    }

    @Test
    fun eachDepthHoldsUntilItsReleaseAngle() {
        seatAll()
        tilt.set(4.9f, 45f); simulate(0.5f)
        assertEquals(5, board.seatedCount, "4.9° holds everything")
        tilt.set(5.1f, 45f); board.step(DexterityBoard.STEP)
        assertFalse(Depth.SHALLOW in seatedDepths(), "shallow lets go past 5°")
        assertTrue(Depth.MEDIUM in seatedDepths())

        seatAll()
        tilt.set(9.1f, 45f); board.step(DexterityBoard.STEP)
        assertEquals(listOf(Depth.DEEP), seatedDepths(), "only deep holds past 9°")

        seatAll()
        tilt.set(15.1f, 45f); board.step(DexterityBoard.STEP)
        assertEquals(emptyList(), seatedDepths(), "nothing holds past 15°")
    }

    @Test
    fun releasedBallRollsDownhill() {
        seatAll()
        tilt.set(20f, 0f)
        board.step(DexterityBoard.STEP)
        assertTrue(board.balls.all { it.vx > 100f && it.vy == 0f })
    }

    @Test
    fun joltPopsBallsByDepth() {
        seatAll()
        tilt.jolt = 6f; board.step(DexterityBoard.STEP)
        assertEquals(listOf(Depth.MEDIUM, Depth.MEDIUM, Depth.DEEP), seatedDepths())
        tilt.jolt = 10f; board.step(DexterityBoard.STEP)
        assertEquals(listOf(Depth.DEEP), seatedDepths())
        tilt.jolt = 14.5f; board.step(DexterityBoard.STEP)
        assertEquals(emptyList(), seatedDepths())
    }

    @Test
    fun gripScaleMovesEveryLimit() {
        board.tuning.gripScale = 2f
        seatAll()
        tilt.set(9f, 45f); tilt.jolt = 9f; simulate(0.2f)
        assertEquals(5, board.seatedCount)
    }

    @Test
    fun warnsNearTheLimitAndFasterCloser() {
        seatAll()
        tilt.set(4f, 90f) // 80 % of shallow's 5°: warn = (0.8 - 0.7) / 0.3
        repeat(240) { board.advance(DexterityBoard.STEP) }
        val slow = log.warnings.size
        assertTrue(slow > 0)
        assertEquals(1f / 3f, log.warnings.last(), 0.001f)
        log.warnings.clear()
        tilt.set(4.9f, 90f)
        repeat(240) { board.advance(DexterityBoard.STEP) }
        assertTrue(log.warnings.size > slow, "closer to the limit warns more often")
        assertEquals(5, board.seatedCount)
    }

    @Test
    fun seatedBallLeansDownhill() {
        seatAll()
        tilt.set(4f, 0f)
        simulate(0.5f)
        val b = board.balls.first { it.isSeated && board.holes[it.hole].depth == Depth.DEEP }
        val hole = board.holes[b.hole]
        // lean = (4/15)² · 26 · 0.32 ≈ 0.59 px to the right
        assertEquals(hole.x + 0.59f, b.x, 0.05f)
        assertEquals(hole.y, b.y, 0.01f)
    }

    @Test
    fun solvedAfterHoldingAllForHalfASecond() {
        seatAll()
        simulate(0.45f)
        assertFalse(board.isSolved)
        simulate(0.1f)
        assertTrue(board.isSolved)
        assertEquals(1, log.of("solved").size)
        val t = board.elapsed
        simulate(1f)
        assertEquals(t, board.elapsed, "clock stops once solved")
    }

    @Test
    fun restartScattersBallsAwayFromDimplesAndEachOther() {
        repeat(50) {
            board.restart()
            assertEquals(0, board.seatedCount)
            for (b in board.balls) {
                for (h in board.holes) assertTrue(dist(b.x, b.y, h.x, h.y) >= 34f + 26f * 2.5f)
                for (o in board.balls) if (o !== b) assertTrue(dist(b.x, b.y, o.x, o.y) >= 26f * 3f)
            }
        }
    }

    @Test
    fun ballsStayInsideTheFrame() {
        board.restart()
        for (dir in listOf(0f, 90f, 180f, 270f, 45f)) {
            tilt.set(30f, dir)
            simulate(1f)
            for (b in board.balls) {
                // Lip + radius = 31 px; ball pushes run after the wall clamp, as in Godot,
                // so allow a pixel or two of overlap.
                assertTrue(b.x in 29f..931f && b.y in 29f..931f, "ball at ${b.x}, ${b.y}")
            }
        }
    }

    @Test
    fun advanceRunsFixedStepsAndCapsLongFrames() {
        board.restart()
        board.advance(1f / 60f)
        val first = board.elapsed
        assertTrue(first in 3f / 240f - 1e-5f..4f / 240f + 1e-5f, "a 60 Hz frame is 4 physics steps, give or take rounding")
        board.advance(5f) // a long hitch runs at most 0.1 s of physics
        assertEquals(first + 0.1f, board.elapsed, 0.005f)
    }

    private fun dist(ax: Float, ay: Float, bx: Float, by: Float) =
        kotlin.math.sqrt((ax - bx) * (ax - bx) + (ay - by) * (ay - by))
}
