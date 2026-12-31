package com.akshayashokcode.pockettoys.engine.ringtoss

import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.HEIGHT
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.STEP
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * A simulated player with only what a real one has: two buttons, and tipping the phone up
 * to [maxTilt] degrees. A few times a second it imagines [tries] things it could do, on a
 * copy of the tank whose water flutters differently, and does the best of them. Fewer
 * tries make a clumsier player.
 */
class RingPlayer(private val level: RingLevel, seed: Int, private val tries: Int = System.getenv("RING_TRIES")?.toInt() ?: 12, private val maxTilt: Float = 40f) {
    private val random = Random(seed)
    var knocks = 0; private set
    private val events = object : RingEvents {
        override fun bounced(strength: Float) { knocks++ }
        override fun batted(strength: Float) { knocks++ }
        override fun spatOut() { knocks++ }
    }
    val tank = RingTank(events, Random(seed), level)
    private val dream = RingTank(random = Random(seed + 1), level = level)
    private var tilt = 0f

    private class Move(val left: Float, val right: Float, val tilt: Float)

    /** Seconds to solve, or null if it isn't solved within [limit]. */
    fun solve(limit: Float = 180f): Float? {
        var best = 0
        var since = 0f
        while (tank.elapsed < limit && !tank.isSolved) {
            if (tank.scored > best) { best = tank.scored; since = tank.elapsed }
            // Getting nowhere: shake it all up, rings already home included, as anyone would.
            if (tank.elapsed - since > PATIENCE) {
                repeat(3) { play(tank, Move(0.45f, 0.45f, 0f), tilt, 0.6f) }
                best = 0; since = tank.elapsed; tilt = 0f
            }
            val mine = List(tries) {
                val press = 0.1f + 0.4f * random.nextFloat()
                val which = random.nextFloat()
                Move(
                    if (which < 0.45f) press else 0f,
                    if (which > 0.3f && which < 0.75f) press else 0f,
                    if (random.nextFloat() < 0.3f) (random.nextFloat() - 0.5f) * 2f * maxTilt
                    else (tilt + (random.nextFloat() - 0.5f) * 40f).coerceIn(-maxTilt, maxTilt),
                )
            } + Move(0f, 0f, 0f) + Move(0f, 0f, tilt)
            // All home: hands off until the water is still.
            val move = if (tank.scored == tank.rings.size) Move(0f, 0f, 0f) else mine.maxBy { m ->
                dream.copyFrom(tank)
                play(dream, m, tilt, 2.2f, STEP * 2) // a rough guess is enough
                worth(dream) - 0.3f * (m.left + m.right)
            }
            play(tank, move, tilt, 0.5f)
            tilt = move.tilt
        }
        return if (tank.isSolved) tank.elapsed else null
    }

    /** A move: tip the phone over a quarter of a second, press each button for a while. */
    private fun play(t: RingTank, m: Move, from: Float, seconds: Float, h: Float = STEP) {
        val n = (seconds / h).toInt()
        for (i in 0 until n) {
            val s = i * h
            t.setJet(0, s < m.left)
            t.setJet(1, s < m.right)
            val a = (from + (m.tilt - from) * (s / 0.25f).coerceAtMost(1f)) * 0.017453f
            t.setGravity(9.8f * sin(a), 9.8f * cos(a))
            t.step(h)
        }
    }

    /** How good a tank looks: rings home, then rings above and near a peg of theirs. */
    private fun worth(t: RingTank): Float {
        var sum = 0f
        for (r in t.rings) {
            val on = r.peg
            if (on >= 0) {
                val c = level.pegs[on].color
                sum += if (c < 0 || c == r.color) 10f else -3f
                continue
            }
            var best = 0f
            for (k in level.pegs.indices) {
                val c = level.pegs[k].color
                if (c >= 0 && c != r.color) continue
                // A ledge in between: it would land on that, not the peg.
                if (level.shelves.any { r.y < it.top && it.top < t.pegTip(k) && r.x > it.left - 60f && r.x < it.right + 60f && it.period <= 0f }) continue
                val above = t.pegTip(k) - r.y
                val near = 1f - abs(r.x - t.pegX(k)) / 1000f
                best = maxOf(best, if (above > 0f) 2f + 2f * near * near * near else 1f - (r.y - t.pegTip(k)) / HEIGHT)
            }
            // Down on the floor, being over a jet with no peg in between is a start.
            if (best < 2f) {
                var jet = 0f
                for (n in RingTank.NOZZLE_X) {
                    val blocked = level.pegs.indices.any { k -> (t.pegX(k) - r.x) * (t.pegX(k) - n) < 0f }
                    if (!blocked) jet = maxOf(jet, 1f - abs(r.x - n) / 900f)
                }
                best += jet
            }
            // Behind a wall, up by the pipe is what counts.
            if (level.portals.isNotEmpty() && r.x < level.startMaxX) {
                val p = level.portals[0]
                val d = kotlin.math.sqrt((r.x - p.ax) * (r.x - p.ax) + (r.y - p.ay) * (r.y - p.ay))
                best = 1.5f * (1f - d / 1400f)
            }
            sum += best
        }
        return sum
    }

    private companion object { const val PATIENCE = 20f }
}
