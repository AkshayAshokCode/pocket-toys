package com.akshayashokcode.pockettoys.engine.carrom

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** What a disc on the board is. The striker is always disc 0. */
enum class Piece { STRIKER, WHITE, BLACK, QUEEN }

class CoinSpec(val piece: Piece, val x: Float, val y: Float)

/**
 * One carrom puzzle: pot [whites] white coins within [strikes] strikes. Potting a black
 * or the striker is a foul and costs a strike. On [queen] levels the red queen must be
 * potted and covered: a white potted on the same strike or the next, or she goes back to
 * the centre.
 */
class CarromLevel(
    val name: String,
    val coins: List<CoinSpec>,
    val whites: Int,
    val strikes: Int,
    val queen: Boolean = false,
    val hint: String = "",
)

interface CarromEvents {
    fun struck(power: Float) {}
    fun clack(strength: Float) {}
    fun cushion(strength: Float) {}
    fun potted(piece: Piece) {}
    fun foul() {}
    fun queenCovered() {}
    fun queenReturned() {}
    /** After every strike, once everything has stopped. */
    fun status(whites: Int, of: Int, strikesLeft: Int, queenDue: Boolean, queenCovered: Boolean) {}
    fun solved(seconds: Float) {}
    fun failed() {}

    companion object {
        val None: CarromEvents = object : CarromEvents {}
    }
}

/**
 * A carrom board seen from above, 1000 × 1000 units, the player's baseline at the
 * bottom. Discs slide with constant friction, as on a powdered board, and bounce off each
 * other and the cushions. Fixed steps at 240 Hz; nothing allocates while playing.
 */
