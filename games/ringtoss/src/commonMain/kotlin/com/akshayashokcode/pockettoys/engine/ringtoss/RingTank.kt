package com.akshayashokcode.pockettoys.engine.ringtoss

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A water ring-toss toy: plastic rings sinking through a water tank, two jets of water
 * at the bottom that blow them up, and pegs to land them on. The phone is held upright
 * like the toy; tipping it moves the tank's "down" and steers the rings.
 *
 * Rings are simulated in cross-section, which is all a 2D tank needs: a ring is a rigid
 * bar with a solid end at each side (the plastic) and an open middle (the hole). A peg
 * can only pass between the ends from above, over its tip, which is threading. Nothing
 * else is special-cased: sliding down the peg, rings stacking, and rings refusing to
 * thread when tipped too far all come out of plain collisions.
 *
 * Units: tank pixels, (0, 0) top-left to ([WIDTH], [HEIGHT]). Fixed 240 Hz steps.
 * Nothing here allocates after construction: [advance] is safe to call every frame.
 */
class RingTank(
    var events: RingEvents = RingEvents.None,
    private val random: Random = Random.Default,
    level: RingLevel = RingLevels.ALL[0],
) {
    class Ring(val color: Int) {
        var x = 0f; internal set
        var y = 0f; internal set
        var vx = 0f; internal set
        var vy = 0f; internal set
        /** Radians; 0 = lying flat (its hole facing up and down). */
        var angle = 0f; internal set
        var spin = 0f; internal set
        /** Index of the peg it's threaded on, or -1. */
        var peg = -1; internal set
        val endDx: Float get() = SPAN * cos(angle)
        val endDy: Float get() = SPAN * sin(angle)
    }

    var level: RingLevel = level; private set
    var rings: List<Ring> = emptyList(); private set
    private var pegs: List<Peg> = level.pegs
    private var shelves: List<Shelf> = level.shelves

    /** A fish's place right now, for drawing. */
    class Swimmer(val spec: Fish) {
        var x = 0f; internal set
        var y = 0f; internal set
        /** +1 swimming right, -1 left. */
        var dir = 1f; internal set
        internal var vx = 0f
        internal var vy = 0f
        internal var t = 0f
    }

    var fish: List<Swimmer> = emptyList(); private set

    /** The tank's "down" as a unit vector in screen axes; see [setGravity]. */
    var gravityX = 0f; private set
    var gravityY = 1f; private set

    private val jetHeld = BooleanArray(2)
    private val jetHeldFor = FloatArray(2)
    /** 0..1 strength of the left and right jets right now. */
    val jetPower = FloatArray(2)

    var elapsed = 0f; private set
    var isSolved = false; private set
    /** Rings on a peg that counts for them. */
    var scored = 0; private set

    private var accum = 0f
    private var solveHold = 0f

    init {
        load(level)
    }

    fun load(level: RingLevel) {
        this.level = level
        pegs = level.pegs
        shelves = level.shelves
        fish = level.fish.map { Swimmer(it) }
        rings = level.rings.map { Ring(it) }
        restart()
    }

    /** Puts the rings in a heap on the floor between the pegs and resets the clock. */
    fun restart() {
        val muted = events
        events = RingEvents.None
        jetHeld.fill(false); jetHeldFor.fill(0f); jetPower.fill(0f)
        val gx = gravityX
        val gy = gravityY
        gravityX = 0f; gravityY = 1f
        for ((k, f) in fish.withIndex()) {
            f.t = 0f
            f.dir = if (k % 2 == 0) 1f else -1f
            f.x = if (f.dir > 0) f.spec.xMin else f.spec.xMax
            f.y = f.spec.y
        }
        for ((i, r) in rings.withIndex()) {
            r.vx = 0f; r.vy = 0f; r.spin = 0f; r.peg = -1
            r.angle = (random.nextFloat() - 0.5f) * 0.3f
            r.x = floorSpot()
            r.y = HEIGHT - END_R - 1f - i * (2 * END_R + 4f) // a loose pile; settles below
        }
        // Let the pile settle before the player sees it.
        repeat((1.5f / STEP).toInt()) { step(STEP) }
        gravityX = gx; gravityY = gy
        events = muted
        elapsed = 0f
        isSolved = false
        solveHold = 0f
        accum = 0f
        scored = countScored()
        events.scoredChanged(scored, rings.size)
    }

    /** Puts a ring at a given spot, still. For tests and demos. */
    fun place(index: Int, x: Float, y: Float, angle: Float = 0f) {
        val r = rings[index]
        r.x = x; r.y = y; r.angle = angle
        r.vx = 0f; r.vy = 0f; r.spin = 0f
    }

    private fun floorSpot(): Float {
        val clear = SPAN + END_R + PEG_R + 12f
        repeat(100) {
            val x = SPAN + END_R + 10f + random.nextFloat() * (WIDTH - 2 * (SPAN + END_R + 10f))
            if (pegs.none { kotlin.math.abs(it.x - x) < clear }) return x
        }
        return WIDTH / 2f
    }

    /** Presses (true) or lets go of (false) the left (0) or right (1) jet button. */
    fun setJet(side: Int, held: Boolean) {
        if (held && !jetHeld[side]) jetHeldFor[side] = 0f
        jetHeld[side] = held
    }

    /**
     * Sets the tank's "down" from the phone's gravity in screen axes (m/s², +y = bottom
     * edge down). Held upright, down is the bottom of the screen; tipped sideways, it
     * swings. A phone lying flat has no clear down, so it fades back to straight down.
     */
    fun setGravity(gx: Float, gy: Float) {
        val m = sqrt(gx * gx + gy * gy)
        val k = ((m - 1.5f) / 2.5f).coerceIn(0f, 1f)
        var dx = if (m > 0.0001f) gx / m * k else 0f
        var dy = if (m > 0.0001f) gy / m * k + (1f - k) else 1f
        val l = sqrt(dx * dx + dy * dy)
        if (l < 0.0001f) { dx = 0f; dy = 1f } else { dx /= l; dy /= l }
        gravityX = dx; gravityY = dy
    }

    // ── Simulation ───────────────────────────────────────────────────────────

    fun advance(frameSeconds: Float) {
        accum = min(accum + frameSeconds, 0.1f)
        while (accum >= STEP) {
            step(STEP)
            accum -= STEP
        }
    }

    fun step(h: Float) {
        if (!isSolved) elapsed += h
        updateJets(h)
        swim(h)
        val linDecay = exp(-LINEAR_DRAG * h)
        val angDecay = exp(-ANGULAR_DRAG * h)
        val gx = gravityX
        val gy = gravityY
        for (i in 0 until rings.size) {
            val r = rings[i]
            var ax = gx * SINK
            var ay = gy * SINK
            var torque = 0f
            val ex = r.endDx
            val ey = r.endDy
            // Water jets push on each end separately, so an off-centre jet flips a ring.
            for (e in 0..1) {
                val sx = if (e == 0) -1f else 1f
                val rx = ex * sx
                val ry = ey * sx
                val px = r.x + rx
                val py = r.y + ry
                for (side in 0..1) {
                    val p = jetPower[side]
                    if (p < 0.01f) continue
                    val height = NOZZLE_Y - py
                    if (height < 0f) continue
                    val w = JET_WIDTH + JET_SPREAD * height
                    val dx = px - NOZZLE_X[side]
                    val q = dx / w
                    val f = JET_FORCE * 0.5f * p * exp(-q * q - height / JET_REACH)
                    val fx = f * JET_FAN * q
                    val fy = -f
                    ax += fx; ay += fy
                    torque += rx * fy - ry * fx
                }
            }
            // A sinking ring turns to fall flat, and flutters as it goes.
            val speed = sqrt(r.vx * r.vx + r.vy * r.vy)
            val hx = gy
            val hy = -gx
            val ca = cos(r.angle)
            val sa = sin(r.angle)
            val phi = atan2(hx * sa - hy * ca, hx * ca + hy * sa)
            val flow = 0.25f + min(speed / 250f, 1.5f)
            torque -= RIGHTING * sin(2f * phi) * flow * INERTIA
            torque += (random.nextFloat() - 0.5f) * FLUTTER * min(speed / 200f, 1f) * INERTIA

            r.vx = (r.vx + ax * h) * linDecay
            r.vy = (r.vy + ay * h) * linDecay
            r.spin = ((r.spin + torque / INERTIA * h) * angDecay).coerceIn(-MAX_SPIN, MAX_SPIN)
            val v = sqrt(r.vx * r.vx + r.vy * r.vy)
            if (v > MAX_SPEED) { r.vx *= MAX_SPEED / v; r.vy *= MAX_SPEED / v }
            r.x += r.vx * h
            r.y += r.vy * h
            r.angle += r.spin * h
            if (r.angle > PI_F) r.angle -= 2 * PI_F else if (r.angle < -PI_F) r.angle += 2 * PI_F
        }
        collideWalls()
        if (shelves.isNotEmpty()) collideShelves()
        if (fish.isNotEmpty()) collideFish()
        collidePegs()
        collideRings()
        updateScore(h)
    }

    private fun updateJets(h: Float) {
        for (side in 0..1) {
            if (jetHeld[side]) {
                jetHeldFor[side] += h
                // A full blast for a moment, then the pump runs low: tapping beats holding.
                val target = if (jetHeldFor[side] < JET_FULL_TIME) 1f else JET_LOW
                jetPower[side] += (target - jetPower[side]) * (1f - exp(-h / 0.05f))
            } else {
                jetPower[side] *= exp(-h / 0.12f)
            }
        }
    }

    /**
     * Pushes ring [r]'s end at offset ([rx], [ry]) out along ([nx], [ny]) by [pen] and
     * bounces it. Returns the impact speed (0 if it was already leaving).
     */
    private fun hitStatic(
        r: Ring, rx: Float, ry: Float, nx: Float, ny: Float, pen: Float, bounce: Float,
        ovx: Float = 0f, ovy: Float = 0f,
    ): Float {
        r.x += nx * pen
        r.y += ny * pen
        // Velocity relative to the obstacle (fish move; everything else is still).
        val vpx = r.vx - r.spin * ry - ovx
        val vpy = r.vy + r.spin * rx - ovy
        val vn = vpx * nx + vpy * ny
        if (vn >= 0f) return 0f
        val rn = rx * ny - ry * nx
        val j = -(1f + bounce) * vn / (1f + rn * rn / INERTIA)
        r.vx += j * nx; r.vy += j * ny
        r.spin += rn * j / INERTIA
        // Friction along the surface, so rings settle instead of skating.
        val tx = -ny
        val ty = nx
        val vt = vpx * tx + vpy * ty
        val rt = rx * ty - ry * tx
        val jt = (-vt / (1f + rt * rt / INERTIA)).coerceIn(-FRICTION * j, FRICTION * j)
        r.vx += jt * tx; r.vy += jt * ty
        r.spin += rt * jt / INERTIA
        return -vn
    }

    private fun collideWalls() {
        for (i in 0 until rings.size) {
            val r = rings[i]
            var impact = 0f
            for (e in 0..1) {
                val s = if (e == 0) -1f else 1f
                val rx = r.endDx * s
                val ry = r.endDy * s
                val px = r.x + rx
                val py = r.y + ry
                if (px < END_R) impact = maxOf(impact, hitStatic(r, rx, ry, 1f, 0f, END_R - px, WALL_BOUNCE))
                else if (px > WIDTH - END_R) impact = maxOf(impact, hitStatic(r, rx, ry, -1f, 0f, px - (WIDTH - END_R), WALL_BOUNCE))
                val py2 = r.y + ry
                if (py2 < END_R) impact = maxOf(impact, hitStatic(r, rx, ry, 0f, 1f, END_R - py2, WALL_BOUNCE))
                else if (py2 > HEIGHT - END_R) impact = maxOf(impact, hitStatic(r, rx, ry, 0f, -1f, py2 - (HEIGHT - END_R), WALL_BOUNCE))
            }
            if (impact > 60f) events.wallHit((impact / 900f).coerceIn(0f, 1f))
        }
    }

    /** Fish swim end to end, turning round at each end, bobbing as they go. */
    private fun swim(h: Float) {
        for (i in 0 until fish.size) {
            val f = fish[i]
            val s = f.spec
            f.t += h
            f.vx = s.speed * f.dir
            f.x += f.vx * h
            if (f.x > s.xMax) { f.x = s.xMax; f.dir = -1f }
            if (f.x < s.xMin) { f.x = s.xMin; f.dir = 1f }
            val y = s.y + 14f * sin(f.t * 2.1f + i)
            f.vy = (y - f.y) / h
            f.y = y
        }
    }

    /**
     * Shelves and fish are wide: a ring's hole can't pass over them as it can a peg. So
     * against them a ring is solid, checked at five points along its width.
     */
    private fun collideShelves() {
        for (i in 0 until rings.size) {
            val r = rings[i]
            var impact = 0f
            for (k in 0 until shelves.size) {
                val sh = shelves[k]
                if (r.x + SPAN + END_R < sh.left || r.x - SPAN - END_R > sh.right) continue
                if (r.y + SPAN + END_R < sh.top || r.y - SPAN - END_R > sh.bottom) continue
                for (q in 0..4) {
                    val f = q * 0.5f - 1f
                    val rx = r.endDx * f
                    val ry = r.endDy * f
                    val px = r.x + rx
                    val py = r.y + ry
                    val cx = px.coerceIn(sh.left, sh.right)
                    val cy = py.coerceIn(sh.top, sh.bottom)
                    var nx = px - cx
                    var ny = py - cy
                    val d = sqrt(nx * nx + ny * ny)
                    if (d >= END_R) continue
                    val pen: Float
                    if (d > 0.0001f) {
                        nx /= d; ny /= d; pen = END_R - d
                    } else {
                        // Inside the shelf: out through the nearer of top and bottom.
                        if (py - sh.top < sh.bottom - py) { nx = 0f; ny = -1f; pen = py - sh.top + END_R }
                        else { nx = 0f; ny = 1f; pen = sh.bottom - py + END_R }
                    }
                    impact = maxOf(impact, hitStatic(r, rx, ry, nx, ny, pen, WALL_BOUNCE))
                }
            }
            if (impact > 60f) events.wallHit((impact / 900f).coerceIn(0f, 1f))
        }
    }

    private fun collideFish() {
        for (i in 0 until rings.size) {
            val r = rings[i]
            var impact = 0f
            for (k in 0 until fish.size) {
                val f = fish[k]
                val half = f.spec.size * 0.32f
                val body = f.spec.size * FISH_THICKNESS
                val minD = body + END_R
                if (kotlin.math.abs(r.x - f.x) > SPAN + half + minD || kotlin.math.abs(r.y - f.y) > SPAN + minD) continue
                for (q in 0..4) {
                    val s = q * 0.5f - 1f
                    val rx = r.endDx * s
                    val ry = r.endDy * s
                    val px = r.x + rx
                    val py = r.y + ry
                    val cx = px.coerceIn(f.x - half, f.x + half)
                    var nx = px - cx
                    var ny = py - f.y
                    val d = sqrt(nx * nx + ny * ny)
                    if (d >= minD) continue
                    if (d < 0.0001f) { nx = 0f; ny = -1f } else { nx /= d; ny /= d }
                    impact = maxOf(impact, hitStatic(r, rx, ry, nx, ny, minD - d, FISH_BOUNCE, f.vx, f.vy))
                }
            }
            if (impact > 30f) events.fishHit((impact / 500f).coerceIn(0f, 1f))
        }
    }

    private fun collidePegs() {
        val minD = END_R + PEG_R
        for (i in 0 until rings.size) {
            val r = rings[i]
            var impact = 0f
            for (k in 0 until pegs.size) {
                val peg = pegs[k]
                if (kotlin.math.abs(r.x - peg.x) > SPAN + minD) continue
                for (e in 0..1) {
                    val s = if (e == 0) -1f else 1f
                    val rx = r.endDx * s
                    val ry = r.endDy * s
                    val px = r.x + rx
                    val py = r.y + ry
                    val cy = py.coerceIn(peg.tipY, HEIGHT)
                    var nx = px - peg.x
                    var ny = py - cy
                    val d = sqrt(nx * nx + ny * ny)
                    if (d >= minD) continue
                    if (d < 0.0001f) { nx = if (rx < 0f) -1f else 1f; ny = 0f } else { nx /= d; ny /= d }
                    impact = maxOf(impact, hitStatic(r, rx, ry, nx, ny, minD - d, PEG_BOUNCE))
                }
            }
            if (impact > 50f) events.pegHit((impact / 800f).coerceIn(0f, 1f))
        }
    }

    /**
     * Ring against ring. Only a thin peg fits through a hole: two rings can't pass through
     * each other, so here each ring is solid from end to end (a capsule).
     */
    private fun collideRings() {
        val minD = 2 * END_R
        val reach = 2 * SPAN + minD
        for (i in 0 until rings.size) {
            for (j in i + 1 until rings.size) {
                val a = rings[i]
                val b = rings[j]
                if (kotlin.math.abs(a.x - b.x) > reach || kotlin.math.abs(a.y - b.y) > reach) continue
                // Closest points between the two centre lines, as offsets along each ring.
                val d1x = 2 * a.endDx
                val d1y = 2 * a.endDy
                val d2x = 2 * b.endDx
                val d2y = 2 * b.endDy
                val p1x = a.x - a.endDx
                val p1y = a.y - a.endDy
                val p2x = b.x - b.endDx
                val p2y = b.y - b.endDy
                val rx0 = p1x - p2x
                val ry0 = p1y - p2y
                val aa = d1x * d1x + d1y * d1y
                val ee = d2x * d2x + d2y * d2y
                val ff = d2x * rx0 + d2y * ry0
                val cc = d1x * rx0 + d1y * ry0
                val bb = d1x * d2x + d1y * d2y
                val denom = aa * ee - bb * bb
                var sA = if (denom > 1e-3f) ((bb * ff - cc * ee) / denom).coerceIn(0f, 1f) else 0.5f
                var tB = (bb * sA + ff) / ee
                if (tB < 0f) { tB = 0f; sA = (-cc / aa).coerceIn(0f, 1f) }
                else if (tB > 1f) { tB = 1f; sA = ((bb - cc) / aa).coerceIn(0f, 1f) }
                val rax = p1x + d1x * sA - a.x
                val ray = p1y + d1y * sA - a.y
                val rbx = p2x + d2x * tB - b.x
                val rby = p2y + d2y * tB - b.y
                var nx = (b.x + rbx) - (a.x + rax)
                var ny = (b.y + rby) - (a.y + ray)
                val d = sqrt(nx * nx + ny * ny)
                if (d >= minD) continue
                if (d < 0.0001f) {
                    // Exactly crossing: push apart along the line between centres.
                    nx = b.x - a.x; ny = b.y - a.y
                    val l = sqrt(nx * nx + ny * ny)
                    if (l < 0.0001f) { nx = 0f; ny = 1f } else { nx /= l; ny /= l }
                } else { nx /= d; ny /= d }
                val half = (minD - d) * 0.5f
                a.x -= nx * half; a.y -= ny * half
                b.x += nx * half; b.y += ny * half
                val vax = a.vx - a.spin * ray
                val vay = a.vy + a.spin * rax
                val vbx = b.vx - b.spin * rby
                val vby = b.vy + b.spin * rbx
                val rel = (vbx - vax) * nx + (vby - vay) * ny
                if (rel >= 0f) continue
                val rna = rax * ny - ray * nx
                val rnb = rbx * ny - rby * nx
                val imp = -(1f + RING_BOUNCE) * rel / (2f + rna * rna / INERTIA + rnb * rnb / INERTIA)
                a.vx -= imp * nx; a.vy -= imp * ny
                a.spin -= rna * imp / INERTIA
                b.vx += imp * nx; b.vy += imp * ny
                b.spin += rnb * imp / INERTIA
                if (-rel > 50f) events.ringHit((-rel / 700f).coerceIn(0f, 1f))
            }
        }
    }

    /** Which peg each ring is on: the peg runs between its two ends, below the peg's tip. */
    private fun pegOf(r: Ring): Int {
        val ex = kotlin.math.abs(r.endDx)
        for (k in 0 until pegs.size) {
            val peg = pegs[k]
            if (r.y > peg.tipY && r.x - ex < peg.x && r.x + ex > peg.x) return k
        }
        return -1
    }

    private fun counts(r: Ring): Boolean {
        if (r.peg < 0) return false
        val c = pegs[r.peg].color
        return c < 0 || c == r.color
    }

    private fun countScored(): Int {
        var n = 0
        for (i in 0 until rings.size) {
            val r = rings[i]
            r.peg = pegOf(r)
            if (counts(r)) n++
        }
        return n
    }

    private fun updateScore(h: Float) {
        var n = 0
        var calm = true
        for (i in 0 until rings.size) {
            val r = rings[i]
            val was = r.peg
            r.peg = pegOf(r)
            if (r.peg >= 0 && was < 0) events.threaded()
            if (counts(r)) n++
            if (r.vx * r.vx + r.vy * r.vy > SETTLED_SPEED * SETTLED_SPEED) calm = false
        }
        if (n != scored) {
            scored = n
            events.scoredChanged(n, rings.size)
        }
        if (isSolved) return
        if (n == rings.size && calm) {
            solveHold += h
            if (solveHold >= SOLVE_HOLD) {
                isSolved = true
                events.solved(elapsed)
            }
        } else {
            solveHold = 0f
        }
    }

    companion object {
        const val PHYSICS_HZ = 240f
        const val STEP = 1f / PHYSICS_HZ
        const val WIDTH = 1000f
        const val HEIGHT = 1400f
        /** Centre of a ring to the middle of its plastic, and the plastic's radius. Outer diameter 2·(SPAN+END_R). */
        const val SPAN = 64f
        const val END_R = 13f
        const val PEG_R = 7f
        /** Where the jets come out, on the tank floor. */
        val NOZZLE_X = floatArrayOf(150f, 850f)
        const val NOZZLE_Y = HEIGHT

        /** Sinking: weight minus buoyancy, px/s², and water drag; terminal speed SINK / LINEAR_DRAG. */
        const val SINK = 520f
        const val LINEAR_DRAG = 2.6f
        const val ANGULAR_DRAG = 3f
        /** I / m: the mass sits in the ends. */
        const val INERTIA = SPAN * SPAN
        const val RIGHTING = 14f
        const val FLUTTER = 90f
        const val JET_FORCE = 5000f
        const val JET_WIDTH = 90f
        const val JET_SPREAD = 0.4f
        const val JET_REACH = 900f
        const val JET_FAN = 0.35f
        const val JET_FULL_TIME = 0.5f
        const val JET_LOW = 0.35f
        const val MAX_SPEED = 1500f
        const val MAX_SPIN = 22f
        const val WALL_BOUNCE = 0.3f
        const val PEG_BOUNCE = 0.25f
        const val RING_BOUNCE = 0.35f
        const val FRICTION = 0.3f
        const val FISH_BOUNCE = 0.5f
        /** A fish's body half-thickness, as a fraction of its length. */
        const val FISH_THICKNESS = 0.2f
        const val SETTLED_SPEED = 60f
        const val SOLVE_HOLD = 1f
        private const val PI_F = PI.toFloat()
    }
}
