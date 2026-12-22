package com.akshayashokcode.pockettoys.engine.pour

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * A container drawn as an open outline: the points run down one side, across the
 * bottom and up the other. The open top joins the last point back to the first.
 */
class Vessel(
    val points: FloatArray,
    val halfThickness: Float = 9f,
    /** How far above the rim liquid still counts as in this vessel (sloshing in a jug). */
    val reach: Float = 0f,
) {
    val size get() = points.size / 2

    // The outline closed across the top, raised by [reach].
    private val region: FloatArray = if (reach <= 0f) points else {
        val n = points.size
        points + floatArrayOf(points[n - 2], points[n - 1] - reach, points[0], points[1] - reach)
    }

    /** Whether ([px], [py]) lies inside the outline, its open top closed straight across. */
    fun contains(px: Float, py: Float): Boolean {
        val r = region
        val n = r.size / 2
        var inside = false
        var j = n - 1
        for (i in 0 until n) {
            val xi = r[2 * i]; val yi = r[2 * i + 1]
            val xj = r[2 * j]; val yj = r[2 * j + 1]
            if ((yi > py) != (yj > py) && px < (xj - xi) * (py - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        return inside
    }

    /** The wall segments, for the fluid: ax, ay, bx, by, halfThickness each. */
    fun walls(): FloatArray {
        val out = FloatArray((size - 1) * 5)
        for (i in 0 until size - 1) {
            out[i * 5] = points[2 * i]; out[i * 5 + 1] = points[2 * i + 1]
            out[i * 5 + 2] = points[2 * i + 2]; out[i * 5 + 3] = points[2 * i + 3]
            out[i * 5 + 4] = halfThickness
        }
        return out
    }
}

/**
 * One pouring puzzle: liquid starts in [jug]; fill [glass] to its line.
 *
 * @param drops particles of liquid in the jug at the start
 * @param target particles in the glass that reach the line
 * @param tolerance how many particles over or under the line still count
 */
class PourLevel(
    val name: String,
    val hint: String,
    val jug: Vessel,
    val glass: Vessel,
    val drops: Int,
    val target: Int,
    val tolerance: Int,
)

object PourLevels {
    val FIRST = PourLevel(
        name = "First Pour",
        hint = "tilt to pour. fill the glass to the line",
        // A wide, shallow pitcher, full almost to the lip on its upper right, its back
        // higher so it only pours one way.
        jug = Vessel(floatArrayOf(50f, 500f, 64f, 760f, 506f, 760f, 520f, 566f, 576f, 552f), reach = 260f),
        // A tall tumbler, a little wider at the top, below and right of the spout.
        glass = Vessel(floatArrayOf(545f, 920f, 565f, 1400f, 825f, 1400f, 845f, 920f)),
        drops = 330,
        target = 160,
        tolerance = 12,
    )
}

/** Where a run stands. */
enum class PourState { POURING, SOLVED, OUT }

/**
 * The game around the liquid: a level's vessels, gravity from the phone, and the
 * rules (fill to the line, spill as little as possible).
 */
class PourTable(level: PourLevel, h: Float = 48f) {
    var level = level; private set
    val fluid = Fluid(1200, h)

    var state = PourState.POURING; private set
    var elapsed = 0f; private set
    var inGlass = 0; private set
    var inJug = 0; private set
    /** Drops in neither vessel and still moving: falling, splashing, pouring. */
    var airborne = 0; private set
    val spilled get() = fluid.lost

    /** The fill line's height on the canvas, from [target] and how tightly liquid packs. */
    var lineY = 0f; private set
    /** The band around the line that still counts, top and bottom. */
    var bandTop = 0f; private set
    var bandBottom = 0f; private set

    private var settled = 0f
    private var started = false

    init { load(level) }

    fun load(level: PourLevel) {
        this.level = level
        restart()
    }

    fun restart() {
        val lv = level
        state = PourState.POURING
        elapsed = 0f
        settled = 0f
        started = false
        fluid.clear()
        val walls = lv.jug.walls() + lv.glass.walls()
        fluid.setWalls(walls)
        fillJug(lv)
        lineY = heightFor(lv.target)
        bandTop = heightFor(lv.target + lv.tolerance)
        bandBottom = heightFor(lv.target - lv.tolerance)
        count()
    }

    /** Stacks the jug from the bottom up in a hexagonal packing. */
    private fun fillJug(lv: PourLevel) {
        val spacing = Fluid.SPACING
        val rowH = spacing * sqrt(3f) / 2f
        val inset = lv.jug.halfThickness + fluid.radius + 1f
        var y = bottomOf(lv.jug) - inset
        var row = 0
        while (fluid.count < lv.drops && y > -500f) {
            val (left, right) = widthAt(lv.jug, y)
            var x = left + inset + if (row % 2 == 1) spacing / 2f else 0f
            while (x <= right - inset && fluid.count < lv.drops) {
                fluid.add(x, y)
                x += spacing
            }
            y -= rowH
            row++
        }
    }

    /**
     * Steps the liquid [dt] seconds under the phone's gravity ([gx], [gy] in m/s², screen
     * axes: +x right edge down, +y bottom edge down).
     */
    fun update(dt: Float, gx: Float, gy: Float) {
        val scale = GRAVITY / 9.80665f
        // The liquid runs faster than the clock: see TIME_SCALE.
        fluid.step(dt * TIME_SCALE, gx * scale, gy * scale)
        count()
        if (state != PourState.POURING) return
        if (!started && airborne > 0) started = true
        if (started) elapsed += dt

        val lv = level
        val onLine = abs(inGlass - lv.target) <= lv.tolerance
        settled = if (onLine && airborne <= 2 && calmInGlass()) settled + dt else 0f
        if (settled >= SETTLE_SECONDS) state = PourState.SOLVED
        else if (airborne == 0 && inGlass + inJug < lv.target - lv.tolerance) state = PourState.OUT
    }

    /** 1 to 3 stars for a solve: the less spilled, the more. */
    fun stars(): Int {
        val share = spilled.toFloat() / level.drops
        return when {
            share <= THREE_STAR_SPILL -> 3
            share <= TWO_STAR_SPILL -> 2
            else -> 1
        }
    }

    private fun count() {
        var g = 0
        var j = 0
        var air = 0
        val lv = level
        val f = fluid
        for (i in 0 until f.count) {
            val x = f.x[i]; val y = f.y[i]
            when {
                lv.glass.contains(x, y) -> g++
                lv.jug.contains(x, y) -> j++
                // Still moving: on its way somewhere. A drop at rest (hanging off the spout,
                // sitting on a rim) is going nowhere and doesn't hold up the finish.
                f.vx[i] * f.vx[i] + f.vy[i] * f.vy[i] > RESTING_SPEED * RESTING_SPEED -> air++
            }
        }
        inGlass = g; inJug = j
        airborne = air
    }

    private fun calmInGlass(): Boolean {
        val lv = level
        var fastest = 0f
        for (i in 0 until fluid.count) {
            if (!lv.glass.contains(fluid.x[i], fluid.y[i])) continue
            fastest = max(fastest, fluid.vx[i] * fluid.vx[i] + fluid.vy[i] * fluid.vy[i])
        }
        return fastest < CALM_SPEED * CALM_SPEED
    }

    /** The surface height [drops] particles settle at in the glass. */
    private fun heightFor(drops: Int): Float {
        val area = drops * AREA_PER_DROP
        val glass = level.glass
        val wall = glass.halfThickness
        var y = bottomOf(glass) - wall
        var filled = 0f
        while (filled < area && y > 0f) {
            val (l, r) = widthAt(glass, y)
            filled += max(0f, r - l - 2 * wall)
            y -= 1f
        }
        return y
    }

    private fun bottomOf(v: Vessel): Float {
        var b = -1e9f
        for (i in 0 until v.size) b = max(b, v.points[2 * i + 1])
        return b
    }

    /** The inside's left and right edges at height [y], from the outline's two sides. */
    private fun widthAt(v: Vessel, y: Float): Pair<Float, Float> {
        var left = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        for (i in 0 until v.size - 1) {
            val ax = v.points[2 * i]; val ay = v.points[2 * i + 1]
            val bx = v.points[2 * i + 2]; val by = v.points[2 * i + 3]
            if ((ay <= y && by >= y) || (by <= y && ay >= y)) {
                val x = if (ay == by) (ax + bx) / 2f else ax + (bx - ax) * (y - ay) / (by - ay)
                if (x < left) left = x
                if (x > right) right = x
            }
        }
        return left to right
    }

    companion object {
        /** Canvas units per (simulated) second² for 1 g. */
        const val GRAVITY = 2600f
        /**
         * Simulated seconds per real second. At 1 the liquid felt floaty, like low gravity:
         * on a phone the jug is a few centimetres wide, where real water moves 4 to 5 times
         * faster than that. Speeding the whole simulation up keeps it just as stable (every
         * step is the same) while it falls and sloshes like water. Same as gravity × 6.25.
         */
        const val TIME_SCALE = 1.7f
        /** How much canvas area one settled particle fills; measured by FluidTest. */
        var AREA_PER_DROP = 241f
        const val SETTLE_SECONDS = 0.8f
        const val CALM_SPEED = 140f
        const val RESTING_SPEED = 40f
        const val THREE_STAR_SPILL = 0.04f
        const val TWO_STAR_SPILL = 0.15f
    }
}