class CarromBoard(
    private val events: CarromEvents = CarromEvents.None,
    level: CarromLevel,
) {
    enum class Phase { AIM, MOVING, SOLVED, FAILED }

    var level: CarromLevel = level
        private set
    var phase = Phase.AIM
        private set

    // Disc 0 is the striker.
    var count = 0
        private set
    val x = FloatArray(MAX)
    val y = FloatArray(MAX)
    val vx = FloatArray(MAX)
    val vy = FloatArray(MAX)
    val piece = arrayOfNulls<Piece>(MAX)
    /** False once a disc is in a pocket. */
    val onBoard = BooleanArray(MAX)
    /** Seconds since each disc dropped into a pocket, for the drop animation; and which pocket. */
    val sinkTime = FloatArray(MAX)
    val sinkPocket = IntArray(MAX)

    var whitesPotted = 0
        private set
    var strikesLeft = 0
        private set
    /** The queen is down and needs covering this strike. */
    var queenDue = false
        private set
    var queenCovered = false
        private set
    var elapsed = 0f
        private set
    /** True while the striker sits on a coin: it can't be shot from there. */
    var strikerBlocked = false
        private set

    // This strike's tally.
    private var whitesNow = 0
    private var blacksNow = 0
    private var queenNow = false
    private var strikerNow = false
    private var accumulator = 0f
    private var restFor = 0f
    /** Where the striker was shot from: it goes back there for the next strike. */
    private var lastBaseX = CENTER
    /** When false, the board plays silently and keeps no time: used for look-ahead copies. */
    var live = true

    init {
        load(level)
    }

    fun load(level: CarromLevel) {
        this.level = level
        restart()
    }

    fun restart() {
        count = 1 + level.coins.size
        piece[0] = Piece.STRIKER
        for (i in level.coins.indices) {
            val c = level.coins[i]
            piece[i + 1] = c.piece
            x[i + 1] = c.x
            y[i + 1] = c.y
        }
        for (i in 0 until count) {
            vx[i] = 0f
            vy[i] = 0f
            onBoard[i] = true
            sinkTime[i] = 9f
        }
        x[0] = CENTER
        y[0] = BASELINE_Y
        whitesPotted = 0
        strikesLeft = level.strikes
        queenDue = false
        queenCovered = false
        elapsed = 0f
        accumulator = 0f
        phase = Phase.AIM
        lastBaseX = CENTER
        placeStriker(CENTER)
        report()
    }

    /** Copies everything from [o], for trying shots ahead. */
    fun copyFrom(o: CarromBoard) {
        level = o.level
        phase = o.phase
        count = o.count
        for (i in 0 until count) {
            x[i] = o.x[i]; y[i] = o.y[i]; vx[i] = o.vx[i]; vy[i] = o.vy[i]
            piece[i] = o.piece[i]; onBoard[i] = o.onBoard[i]; sinkTime[i] = o.sinkTime[i]
        }
        whitesPotted = o.whitesPotted
        strikesLeft = o.strikesLeft
        queenDue = o.queenDue
        queenCovered = o.queenCovered
        strikerBlocked = o.strikerBlocked
    }

    /** Slides the striker along the baseline. */
    fun placeStriker(atX: Float) {
        if (phase != Phase.AIM) return
        x[0] = atX.coerceIn(BASE_MIN, BASE_MAX)
        y[0] = BASELINE_Y
        onBoard[0] = true
        sinkTime[0] = 9f
        strikerBlocked = false
        for (i in 1 until count) {
            if (!onBoard[i]) continue
            val dx = x[i] - x[0]
            val dy = y[i] - y[0]
            val r = STRIKER_R + COIN_R
            if (dx * dx + dy * dy < r * r) strikerBlocked = true
        }
    }

    /** Flicks the striker at [angle] radians (0 = right, -π/2 = up the board) with [power] 0..1. */
    fun strike(angle: Float, power: Float): Boolean {
        if (phase != Phase.AIM || strikerBlocked || strikesLeft <= 0) return false
        val p = power.coerceIn(0f, 1f)
        val speed = MIN_SPEED + (MAX_SPEED - MIN_SPEED) * p
        vx[0] = cos(angle) * speed
        vy[0] = sin(angle) * speed
        lastBaseX = x[0]
        strikesLeft--
        whitesNow = 0
        blacksNow = 0
        queenNow = false
        strikerNow = false
        restFor = 0f
        phase = Phase.MOVING
        if (live) events.struck(p)
        return true
    }

    fun advance(dt: Float) {
        accumulator = (accumulator + dt).coerceAtMost(0.1f)
        while (accumulator >= STEP) {
            step(STEP)
            accumulator -= STEP
        }
    }

    fun step(dt: Float) {
        for (i in 0 until count) if (!onBoard[i]) sinkTime[i] += dt
        if (phase == Phase.SOLVED || phase == Phase.FAILED) return
        if (live) elapsed += dt
        if (phase != Phase.MOVING) return

        var moving = false
        for (i in 0 until count) {
            if (!onBoard[i]) continue
            val sp = sqrt(vx[i] * vx[i] + vy[i] * vy[i])
            if (sp > 0f) {
                val drop = FRICTION * dt
                if (sp <= drop) { vx[i] = 0f; vy[i] = 0f } else {
                    val k = (sp - drop) / sp
                    vx[i] *= k
                    vy[i] *= k
                    moving = true
                }
            }
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
        }
        collideDiscs()
        for (i in 0 until count) if (onBoard[i]) { cushions(i); pockets(i) }

        if (!moving) restFor += dt else restFor = 0f
        if (restFor > 0.15f) settle()
    }

    private fun radius(i: Int) = if (i == 0) STRIKER_R else COIN_R
    private fun mass(i: Int) = if (i == 0) STRIKER_MASS else 1f

    private fun collideDiscs() {
        for (i in 0 until count) {
            if (!onBoard[i]) continue
            for (j in i + 1 until count) {
                if (!onBoard[j]) continue
                val dx = x[j] - x[i]
                val dy = y[j] - y[i]
                val r = radius(i) + radius(j)
                if (abs(dx) >= r || abs(dy) >= r) continue
                val d2 = dx * dx + dy * dy
                if (d2 >= r * r || d2 < 1e-6f) continue
                val d = sqrt(d2)
                val nx = dx / d
                val ny = dy / d
                val mi = mass(i)
                val mj = mass(j)
                // Separate by inverse mass.
                val overlap = r - d
                val wi = mj / (mi + mj)
                val wj = mi / (mi + mj)
                x[i] -= nx * overlap * wi
                y[i] -= ny * overlap * wi
                x[j] += nx * overlap * wj
                y[j] += ny * overlap * wj
                val rel = (vx[j] - vx[i]) * nx + (vy[j] - vy[i]) * ny
                if (rel < 0f) {
                    val impulse = -(1f + DISC_BOUNCE) * rel / (1f / mi + 1f / mj)
                    vx[i] -= impulse / mi * nx
                    vy[i] -= impulse / mi * ny
                    vx[j] += impulse / mj * nx
                    vy[j] += impulse / mj * ny
                    if (live) events.clack((-rel / 1500f).coerceIn(0f, 1f))
                }
            }
        }
    }

    private fun cushions(i: Int) {
        val r = radius(i)
        var hit = 0f
        if (x[i] < r) { x[i] = r; if (vx[i] < 0f) { hit = -vx[i]; vx[i] = -vx[i] * CUSHION_BOUNCE } }
        if (x[i] > SIZE - r) { x[i] = SIZE - r; if (vx[i] > 0f) { hit = vx[i]; vx[i] = -vx[i] * CUSHION_BOUNCE } }
        if (y[i] < r) { y[i] = r; if (vy[i] < 0f) { hit = -vy[i]; vy[i] = -vy[i] * CUSHION_BOUNCE } }
        if (y[i] > SIZE - r) { y[i] = SIZE - r; if (vy[i] > 0f) { hit = vy[i]; vy[i] = -vy[i] * CUSHION_BOUNCE } }
        if (hit > 0f && live) events.cushion((hit / 1500f).coerceIn(0f, 1f))
    }

    private fun pockets(i: Int) {
        for (p in 0..3) {
            val px = if (p % 2 == 0) POCKET_INSET else SIZE - POCKET_INSET
            val py = if (p < 2) POCKET_INSET else SIZE - POCKET_INSET
            val dx = x[i] - px
            val dy = y[i] - py
            if (dx * dx + dy * dy < POCKET_R * POCKET_R) {
                onBoard[i] = false
                sinkTime[i] = 0f
                sinkPocket[i] = p
                x[i] = px
                y[i] = py
                vx[i] = 0f
                vy[i] = 0f
                when (piece[i]) {
                    Piece.STRIKER -> strikerNow = true
                    Piece.WHITE -> whitesNow++
                    Piece.BLACK -> blacksNow++
                    Piece.QUEEN -> queenNow = true
                    null -> {}
                }
                if (live) events.potted(piece[i]!!)
                return
            }
        }
    }

    /** Everything has stopped: apply this strike's results. */
    private fun settle() {
        whitesPotted += whitesNow
        if (strikerNow || blacksNow > 0) {
            strikesLeft = (strikesLeft - 1).coerceAtLeast(0)
            if (live) events.foul()
        }
        if (queenNow) {
            if (whitesNow > 0) cover() else queenDue = true
        } else if (queenDue) {
            if (whitesNow > 0) cover() else {
                queenDue = false
                returnQueen()
            }
        }
        val won = whitesPotted >= level.whites && (!level.queen || queenCovered)
        phase = when {
            won -> Phase.SOLVED
            strikesLeft <= 0 -> Phase.FAILED
            else -> Phase.AIM
        }
        if (phase == Phase.AIM) placeStriker(lastBaseX)
        report()
        if (live) {
            if (phase == Phase.SOLVED) events.solved(elapsed)
            if (phase == Phase.FAILED) events.failed()
        }
    }

    private fun cover() {
        queenDue = false
        queenCovered = true
        if (live) events.queenCovered()
    }

    /** The queen goes back on the centre spot, or the nearest free place to it. */
    private fun returnQueen() {
        var q = -1
        for (i in 1 until count) if (piece[i] == Piece.QUEEN) q = i
        if (q < 0) return
        var ring = 0f
        var a = 0f
        while (true) {
            val cx = CENTER + ring * cos(a)
            val cy = CENTER + ring * sin(a)
            var free = true
            for (i in 0 until count) {
                if (i == q || !onBoard[i]) continue
                val dx = x[i] - cx
                val dy = y[i] - cy
                val r = radius(i) + COIN_R + 1f
                if (dx * dx + dy * dy < r * r) { free = false; break }
            }
            if (free) {
                x[q] = cx; y[q] = cy; vx[q] = 0f; vy[q] = 0f
                onBoard[q] = true
                sinkTime[q] = 9f
                break
            }
            a += 0.5f
            if (a > 6.3f) { a = 0f; ring += COIN_R }
        }
        if (live) events.queenReturned()
    }

    private fun report() {
        if (live) events.status(whitesPotted, level.whites, strikesLeft, queenDue, queenCovered)
    }

    /** Runs the board until everything stops, for look-ahead. */
    fun runToRest(maxSeconds: Float = 12f) {
        var t = 0f
        while (phase == Phase.MOVING && t < maxSeconds) {
            step(STEP * 2f)
            t += STEP * 2f
        }
    }

    companion object {
        const val SIZE = 1000f
        const val CENTER = 500f
        const val STEP = 1f / 240f
        const val MAX = 24
        const val COIN_R = 26f
        const val STRIKER_R = 34f
        const val STRIKER_MASS = 2.6f
        const val POCKET_R = 42f
        /** Pocket centres sit this far in from each corner, on both axes. */
        const val POCKET_INSET = 44f
        const val BASELINE_Y = 850f
        const val BASE_MIN = 215f
        const val BASE_MAX = 785f
        /** Constant slowing, units/s², like a powdered board. */
        const val FRICTION = 950f
        const val MIN_SPEED = 250f
        const val MAX_SPEED = 2900f
        const val DISC_BOUNCE = 0.9f
        const val CUSHION_BOUNCE = 0.7f
    }
}
