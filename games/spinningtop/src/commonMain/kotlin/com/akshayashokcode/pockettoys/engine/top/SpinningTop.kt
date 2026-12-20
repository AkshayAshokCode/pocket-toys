package com.akshayashokcode.pockettoys.engine.top

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A rival top. [spin] 0..1 is how hard it's thrown; [mass] makes it harder to shove and
 * hurt; [aggression] 0..1 is how keenly it hunts yours.
 */
class Rival(val x: Float, val y: Float, val spin: Float, val mass: Float = 1f, val aggression: Float = 0.3f)

/** A post standing in the dish. */
class Post(val x: Float, val y: Float, val r: Float = 30f)

/**
 * One battle. Your top against [rivals] in a dish of radius [radius]. With [walls] the
 * dish has a rim to bounce off; without, a top pushed over the edge is out. [slope] is
 * how strongly the dish pulls tops to the middle.
 */
class TopLevel(
    val name: String,
    val rivals: List<Rival>,
    val radius: Float = 440f,
    val walls: Boolean = true,
    val slope: Float = 1.2f,
    val posts: List<Post> = emptyList(),
    val hint: String = "",
)

interface TopEvents {
    fun wound(wraps: Int) {}
    fun thrown(power: Float) {}
    /** Two tops struck each other. */
    fun clash(strength: Float, x: Float, y: Float) {}
    fun rim(strength: Float) {}
    /** Top [i] stopped (toppled) or left the dish. 0 is yours. */
    fun down(i: Int, out: Boolean) {}
    fun won(seconds: Float) {}
    fun lost() {}

    companion object {
        val None: TopEvents = object : TopEvents {}
    }
}

/**
 * The battle dish, 1000 × 1000 units seen from above, centred at (500, 500). Spin drains
 * slowly, faster with every clash; a top with no spin left topples. Fixed 240 Hz steps;
 * nothing allocates while playing.
 */
