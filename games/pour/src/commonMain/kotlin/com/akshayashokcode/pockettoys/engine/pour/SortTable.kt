package com.akshayashokcode.pockettoys.engine.pour

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * A glass tube that can be picked up, moved and tipped. In its own frame the mouth's
 * centre is the origin, the walls run down to [height], and it is [width] across
 * (wall centre to wall centre). Its pose places that frame in the world: [x], [y] is
 * where the mouth's centre is, [angle] (radians) turns it clockwise on screen.
 */
class Tube(val width: Float = 170f, val height: Float = 420f, val half: Float = 9f) {
    var x = 0f; private set
    var y = 0f; private set
    var angle = 0f; private set

    /** Where it stands on the shelf: mouth centre. */
    var homeX = 0f
    var homeY = 0f

    private val cosA get() = cos(angle)
    private val sinA get() = sin(angle)

    // The outline in the tube's frame: down one side, round the bottom, up the other.
    private val local: FloatArray = run {
        val w = width / 2f
        val r = 30f
        floatArrayOf(
            -w, 0f, -w, height - r, -w + r * 0.3f, height - r * 0.3f, -w + r, height,
            w - r, height, w - r * 0.3f, height - r * 0.3f, w, height - r, w, 0f,
        )
    }
    val points = local.size / 2

    fun place(x: Float, y: Float, angle: Float) {
        this.x = x; this.y = y; this.angle = angle
    }

    /** Point [i] of the outline, in the world. */
    fun worldX(i: Int) = x + local[2 * i] * cosA - local[2 * i + 1] * sinA
    fun worldY(i: Int) = y + local[2 * i] * sinA + local[2 * i + 1] * cosA

    /**
     * Writes the walls (ax, ay, bx, by, half) into [out] from [at]; returns how many.
     * With [lid], a last wall closes the mouth.
     */
    fun writeWalls(out: FloatArray, at: Int, lid: Boolean = false): Int {
        val c = cosA; val s = sinA
        for (i in 0 until points - 1) {
            val o = (at + i) * 5
            val ax = local[2 * i]; val ay = local[2 * i + 1]
            val bx = local[2 * i + 2]; val by = local[2 * i + 3]
            out[o] = x + ax * c - ay * s; out[o + 1] = y + ax * s + ay * c
            out[o + 2] = x + bx * c - by * s; out[o + 3] = y + bx * s + by * c
            out[o + 4] = half
        }
        if (!lid) return points - 1
        val o = (at + points - 1) * 5
        val w = width / 2f
        out[o] = x + w * c; out[o + 1] = y + w * s
        out[o + 2] = x - w * c; out[o + 3] = y - w * s
        out[o + 4] = half
        return points
    }

    /** Whether a world point is inside the tube (or just above its mouth). */
    fun contains(px: Float, py: Float, reach: Float = 60f): Boolean {
        val dx = px - x; val dy = py - y
        val lx = dx * cosA + dy * sinA
        val ly = -dx * sinA + dy * cosA
        return abs(lx) < width / 2f && ly > -reach && ly < height
    }

    /** Converts a world point to the tube's frame. */
    fun toLocalX(px: Float, py: Float) = (px - x) * cosA + (py - y) * sinA
    fun toLocalY(px: Float, py: Float) = -(px - x) * sinA + (py - y) * cosA
}

/**
 * One sorting puzzle: each tube's layers of liquid, bottom first, as colour indices;
 * an empty list is an empty tube.
 */
class SortLevel(
    val name: String,
    val hint: String,
    val tubes: List<List<Int>>,
    /** Drops per layer. */
    val layer: Int = 60,
    val colours: Int = 2,
)

object SortLevels {
    val FIRST = SortLevel(
        name = "Two Colours",
        hint = "drag a tube onto another, tilt to pour",
        tubes = listOf(listOf(0, 1, 0), listOf(1, 0, 1), emptyList()),
    )
}

/** What the player is doing with a tube. */
enum class Hold { NONE, CARRY, POUR, HOME }

/**
 * Tubes of coloured liquids that don't mix. Drag a tube onto another to hold it over
 * it; tilt the phone to tip it (further than the phone, the way a hand tips a glass);
 * tap to put it back. Tap a tube that holds one colour to put its lid on: a lid only
 * fits a sorted tube, and pops off anything else. Solved when every colour is capped
 * in a tube of its own.
 */
