package com.akshayashokcode.pockettoys.engine

import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A palm-sized dexterity puzzle: steel balls rolling on a flat board with shallow
 * dimples. Tilt to seat every ball; too much tilt or a jolt pops seated balls out.
 *
 * Ported as-is from the Godot prototype (scripts/board.gd). Physics is hand-written
 * because the feel lives in the dimple rules (capture speed, release angle, jolt and
 * knock limits), which a generic engine can't express.
 *
 * Units: board pixels, where the [SIZE] px board is a 9.6 cm toy. The board spans
 * (0, 0) to (SIZE, SIZE); the renderer scales it to the screen.
 *
 * Nothing here allocates after construction: [advance] is safe to call every frame.
 */
class DexterityBoard(
    val tuning: Tuning,
    var tilt: Tilt,
    var events: BoardEvents = BoardEvents.None,
    private val random: Random = Random.Default,
    level: Level = Levels.CLASSIC,
) {
    class Ball {
        var x = 0f; internal set
        var y = 0f; internal set
        var vx = 0f; internal set
        var vy = 0f; internal set
        var isSeated = false; internal set
        /** Index of the dimple it sits in, or -1. */
        var hole = -1; internal set
        /** 0..1, how close a seated ball is to rolling out (shown as a tremble). */
        var warn = 0f; internal set
        /** 0 normally; 0..1 while dropping through a trap (1 = gone). */
        var fall = 0f; internal set
        val isFalling: Boolean get() = fall > 0f
        internal var overHole = -1
        internal var ignoreHole = -1
        internal var ignoreT = 0f
        internal var startX = 0f
        internal var startY = 0f
        internal var trapX = 0f
        internal var trapY = 0f
    }

    class Hole(val x: Float, val y: Float, val depth: Depth) {
        /** Index of the seated ball, or -1. */
        var occupant = -1; internal set
    }

    var level: Level = level; private set
    var holes: List<Hole> = emptyList(); private set
    var balls: List<Ball> = emptyList(); private set
    private var walls: List<Wall> = level.walls
    private var posts: List<Post> = level.posts
    private var traps: List<Trap> = level.traps
    private var checkpoints: FloatArray? = level.checkpoints
    /** Which checkpoints have been reached, for drawing and events. */
    var checkpointReached = BooleanArray(0); private set

    /**
     * The checkpoint to reach next. Checkpoints count only in order, so a short cut past
     * one leaves it (and every later one) red.
     */
    var nextCheckpoint = 0; private set

    /** The goal takes a ball only once every checkpoint is reached. */
    val goalOpen: Boolean get() = nextCheckpoint >= checkpointReached.size

    /** Seconds since the start, frozen once solved. */
    var elapsed = 0f; private set
    var isSolved = false; private set
    var seatedCount = 0; private set

    private var accum = 0f
    private var solveHold = 0f
    private var warnTimer = 0f

    init {
        load(level)
    }

    /** Switches to another puzzle and starts it. */
    fun load(level: Level) {
        this.level = level
        holes = level.holes.map { Hole(it.x, it.y, it.depth) }
        balls = List(holes.size) { Ball() }
        walls = level.walls
        posts = level.posts
        traps = level.traps
        checkpoints = level.checkpoints
        restart()
    }

    /** Puts the balls at their starts (or scatters them away from everything) and resets the clock. */
    fun restart() {
        for (h in holes) h.occupant = -1
        checkpointReached = BooleanArray((checkpoints?.size ?: 0) / 2)
        nextCheckpoint = 0
        val starts = level.starts
        for ((i, b) in balls.withIndex()) {
            b.isSeated = false
            b.vx = 0f; b.vy = 0f
            b.hole = -1
            b.overHole = -1
            b.ignoreHole = -1
            b.ignoreT = 0f
            b.warn = 0f
            b.fall = 0f
            if (starts != null) {
                b.x = starts[2 * i]; b.y = starts[2 * i + 1]
            } else {
                placeRandomly(b, i)
            }
            b.startX = b.x; b.startY = b.y
        }
        elapsed = 0f
        isSolved = false
        solveHold = 0f
        accum = 0f
        setSeatedCount(0)
    }

    /** Puts every ball at a given spot, free and at rest. For tests and scripted demos. */
    fun placeBalls(xy: FloatArray) {
        require(xy.size == balls.size * 2)
        restart()
        for ((i, b) in balls.withIndex()) {
            b.x = xy[2 * i]; b.y = xy[2 * i + 1]
            b.startX = b.x; b.startY = b.y
        }
    }

    private fun placeRandomly(b: Ball, index: Int) {
        val lo = BALL_RADIUS * 2f
        val hi = SIZE - BALL_RADIUS * 2f
        repeat(200) {
            val px = random.nextFloat() * (hi - lo) + lo
            val py = random.nextFloat() * (hi - lo) + lo
            var ok = holes.none { dist(px, py, it.x, it.y) < HOLE_RADIUS + BALL_RADIUS * 2.5f } &&
                isClearOfObstacles(px, py)
            for (j in 0 until index) {
                if (!ok) break
                if (dist(px, py, balls[j].x, balls[j].y) < BALL_RADIUS * 3f) ok = false
            }
            if (ok) {
                b.x = px; b.y = py
                return
            }
        }
        b.x = CENTER + (random.nextFloat() * 600f - 300f)
        b.y = CENTER + 400f
    }

    /** True if a ball centred here would stand well clear of every wall, post and trap. */
    fun isClearOfObstacles(px: Float, py: Float): Boolean {
        for (i in 0 until walls.size) {
            val w = walls[i]
            val cx = px.coerceIn(w.left, w.right)
            val cy = py.coerceIn(w.top, w.bottom)
            if (dist(px, py, cx, cy) < BALL_RADIUS * 1.5f) return false
        }
        for (i in 0 until posts.size) {
            val p = posts[i]
            if (dist(px, py, p.x, p.y) < p.radius + BALL_RADIUS * 2f) return false
        }
        for (i in 0 until traps.size) {
            val t = traps[i]
            if (dist(px, py, t.x, t.y) < TRAP_RADIUS + BALL_RADIUS * 2.5f) return false
        }
        return true
    }

    // ── Simulation ───────────────────────────────────────────────────────────

    /** Runs the fixed-step physics for one frame of [frameSeconds]. */
    fun advance(frameSeconds: Float) {
        accum = min(accum + frameSeconds, 0.1f)
        while (accum >= STEP) {
            step(STEP)
            accum -= STEP
        }
        updateWarning(frameSeconds)
    }

    /** One physics step of [h] seconds. */
    fun step(h: Float) {
        if (!isSolved) elapsed += h
        val ax = tilt.tiltX * ROLL_ACCEL * tuning.gravityGain
        val ay = tilt.tiltY * ROLL_ACCEL * tuning.gravityGain
        val aLen = sqrt(ax * ax + ay * ay)
        val fr = tuning.rollingFriction
        val decay = exp(-tuning.damping * h)

        for (i in 0 until balls.size) {
            val b = balls[i]
            if (b.isSeated) {
                updateSeated(b, h)
                continue
            }
            if (b.isFalling) {
                updateFalling(b, h)
                continue
            }
            var bx = ax
            var by = ay
            val speed = sqrt(b.vx * b.vx + b.vy * b.vy)
            if (speed > 0f) {
                val dv = fr * h
                if (speed <= dv && aLen < fr) {
                    b.vx = 0f; b.vy = 0f
                } else {
                    val k = min(dv, speed) / speed
                    b.vx -= b.vx * k; b.vy -= b.vy * k
                }
            } else if (aLen < fr) {
                bx = 0f; by = 0f // static friction holds a resting ball
            }
            b.vx = (b.vx + bx * h) * decay
            b.vy = (b.vy + by * h) * decay
            holeInteraction(b, i, h)
            if (!b.isSeated && traps.isNotEmpty()) trapInteraction(b, h)
            if (b.isFalling) continue
            val v = speedOf(b)
            if (v > MAX_SPEED) {
                b.vx *= MAX_SPEED / v; b.vy *= MAX_SPEED / v
            }
            if (!b.isSeated) {
                b.x += b.vx * h
                b.y += b.vy * h
            }
            if (b.ignoreT > 0f) b.ignoreT -= h
            if (checkpoints != null) checkCheckpoints(b)
        }

        collideWalls()
        if (walls.isNotEmpty() || posts.isNotEmpty()) collideObstacles()
        collideBalls()
        checkSolved(h)
    }

    private fun holeInteraction(b: Ball, ballIndex: Int, h: Float) {
        // Until every checkpoint is green the goal is flat board: the ball rolls over it.
        if (!goalOpen) return
        for (i in 0 until holes.size) {
            val hole = holes[i]
            val dx = b.x - hole.x
            val dy = b.y - hole.y
            val dist = sqrt(dx * dx + dy * dy)
            if (dist >= HOLE_RADIUS) {
                if (b.overHole == i) b.overHole = -1
                continue
            }
            if (hole.occupant >= 0) continue // the seated ball blocks it; ball-ball collision handles the rest
            if (i == b.ignoreHole && b.ignoreT > 0f) continue
            val depth = hole.depth
            if (b.overHole != i) {
                b.overHole = i
                events.lipHit((speedOf(b) / 900f).coerceIn(0f, 1f))
            }
            // The dimple is a shallow bowl: it pulls toward the centre, harder near the rim.
            if (dist > 0.001f) {
                val k = depth.pull * (dist / HOLE_RADIUS) * h / dist
                b.vx -= dx * k
                b.vy -= dy * k
            }
            val grip = tuning.gripScale
            if (dist < HOLE_RADIUS * 0.55f && speedOf(b) < depth.captureSpeed * grip &&
                tilt.tiltDeg < depth.releaseDeg * grip
            ) {
                seat(b, ballIndex, i)
                return
            }
        }
    }

    /** A trap is a hole right through the board: its rim tips the ball in, and past the middle it drops. */
    private fun trapInteraction(b: Ball, h: Float) {
        for (i in 0 until traps.size) {
            val t = traps[i]
            val dx = b.x - t.x
            val dy = b.y - t.y
            val d = sqrt(dx * dx + dy * dy)
            if (d >= TRAP_RADIUS) continue
            if (d < TRAP_RADIUS * 0.45f) {
                b.fall = 0.0001f
                b.trapX = t.x; b.trapY = t.y
                b.vx = 0f; b.vy = 0f
                b.overHole = -1
                events.trapped()
                return
            }
            val k = TRAP_PULL * h / d
            b.vx -= dx * k
            b.vy -= dy * k
        }
    }

    /** Reaching the next checkpoint turns it green and makes it the ball's new start. */
    private fun checkCheckpoints(b: Ball) {
        val cp = checkpoints ?: return
        val k = nextCheckpoint
        if (k >= cp.size / 2) return
        val dx = b.x - cp[2 * k]
        val dy = b.y - cp[2 * k + 1]
        if (dx * dx + dy * dy > CHECKPOINT_RADIUS * CHECKPOINT_RADIUS) return
        b.startX = cp[2 * k]; b.startY = cp[2 * k + 1]
        checkpointReached[k] = true
        nextCheckpoint = k + 1
        events.checkpoint()
    }

    /** Drops into the trap, then comes back at the start once the start is clear. */
    private fun updateFalling(b: Ball, h: Float) {
        if (b.fall < 1f) {
            b.fall = min(1f, b.fall + h / FALL_TIME)
            val k = 1f - exp(-h * 30f)
            b.x = lerp(b.x, b.trapX, k)
            b.y = lerp(b.y, b.trapY, k)
            return
        }
        for (j in 0 until balls.size) {
            val o = balls[j]
            if (o === b || o.isFalling) continue
            if (dist(o.x, o.y, b.startX, b.startY) < BALL_RADIUS * 2.2f) return // wait for room
        }
        b.x = b.startX; b.y = b.startY
        b.vx = 0f; b.vy = 0f
        b.fall = 0f
    }

    private fun seat(b: Ball, ballIndex: Int, holeIndex: Int) {
        val hole = holes[holeIndex]
        b.isSeated = true
        b.hole = holeIndex
        b.vx = 0f; b.vy = 0f
        b.warn = 0f
        hole.occupant = ballIndex
        events.seated(hole.depth)
        setSeatedCount(seatedCount + 1)
    }

    private fun release(b: Ball, vx: Float, vy: Float) {
        val hole = holes[b.hole]
        hole.occupant = -1
        b.isSeated = false
        b.ignoreHole = b.hole
        b.ignoreT = 0.3f
        b.hole = -1
        b.warn = 0f
        b.vx = vx; b.vy = vy
        events.released(hole.depth)
        setSeatedCount(seatedCount - 1)
    }

    private fun updateSeated(b: Ball, h: Float) {
        val hole = holes[b.hole]
        val depth = hole.depth
        val grip = tuning.gripScale
        val ratio = tilt.tiltDeg / (depth.releaseDeg * grip)

        // Direction of the tilt, or a random one when the board reads level.
        val tx = tilt.tiltX
        val ty = tilt.tiltY
        val tLen = sqrt(tx * tx + ty * ty)
        val dirX: Float
        val dirY: Float
        if (tLen > 0f) {
            dirX = tx / tLen; dirY = ty / tLen
        } else {
            val a = random.nextFloat() * TAU
            dirX = kotlin.math.cos(a); dirY = kotlin.math.sin(a)
        }

        if (ratio >= 1f) {
            val v = 140f + 60f * depth.ordinal
            release(b, dirX * v, dirY * v)
            return
        }
        val jolt = tilt.jolt
        if (jolt > depth.joltLimit * grip) {
            val a = random.nextFloat() * TAU
            val v = 220f + jolt * 12f
            release(b, kotlin.math.cos(a) * v, kotlin.math.sin(a) * v)
            return
        }

        // Near the limit the ball leans toward the low side and trembles on the rim.
        val r = ratio.coerceIn(0f, 1f)
        val lean = r * r * BALL_RADIUS * 0.32f
        var trembleX = 0f
        var trembleY = 0f
        b.warn = ((ratio - 0.7f) / 0.3f).coerceIn(0f, 1f)
        if (b.warn > 0f) {
            val amp = BALL_RADIUS * 0.06f * b.warn
            trembleX = (random.nextFloat() * 2f - 1f) * amp
            trembleY = (random.nextFloat() * 2f - 1f) * amp
        }
        val k = 1f - exp(-h * 40f)
        b.x = lerp(b.x, hole.x + dirX * lean + trembleX, k)
        b.y = lerp(b.y, hole.y + dirY * lean + trembleY, k)
    }

    private fun collideWalls() {
        val lo = LIP + BALL_RADIUS
        val hi = SIZE - LIP - BALL_RADIUS
        val bounce = tuning.wallBounce
        for (i in 0 until balls.size) {
            val b = balls[i]
            if (b.isSeated) continue
            var impact = 0f
            if (b.x < lo) {
                b.x = lo
                if (b.vx < 0f) { impact = maxOf(impact, -b.vx); b.vx = -b.vx * bounce }
            } else if (b.x > hi) {
                b.x = hi
                if (b.vx > 0f) { impact = maxOf(impact, b.vx); b.vx = -b.vx * bounce }
            }
            if (b.y < lo) {
                b.y = lo
                if (b.vy < 0f) { impact = maxOf(impact, -b.vy); b.vy = -b.vy * bounce }
            } else if (b.y > hi) {
                b.y = hi
                if (b.vy > 0f) { impact = maxOf(impact, b.vy); b.vy = -b.vy * bounce }
            }
            if (impact > 40f) events.wallHit((impact / 1500f).coerceIn(0f, 1f))
        }
    }

    /** Maze walls (rectangles) and posts (circles). */
    private fun collideObstacles() {
        val r = BALL_RADIUS
        val bounce = tuning.wallBounce
        for (i in 0 until balls.size) {
            val b = balls[i]
            if (b.isSeated || b.isFalling) continue
            var wallImpact = 0f
            for (k in 0 until walls.size) {
                val w = walls[k]
                val cx = b.x.coerceIn(w.left, w.right)
                val cy = b.y.coerceIn(w.top, w.bottom)
                var nx = b.x - cx
                var ny = b.y - cy
                val d2 = nx * nx + ny * ny
                if (d2 >= r * r) continue
                val push: Float
                if (d2 > 1e-6f) {
                    val d = sqrt(d2)
                    nx /= d; ny /= d
                    push = r - d
                } else {
                    // Centre inside the wall: leave by the nearest face.
                    val l = b.x - w.left
                    val rr = w.right - b.x
                    val t = b.y - w.top
                    val bt = w.bottom - b.y
                    val m = minOf(minOf(l, rr), minOf(t, bt))
                    when (m) {
                        l -> { nx = -1f; ny = 0f }
                        rr -> { nx = 1f; ny = 0f }
                        t -> { nx = 0f; ny = -1f }
                        else -> { nx = 0f; ny = 1f }
                    }
                    push = m + r
                }
                b.x += nx * push
                b.y += ny * push
                val vn = b.vx * nx + b.vy * ny
                if (vn < 0f) {
                    b.vx -= (1f + bounce) * vn * nx
                    b.vy -= (1f + bounce) * vn * ny
                    wallImpact = maxOf(wallImpact, -vn)
                }
            }
            if (wallImpact > 40f) events.wallHit((wallImpact / 1500f).coerceIn(0f, 1f))

            for (k in 0 until posts.size) {
                val p = posts[k]
                val minD = r + p.radius
                var nx = b.x - p.x
                var ny = b.y - p.y
                val d = sqrt(nx * nx + ny * ny)
                if (d >= minD) continue
                if (d < 0.0001f) { nx = 0f; ny = -1f } else { nx /= d; ny /= d }
                b.x = p.x + nx * minD
                b.y = p.y + ny * minD
                val vn = b.vx * nx + b.vy * ny
                if (vn >= 0f) continue
                if (p.bumper) {
                    // Spring-loaded: gives back more than it took, and never less than a kick.
                    val out = maxOf(-vn * BUMPER_GAIN, BUMPER_KICK)
                    b.vx += (out - vn) * nx
                    b.vy += (out - vn) * ny
                    events.postHit((-vn / 1200f).coerceIn(0.3f, 1f), true)
                } else {
                    b.vx -= (1f + bounce) * vn * nx
                    b.vy -= (1f + bounce) * vn * ny
                    if (-vn > 40f) events.postHit((-vn / 1500f).coerceIn(0f, 1f), false)
                }
            }
        }
    }

    private fun collideBalls() {
        val minD = BALL_RADIUS * 2f
        val e = tuning.ballBounce
        val grip = tuning.gripScale
        for (i in 0 until balls.size) {
            for (j in i + 1 until balls.size) {
                val a = balls[i]
                val b = balls[j]
                if (a.isFalling || b.isFalling) continue
                val dx = b.x - a.x
                val dy = b.y - a.y
                val dist = sqrt(dx * dx + dy * dy)
                if (dist >= minD || dist < 0.0001f) continue
                val nx = dx / dist
                val ny = dy / dist
                val overlap = minD - dist
                val rel = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny // < 0 means closing in

                // A hard enough hit knocks a seated ball out of its dimple.
                if (rel < 0f) {
                    if (a.isSeated && -rel > holes[a.hole].depth.knockSpeed * grip) release(a, 0f, 0f)
                    if (b.isSeated && -rel > holes[b.hole].depth.knockSpeed * grip) release(b, 0f, 0f)
                }

                val aFixed = a.isSeated
                val bFixed = b.isSeated
                if (aFixed && bFixed) continue
                when {
                    aFixed -> { b.x += nx * overlap; b.y += ny * overlap }
                    bFixed -> { a.x -= nx * overlap; a.y -= ny * overlap }
                    else -> {
                        val half = overlap * 0.5f
                        a.x -= nx * half; a.y -= ny * half
                        b.x += nx * half; b.y += ny * half
                    }
                }

                if (rel < 0f) {
                    when {
                        aFixed -> { val k = (1f + e) * rel; b.vx -= k * nx; b.vy -= k * ny }
                        bFixed -> { val k = (1f + e) * rel; a.vx += k * nx; a.vy += k * ny }
                        else -> {
                            val imp = -(1f + e) * rel * 0.5f
                            a.vx -= imp * nx; a.vy -= imp * ny
                            b.vx += imp * nx; b.vy += imp * ny
                        }
                    }
                    if (-rel > 30f) events.ballHit((-rel / 1200f).coerceIn(0f, 1f))
                }
            }
        }
    }

    private fun checkSolved(h: Float) {
        if (isSolved) return
        if (seatedCount == balls.size) {
            solveHold += h
            if (solveHold >= 0.5f) {
                isSolved = true
                events.solved(elapsed)
            }
        } else {
            solveHold = 0f
        }
    }

    private fun setSeatedCount(count: Int) {
        seatedCount = count
        events.seatedCountChanged(count, balls.size)
    }

    private fun updateWarning(frameSeconds: Float) {
        var worst = 0f
        for (i in 0 until balls.size) {
            val b = balls[i]
            if (b.isSeated) worst = maxOf(worst, b.warn)
        }
        if (worst <= 0f) {
            warnTimer = 0f
            return
        }
        warnTimer -= frameSeconds
        if (warnTimer <= 0f) {
            events.warning(worst)
            warnTimer = lerp(0.32f, 0.12f, worst)
        }
    }

    companion object {
        /** Board pixels per real metre: the 960 px board is a 9.6 cm toy. */
        const val PX_PER_M = 10000f
        const val PHYSICS_HZ = 240f
        const val STEP = 1f / PHYSICS_HZ
        const val SIZE = 960f
        const val CENTER = SIZE / 2f
        const val BALL_RADIUS = 26f
        const val HOLE_RADIUS = 34f
        /** Width of the raised lip around the board, in px. Balls stop against it. */
        const val LIP = 5f
        /** A solid sphere rolling down a slope: 5/7 · g, per unit of sin θ. */
        const val ROLL_ACCEL = 5f / 7f * 9.80665f * PX_PER_M
        /** No ball moves faster than this (25 px a step), so none can pass through a wall. */
        const val MAX_SPEED = 6000f
        const val TRAP_RADIUS = 32f
        const val CHECKPOINT_RADIUS = 60f
        /** How hard a trap's rim tips a ball toward the drop, px/s². */
        const val TRAP_PULL = 2600f
        /** Seconds to drop out of sight through a trap. */
        const val FALL_TIME = 0.25f
        const val BUMPER_GAIN = 1.15f
        const val BUMPER_KICK = 260f

        /** Dimples in an X: position relative to the centre, and depth. */
        val LAYOUT = listOf(
            Triple(-250f, -240f, Depth.SHALLOW),
            Triple(250f, -240f, Depth.MEDIUM),
            Triple(0f, 0f, Depth.DEEP),
            Triple(-250f, 240f, Depth.MEDIUM),
            Triple(250f, 240f, Depth.SHALLOW),
        )

        private fun speedOf(b: Ball) = sqrt(b.vx * b.vx + b.vy * b.vy)
        private fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float {
            val dx = ax - bx
            val dy = ay - by
            return sqrt(dx * dx + dy * dy)
        }
    }
}
