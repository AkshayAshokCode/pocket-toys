package com.akshayashokcode.pockettoys.engine.marbles

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A stone in the dirt: marbles bounce off it. */
class Stone(val x: Float, val y: Float, val r: Float)

/** A patch of loose sand: marbles slow down fast in it. */
class Sand(val x: Float, val y: Float, val r: Float)

/** A target marble. [gold] ones must be taken, on levels that say so. */
class MarbleSpec(val x: Float, val y: Float, val gold: Boolean = false)

enum class Goal {
    /** Knock marbles out of the chalk ring. */
    RING,
    /** Knock marbles into the pit. */
    PIT,
}

/**
 * One marbles level: take [take] marbles within [shots] shots, by knocking them out of
 * the ring or into the pit. If [goldNeeded], the gold marble must be one of them. Your
 * shooter starts on the line at the bottom; after that, you shoot from where it stopped.
 */
class MarbleLevel(
    val name: String,
    val goal: Goal,
    val marbles: List<MarbleSpec>,
    val take: Int,
    val shots: Int,
    val goldNeeded: Boolean = false,
    val stones: List<Stone> = emptyList(),
    val sand: List<Sand> = emptyList(),
    val ringX: Float = 500f,
    val ringY: Float = 600f,
    val ringR: Float = 400f,
    val pitX: Float = 500f,
    val pitY: Float = 520f,
    val hint: String = "",
)

interface MarbleEvents {
    fun shot(power: Float) {}
    fun clink(strength: Float) {}
    fun bump(strength: Float) {}
    /** A marble rolled over the pit too fast to drop. */
    fun rattle() {}
    fun taken(gold: Boolean) {}
    fun foul() {}
    fun status(taken: Int, of: Int, shotsLeft: Int, goldTaken: Boolean) {}
    fun solved(seconds: Float) {}
    fun failed() {}

    companion object {
        val None: MarbleEvents = object : MarbleEvents {}
    }
}

/**
 * The patch of ground, 1000 × 1400 units seen from above, walled all round. Marbles roll
 * with light friction (heavier in sand), clink off each other and bounce off stones.
 * Fixed 240 Hz steps; nothing allocates while playing.
 */