class SortTable(level: SortLevel) {
    var level = level; private set
    val fluid = Fluid(1200)
    val tubes = ArrayList<Tube>()

    /** The tube in the player's hand, or -1. */
    var held = -1; private set
    var hold = Hold.NONE; private set
    /** The tube [held] is pouring into, and which way: +1 pours rightwards. */
    var target = -1; private set
    var side = 1; private set

    /** Lids: whether each tube is capped; seconds since its lid went on, or last popped off. */
    val capped = BooleanArray(MAX_TUBES)
    val lidTime = FloatArray(MAX_TUBES) { 99f }
    val popTime = FloatArray(MAX_TUBES) { 99f }
    /** Lids put on, and lids that popped off an unsorted tube. */
    var caps = 0; private set
    var pops = 0; private set

    var solved = false; private set
    var elapsed = 0f; private set
    var pours = 0; private set
    val spilled get() = fluid.lost

    private val walls = FloatArray(MAX_TUBES * 9 * 5)
    private val wallGroups = IntArray(MAX_TUBES * 9)
    /** The tube last poured into: its rim eases near misses in. */
    private var catching = -1
    /** A tube the finger is on that is not yet lifted: a tap, unless it drags or lingers. */
    private var pending = -1
    private var pendingX = 0f
    private var pendingT = 0f
    private val carried = BooleanArray(1200)
    private var startX = 0f; private var startY = 0f; private var startA = 0f
    private var endX = 0f; private var endY = 0f; private var endA = 0f
    private var moveT = 1f
    private var carryX = 0f
    private var settled = 0f
    private var tilt = 0f
    private var started = false
    private val initial = IntArray(Fluid.MAX_KINDS)
    /** Moves still to come after the current one: x, y, angle, seconds. */
    private val queue = ArrayDeque<FloatArray>()

    init { load(level) }

    fun load(level: SortLevel) {
        this.level = level
        restart()
    }

    fun restart() {
        val lv = level
        fluid.clear()
        tubes.clear()
        held = -1; hold = Hold.NONE; target = -1
        queue.clear()
        solved = false; elapsed = 0f; pours = 0; settled = 0f; started = false
        capped.fill(false); lidTime.fill(99f); popTime.fill(99f)
        caps = 0; pops = 0; pending = -1; catching = -1
        initial.fill(0)
        val n = lv.tubes.size
        for (i in 0 until n) {
            val t = Tube()
            t.homeX = SLOT_SPAN * (i + 0.5f) / n + (1080f - SLOT_SPAN) / 2f
            t.homeY = SHELF_Y - t.height
            t.place(t.homeX, t.homeY, 0f)
            tubes += t
            fill(t, lv.tubes[i], lv.layer)
        }
        writeWalls()
    }

    /** Stacks [layers] of liquid in [t] from the bottom, hexagonally packed. */
    private fun fill(t: Tube, layers: List<Int>, perLayer: Int) {
        val spacing = Fluid.SPACING
        val rowH = spacing * sqrt(3f) / 2f
        val inset = t.half + fluid.radius + 1f
        var y = t.y + t.height - inset
        var row = 0
        for (colour in layers) {
            var placed = 0
            while (placed < perLayer) {
                var x = t.x - t.width / 2f + inset + if (row % 2 == 1) spacing / 2f else 0f
                while (x <= t.x + t.width / 2f - inset && placed < perLayer) {
                    fluid.add(x, y, colour)
                    placed++
                    x += spacing
                }
                y -= rowH
                row++
            }
            initial[colour] += perLayer
        }
    }

    // ── Input, in design units ──────────────────────────────────────────────────

    /**
     * A finger comes down: on a tube, it is a tap (lid) unless it drags or lingers (pick
     * up); while holding a tube, it puts it back.
     */
    fun press(px: Float, py: Float) {
        if (solved) return
        if (hold == Hold.POUR || hold == Hold.CARRY) { goHome(); return }
        if (hold != Hold.NONE) return
        for (i in tubes.indices) {
            val t = tubes[i]
            if (abs(px - t.x) < t.width / 2f + 20f && py > t.y - 80f && py < t.y + t.height + 30f) {
                pending = i
                pendingX = px
                pendingT = 0f
                return
            }
        }
    }

    /** The finger moves: a carried tube follows it sideways. */
    fun drag(px: Float) {
        if (pending >= 0 && abs(px - pendingX) > DRAG_START) pickUp(pending, px)
        if (hold == Hold.CARRY) carryX = px.coerceIn(120f, 960f)
    }

