package com.akshayashokcode.pockettoys.engine.carrom

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Twelve carrom puzzles, from a lone coin by a pocket to clearing a full rack with the
 * queen. Later levels ask for more coins from fewer strikes and put blacks in the way.
 */
object CarromLevels {
    private fun w(x: Float, y: Float) = CoinSpec(Piece.WHITE, x, y)
    private fun b(x: Float, y: Float) = CoinSpec(Piece.BLACK, x, y)
    private fun q(x: Float = CarromBoard.CENTER, y: Float = CarromBoard.CENTER) = CoinSpec(Piece.QUEEN, x, y)

    /** Coins in a circle round ([cx], [cy]), colours from [pattern] ('w' or 'b'). */
    private fun ring(cx: Float, cy: Float, r: Float, pattern: String, start: Float = 0f): List<CoinSpec> =
        pattern.mapIndexed { k, c ->
            val a = start + 2f * PI.toFloat() * k / pattern.length
            val x = cx + r * cos(a)
            val y = cy + r * sin(a)
            if (c == 'w') w(x, y) else b(x, y)
        }

    /** The starting rack: queen in the middle, six round her, twelve round them, 9 white and 9 black. */
    private fun fullRack(): List<CoinSpec> {
        val c = CarromBoard.CENTER
        val gap = 2 * CarromBoard.COIN_R + 1.5f
        return listOf(q()) + ring(c, c, gap, "wbwbwb") +
            ring(c, c, 2 * gap, "bwbwbw") + ring(c, c, 1.732f * gap, "wbwbwb", PI.toFloat() / 6f)
    }

    val ALL: List<CarromLevel> = listOf(
        CarromLevel(
            "First Flick", listOf(w(130f, 130f), w(870f, 130f)), whites = 1, strikes = 3,
            hint = "slide the bar to place the striker. pull back on the board to aim, let go to flick",
        ),
        CarromLevel("Both Corners", listOf(w(130f, 130f), w(870f, 130f)), whites = 2, strikes = 4),
        CarromLevel("Full Break", fullRack(), whites = 4, strikes = 6, hint = "break the rack, then pick them off"),
        CarromLevel(
            "Three in a Row", listOf(w(300f, 330f), w(500f, 330f), w(700f, 330f)), whites = 3, strikes = 6,
            hint = "hit a coin off-centre to cut it toward a pocket",
        ),
        CarromLevel(
            "Mind the Blacks", listOf(w(160f, 160f), w(840f, 160f), w(500f, 300f), b(260f, 260f), b(740f, 260f), b(500f, 190f)),
            whites = 3, strikes = 6, hint = "potting a black is a foul: it costs a strike",
        ),
        CarromLevel(
            "Down the Sides", listOf(w(70f, 420f), w(930f, 420f), w(70f, 650f), w(930f, 650f), b(70f, 250f), b(930f, 250f)),
            whites = 3, strikes = 6, hint = "coins on the cushion run along it",
        ),
        CarromLevel(
            "Scattered", listOf(
                w(220f, 180f), w(780f, 240f), w(420f, 420f), w(640f, 560f), w(300f, 640f),
                b(320f, 260f), b(680f, 160f), b(540f, 360f), b(200f, 480f), b(760f, 460f),
            ),
            whites = 4, strikes = 7,
        ),
        CarromLevel(
            "Ring of Six", listOf(q()) + ring(CarromBoard.CENTER, CarromBoard.CENTER, 2 * CarromBoard.COIN_R + 1.5f, "wbwbwb"),
            whites = 3, strikes = 6,
        ),
        CarromLevel(
            "The Queen", listOf(q(), w(330f, 330f), w(670f, 330f), w(500f, 260f), w(200f, 560f), w(800f, 560f)), whites = 1, strikes = 7, queen = true,
            hint = "pot the red queen, then cover her: pot a white on the same strike or the next",
        ),
        CarromLevel("Big Clear", fullRack(), whites = 7, strikes = 10),
        CarromLevel("Queen's Court", fullRack(), whites = 4, strikes = 12, queen = true),
        CarromLevel("Champion", fullRack(), whites = 9, strikes = 14, queen = true, hint = "every white, and the queen"),
    )
}
