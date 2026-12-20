package com.akshayashokcode.pockettoys.engine.carrom

import com.akshayashokcode.pockettoys.engine.carrom.CarromBoard.Companion.BASE_MAX
import com.akshayashokcode.pockettoys.engine.carrom.CarromBoard.Companion.BASE_MIN
import com.akshayashokcode.pockettoys.engine.carrom.CarromBoard.Companion.POCKET_INSET
import com.akshayashokcode.pockettoys.engine.carrom.CarromBoard.Companion.SIZE
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CarromTest {
    private class Log : CarromEvents {
        val potted = ArrayList<Piece>()
        var fouls = 0
        var returned = 0
        var covered = 0
        override fun potted(piece: Piece) { potted += piece }
        override fun foul() { fouls++ }
        override fun queenReturned() { returned++ }
        override fun queenCovered() { covered++ }
    }

    private fun CarromBoard.settle() {
        var t = 0
        while (phase == CarromBoard.Phase.MOVING) { step(CarromBoard.STEP); check(++t < 240 * 30) }
    }

    /** Aims the striker from [sx] on the baseline straight through ([cx], [cy]). */
    private fun CarromBoard.shootAt(sx: Float, cx: Float, cy: Float, power: Float) {
        placeStriker(sx)
        assertTrue(strike(atan2(cy - y[0], cx - x[0]), power))
    }

    @Test
    fun aStraightHitPotsTheCoin() {
        // A coin on the line from the striker to the top-left pocket.
        val sx = 700f
        val sy = CarromBoard.BASELINE_Y
        val t = 0.75f
        val cx = sx + (POCKET_INSET - sx) * t
        val cy = sy + (POCKET_INSET - sy) * t
        val log = Log()
        val board = CarromBoard(log, CarromLevel("t", listOf(CoinSpec(Piece.WHITE, cx, cy)), whites = 1, strikes = 3))
        board.shootAt(sx, cx, cy, 0.45f)
        board.settle()
        assertEquals(listOf(Piece.WHITE), log.potted)
        assertEquals(CarromBoard.Phase.SOLVED, board.phase)
    }

    @Test
    fun frictionStopsEverythingAndStrikesRunOut() {
        val board = CarromBoard(level = CarromLevel("t", listOf(CoinSpec(Piece.WHITE, 500f, 500f)), whites = 1, strikes = 1))
        board.placeStriker(300f)
        board.strike(-PI.toFloat() / 2f, 0.2f)
        board.settle()
        assertEquals(CarromBoard.Phase.FAILED, board.phase)
        assertEquals(0, board.strikesLeft)
    }

    @Test
    fun pottingABlackIsAFoul() {
        val sx = 500f
        val sy = CarromBoard.BASELINE_Y
        val cx = sx + (POCKET_INSET - sx) * 0.8f
        val cy = sy + (POCKET_INSET - sy) * 0.8f
        val log = Log()
        val board = CarromBoard(
            log,
            CarromLevel("t", listOf(CoinSpec(Piece.BLACK, cx, cy), CoinSpec(Piece.WHITE, 900f, 500f)), whites = 1, strikes = 5),
        )
        board.shootAt(sx, cx, cy, 0.7f)
        board.settle()
        assertEquals(1, log.fouls)
        assertEquals(3, board.strikesLeft, "the strike and the foul")
    }

    @Test
    fun anUncoveredQueenGoesBackToTheCentre() {
        val sx = 500f
        val sy = CarromBoard.BASELINE_Y
        val cx = sx + (POCKET_INSET - sx) * 0.8f
        val cy = sy + (POCKET_INSET - sy) * 0.8f
        val log = Log()
        val level = CarromLevel("t", listOf(CoinSpec(Piece.QUEEN, cx, cy), CoinSpec(Piece.WHITE, 900f, 300f)), whites = 1, strikes = 5, queen = true)
        val board = CarromBoard(log, level)
        board.shootAt(sx, cx, cy, 0.7f)
        board.settle()
        assertTrue(board.queenDue)
        // Miss everything.
        board.placeStriker(BASE_MIN)
        board.strike(-PI.toFloat() * 0.75f, 0.15f)
        board.settle()
        assertFalse(board.queenDue)
        assertEquals(1, log.returned)
        assertTrue(board.onBoard[1], "queen is back")
        val dx = board.x[1] - CarromBoard.CENTER
        val dy = board.y[1] - CarromBoard.CENTER
        assertTrue(sqrt(dx * dx + dy * dy) < 50f)
    }

    @Test
    fun theStartingRackDoesNotOverlap() {
        for (level in CarromLevels.ALL) {
            val c = level.coins
            for (i in c.indices) for (j in i + 1 until c.size) {
                val dx = c[i].x - c[j].x
                val dy = c[i].y - c[j].y
                assertTrue(sqrt(dx * dx + dy * dy) >= 2 * CarromBoard.COIN_R, "${level.name}: coins $i and $j overlap")
            }
            assertTrue(c.count { it.piece == Piece.WHITE } >= level.whites, level.name)
            if (level.queen) assertTrue(c.any { it.piece == Piece.QUEEN }, level.name)
        }
    }

    /** Value of a board after a shot, for the bots. */
    private fun score(b: CarromBoard, before: CarromBoard): Float {
        var s = 0f
        s += 10f * (b.whitesPotted - before.whitesPotted)
        if (b.queenCovered && !before.queenCovered) s += 12f
        if (b.queenDue) s += 8f
        val fouled = before.strikesLeft - b.strikesLeft - 1
        s -= 14f * fouled
        if (b.phase == CarromBoard.Phase.SOLVED) s += 1000f
        // On queen levels, keep a white to cover her with.
        if (b.level.queen && !b.queenCovered) {
            var whitesLeft = 0
            for (i in 1 until b.count) if (b.onBoard[i] && b.piece[i] == Piece.WHITE) whitesLeft++
            if (whitesLeft == 0) s -= 60f
        }
        // Whites near pockets are worth a little.
        for (i in 1 until b.count) {
            if (!b.onBoard[i] || b.piece[i] != Piece.WHITE) continue
            val dx = minOf(b.x[i], SIZE - b.x[i])
            val dy = minOf(b.y[i], SIZE - b.y[i])
            s -= sqrt(dx * dx + dy * dy) / 600f
        }
        return s
    }

    /** A bot that tries [tries] random shots ahead on a copy and plays the best. */
    private fun play(level: CarromLevel, seed: Int, tries: Int): Boolean {
        val random = Random(seed)
        val board = CarromBoard(level = level).apply { live = false }
        val scratch = CarromBoard(level = level).apply { live = false }
        val ahead = CarromBoard(level = level).apply { live = false }
        /** Can some shot from [from] pot a white? */
        fun canCover(from: CarromBoard): Boolean {
            repeat(25) {
                ahead.copyFrom(from)
                ahead.placeStriker(BASE_MIN + random.nextFloat() * (BASE_MAX - BASE_MIN))
                if (!ahead.strike(-PI.toFloat() * (0.08f + random.nextFloat() * 0.84f), 0.25f + random.nextFloat() * 0.75f)) return@repeat
                ahead.runToRest()
                if (ahead.whitesPotted > from.whitesPotted && ahead.strikesLeft == from.strikesLeft - 1) return true
            }
            return false
        }
        while (board.phase == CarromBoard.Phase.AIM) {
            var bestScore = -1e9f
            var bx = 0f
            var ba = 0f
            var bp = 0f
            repeat(tries) {
                val sx = BASE_MIN + random.nextFloat() * (BASE_MAX - BASE_MIN)
                // Mostly up the board; sometimes any way.
                val a = if (random.nextFloat() < 0.85f) -PI.toFloat() * (0.08f + random.nextFloat() * 0.84f) else random.nextFloat() * 2f * PI.toFloat()
                val p = 0.25f + random.nextFloat() * 0.75f
                scratch.copyFrom(board)
                scratch.placeStriker(sx)
                if (!scratch.strike(a, p)) return@repeat
                scratch.runToRest()
                var s = score(scratch, board)
                // Pot the queen only with a cover shot to follow.
                if (scratch.queenDue && scratch.phase == CarromBoard.Phase.AIM) s += if (canCover(scratch)) 10f else -12f
                if (s > bestScore) { bestScore = s; bx = sx; ba = a; bp = p }
            }
            board.placeStriker(bx)
            if (!board.strike(ba, bp)) {
                board.placeStriker(BASE_MIN + random.nextFloat() * (BASE_MAX - BASE_MIN))
                continue
            }
            board.runToRest(30f)
        }
        return board.phase == CarromBoard.Phase.SOLVED
    }

    @Test
    fun levelsGetHarder() {
        val strong = CarromLevels.ALL.map { l -> (0 until 6).count { play(l, it * 7 + 1, 60) } / 6f }
        val weak = CarromLevels.ALL.map { l -> (0 until 16).count { play(l, it * 11 + 3, 5) } / 16f }
        for ((i, l) in CarromLevels.ALL.withIndex()) println("${l.name}: careful ${strong[i]}, careless ${weak[i]}")
        for ((i, l) in CarromLevels.ALL.withIndex()) assertTrue(strong[i] >= 0.5f, "${l.name}: a careful player wins only ${strong[i]}")
        val d = CarromLevels.ALL.indices.map { (1f - weak[it]) + 0.5f * (1f - strong[it]) }
        for (i in 1 until d.size) {
            assertTrue(d[i] >= d[i - 1] - 0.13f, "${CarromLevels.ALL[i].name} (${d[i]}) is easier than ${CarromLevels.ALL[i - 1].name} (${d[i - 1]})")
        }
    }
}