    private fun pickUp(i: Int, px: Float) {
        pending = -1
        // A capped tube is finished: it stays on the shelf.
        if (capped[i]) return
        val t = tubes[i]
        held = i
        hold = Hold.CARRY
        carryX = px
        moveTo(t.x, CARRY_Y, 0f, 0.15f)
    }

    /** Puts the lid on tube [i] if it holds one colour; otherwise the lid pops off. */
    private fun tap(i: Int) {
        if (capped[i]) return
        if (isDone(i)) {
            capped[i] = true
            lidTime[i] = 0f
            caps++
        } else {
            popTime[i] = 0f
            pops++
        }
    }

    /** The finger lifts: a tap caps; over another tube, start pouring into it; anywhere else, put it back. */
    fun release() {
        if (pending >= 0) {
            val i = pending
            pending = -1
            tap(i)
            return
        }
        if (hold != Hold.CARRY) return
        val t = tubes[held]
        var best = -1
        var bestD = Float.MAX_VALUE
        for (i in tubes.indices) {
            if (i == held || capped[i]) continue
            val d = abs(tubes[i].homeX - t.x)
            if (d < bestD) { bestD = d; best = i }
        }
        if (best >= 0 && bestD < TARGET_RANGE) {
            target = best
            catching = best
            val tt = tubes[best]
            // Pour from whichever side the tube came from, but never off the screen.
            side = if (t.homeX < tt.homeX) 1 else -1
            if (tt.homeX < 300f) side = -1
            if (tt.homeX > 780f) side = 1
            hold = Hold.POUR
            aim = 0f
            landing = tt.homeX
            pours++
            started = true
            val (lx, ly, a) = pourPose(0f)
            moveTo(lx, ly, a, 0.25f)
        } else goHome()
    }

    /** Back to its slot the way a hand does it: up and upright, across, then down. */
    private fun goHome() {
        val t = tubes[held]
        hold = Hold.HOME
        target = -1
        queue.clear()
        moveTo(t.x, min(t.y, CARRY_Y), 0f, 0.22f)
        queue.addLast(floatArrayOf(t.homeX, CARRY_Y, 0f, 0.1f + abs(t.homeX - t.x) / 2400f))
        queue.addLast(floatArrayOf(t.homeX, t.homeY, 0f, 0.2f))
    }

    // ── Motion ───────────────────────────────────────────────────────────────────

    /** Glides the held tube to a pose, carrying the liquid inside with it. */
    private fun moveTo(x: Float, y: Float, a: Float, seconds: Float) {
        val t = tubes[held]
        startX = t.x; startY = t.y; startA = t.angle
        endX = x; endY = y; endA = a
        moveT = 0f
        moveSeconds = seconds
        for (i in 0 until fluid.count) carried[i] = owns(t, i, 30f)
    }
    private var moveSeconds = 0.2f

    /** How far the hand has shifted the lip to keep the stream landing in the target. */
    private var aim = 0f
    private var landing = 0f
    /** Whether the hand steers the stream (off only to calibrate it). */
    var steering = true

    /**
     * Predicts where the drops in the air will cross the target's mouth and slides the
     * lip to centre them: a steady hand keeps the stream in the glass.
     */
    private fun steer(dt: Float, gx: Float, gy: Float) {
        val tt = tubes[target]
        val mouth = tt.homeY
        val f = fluid
        var sum = 0f
        var n = 0
        for (i in 0 until f.count) {
            if (f.solo[i] >= 0 || f.y[i] > mouth) continue
            // Solve y + vy t + gy t²/2 = mouth for the first t > 0.
            val a = 0.5f * gy
            val b = f.vy[i]
            val c = f.y[i] - mouth
            val disc = b * b - 4 * a * c
            if (a <= 1f || disc < 0f) continue
            val t = (-b + sqrt(disc)) / (2 * a)
            if (t <= 0f || t > 1.2f) continue
            sum += f.x[i] + f.vx[i] * t + 0.5f * gx * t * t
            n++
        }
        if (n < 3) return
        // Average the predicted landing over a moment, and leave small misses alone.
        landing += (sum / n - landing) * (1f - exp(-dt / LANDING_SMOOTH))
        val miss = landing - tt.homeX
        val beyond = if (miss > AIM_SLACK) miss - AIM_SLACK else if (miss < -AIM_SLACK) miss + AIM_SLACK else 0f
        aim = (aim - beyond * AIM_GAIN * dt).coerceIn(-MAX_AIM, MAX_AIM)
    }

