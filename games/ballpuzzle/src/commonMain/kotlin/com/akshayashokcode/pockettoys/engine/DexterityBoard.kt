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
        /** 0 normally; 0..1 while a tornado whirls it up and throws it back. */
        var flight = 0f; internal set
        val isFlying: Boolean get() = flight > 0f
        /** How high above the board a flying ball is, 0..1, for drawing. */
        var height = 0f; internal set
        /** Off the board, dropping or flying: nothing touches it. */
        val isAway: Boolean get() = fall > 0f || flight > 0f
        internal var inRiver = false
        /** The portal end it just came out of, which stays shut until it rolls clear. */
        internal var portalLock = -1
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
    private var obstacles: Obstacles = level.obstacles

    /** Seconds since the level started, for everything that moves. Unlike [elapsed] it never stops. */
    var clock = 0f; internal set

    /** When each door's button was pressed on the [clock], or -1 while it is shut. */
    var doorOpenedAt = FloatArray(0); private set

    /** When each bowling pin toppled on the [clock], or -1 while it stands, and which way it fell. */
    var pinDownAt = FloatArray(0); private set
    var pinFallX = FloatArray(0); private set
    var pinFallY = FloatArray(0); private set
    var pinsStanding = 0; internal set
    /** Where each pin is, standing or sliding, and how fast. */
    var pinX = FloatArray(0); private set
    var pinY = FloatArray(0); private set
    internal var pinVX = FloatArray(0); private set
    internal var pinVY = FloatArray(0); private set

    /** Where each hockey player is along their rail, and how fast they are sliding. */
    var keeperY = FloatArray(0); private set
    private var keeperV = FloatArray(0)

    // What the floor and air do to the ball being stepped; filled in by sampleFields.
    private var pushX = 0f
    private var pushY = 0f
    private var drag = 0f
    private var steer = 1f
    private var slide = 1f
    /** Which checkpoints have been reached, for drawing and events. */
    var checkpointReached = BooleanArray(0); private set

    /**
     * The checkpoint to reach next. Checkpoints count only in order, so a short cut past
     * one leaves it (and every later one) red.
     */
    var nextCheckpoint = 0; internal set

    /** The goal takes a ball only once every checkpoint is reached and every pin is down. */
    val goalOpen: Boolean get() = nextCheckpoint >= checkpointReached.size && pinsStanding == 0

    /** Seconds since the start, frozen once solved. */
    var elapsed = 0f; private set
    var isSolved = false; internal set
    var seatedCount = 0; internal set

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
        obstacles = level.obstacles
        restart()
    }

    /** Puts the balls at their starts (or scatters them away from everything) and resets the clock. */
    fun restart() {
        for (h in holes) h.occupant = -1
        checkpointReached = BooleanArray((checkpoints?.size ?: 0) / 2)
        nextCheckpoint = 0
        clock = 0f
        doorOpenedAt = FloatArray(obstacles.doors.size) { -1f }
        pinDownAt = FloatArray(obstacles.pins.size) { -1f }
        pinFallX = FloatArray(obstacles.pins.size)
        pinFallY = FloatArray(obstacles.pins.size)
        pinsStanding = obstacles.pins.size
        pinX = FloatArray(pinsStanding) { obstacles.pins[it].x }
        pinY = FloatArray(pinsStanding) { obstacles.pins[it].y }
        pinVX = FloatArray(pinsStanding)
        pinVY = FloatArray(pinsStanding)
        keeperY = FloatArray(obstacles.keepers.size) { obstacles.keepers[it].run { (top + bottom) / 2f } }
        keeperV = FloatArray(obstacles.keepers.size)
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
            b.flight = 0f
            b.height = 0f
            b.inRiver = false
            b.portalLock = -1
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

    /** Poses the first ball and everything that moves, without any physics. For pictures. */
    fun showAt(x: Float, y: Float, clock: Float) {
        this.clock = clock
        balls[0].let { it.x = x; it.y = y }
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
        return isClearOfMovers(px, py)
    }

    /** The same for everything that moves, wherever it may get to. */
    private fun isClearOfMovers(px: Float, py: Float): Boolean {
        val o = obstacles
        val r = BALL_RADIUS
        for (v in o.rivers) if (rectDist(px, py, v.left, v.top, v.right, v.bottom) < r) return false
        for (f in o.fans) if (f.contains(px, py)) return false
        for (t in o.tornadoes) for (k in 0 until 48) {
            val at = t.period * k / 48f
            if (dist(px, py, t.x(at), t.y(at)) < t.reach + r) return false
        }
        for (s in o.spinners) if (dist(px, py, s.x, s.y) < s.length + Spinner.HALF + r * 1.3f) return false
        for (s in o.sliders) {
            val ex = kotlin.math.abs(s.dx)
            val ey = kotlin.math.abs(s.dy)
            if (rectDist(px, py, s.left - ex, s.top - ey, s.right + ex, s.bottom + ey) < r * 1.3f) return false
        }
        for (m in o.magnets) if (dist(px, py, m.x, m.y) < Magnet.RADIUS + r * 2f) return false
        for (p in o.portals) {
            if (dist(px, py, p.ax, p.ay) < Portal.RADIUS + r * 1.5f || dist(px, py, p.bx, p.by) < Portal.RADIUS + r * 1.5f) return false
        }
        for (k in o.blinkers) if (dist(px, py, k.x, k.y) < TRAP_RADIUS + r * 2f) return false
        for (k in o.rods) if (kotlin.math.abs(px - k.x) < FoosballRod.HALF_X + FoosballRod.KICK + r * 1.3f) return false
        for (k in o.hills) if (kotlin.math.abs(k.push(dist(px, py, k.x, k.y))) > 150f) return false
        for (k in o.pits) if (k.depth(px, py) > -r * 1.2f) return false
        for (k in o.pins) if (dist(px, py, k.x, k.y) < Pin.RADIUS + r * 1.5f) return false
        for (k in o.keepers) if (rectDist(px, py, k.x - Keeper.HALF_X, k.top - k.half, k.x + Keeper.HALF_X, k.bottom + k.half) < r * 1.3f) return false
        for (k in o.flippers) if (dist(px, py, k.x, k.y) < k.length + Flipper.HALF + r * 1.3f) return false
        for (d in o.doors) if (rectDist(px, py, d.wall.left, d.wall.top, d.wall.right, d.wall.bottom) < r * 1.5f) return false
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
        clock += h
        val ax = tilt.tiltX * ROLL_ACCEL * tuning.gravityGain
        val ay = tilt.tiltY * ROLL_ACCEL * tuning.gravityGain
        val aLen = sqrt(ax * ax + ay * ay)
        val friction = tuning.rollingFriction
        val boardDecay = exp(-tuning.damping * h)
        val fields = obstacles.hasFields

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
            if (b.isFlying) {
                updateFlying(b, h)
                continue
            }
            var bx = ax
            var by = ay
            var push = aLen
            var fr = friction
            var decay = boardDecay
            if (fields) {
                sampleFields(b)
                bx = ax * steer + pushX
                by = ay * steer + pushY
                push = sqrt(bx * bx + by * by)
                fr = friction * slide
                decay = exp(-(tuning.damping * slide + drag) * h)
            }
            val speed = sqrt(b.vx * b.vx + b.vy * b.vy)
            if (speed > 0f) {
                val dv = fr * h
                if (speed <= dv && push < fr) {
                    b.vx = 0f; b.vy = 0f
                } else {
                    val k = min(dv, speed) / speed
                    b.vx -= b.vx * k; b.vy -= b.vy * k
                }
            } else if (push < fr) {
                bx = 0f; by = 0f // static friction holds a resting ball
            }
            b.vx = (b.vx + bx * h) * decay
            b.vy = (b.vy + by * h) * decay
            holeInteraction(b, i, h)
            if (!b.isSeated && traps.isNotEmpty()) trapInteraction(b, h)
            if (!b.isSeated && !b.isFalling) obstacleInteraction(b, h)
            if (b.isAway) continue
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
        if (obstacles.hasSolids) {
            if (keeperY.isNotEmpty()) moveKeepers(h)
            if (pinDownAt.isNotEmpty()) movePins(h)
            collideMovers()
            // A moving block may have shoved a ball into the frame or a wall: those win.
            collideWalls()
            if (walls.isNotEmpty() || posts.isNotEmpty()) collideObstacles()
        }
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
            if (holeRim(b, t.x, t.y, h)) return
        }
    }

    /** Tips [b] toward an open hole at ([x], [y]) if it is over the rim. True once it drops. */
    private fun holeRim(b: Ball, x: Float, y: Float, h: Float): Boolean {
        val dx = b.x - x
        val dy = b.y - y
        val d = sqrt(dx * dx + dy * dy)
        if (d >= TRAP_RADIUS) return false
        if (d < TRAP_RADIUS * 0.45f) {
            b.fall = 0.0001f
            b.trapX = x; b.trapY = y
            b.vx = 0f; b.vy = 0f
            b.overHole = -1
            events.trapped()
            return true
        }
        val k = TRAP_PULL * h / d
        b.vx -= dx * k
        b.vy -= dy * k
        return false
    }

    // ── Things that move, push and open ──────────────────────────────────────

    /** Adds up what the ground, water, air and magnets do to [b] where it is now. */
    private fun sampleFields(b: Ball) {
        val o = obstacles
        pushX = 0f; pushY = 0f
        drag = 0f; steer = 1f; slide = 1f
        for (i in 0 until o.patches.size) {
            val p = o.patches[i]
            if (!p.contains(b.x, b.y)) continue
            if (p.ground == Ground.ICE) {
                steer = ICE_STEER; slide = 0f
            } else {
                drag += if (p.ground == Ground.SAND) SAND_DRAG else HONEY_DRAG
            }
        }
        for (i in 0 until o.hills.size) {
            val k = o.hills[i]
            val dx = b.x - k.x
            val dy = b.y - k.y
            val d = sqrt(dx * dx + dy * dy)
            val f = k.push(d)
            if (f == 0f || d < 0.001f) continue
            pushX += dx / d * f
            pushY += dy / d * f
        }
        var wet = false
        for (i in 0 until o.rivers.size) {
            val r = o.rivers[i]
            if (!r.contains(b.x, b.y)) continue
            // Drag toward the water's speed, not toward rest.
            pushX += r.flowX * River.DRAG
            pushY += r.flowY * River.DRAG
            drag += River.DRAG
            wet = true
        }
        if (wet && !b.inRiver) events.splashed((speedOf(b) / 900f).coerceIn(0f, 1f))
        b.inRiver = wet
        for (i in 0 until o.fans.size) {
            val f = o.fans[i]
            if (!f.contains(b.x, b.y)) continue
            val s = f.strength(clock)
            pushX += f.pushX * s
            pushY += f.pushY * s
        }
        for (i in 0 until o.magnets.size) {
            val m = o.magnets[i]
            val dx = m.x - b.x
            val dy = m.y - b.y
            val d = sqrt(dx * dx + dy * dy)
            if (d >= m.reach || d < 0.001f) continue
            val k = m.pull * m.strength(clock) * (1f - d / m.reach) / d
            pushX += dx * k
            pushY += dy * k
        }
        for (i in 0 until o.tornadoes.size) {
            val t = o.tornadoes[i]
            val dx = t.x(clock) - b.x
            val dy = t.y(clock) - b.y
            val d = sqrt(dx * dx + dy * dy)
            if (d >= t.reach || d < 0.001f) continue
            // In, and round.
            val k = (1f - d / t.reach) / d
            pushX += (dx * TORNADO_PULL - dy * TORNADO_SWIRL) * k
            pushY += (dy * TORNADO_PULL + dx * TORNADO_SWIRL) * k
        }
    }

    /** Tornado feet, lidded holes, portals and buttons. */
    private fun obstacleInteraction(b: Ball, h: Float) {
        val o = obstacles
        for (i in 0 until o.tornadoes.size) {
            val t = o.tornadoes[i]
            val tx = t.x(clock)
            val ty = t.y(clock)
            if (dist(b.x, b.y, tx, ty) >= Tornado.CORE) continue
            b.flight = 0.0001f
            b.trapX = tx; b.trapY = ty
            b.vx = 0f; b.vy = 0f
            b.overHole = -1
            events.whirled()
            return
        }
        for (i in 0 until o.pits.size) {
            val p = o.pits[i]
            if (p.depth(b.x, b.y) <= PIT_EDGE) continue
            b.fall = 0.0001f
            // It goes under a little further on, the way it was rolling.
            b.trapX = b.x + b.vx * 0.04f; b.trapY = b.y + b.vy * 0.04f
            b.vx = 0f; b.vy = 0f
            b.overHole = -1
            if (p.water) events.splashed(1f)
            events.trapped()
            return
        }
        for (i in 0 until o.blinkers.size) {
            val k = o.blinkers[i]
            if (k.aperture(clock) < 0.5f) continue
            if (holeRim(b, k.x, k.y, h)) return
        }
        for (i in 0 until o.portals.size) {
            val p = o.portals[i]
            for (end in 0..1) {
                val ex = if (end == 0) p.ax else p.bx
                val ey = if (end == 0) p.ay else p.by
                val d = dist(b.x, b.y, ex, ey)
                val id = 2 * i + end
                if (b.portalLock == id) {
                    if (d > Portal.RADIUS + BALL_RADIUS * 0.5f) b.portalLock = -1
                    continue
                }
                if (d >= Portal.ENTER) continue
                b.x = if (end == 0) p.bx else p.ax
                b.y = if (end == 0) p.by else p.ay
                b.portalLock = 2 * i + 1 - end
                events.teleported()
                return
            }
        }
        for (i in 0 until o.doors.size) {
            if (doorOpenedAt[i] >= 0f) continue
            val d = o.doors[i]
            if (dist(b.x, b.y, d.buttonX, d.buttonY) >= Door.BUTTON_RADIUS) continue
            doorOpenedAt[i] = clock
            events.doorOpened()
        }
    }

    /** Whirled up and round the tornado's foot, then thrown in an arc back to its start. */
    private fun updateFlying(b: Ball, h: Float) {
        b.flight += h / FLIGHT_TIME
        if (b.flight >= 1f) {
            b.flight = 0f
            b.height = 0f
            b.x = b.startX; b.y = b.startY
            b.vx = 0f; b.vy = 0f
            b.inRiver = false
            b.portalLock = -1
            events.wallHit(0.5f)
            return
        }
        val f = b.flight
        val a = f * WHIRL_TURNS * TAU
        val r = 12f + 40f * minOf(f / WHIRL_PART, 1f)
        val wx = b.trapX + kotlin.math.cos(a) * r
        val wy = b.trapY + kotlin.math.sin(a) * r
        if (f < WHIRL_PART) {
            b.x = wx; b.y = wy
            b.height = f / WHIRL_PART * 0.6f
        } else {
            val q = (f - WHIRL_PART) / (1f - WHIRL_PART)
            b.x = lerp(wx, b.startX, q)
            b.y = lerp(wy, b.startY, q)
            b.height = 0.6f * (1f - q) + 2.4f * q * (1f - q)
        }
    }

    /** Hockey players slide after the ball, as fast as they can. */
    private fun moveKeepers(h: Float) {
        val b = balls[0]
        for (i in keeperY.indices) {
            val k = obstacles.keepers[i]
            val aim = if (b.isAway) (k.top + k.bottom) / 2f else b.y.coerceIn(k.top, k.bottom)
            val step = (aim - keeperY[i]).coerceIn(-k.speed * h, k.speed * h)
            keeperY[i] += step
            keeperV[i] = step / h
        }
    }

    /** Pin [i] goes over, sliding off at ([vx], [vy]). */
    private fun topple(i: Int, vx: Float, vy: Float) {
        val v = sqrt(vx * vx + vy * vy).coerceAtLeast(1f)
        pinDownAt[i] = clock
        pinFallX[i] = vx / v; pinFallY[i] = vy / v
        val k = min(1f, PIN_MAX_SPEED / v)
        pinVX[i] = vx * k; pinVY[i] = vy * k
        pinsStanding--
        if (pinsStanding == 0) events.doorOpened() else events.postHit(0.55f, false)
    }

    /** Fallen pins slide to a stop, and fell the standing ones they run into. */
    private fun movePins(h: Float) {
        val decay = exp(-Pin.DRAG * h)
        for (i in pinDownAt.indices) {
            val age = clock - pinDownAt[i]
            if (pinDownAt[i] < 0f || age >= Pin.LIFE) continue
            pinX[i] += pinVX[i] * h
            pinY[i] += pinVY[i] * h
            pinVX[i] *= decay
            pinVY[i] *= decay
            // It lies between its foot and its head, which swings down as it falls.
            val down = min(age / Pin.FALL, 1f) * Pin.LENGTH
            val swing = if (age < Pin.FALL) Pin.LENGTH / Pin.FALL else 0f
            for (j in pinDownAt.indices) {
                if (pinDownAt[j] >= 0f) continue
                val rx = pinX[j] - pinX[i]
                val ry = pinY[j] - pinY[i]
                val t = (rx * pinFallX[i] + ry * pinFallY[i]).coerceIn(0f, down)
                val dx = rx - pinFallX[i] * t
                val dy = ry - pinFallY[i] * t
                val d = sqrt(dx * dx + dy * dy)
                if (d >= Pin.BODY + Pin.RADIUS || d < 0.0001f) continue
                val nx = dx / d
                val ny = dy / d
                val sweep = if (down > 0f) swing * t / down else 0f
                val into = (pinVX[i] + pinFallX[i] * sweep) * nx + (pinVY[i] + pinFallY[i] * sweep) * ny
                if (into <= 0f) continue
                if (into >= Pin.TOPPLE_PIN) topple(j, nx * into * PIN_PASS, ny * into * PIN_PASS)
                // Either way it gives up the speed it hit with.
                val lost = (pinVX[i] * nx + pinVY[i] * ny).coerceAtLeast(0f) * PIN_PASS
                pinVX[i] -= nx * lost
                pinVY[i] -= ny * lost
            }
        }
    }

    /** Everything solid that moves or can be moved. */
    private fun collideMovers() {
        val o = obstacles
        for (i in 0 until balls.size) {
            val b = balls[i]
            if (b.isSeated || b.isAway) continue
            var impact = 0f
            for (k in 0 until o.doors.size) {
                if (doorOpenedAt[k] >= 0f) continue
                val w = o.doors[k].wall
                impact = maxOf(impact, hitRect(b, w.left, w.top, w.right, w.bottom, 0f, 0f))
            }
            for (k in 0 until o.sliders.size) {
                val s = o.sliders[k]
                val sx = s.offsetX(clock)
                val sy = s.offsetY(clock)
                impact = maxOf(impact, hitRect(b, s.left + sx, s.top + sy, s.right + sx, s.bottom + sy, s.speedX(clock), s.speedY(clock)))
            }
            for (k in 0 until o.magnets.size) {
                val m = o.magnets[k]
                impact = maxOf(impact, hitRound(b, m.x, m.y, Magnet.RADIUS, 0f, 0f))
            }
            for (k in 0 until o.spinners.size) {
                val s = o.spinners[k]
                impact = maxOf(impact, hitRound(b, s.x, s.y, Spinner.HUB, 0f, 0f))
                for (arm in 0 until s.arms) {
                    val a = s.angle(clock, arm)
                    val ux = kotlin.math.cos(a)
                    val uy = kotlin.math.sin(a)
                    // The nearest point along the arm, and how fast the arm sweeps there.
                    val t = ((b.x - s.x) * ux + (b.y - s.y) * uy).coerceIn(0f, s.length)
                    impact = maxOf(impact, hitRound(b, s.x + ux * t, s.y + uy * t, Spinner.HALF, -uy * t * s.omega, ux * t * s.omega))
                }
            }
            for (k in 0 until o.pins.size) {
                if (pinDownAt[k] >= 0f) continue
                val p = o.pins[k]
                val dx = p.x - b.x
                val dy = p.y - b.y
                val d = sqrt(dx * dx + dy * dy)
                if (d >= BALL_RADIUS + Pin.RADIUS || d < 0.0001f) continue
                val into = (b.vx * dx + b.vy * dy) / d
                if (into < Pin.TOPPLE) {
                    hitRound(b, p.x, p.y, Pin.RADIUS, 0f, 0f)
                    continue
                }
                // Over it goes, and the heavy ball rolls on, a little slower.
                b.vx -= dx / d * into * PIN_COST
                b.vy -= dy / d * into * PIN_COST
                topple(k, dx / d * into * PIN_KICK, dy / d * into * PIN_KICK)
            }
            for (k in 0 until o.keepers.size) {
                val p = o.keepers[k]
                val y = keeperY[k]
                val hit = hitRect(b, p.x - Keeper.HALF_X, y - p.half, p.x + Keeper.HALF_X, y + p.half, 0f, keeperV[k])
                if (hit > 40f) events.postHit((hit / 1200f).coerceIn(0f, 1f), false)
            }
            for (k in 0 until o.flippers.size) {
                val f = o.flippers[k]
                val a = f.angle(clock)
                val ux = kotlin.math.cos(a)
                val uy = kotlin.math.sin(a)
                val t = ((b.x - f.x) * ux + (b.y - f.y) * uy).coerceIn(0f, f.length)
                val w = f.omega(clock)
                impact = maxOf(impact, hitRound(b, f.x + ux * t, f.y + uy * t, Flipper.HALF, -uy * t * w, ux * t * w))
            }
            for (k in 0 until o.rods.size) {
                val rod = o.rods[k]
                val x = rod.x + rod.foot(clock)
                if (kotlin.math.abs(b.x - x) > BALL_RADIUS + FoosballRod.HALF_X) continue
                val kick = rod.footSpeed(clock)
                val slide = rod.slideSpeed(clock)
                for (man in 0 until rod.men) {
                    val y = rod.manY(clock, man)
                    val hit = hitRect(
                        b, x - FoosballRod.HALF_X, y - FoosballRod.HALF_Y, x + FoosballRod.HALF_X, y + FoosballRod.HALF_Y, kick, slide,
                    )
                    if (hit > 40f) events.postHit((hit / 1200f).coerceIn(0f, 1f), false)
                }
            }
            if (impact > 40f) events.wallHit((impact / 1500f).coerceIn(0f, 1f))
        }
    }

    /** Pushes [b] out of a round thing moving at ([mx], [my]) px/s and bounces it. Returns the impact speed. */
    private fun hitRound(b: Ball, x: Float, y: Float, radius: Float, mx: Float, my: Float): Float {
        val minD = BALL_RADIUS + radius
        val dx = b.x - x
        val dy = b.y - y
        val d = sqrt(dx * dx + dy * dy)
        if (d >= minD || d < 0.0001f) return 0f
        return bounceOff(b, dx / d, dy / d, minD - d, mx, my)
    }

    /** The same for a rectangle. */
    private fun hitRect(b: Ball, left: Float, top: Float, right: Float, bottom: Float, mx: Float, my: Float): Float {
        val dx = b.x - b.x.coerceIn(left, right)
        val dy = b.y - b.y.coerceIn(top, bottom)
        val d2 = dx * dx + dy * dy
        if (d2 >= BALL_RADIUS * BALL_RADIUS) return 0f
        if (d2 > 1e-6f) {
            val d = sqrt(d2)
            return bounceOff(b, dx / d, dy / d, BALL_RADIUS - d, mx, my)
        }
        // Centre inside: leave by the nearest side.
        val l = b.x - left
        val r = right - b.x
        val t = b.y - top
        val bt = bottom - b.y
        val m = minOf(minOf(l, r), minOf(t, bt))
        val nx = if (m == l) -1f else if (m == r) 1f else 0f
        val ny = if (nx != 0f) 0f else if (m == t) -1f else 1f
        return bounceOff(b, nx, ny, m + BALL_RADIUS, mx, my)
    }

    private fun bounceOff(b: Ball, nx: Float, ny: Float, push: Float, mx: Float, my: Float): Float {
        b.x += nx * push
        b.y += ny * push
        val vn = (b.vx - mx) * nx + (b.vy - my) * ny
        if (vn >= 0f) return 0f
        val k = (1f + tuning.wallBounce) * vn
        b.vx -= k * nx
        b.vy -= k * ny
        return -vn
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
            if (o === b || o.isAway) continue
            if (dist(o.x, o.y, b.startX, b.startY) < BALL_RADIUS * 2.2f) return // wait for room
        }
        b.x = b.startX; b.y = b.startY
        b.vx = 0f; b.vy = 0f
        b.fall = 0f
        b.inRiver = false
        b.portalLock = -1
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
            if (b.isSeated || b.isFlying) continue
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
            if (b.isSeated || b.isAway) continue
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
                if (a.isAway || b.isAway) continue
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
        /** On ice, how much of the tilt still steers. */
        const val ICE_STEER = 0.42f
        /** How fast honey eats a ball's speed, per second. */
        const val HONEY_DRAG = 8f
        const val SAND_DRAG = 5f
        /** How far over a pond's or gutter's edge a ball gets before it is lost. */
        const val PIT_EDGE = 5f
        /** The part of its speed a ball loses knocking a pin over. */
        const val PIN_COST = 0.2f
        /** How much faster than the blow a pin flies off, and the most it can do, px/s. */
        const val PIN_KICK = 1.15f
        const val PIN_MAX_SPEED = 1300f
        /** The part of its speed a pin hands to one it runs into. */
        const val PIN_PASS = 0.75f
        /** A tornado's pull inward and round, px/s² near its foot. */
        const val TORNADO_PULL = 2600f
        const val TORNADO_SWIRL = 1700f
        /** Seconds from being picked up to landing back at the start, */
        const val FLIGHT_TIME = 1.3f
        /** of which this part is spent whirling round, this many times. */
        const val WHIRL_PART = 0.45f
        const val WHIRL_TURNS = 5f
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

        private fun rectDist(x: Float, y: Float, l: Float, t: Float, r: Float, b: Float) =
            dist(x, y, x.coerceIn(l, r), y.coerceIn(t, b))
        private fun speedOf(b: Ball) = sqrt(b.vx * b.vx + b.vy * b.vy)
        private fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float {
            val dx = ax - bx
            val dy = ay - by
            return sqrt(dx * dx + dy * dy)
        }
    }
}
