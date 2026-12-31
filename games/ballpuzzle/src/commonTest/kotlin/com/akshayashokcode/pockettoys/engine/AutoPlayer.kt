package com.akshayashokcode.pockettoys.engine

import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.BALL_RADIUS
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.HOLE_RADIUS
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.LIP
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.SIZE
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.STEP
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.TRAP_RADIUS
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Plays a level by thinking half a second ahead: ten times a second it tries out pairs of
 * tilts on a copy of the board and takes the one that ends up nearest the goal. To prove a
 * level can be solved, and to compare how hard levels are.
 *
 * [delay] decisions late and [wobbleDeg] unsteady, it plays more like a person.
 */
internal class AutoPlayer(
    val level: Level,
    seed: Int,
    private val delay: Int = 0,
    private val wobbleDeg: Float = 0f,
    private val maxDeg: Float = 7f,
) {
    class Result(val solved: Boolean, val seconds: Float, val throwBacks: Int)

    private val random = Random(seed)
    private val tilt = FixedTilt()
    private val simTilt = FixedTilt()
    private val log = EventLog()
    private var throwBacks = 0
    val board = DexterityBoard(
        Tuning(), tilt,
        object : BoardEvents {
            override fun trapped() { throwBacks++ }
            override fun whirled() { throwBacks++ }
        },
        Random(seed), level,
    )
    private val sim = DexterityBoard(Tuning(), simTilt, random = Random(1), level = level)
    private val fields = HashMap<Int, FloatArray>()

    /** Every tilt applied, one per frame of [FRAME] steps: degrees, direction. For replays. */
    val tilts = ArrayList<Pair<Float, Float>>()

    fun play(limitSeconds: Float): Result {
        val queue = ArrayDeque<Pair<Float, Float>>()
        repeat(delay) { queue += 0f to 0f }
        while (!board.isSolved && board.clock < limitSeconds) {
            turn = random.nextFloat() * 45f
            ease = 0.45f + 0.55f * random.nextFloat()
            val pick = if (feint > 0) { feint--; feintTilt } else choose().also { watchProgress() }
            queue += deg(pick) to dir(pick)
            val (d, a) = queue.removeFirst()
            val deg = (d + (random.nextFloat() * 2f - 1f) * wobbleDeg).coerceAtLeast(0f)
            val dir = a + (random.nextFloat() * 2f - 1f) * wobbleDeg * 8f
            tilt.set(deg, dir)
            repeat(THINK / FRAME) {
                tilts += deg to dir
                repeat(FRAME) { board.step(STEP) }
            }
        }
        return Result(board.isSolved, board.elapsed, throwBacks)
    }

    // Action 0 is level; the rest are 8 directions at two strengths. Both shift a little
    // from one decision to the next, so it never gets stuck repeating itself.
    private var turn = 0f
    private var ease = 1f
    private fun deg(a: Int) = if (a == 0) 0f else if (a <= 8) maxDeg * 0.4f * ease else maxDeg * ease
    private fun dir(a: Int) = if (a == 0) 0f else ((a - 1) % 8) * 45f + turn

    // Going nowhere for a second and a half (a goalkeeper in the way, say), it backs off and comes again.
    private var nearest = Float.MAX_VALUE
    private var done = 0
    private var progressAt = 0f
    private var feint = 0
    private var feintTilt = 0

    private fun watchProgress() {
        val now = board.seatedCount + board.nextCheckpoint + board.doorOpenedAt.count { it >= 0f } - board.pinsStanding
        val b = board.balls.firstOrNull { !it.isSeated && !it.isAway } ?: return
        val d = targets.minOfOrNull { at(it, b.x, b.y) } ?: return
        if (now != done || d < nearest - 30f) { done = now; nearest = d; progressAt = board.clock }
        if (board.clock - progressAt < 1.5f) return
        nearest = Float.MAX_VALUE
        progressAt = board.clock
        feintTilt = 1 + random.nextInt(ACTIONS - 1)
        feint = 5 + random.nextInt(4)
    }

    private fun choose(): Int {
        prepareFields()
        var best = 0
        var bestCost = Float.MAX_VALUE
        for (a in 0 until ACTIONS) for (b in 0 until ACTIONS) {
            copyState(board, sim)
            simTilt.set(deg(a), dir(a))
            repeat(THINK * 2) { sim.step(STEP) }
            val soon = cost()
            simTilt.set(deg(b), dir(b))
            repeat(THINK * 3) { sim.step(STEP) }
            // Counting the halfway point too, or it would put off the last move for ever.
            val c = cost() + soon * 0.3f
            if (c < bestCost) { bestCost = c; best = a }
        }
        return best
    }

    /** Ball [i] of the real board heads for this: a dimple's index, or a spot on the way. */
    private val targets = ArrayList<FloatArray>()

    private fun prepareFields() {
        targets.clear()
        val cp = level.checkpoints
        val doors = level.obstacles.doors
        if (board.pinsStanding > 0) {
            for ((i, p) in level.obstacles.pins.withIndex()) if (board.pinDownAt[i] < 0f) targets += field(300 + i, p.x, p.y)
            return
        }
        if (cp != null && !board.goalOpen) {
            val k = board.nextCheckpoint
            targets += field(100 + k, cp[2 * k], cp[2 * k + 1])
            return
        }
        for ((i, h) in board.holes.withIndex()) {
            if (h.occupant < 0) targets += field(i, h.x, h.y)
        }
        // Can't get there yet: first a button we can get to.
        val b = board.balls.firstOrNull { !it.isSeated && !it.isAway } ?: return
        if (targets.isNotEmpty() && targets.all { at(it, b.x, b.y) >= FAR }) {
            for ((i, d) in doors.withIndex()) {
                if (board.doorOpenedAt[i] >= 0f) continue
                val f = field(200 + i, d.buttonX, d.buttonY)
                if (at(f, b.x, b.y) < FAR) { targets.clear(); targets += f; return }
            }
        }
    }

    private fun cost(): Float {
        var c = 0f
        var free = 0
        var nearest = Float.MAX_VALUE
        for (i in sim.balls.indices) {
            val b = sim.balls[i]
            if (b.isSeated) { c -= 3000f; continue }
            free++
            val v = sqrt(b.vx * b.vx + b.vy * b.vy)
            val one = if (b.isAway) 2500f else (targets.minOfOrNull { at(it, b.x, b.y) } ?: 0f).coerceAtMost(2400f) + 0.1f * v + crowding(b)
            nearest = minOf(nearest, one)
            c += one * 0.15f
        }
        if (free > 0) c += nearest * 0.85f
        // A checkpoint or door reached in the sim beats being near it.
        c -= 2500f * (sim.nextCheckpoint - board.nextCheckpoint)
        c -= 700f * (board.pinsStanding - sim.pinsStanding)
        for (k in sim.doorOpenedAt.indices) if (sim.doorOpenedAt[k] >= 0f && board.doorOpenedAt[k] < 0f) c -= 2500f
        return c
    }

    /** Keeps a little away from tornadoes. */
    private fun crowding(b: DexterityBoard.Ball): Float {
        var c = 0f
        for (t in level.obstacles.tornadoes) {
            val d = dist(b.x, b.y, t.x(sim.clock), t.y(sim.clock))
            if (d < t.reach) c += (t.reach - d) * 2f
        }
        return c
    }

    // ── Distance to a target, round whatever stands still ────────────────────

    private fun field(key: Int, x: Float, y: Float): FloatArray {
        var doors = 0
        for (k in board.doorOpenedAt.indices) if (board.doorOpenedAt[k] >= 0f) doors = doors or (1 shl k)
        return fields.getOrPut(key * 64 + doors) { flood(x, y) }
    }

    private fun flood(x: Float, y: Float): FloatArray {
        val out = FloatArray(N * N) { FAR }
        val free = BooleanArray(N * N) { isFree(pos(it % N), pos(it / N)) }
        // Bellman-Ford with a queue: small grid, few targets.
        val queue = ArrayDeque<Int>()
        fun relax(k: Int, d: Float) { if (free[k] && d < out[k] - 0.01f) { out[k] = d; queue += k } }
        for (k in 0 until N * N) if (dist(pos(k % N), pos(k / N), x, y) < HOLE_RADIUS * 0.6f) { free[k] = true; relax(k, dist(pos(k % N), pos(k / N), x, y)) }
        while (queue.isNotEmpty()) {
            val k = queue.removeFirst()
            val i = k % N
            val j = k / N
            for (dj in -1..1) for (di in -1..1) {
                if ((di == 0 && dj == 0) || i + di !in 0 until N || j + dj !in 0 until N) continue
                relax((j + dj) * N + i + di, out[k] + G * (if (di != 0 && dj != 0) 1.4142f else 1f))
            }
            for (p in level.obstacles.portals) {
                for (end in 0..1) {
                    val outX = if (end == 0) p.bx else p.ax
                    val outY = if (end == 0) p.by else p.ay
                    if (dist(pos(i), pos(j), outX, outY) > G) continue
                    val inX = if (end == 0) p.ax else p.bx
                    val inY = if (end == 0) p.ay else p.by
                    for (m in 0 until N * N) if (dist(pos(m % N), pos(m / N), inX, inY) < Portal.ENTER * 0.7f) relax(m, out[k] + G)
                }
            }
        }
        return out
    }

    private fun isFree(x: Float, y: Float): Boolean {
        fun wall(w: Wall) = dist(x, y, x.coerceIn(w.left, w.right), y.coerceIn(w.top, w.bottom)) < BALL_RADIUS + 1f
        if (level.walls.any(::wall)) return false
        for ((k, d) in level.obstacles.doors.withIndex()) if (board.doorOpenedAt[k] < 0f && wall(d.wall)) return false
        if (level.posts.any { dist(x, y, it.x, it.y) < it.radius + BALL_RADIUS + 1f }) return false
        if (level.traps.any { dist(x, y, it.x, it.y) < TRAP_RADIUS + 5f }) return false
        if (level.obstacles.pits.any { it.depth(x, y) > -8f }) return false
        if (level.obstacles.magnets.any { dist(x, y, it.x, it.y) < Magnet.RADIUS + BALL_RADIUS + 1f }) return false
        if (level.obstacles.spinners.any { dist(x, y, it.x, it.y) < Spinner.HUB + BALL_RADIUS + 1f }) return false
        return true
    }

    private fun at(f: FloatArray, x: Float, y: Float): Float {
        // The nearest free cell, so a ball touching a wall still knows the way.
        val i = index(x)
        val j = index(y)
        var best = FAR
        for (dj in -1..1) for (di in -1..1) {
            if (i + di !in 0 until N || j + dj !in 0 until N) continue
            val k = (j + dj) * N + i + di
            best = minOf(best, f[k] + dist(x, y, pos(i + di), pos(j + dj)))
        }
        return best
    }

    companion object {
        /** Steps between decisions, and between recorded tilts. */
        const val THINK = 24
        const val FRAME = 4
        private const val ACTIONS = 17
        private const val G = 10f
        private const val FAR = 1e6f
        private const val LO = LIP + BALL_RADIUS
        private val N = ((SIZE - 2 * LO) / G).toInt() + 1
        private fun pos(i: Int) = LO + i * G
        private fun index(v: Float) = ((v - LO) / G + 0.5f).toInt().coerceIn(0, N - 1)

        private fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float {
            val dx = ax - bx
            val dy = ay - by
            return sqrt(dx * dx + dy * dy)
        }

        private fun copyState(from: DexterityBoard, to: DexterityBoard) {
            for (i in from.balls.indices) {
                val a = from.balls[i]
                val b = to.balls[i]
                b.x = a.x; b.y = a.y; b.vx = a.vx; b.vy = a.vy
                b.isSeated = a.isSeated; b.hole = a.hole; b.warn = a.warn
                b.fall = a.fall; b.flight = a.flight; b.height = a.height
                b.overHole = a.overHole; b.ignoreHole = a.ignoreHole; b.ignoreT = a.ignoreT
                b.startX = a.startX; b.startY = a.startY; b.trapX = a.trapX; b.trapY = a.trapY
                b.inRiver = a.inRiver; b.portalLock = a.portalLock
            }
            for (i in from.holes.indices) to.holes[i].occupant = from.holes[i].occupant
            for (i in from.checkpointReached.indices) to.checkpointReached[i] = from.checkpointReached[i]
            for (i in from.doorOpenedAt.indices) to.doorOpenedAt[i] = from.doorOpenedAt[i]
            for (i in from.pinDownAt.indices) {
                to.pinDownAt[i] = from.pinDownAt[i]; to.pinFallX[i] = from.pinFallX[i]; to.pinFallY[i] = from.pinFallY[i]
                to.pinX[i] = from.pinX[i]; to.pinY[i] = from.pinY[i]; to.pinVX[i] = from.pinVX[i]; to.pinVY[i] = from.pinVY[i]
            }
            for (i in from.keeperY.indices) to.keeperY[i] = from.keeperY[i]
            to.pinsStanding = from.pinsStanding
            to.nextCheckpoint = from.nextCheckpoint
            to.seatedCount = from.seatedCount
            to.isSolved = from.isSolved
            to.clock = from.clock
        }
    }
}