    /** Moves the held tube to a pose, taking the [carried] drops along rigidly. */
    private fun setPose(x: Float, y: Float, a: Float, carry: Boolean) {
        val t = tubes[held]
        if (carry) {
            val c = cos(a); val s = sin(a)
            val f = fluid
            for (i in 0 until f.count) {
                if (!carried[i]) continue
                val lx = t.toLocalX(f.x[i], f.y[i])
                val ly = t.toLocalY(f.x[i], f.y[i])
                f.x[i] = x + lx * c - ly * s
                f.y[i] = y + lx * s + ly * c
            }
        }
        t.place(x, y, a)
    }

    /**
     * Where the pouring tube sits for a phone tilt of [phi] radians: its lip just inside
     * the target's rim, lifted clear, turned [TIP] times the phone's tilt past its rest
     * angle. As the phone tilts the stream drifts with gravity, so the hand moves the
     * lip back to keep it over the target, as anyone would.
     */
    private fun pourPose(phi: Float): Triple<Float, Float, Float> {
        val t = tubes[held]
        val tt = tubes[target]
        val s = side
        val tip = (REST_TIP + TIP * phi * s).coerceIn(0f, MAX_TIP)
        val lipY = tt.homeY - LIFT
        val drift = LIFT * tan(phi.coerceIn(-0.7f, 0.7f)) * DRIFT_FOLLOW
        // The stream leaves just past the lip: aim it at the target's middle.
        // Where the stream would land at this tilt (measured), moved back over the target.
        val throwX = s * throwAt(abs(phi) * 180f / PI.toFloat())
        val lipX = tt.homeX - s * LIP_INSET - drift - (if (steering) throwX else 0f) + aim
        // The lip is at (s·w/2, 0) in the tube's frame; put it at (lipX, lipY).
        val a = s * tip
        val lx = s * t.width / 2f
        val x = lipX - lx * cos(a)
        val y = lipY - lx * sin(a)
        return Triple(x, y, a)
    }

    // ── Frame ────────────────────────────────────────────────────────────────────

    /** One frame: [gx], [gy] is the phone's gravity in screen axes (m/s²). */
    fun update(dt: Float, gx: Float, gy: Float) {
        // A hand is steadier than the sensor: follow the tilt smoothly, not every tremor.
        val raw = atan2(gx, gy)
        tilt += (raw - tilt) * (1f - exp(-dt / TILT_SMOOTH))
        for (i in tubes.indices) { lidTime[i] += dt; popTime[i] += dt }
        if (pending >= 0) {
            pendingT += dt
            if (pendingT > HOLD_START) pickUp(pending, pendingX)
        }
        if (held >= 0) {
            val t = tubes[held]
            if (moveT < 1f) {
                moveT = min(1f, moveT + dt / moveSeconds)
                val e = ease(moveT)
                val tx = if (hold == Hold.POUR) pourPose(tilt).first else endX
                val ty = if (hold == Hold.POUR) pourPose(tilt).second else endY
                val ta = if (hold == Hold.POUR) pourPose(tilt).third else endA
                val cx = if (hold == Hold.CARRY) carryX else tx
                setPose(startX + (cx - startX) * e, startY + (ty - startY) * e, startA + (ta - startA) * e, carry = true)
                if (moveT >= 1f && queue.isNotEmpty()) {
                    val m = queue.removeFirst()
                    moveTo(m[0], m[1], m[2], m[3])
                } else if (moveT >= 1f && hold == Hold.HOME) { hold = Hold.NONE; held = -1 }
            } else when (hold) {
                // Follows the finger, liquid and all.
                Hold.CARRY -> {
                    recarry(t)
                    setPose(t.x + (carryX - t.x) * min(1f, dt * 18f), CARRY_Y, 0f, carry = true)
                }
                // Tips with the phone. The liquid inside turns with the glass (walls that
                // swept through it would fling it out); gravity then runs it to the mouth.
                Hold.POUR -> {
                    val scaleG = PourTable.GRAVITY / 9.80665f
                    if (steering) steer(dt, gx * scaleG, gy * scaleG)
                    val (x, y, a) = pourPose(tilt)
                    // Glide toward that pose, the way a hand moves: no jumps, no jitter.
                    val k = 1f - exp(-dt / POSE_SMOOTH)
                    val maxStep = MAX_TURN * dt
                    recarry(t)
                    setPose(
                        t.x + (x - t.x) * k, t.y + (y - t.y) * k,
                        t.angle + ((a - t.angle) * k).coerceIn(-maxStep, maxStep), carry = true,
                    )
                }
                else -> {}
            }
        }
        writeWalls()
        catchDrops(dt)
        val scale = PourTable.GRAVITY / 9.80665f
        fluid.step(dt, gx * scale, gy * scale)
        if (started && !solved) elapsed += dt
        checkSolved(dt)
    }