class TopArena(
    private val events: TopEvents = TopEvents.None,
    level: TopLevel,
    private val random: Random = Random.Default,
) {
    enum class Phase { WIND, BATTLE, WON, LOST }

    var level: TopLevel = level
        private set
    var phase = Phase.WIND
        private set

    // Top 0 is yours.
    var count = 0
        private set
    val x = FloatArray(MAX)
    val y = FloatArray(MAX)
    val vx = FloatArray(MAX)
    val vy = FloatArray(MAX)
    val spin = FloatArray(MAX)
    val mass = FloatArray(MAX)
    val radius = FloatArray(MAX)
    /** Painted pattern angle: turns with the spin. */
    val angle = FloatArray(MAX)
    val alive = BooleanArray(MAX)
    /** True for tops that left the dish (else they toppled). */
    val out = BooleanArray(MAX)
    /** Seconds since each top went down. */
    val downTime = FloatArray(MAX)
    private val aggression = FloatArray(MAX)
    private val wanderX = FloatArray(MAX)
    private val wanderY = FloatArray(MAX)

    /** String wraps wound so far, before the throw. */
    var wraps = 0
        private set
    private var windAngle = 0f
    var elapsed = 0f
        private set
    private var steerX = 0f
    private var steerY = 0f
    private var accumulator = 0f
    var live = true

    init {
        load(level)
    }

    fun load(level: TopLevel) {
        this.level = level
        restart()
    }

    fun restart() {
        count = 1 + level.rivals.size
        x[0] = CENTER
        y[0] = CENTER + level.radius - 70f
        mass[0] = 1f
        radius[0] = TOP_R
        aggression[0] = 0f
        for (k in level.rivals.indices) {
            val r = level.rivals[k]
            val i = k + 1
            x[i] = r.x; y[i] = r.y
            spin[i] = r.spin
            mass[i] = r.mass
            radius[i] = TOP_R * sqrt(r.mass)
            aggression[i] = r.aggression
        }
        for (i in 0 until count) {
            vx[i] = 0f; vy[i] = 0f
            alive[i] = true; out[i] = false; downTime[i] = 0f
            angle[i] = i * 1.3f
            wanderX[i] = 0f; wanderY[i] = 0f
        }
        spin[0] = 0f
        wraps = 0
        windAngle = 0f
        elapsed = 0f
        steerX = 0f
        steerY = 0f
        accumulator = 0f
        phase = Phase.WIND
    }

    fun copyFrom(o: TopArena) {
        level = o.level; phase = o.phase; count = o.count
        for (i in 0 until count) {
            x[i] = o.x[i]; y[i] = o.y[i]; vx[i] = o.vx[i]; vy[i] = o.vy[i]
            spin[i] = o.spin[i]; mass[i] = o.mass[i]; radius[i] = o.radius[i]
            alive[i] = o.alive[i]; out[i] = o.out[i]; aggression[i] = o.aggression[i]
        }
        wraps = o.wraps
    }

    /**
     * Winding: the finger has swept [radians] round the top (either way). Every full turn
     * is one more wrap of string, up to [MAX_WRAPS].
     */
    fun wind(radians: Float) {
        if (phase != Phase.WIND || wraps >= MAX_WRAPS) return
        windAngle += abs(radians)
        while (windAngle >= WRAP_ANGLE && wraps < MAX_WRAPS) {
            windAngle -= WRAP_ANGLE
            wraps++
            if (live) events.wound(wraps)
        }
    }

    /** How far into the next wrap, 0..1, for drawing. */
    val windProgress: Float get() = if (wraps >= MAX_WRAPS) 1f else windAngle / WRAP_ANGLE

    /**
     * Throws your top into the dish from the near rim at [angle] (radians, y down) with
     * [power] 0..1. Spin comes from the wraps, a little from the throw. The rivals land at
     * the same moment.
     */
    fun throwTop(angle: Float, power: Float): Boolean {
        if (phase != Phase.WIND || wraps == 0) return false
        val p = power.coerceIn(0f, 1f)
        spin[0] = (wraps.toFloat() / MAX_WRAPS * 0.9f + 0.1f * p).coerceAtMost(1f)
        val sp = THROW_MIN + (THROW_MAX - THROW_MIN) * p
        vx[0] = cos(angle) * sp
        vy[0] = sin(angle) * sp
        // Rivals are tossed toward the middle with a little sideways drift.
        for (i in 1 until count) {
            val dx = CENTER - x[i]
            val dy = CENTER - y[i]
            val d = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
            vx[i] = dx / d * 260f + -dy / d * 120f
            vy[i] = dy / d * 260f + dx / d * 120f
        }
        phase = Phase.BATTLE
        if (live) events.thrown(p)
        return true
    }

    /** Your steering, -1..1 on each axis (from tilt). */
    fun steer(sx: Float, sy: Float) {
        steerX = sx.coerceIn(-1f, 1f)
        steerY = sy.coerceIn(-1f, 1f)
    }

    fun advance(dt: Float) {
        accumulator = (accumulator + dt).coerceAtMost(0.1f)
        while (accumulator >= STEP) {
            step(STEP)
            accumulator -= STEP
        }
    }

    fun step(dt: Float) {
        for (i in 0 until count) if (!alive[i]) downTime[i] += dt
        if (phase != Phase.BATTLE) {
            // Spinning on after the battle, for show.
            for (i in 0 until count) if (alive[i]) angle[i] += spin[i] * SPIN_DRAW * dt
            return
        }
        if (live) elapsed += dt
        val k = level.slope
        for (i in 0 until count) {
            if (!alive[i]) {
                // Toppled tops skid to a stop; tops off the edge keep flying.
                if (!out[i]) { vx[i] *= 1f - 4f * dt; vy[i] *= 1f - 4f * dt }
                x[i] += vx[i] * dt
                y[i] += vy[i] * dt
                continue
            }
            var ax = -k * (x[i] - CENTER)
            var ay = -k * (y[i] - CENTER)
            if (i == 0) {
                ax += steerX * STEER
                ay += steerY * STEER
            } else if (aggression[i] > 0f && alive[0]) {
                // Rivals hunt your top, harder when they out-spin it.
                val dx = x[0] - x[i]
                val dy = y[0] - y[i]
                val d = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
                val keen = aggression[i] * (if (spin[i] >= spin[0]) 1f else 0.6f)
                ax += dx / d * HUNT * keen
                ay += dy / d * HUNT * keen
            }
            // A wobbling top wanders.
            val wobble = (1f - spin[i]).coerceIn(0f, 1f)
            wanderX[i] += (random.nextFloat() - 0.5f) * 8f * dt
            wanderY[i] += (random.nextFloat() - 0.5f) * 8f * dt
            wanderX[i] *= 1f - dt
            wanderY[i] *= 1f - dt
            ax += wanderX[i] * WANDER * wobble
            ay += wanderY[i] * WANDER * wobble

            vx[i] += ax * dt
            vy[i] += ay * dt
            vx[i] *= 1f - DRAG * dt
            vy[i] *= 1f - DRAG * dt
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
            angle[i] += spin[i] * SPIN_DRAW * dt
            spin[i] -= (SPIN_DECAY / sqrt(mass[i])) * dt
        }
        clashes()
        for (i in 0 until count) if (alive[i]) { edge(i); posts(i) }
        for (i in 0 until count) if (alive[i] && spin[i] <= 0f) knockDown(i, false)
        decide()
    }

    private fun clashes() {
        for (i in 0 until count) {
            if (!alive[i]) continue
            for (j in i + 1 until count) {
                if (!alive[j]) continue
                val dx = x[j] - x[i]
                val dy = y[j] - y[i]
                val r = radius[i] + radius[j]
                if (abs(dx) >= r || abs(dy) >= r) continue
                val d2 = dx * dx + dy * dy
                if (d2 >= r * r || d2 < 1e-6f) continue
                val d = sqrt(d2)
                val nx = dx / d
                val ny = dy / d
                val mi = mass[i]
                val mj = mass[j]
                val overlap = r - d
                x[i] -= nx * overlap * mj / (mi + mj)
                y[i] -= ny * overlap * mj / (mi + mj)
                x[j] += nx * overlap * mi / (mi + mj)
                y[j] += ny * overlap * mi / (mi + mj)
                val rel = (vx[j] - vx[i]) * nx + (vy[j] - vy[i]) * ny
                if (rel >= 0f) continue
                // Spinning tops spark apart: a normal bounce plus a kick from the spin.
                val kick = KICK * (spin[i] + spin[j]) * 0.5f
                val impulse = (-(1f + BOUNCE) * rel + kick) / (1f / mi + 1f / mj)
                vx[i] -= impulse / mi * nx
                vy[i] -= impulse / mi * ny
                vx[j] += impulse / mj * nx
                vy[j] += impulse / mj * ny
                // Both lose spin; the heavier, faster-spinning top loses less.
                val hit = (-rel / 1000f + 0.05f)
                spin[i] -= DAMAGE * hit * sqrt(mj / mi) * ((0.3f + spin[j]) / (0.3f + spin[i]))
                spin[j] -= DAMAGE * hit * sqrt(mi / mj) * ((0.3f + spin[i]) / (0.3f + spin[j]))
                if (live) events.clash((-rel / 900f).coerceIn(0.1f, 1f), x[i] + nx * radius[i], y[i] + ny * radius[i])
            }
        }
    }

    private fun edge(i: Int) {
        val dx = x[i] - CENTER
        val dy = y[i] - CENTER
        val d = sqrt(dx * dx + dy * dy)
        if (level.walls) {
            val lim = level.radius - radius[i]
            if (d <= lim) return
            val nx = dx / d
            val ny = dy / d
            x[i] = CENTER + nx * lim
            y[i] = CENTER + ny * lim
            val vn = vx[i] * nx + vy[i] * ny
            if (vn > 0f) {
                vx[i] -= (1f + RIM_BOUNCE) * vn * nx
                vy[i] -= (1f + RIM_BOUNCE) * vn * ny
                spin[i] -= RIM_DAMAGE * vn / 1000f / mass[i]
                if (live) events.rim((vn / 900f).coerceIn(0f, 1f))
            }
        } else if (d > level.radius) {
            knockDown(i, true)
        }
    }

    private fun posts(i: Int) {
        for (p in level.posts) {
            val dx = x[i] - p.x
            val dy = y[i] - p.y
            val reach = radius[i] + p.r
            val d2 = dx * dx + dy * dy
            if (d2 >= reach * reach || d2 < 1e-6f) continue
            val d = sqrt(d2)
            val nx = dx / d
            val ny = dy / d
            x[i] = p.x + nx * reach
            y[i] = p.y + ny * reach
            val vn = vx[i] * nx + vy[i] * ny
            if (vn < 0f) {
                vx[i] -= (1f + RIM_BOUNCE) * vn * nx
                vy[i] -= (1f + RIM_BOUNCE) * vn * ny
                spin[i] -= RIM_DAMAGE * -vn / 1000f / mass[i]
                if (live) events.rim((-vn / 900f).coerceIn(0f, 1f))
            }
        }
    }

    private fun knockDown(i: Int, offEdge: Boolean) {
        alive[i] = false
        out[i] = offEdge
        spin[i] = 0f
        downTime[i] = 0f
        if (live) events.down(i, offEdge)
    }

    private fun decide() {
        if (!alive[0]) {
            phase = Phase.LOST
            if (live) events.lost()
            return
        }
        for (i in 1 until count) if (alive[i]) return
        phase = Phase.WON
        if (live) events.won(elapsed)
    }

    companion object {
        const val SIZE = 1000f
        const val CENTER = 500f
        const val STEP = 1f / 240f
        const val MAX = 8
        const val TOP_R = 36f
        const val MAX_WRAPS = 5
        /** Radians of circling for one wrap of string. */
        const val WRAP_ANGLE = 6.2832f
        const val THROW_MIN = 150f
        const val THROW_MAX = 900f
        /** Your steering at full tilt, units/s². */
        const val STEER = 520f
        /** A fully keen rival's push toward you, units/s². */
        const val HUNT = 420f
        const val WANDER = 90f
        /** Velocity damping, 1/s. */
        const val DRAG = 0.35f
        /** Spin lost per second for a mass-1 top: a full wind lasts about half a minute. */
        const val SPIN_DECAY = 0.03f
        const val SPIN_DRAW = 40f
        const val BOUNCE = 0.75f
        /** Extra parting speed from two full-spin tops meeting, units/s. */
        const val KICK = 420f
        /** Spin lost per clash, scaled by impact. */
        const val DAMAGE = 0.11f
        const val RIM_BOUNCE = 0.6f
        const val RIM_DAMAGE = 0.05f
    }
}