class MarbleField(
    private val events: MarbleEvents = MarbleEvents.None,
    level: MarbleLevel,
) {
    enum class Phase { AIM, ROLLING, SOLVED, FAILED }

    var level: MarbleLevel = level
        private set
    var phase = Phase.AIM
        private set

    // Marble 0 is the shooter.
    var count = 0
        private set
    val x = FloatArray(MAX)
    val y = FloatArray(MAX)
    val vx = FloatArray(MAX)
    val vy = FloatArray(MAX)
    /** Rolled distance over radius: how far each marble's swirl has turned. */
    val spin = FloatArray(MAX)
    val gold = BooleanArray(MAX)
    /** Still in play: false once taken (out of the ring, or down the pit). */
    val inPlay = BooleanArray(MAX)
    /** Seconds since each marble was taken, for its exit animation. */
    val takenTime = FloatArray(MAX)
    /** Set when a marble went down the pit (else it left the ring). */
    val pitted = BooleanArray(MAX)

    var taken = 0
        private set
    var goldTaken = false
        private set
    var shotsLeft = 0
        private set
    var elapsed = 0f
        private set
    /** True before the first shot: the shooter can slide along the start line. */
    var onLine = true
        private set
    var live = true

    private var shooterPitted = false
    private var accumulator = 0f
    private var restFor = 0f

    init {
        load(level)
    }

    fun load(level: MarbleLevel) {
        this.level = level
        restart()
    }

    fun restart() {
        count = 1 + level.marbles.size
        x[0] = 500f
        y[0] = START_Y
        gold[0] = false
        for (i in level.marbles.indices) {
            val m = level.marbles[i]
            x[i + 1] = m.x
            y[i + 1] = m.y
            gold[i + 1] = m.gold
        }
        for (i in 0 until count) {
            vx[i] = 0f; vy[i] = 0f; spin[i] = i * 1.7f
            inPlay[i] = true; takenTime[i] = 9f; pitted[i] = false
        }
        taken = 0
        goldTaken = false
        shotsLeft = level.shots
        elapsed = 0f
        onLine = true
        accumulator = 0f
        phase = Phase.AIM
        report()
    }

    fun copyFrom(o: MarbleField) {
        level = o.level
        phase = o.phase
        count = o.count
        for (i in 0 until count) {
            x[i] = o.x[i]; y[i] = o.y[i]; vx[i] = o.vx[i]; vy[i] = o.vy[i]
            gold[i] = o.gold[i]; inPlay[i] = o.inPlay[i]; pitted[i] = o.pitted[i]; takenTime[i] = o.takenTime[i]
        }
        taken = o.taken
        goldTaken = o.goldTaken
        shotsLeft = o.shotsLeft
        onLine = o.onLine
    }

    /** Before the first shot, slides the shooter along the start line. */
    fun placeShooter(atX: Float) {
        if (phase != Phase.AIM || !onLine) return
        x[0] = atX.coerceIn(LINE_MIN, LINE_MAX)
        y[0] = START_Y
    }

    /** Flicks the shooter at [angle] radians with [power] 0..1. */
    fun shoot(angle: Float, power: Float): Boolean {
        if (phase != Phase.AIM || shotsLeft <= 0) return false
        val p = power.coerceIn(0f, 1f)
        val speed = MIN_SPEED + (MAX_SPEED - MIN_SPEED) * p
        vx[0] = cos(angle) * speed
        vy[0] = sin(angle) * speed
        shotsLeft--
        onLine = false
        shooterPitted = false
        restFor = 0f
        phase = Phase.ROLLING
        if (live) events.shot(p)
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
        for (i in 0 until count) if (!inPlay[i]) takenTime[i] += dt
        if (phase == Phase.SOLVED || phase == Phase.FAILED) return
        if (live) elapsed += dt
        if (phase != Phase.ROLLING) return

        var moving = false
        for (i in 0 until count) {
            if (!inPlay[i]) continue
            val sp = sqrt(vx[i] * vx[i] + vy[i] * vy[i])
            if (sp > 0f) {
                var f = FRICTION
                for (s in level.sand) {
                    val dx = x[i] - s.x
                    val dy = y[i] - s.y
                    if (dx * dx + dy * dy < s.r * s.r) { f = SAND_FRICTION; break }
                }
                val drop = (f + DRAG * sp) * dt
                if (sp <= drop) { vx[i] = 0f; vy[i] = 0f } else {
                    val k = (sp - drop) / sp
                    vx[i] *= k
                    vy[i] *= k
                    moving = true
                }
            }
            val mx = vx[i] * dt
            val my = vy[i] * dt
            x[i] += mx
            y[i] += my
            spin[i] += sqrt(mx * mx + my * my) / radius(i)
        }
        collideMarbles()
        for (i in 0 until count) {
            if (!inPlay[i]) continue
            walls(i)
            stones(i)
            if (level.goal == Goal.PIT) pit(i)
        }

        if (!moving) restFor += dt else restFor = 0f
        if (restFor > 0.15f) settle()
    }

    fun radius(i: Int) = if (i == 0) SHOOTER_R else MARBLE_R
    private fun mass(i: Int) = if (i == 0) SHOOTER_MASS else 1f

    private fun collideMarbles() {
        for (i in 0 until count) {
            if (!inPlay[i]) continue
            for (j in i + 1 until count) {
                if (!inPlay[j]) continue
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
                val overlap = r - d
                x[i] -= nx * overlap * mj / (mi + mj)
                y[i] -= ny * overlap * mj / (mi + mj)
                x[j] += nx * overlap * mi / (mi + mj)
                y[j] += ny * overlap * mi / (mi + mj)
                val rel = (vx[j] - vx[i]) * nx + (vy[j] - vy[i]) * ny
                if (rel < 0f) {
                    val impulse = -(1f + GLASS_BOUNCE) * rel / (1f / mi + 1f / mj)
                    vx[i] -= impulse / mi * nx
                    vy[i] -= impulse / mi * ny
                    vx[j] += impulse / mj * nx
                    vy[j] += impulse / mj * ny
                    if (live) events.clink((-rel / 1400f).coerceIn(0f, 1f))
                }
            }
        }
    }

    private fun walls(i: Int) {
        val r = radius(i)
        var hit = 0f
        if (x[i] < r) { x[i] = r; if (vx[i] < 0f) { hit = -vx[i]; vx[i] = -vx[i] * WALL_BOUNCE } }
        if (x[i] > WIDTH - r) { x[i] = WIDTH - r; if (vx[i] > 0f) { hit = vx[i]; vx[i] = -vx[i] * WALL_BOUNCE } }
        if (y[i] < r) { y[i] = r; if (vy[i] < 0f) { hit = -vy[i]; vy[i] = -vy[i] * WALL_BOUNCE } }
        if (y[i] > HEIGHT - r) { y[i] = HEIGHT - r; if (vy[i] > 0f) { hit = vy[i]; vy[i] = -vy[i] * WALL_BOUNCE } }
        if (hit > 0f && live) events.bump((hit / 1400f).coerceIn(0f, 1f))
    }

    private fun stones(i: Int) {
        for (s in level.stones) {
            val dx = x[i] - s.x
            val dy = y[i] - s.y
            val reach = radius(i) + s.r
            val d2 = dx * dx + dy * dy
            if (d2 >= reach * reach || d2 < 1e-6f) continue
            val d = sqrt(d2)
            val nx = dx / d
            val ny = dy / d
            x[i] = s.x + nx * reach
            y[i] = s.y + ny * reach
            val vn = vx[i] * nx + vy[i] * ny
            if (vn < 0f) {
                vx[i] -= (1f + STONE_BOUNCE) * vn * nx
                vy[i] -= (1f + STONE_BOUNCE) * vn * ny
                if (live) events.bump((-vn / 1400f).coerceIn(0f, 1f))
            }
        }
    }

    /** Slow marbles over the pit drop in; fast ones rattle across, pulled a little toward it. */
    private fun pit(i: Int) {
        val dx = x[i] - level.pitX
        val dy = y[i] - level.pitY
        val d2 = dx * dx + dy * dy
        if (d2 >= PIT_R * PIT_R) return
        val sp = sqrt(vx[i] * vx[i] + vy[i] * vy[i])
        if (sp < PIT_CAPTURE) {
            inPlay[i] = false
            pitted[i] = true
            takenTime[i] = 0f
            x[i] = level.pitX
            y[i] = level.pitY
            vx[i] = 0f
            vy[i] = 0f
            if (i == 0) shooterPitted = true else take(i)
        } else {
            val d = sqrt(d2).coerceAtLeast(1f)
            vx[i] -= dx / d * PIT_PULL * STEP
            vy[i] -= dy / d * PIT_PULL * STEP
            if (live) events.rattle()
        }
    }

    private fun take(i: Int) {
        taken++
        if (gold[i]) goldTaken = true
        if (live) events.taken(gold[i])
    }

    /** Everything has stopped: marbles out of the ring are taken; a pitted shooter is a foul. */
    private fun settle() {
        if (level.goal == Goal.RING) {
            for (i in 1 until count) {
                if (!inPlay[i]) continue
                val dx = x[i] - level.ringX
                val dy = y[i] - level.ringY
                if (dx * dx + dy * dy > level.ringR * level.ringR) {
                    inPlay[i] = false
                    takenTime[i] = 0f
                    take(i)
                }
            }
        }
        if (shooterPitted) {
            // Lose a shot; the shooter comes back to the line.
            shotsLeft = (shotsLeft - 1).coerceAtLeast(0)
            inPlay[0] = true
            takenTime[0] = 9f
            pitted[0] = false
            x[0] = 500f
            y[0] = START_Y
            onLine = true
            if (live) events.foul()
        }
        val won = taken >= level.take && (!level.goldNeeded || goldTaken)
        phase = when {
            won -> Phase.SOLVED
            shotsLeft <= 0 -> Phase.FAILED
            else -> Phase.AIM
        }
        report()
        if (live) {
            if (phase == Phase.SOLVED) events.solved(elapsed)
            if (phase == Phase.FAILED) events.failed()
        }
    }

    private fun report() {
        if (live) events.status(taken, level.take, shotsLeft, goldTaken)
    }

    /** Runs until everything stops, for look-ahead. */
    fun runToRest(maxSeconds: Float = 15f) {
        var t = 0f
        while (phase == Phase.ROLLING && t < maxSeconds) {
            step(STEP * 2f)
            t += STEP * 2f
        }
    }

    companion object {
        const val WIDTH = 1000f
        const val HEIGHT = 1400f
        const val STEP = 1f / 240f
        const val MAX = 24
        const val MARBLE_R = 23f
        const val SHOOTER_R = 30f
        const val SHOOTER_MASS = 1.8f
        const val START_Y = 1260f
        const val LINE_MIN = 150f
        const val LINE_MAX = 850f
        /** Rolling friction, units/s²: marbles roll far on hard dirt. */
        const val FRICTION = 750f
        const val SAND_FRICTION = 3200f
        /** Speed-proportional drag, 1/s. */
        const val DRAG = 0.9f
        const val MIN_SPEED = 200f
        const val MAX_SPEED = 2000f
        const val GLASS_BOUNCE = 0.93f
        const val WALL_BOUNCE = 0.5f
        const val STONE_BOUNCE = 0.6f
        const val PIT_R = 34f
        /** Slower than this over the pit, a marble drops in. */
        const val PIT_CAPTURE = 520f
        const val PIT_PULL = 1400f
    }
}