    /**
     * A forgiving rim: drops falling just beside an open tube's mouth are eased in, so the
     * tail of a stream and the last drips land where the pour was going. Spills come from
     * tipping too far, not from a near miss. Only the tube last poured into catches:
     * a stream crossing another tube on its way is left alone.
     */
    private fun catchDrops(dt: Float) {
        val ti = catching
        if (ti < 0 || ti == held || capped[ti]) return
        val f = fluid
        val k = min(1f, dt * CATCH_RATE)
        run {
            val t = tubes[ti]
            val reach = t.width / 2f + CATCH
            for (i in 0 until f.count) {
                if (f.solo[i] >= 0 || f.vy[i] <= 0f) continue
                val above = t.y - f.y[i]
                if (above < 0f || above > CATCH_HEIGHT) continue
                val dx = f.x[i] - t.x
                if (abs(dx) > reach) continue
                // Where it would cross the mouth; only a miss is nudged, to just inside.
                val time = max(0.05f, above / f.vy[i])
                val lands = dx + f.vx[i] * time
                val inside = t.width / 2f - CATCH_INSET
                if (abs(lands) <= inside || abs(lands) > reach + 40f) continue
                val goal = lands.coerceIn(-inside, inside)
                val want = (goal - dx) / time
                f.vx[i] += (want - f.vx[i]) * k
            }
        }
    }

    /** Marks the drops inside [t] (not those already out of its mouth). */
    private fun recarry(t: Tube) {
        for (i in 0 until fluid.count) carried[i] = owns(t, i, 0f)
    }

    /** Whether drop [i] is [t]'s own liquid: inside it, and not another tube's it is passing in front of. */
    private fun owns(t: Tube, i: Int, reach: Float): Boolean {
        val f = fluid
        if (!t.contains(f.x[i], f.y[i], reach)) return false
        val o = f.solo[i]
        return o < 0 || tubes[o] === t
    }

    private fun writeWalls() {
        var n = 0
        for (k in tubes.indices) {
            val m = tubes[k].writeWalls(walls, n, lid = capped[k])
            for (w in n until n + m) wallGroups[w] = k
            n += m
        }
        fluid.useWalls(walls, n, wallGroups)
        // Drops inside a tube belong to it and only meet its walls; drops in the air meet all.
        val f = fluid
        for (i in 0 until f.count) {
            var owner = -1
            for (k in tubes.indices) if (tubes[k].contains(f.x[i], f.y[i], 0f)) { owner = k; break }
            // Inside two at once (a carried tube in front of another): keep what it had.
            if (owner >= 0 && f.solo[i] >= 0 && f.solo[i] != owner && tubes[f.solo[i]].contains(f.x[i], f.y[i], 0f)) owner = f.solo[i]
            f.solo[i] = owner
        }
    }

    // ── Rules ────────────────────────────────────────────────────────────────────

    /** Drops of each colour in each tube: [tube * MAX_KINDS + colour]. */
    val counts = IntArray(16 * Fluid.MAX_KINDS)

    /** Whether tube [i] holds one colour, nearly all of it. */
    fun isDone(i: Int): Boolean {
        val o = i * Fluid.MAX_KINDS
        var total = 0
        var best = 0
        var bestC = 0
        for (c in 0 until level.colours) {
            total += counts[o + c]
            if (counts[o + c] > best) { best = counts[o + c]; bestC = c }
        }
        if (total < 5) return false
        val left = initial[bestC] - fluid.lostOfKind[bestC]
        // Most of the colour must still be here: spilling it all doesn't count as sorting.
        return best >= total * PURE && best >= left * GATHERED && best >= initial[bestC] * KEPT
    }

    /** Drops outside every tube and still moving: a pour in flight. */
    var airborne = 0; private set

    private fun countTubes() {
        counts.fill(0)
        var air = 0
        val f = fluid
        for (k in 0 until f.count) {
            var inside = false
            for (i in tubes.indices) {
                if (tubes[i].contains(f.x[k], f.y[k], 0f)) {
                    counts[i * Fluid.MAX_KINDS + f.kind[k]]++
                    inside = true
                    break
                }
            }
            if (!inside && f.vx[k] * f.vx[k] + f.vy[k] * f.vy[k] > 40f * 40f) air++
        }
        airborne = air
    }

    private fun checkSolved(dt: Float) {
        countTubes()
        if (solved || hold != Hold.NONE) { settled = 0f; return }
        var done = 0
        for (i in tubes.indices) if (capped[i]) done++
        // Let the last lid land before calling it.
        settled = if (done >= level.colours) settled + dt else 0f
        if (settled > SETTLE) solved = true
    }

    /** Whether tube [i] is sorted and waiting for its lid. */
    fun readyToCap(i: Int) = !capped[i] && hold == Hold.NONE && isDone(i)

    /** The colour tube [i] holds most of, or -1 if it is empty. */
    fun colourOf(i: Int): Int {
        val o = i * Fluid.MAX_KINDS
        var best = 0
        var c = -1
        for (k in 0 until level.colours) if (counts[o + k] > best) { best = counts[o + k]; c = k }
        return c
    }

    /** 1 to 3 stars: fewer pours, less spilt and no lid on an unsorted tube is better. */
    fun stars(): Int {
        val share = spilled.toFloat() / max(1, initial.sum())
        return when {
            share <= 0.03f && pours <= par() && pops == 0 -> 3
            share <= 0.1f && pops <= 1 -> 2
            else -> 1
        }
    }

    /** The fewest pours a clean solve takes: a rough guide for now. */
    fun par() = level.tubes.sumOf { it.size } - level.colours + 1

    /** How far right of the lip a full tube's stream lands at [deg] of tilt: measured. */
    private fun throwAt(deg: Float): Float {
        val d = THROW_DEG
        if (deg <= d[0]) return THROW[0]
        for (i in 1 until d.size) {
            if (deg <= d[i]) return THROW[i - 1] + (THROW[i] - THROW[i - 1]) * (deg - d[i - 1]) / (d[i] - d[i - 1])
        }
        return THROW.last()
    }

    private fun ease(t: Float) = t * t * (3f - 2f * t)

    companion object {
        const val SHELF_Y = 1490f
        const val SLOT_SPAN = 900f
        /** Where a carried tube rides: its bottom clear of the others' mouths. */
        const val CARRY_Y = 560f
        /** Lip height above the target's mouth while pouring. */
        const val LIFT = 200f
        const val LIP_INSET = 16f
        const val TARGET_RANGE = 220f
        /** The tube's tip at a level phone, and how many times the phone's tilt it adds. */
        val REST_TIP = (35.0 * PI / 180).toFloat()
        const val TIP = 3f
        val MAX_TIP = (165.0 * PI / 180).toFloat()
        /** How fast a hand turns a tube, radians per second. */
        const val MAX_TURN = 4f
        const val DRIFT_FOLLOW = 0.3f
        const val AIM_GAIN = 1.5f
        const val AIM_SLACK = 25f
        private val THROW_DEG = floatArrayOf(0f, 9f, 12f, 14f, 16f, 18f, 20f, 24f, 28f)
        private val THROW = floatArrayOf(0f, 0f, 112f, 176f, 207f, 248f, 274f, 286f, 269f)
        /** Smoothing time constants, seconds. */
        const val TILT_SMOOTH = 0.12f
        const val POSE_SMOOTH = 0.08f
        const val LANDING_SMOOTH = 0.2f
        const val MAX_AIM = 320f
        const val PURE = 0.92f
        const val GATHERED = 0.85f
        const val KEPT = 0.6f
        const val SETTLE = 0.6f
        const val MAX_TUBES = 16
        /** The forgiving rim: how far beside the mouth and how high above it drops are eased in. */
        const val CATCH = 55f
        const val CATCH_HEIGHT = 160f
        const val CATCH_INSET = 30f
        const val CATCH_RATE = 12f
        /** A press becomes a pick-up once it moves this far or lasts this long; else it is a tap. */
        const val DRAG_START = 30f
        const val HOLD_START = 0.25f
    }
}
