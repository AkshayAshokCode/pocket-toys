package com.akshayashokcode.pockettoys.engine.pour

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A 2D particle liquid: double density relaxation (Clavet, Beaudoin and Poulin, 2005).
 * Each particle pushes its neighbours apart when they crowd and pulls them in when
 * they spread, which gives splashes, sloshing and a little surface tension.
 *
 * Units are the design canvas (1080 × 1920, y down) and seconds. Walls are capsules:
 * thick line segments with round ends. Allocates nothing per step.
 */
class Fluid(
    val capacity: Int,
    /** Interaction radius: particles closer than this push or pull each other. */
    val h: Float = 48f,
) {
    /** Particles keep this far from a wall's centre line, on top of the wall's own half-thickness. */
    val radius = 7f

    // Tuning, per substep at the reference substep length; see [step].
    var stiffness = 0.007f
    var nearStiffness = 0.021f
    var restDensity = restDensityFor(SPACING, h)
    /** Pulls neighbours' velocities together: thicker, calmer liquid. */
    var viscosity = 0.004f
    /**
     * How strongly drops pull each other together when spread out, as a share of the
     * rest density: surface tension. Too much and water hangs off walls in blobs.
     */
    var cohesion = 1f
    /** Share of sliding motion a wall takes off per substep: liquid clings a little. */
    var wallFriction = 0.02f

    var count = 0; private set
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val vx = FloatArray(capacity)
    val vy = FloatArray(capacity)
    private val px = FloatArray(capacity)
    private val py = FloatArray(capacity)

    /** Particles that left the play area since [clear]. */
    var lost = 0; private set
    /** The same, per [kind]. */
    val lostOfKind = IntArray(MAX_KINDS)

    // Walls: ax, ay, bx, by, half-thickness, packed.
    private var walls = FloatArray(0)
    private var wallCount = 0

    // Uniform grid over the play area, rebuilt every substep (counting sort).
    private val cols = ((MAX_X - MIN_X) / h).toInt() + 1
    private val rows = ((MAX_Y - MIN_Y) / h).toInt() + 1
    private val cellStart = IntArray(cols * rows + 1)
    private val cellOf = IntArray(capacity)
    private val sorted = IntArray(capacity)
    private val neighbours = IntArray(capacity * MAX_NEIGHBOURS)
    private val neighbourCount = IntArray(capacity)

    fun clear() {
        count = 0
        lost = 0
        lostOfKind.fill(0)
    }

    /** Adds a drop of liquid [kind] (its colour) at rest. */
    fun add(x0: Float, y0: Float, kind: Int = 0) {
        if (count == capacity) return
        x[count] = x0; y[count] = y0
        vx[count] = 0f; vy[count] = 0f
        this.kind[count] = kind
        solo[count] = -1
        count++
    }

    /** Which liquid each drop is. Different kinds don't pull on each other, so they don't mix. */
    val kind = IntArray(capacity)

    /** Replaces the walls: [segments] holds ax, ay, bx, by, halfThickness per wall. */
    fun setWalls(segments: FloatArray) {
        walls = segments.copyOf()
        wallCount = segments.size / 5
    }

    /**
     * Uses the first [n] walls of [segments] directly, without copying: for walls that
     * move every frame. The caller keeps the array and may rewrite it between steps.
     */
    fun useWalls(segments: FloatArray, n: Int, groups: IntArray? = null) {
        walls = segments
        wallCount = n
        wallGroups = groups
    }

    // Which container each wall belongs to, when walls come in groups.
    private var wallGroups: IntArray? = null

    /**
     * Per drop: -1 to meet every wall, or a group to meet only that group's walls. A drop
     * inside a container only touches that container, so a glass carried in front of
     * another passes it by instead of scooping its liquid.
     */
    val solo = IntArray(capacity) { -1 }

    /**
     * Advances [dt] seconds under gravity ([gx], [gy] in units/s²), in substeps of at
     * most [SUBSTEP] so the liquid stays stable at any frame rate.
     */
    fun step(dt: Float, gx: Float, gy: Float) {
        if (dt <= 0f) return
        val n = min(MAX_SUBSTEPS, max(1, ceil(dt / SUBSTEP).toInt()))
        val s = dt / n
        repeat(n) { substep(s, gx, gy) }
    }

    private fun substep(dt: Float, gx: Float, gy: Float) {
        // Relaxation constants were tuned at SUBSTEP; scale so shorter steps act the same.
        val scale = (dt / SUBSTEP) * (dt / SUBSTEP)
        val k = stiffness * scale * h
        val kn = nearStiffness * scale * h

        for (i in 0 until count) {
            vx[i] += gx * dt
            vy[i] += gy * dt
            px[i] = x[i]; py[i] = y[i]
            x[i] += vx[i] * dt
            y[i] += vy[i] * dt
        }

        findNeighbours()
        relax(k, kn)
        collide()

        val inv = 1f / dt
        for (i in 0 until count) {
            var ux = (x[i] - px[i]) * inv
            var uy = (y[i] - py[i]) * inv
            val sp2 = ux * ux + uy * uy
            if (sp2 > MAX_SPEED * MAX_SPEED) {
                val f = MAX_SPEED / sqrt(sp2)
                ux *= f; uy *= f
            }
            vx[i] = ux; vy[i] = uy
        }
        if (viscosity > 0f) smoothVelocities()
        removeLost()
    }

    private fun cellIndex(px: Float, py: Float): Int {
        val c = ((px - MIN_X) / h).toInt().coerceIn(0, cols - 1)
        val r = ((py - MIN_Y) / h).toInt().coerceIn(0, rows - 1)
        return r * cols + c
    }

    private fun findNeighbours() {
        cellStart.fill(0)
        for (i in 0 until count) {
            val c = cellIndex(x[i], y[i])
            cellOf[i] = c
            cellStart[c + 1]++
        }
        for (c in 0 until cols * rows) cellStart[c + 1] += cellStart[c]
        // cellStart[c] is now the first slot of cell c; fill using a running cursor.
        for (i in 0 until count) {
            val c = cellOf[i]
            sorted[cellStart[c]++] = i
        }
        // Undo the cursor walk: shift back by one cell.
        for (c in cols * rows downTo 1) cellStart[c] = cellStart[c - 1]
        cellStart[0] = 0

        // Which particles are close enough to a wall that a pair of theirs might cross it.
        for (i in 0 until count) {
            var near = false
            for (w in 0 until wallCount) {
                val o = w * 5
                val reach = h + walls[o + 4]
                if (x[i] >= min(walls[o], walls[o + 2]) - reach && x[i] <= max(walls[o], walls[o + 2]) + reach &&
                    y[i] >= min(walls[o + 1], walls[o + 3]) - reach && y[i] <= max(walls[o + 1], walls[o + 3]) + reach
                ) { near = true; break }
            }
            nearWall[i] = near
        }

        val h2 = h * h
        for (i in 0 until count) {
            var nc = 0
            val base = i * MAX_NEIGHBOURS
            val ci = cellOf[i]
            val cc = ci % cols
            val cr = ci / cols
            for (r in max(0, cr - 1)..min(rows - 1, cr + 1)) {
                for (c in max(0, cc - 1)..min(cols - 1, cc + 1)) {
                    val cell = r * cols + c
                    for (slot in cellStart[cell] until cellStart[cell + 1]) {
                        val j = sorted[slot]
                        if (j <= i) continue // each pair once
                        val dx = x[j] - x[i]
                        val dy = y[j] - y[i]
                        if (dx * dx + dy * dy < h2 && nc < MAX_NEIGHBOURS) {
                            // Water doesn't feel water through a wall: without this, liquid
                            // inside a jug held drops on its outside, stuck to the wall.
                            if (nearWall[i] && crossesWall(x[i], y[i], x[j], y[j])) continue
                            // Liquid in two different containers never meets, even where a
                            // carried glass passes in front of another.
                            if (solo[i] >= 0 && solo[j] >= 0 && solo[i] != solo[j]) continue
                            neighbours[base + nc++] = j
                        }
                    }
                }
            }
            neighbourCount[i] = nc
        }
    }

    private val nearWall = BooleanArray(capacity)

    /** Whether the line from ([ax], [ay]) to ([bx], [by]) crosses any wall's centre line. */
    private fun crossesWall(ax: Float, ay: Float, bx: Float, by: Float): Boolean {
        for (w in 0 until wallCount) {
            val o = w * 5
            val cx = walls[o]; val cy = walls[o + 1]
            val dx = walls[o + 2]; val dy = walls[o + 3]
            val d1 = (dx - cx) * (ay - cy) - (dy - cy) * (ax - cx)
            val d2 = (dx - cx) * (by - cy) - (dy - cy) * (bx - cx)
            if ((d1 > 0f) == (d2 > 0f)) continue // both ends on one side of the wall's line
            val d3 = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
            val d4 = (bx - ax) * (dy - ay) - (by - ay) * (dx - ax)
            if ((d3 > 0f) != (d4 > 0f)) return true
        }
        return false
    }

    // Densities accumulate over both members of each pair, so they need their own pass.
    private val rho = FloatArray(capacity)
    private val rhoNear = FloatArray(capacity)

    private fun relax(k: Float, kn: Float) {
        rho.fill(0f, 0, count)
        rhoNear.fill(0f, 0, count)
        for (i in 0 until count) {
            val base = i * MAX_NEIGHBOURS
            for (t in 0 until neighbourCount[i]) {
                val j = neighbours[base + t]
                val dx = x[j] - x[i]
                val dy = y[j] - y[i]
                val q = 1f - sqrt(dx * dx + dy * dy) / h
                if (q <= 0f) continue
                val q2 = q * q
                rho[i] += q2; rho[j] += q2
                val q3 = q2 * q
                rhoNear[i] += q3; rhoNear[j] += q3
            }
        }
        for (i in 0 until count) {
            val base = i * MAX_NEIGHBOURS
            for (t in 0 until neighbourCount[i]) {
                val j = neighbours[base + t]
                val dx = x[j] - x[i]
                val dy = y[j] - y[i]
                val r = sqrt(dx * dx + dy * dy)
                if (r < 1e-4f) continue
                val q = 1f - r / h
                if (q <= 0f) continue
                // Pressure of the pair: the mean of both ends keeps it symmetric.
                var p = max((rho[i] + rho[j]) * 0.5f - restDensity, -cohesion * restDensity)
                // Unlike liquids push but never pull: they keep apart like oil and water.
                if (kind[i] != kind[j] && p < 0f) p = 0f
                val pn = (rhoNear[i] + rhoNear[j]) * 0.5f
                val d = (k * p * q + kn * pn * q * q) * 0.5f / r
                val ox = dx * d
                val oy = dy * d
                x[i] -= ox; y[i] -= oy
                x[j] += ox; y[j] += oy
            }
        }
    }

    private fun collide() {
        for (w in 0 until wallCount) {
            val o = w * 5
            val ax = walls[o]; val ay = walls[o + 1]
            val bx = walls[o + 2]; val by = walls[o + 3]
            val reach = walls[o + 4] + radius
            val ex = bx - ax; val ey = by - ay
            val len2 = ex * ex + ey * ey
            val minX = min(ax, bx) - reach; val maxX = max(ax, bx) + reach
            val minY = min(ay, by) - reach; val maxY = max(ay, by) + reach
            val group = wallGroups?.get(w) ?: -1
            for (i in 0 until count) {
                val qx = x[i]; val qy = y[i]
                if (qx < minX || qx > maxX || qy < minY || qy > maxY) continue
                if (solo[i] >= 0 && group >= 0 && solo[i] != group) continue
                val t = if (len2 > 0f) (((qx - ax) * ex + (qy - ay) * ey) / len2).coerceIn(0f, 1f) else 0f
                val cx = ax + ex * t; val cy = ay + ey * t
                val dx = qx - cx; val dy = qy - cy
                val d2 = dx * dx + dy * dy
                if (d2 >= reach * reach) continue
                val d = sqrt(d2)
                val nx: Float; val ny: Float
                if (d > 1e-4f) { nx = dx / d; ny = dy / d } else { nx = -ey; ny = ex } // dead centre: any side
                val push = reach - d
                x[i] += nx * push
                y[i] += ny * push
                // Friction: take some of the sliding motion off, so liquid clings a little.
                val mx = x[i] - px[i]; val my = y[i] - py[i]
                val along = mx * -ny + my * nx
                x[i] -= -ny * along * wallFriction
                y[i] -= nx * along * wallFriction
            }
        }
    }

    private fun smoothVelocities() {
        val c = viscosity
        for (i in 0 until count) {
            val base = i * MAX_NEIGHBOURS
            for (t in 0 until neighbourCount[i]) {
                val j = neighbours[base + t]
                val dx = x[j] - x[i]
                val dy = y[j] - y[i]
                val q = 1f - sqrt(dx * dx + dy * dy) / h
                if (q <= 0f) continue
                val w = c * q
                val ddx = (vx[j] - vx[i]) * w
                val ddy = (vy[j] - vy[i]) * w
                vx[i] += ddx; vy[i] += ddy
                vx[j] -= ddx; vy[j] -= ddy
            }
        }
    }

    private fun removeLost() {
        var i = 0
        while (i < count) {
            if (x[i] < MIN_X + 1f || x[i] > MAX_X - 1f || y[i] > MAX_Y - 1f || y[i] < MIN_Y + 1f) {
                lostOfKind[kind[i]]++
                val last = --count
                x[i] = x[last]; y[i] = y[last]
                vx[i] = vx[last]; vy[i] = vy[last]
                kind[i] = kind[last]
                solo[i] = solo[last]
                px[i] = px[last]; py[i] = py[last]
                lost++
            } else i++
        }
    }

    companion object {
        /** Rest spacing between particles, in canvas units. */
        const val SPACING = 15f
        const val SUBSTEP = 1f / 240f
        const val MAX_SUBSTEPS = 24
        const val MAX_SPEED = 3500f
        const val MAX_NEIGHBOURS = 64
        const val MAX_KINDS = 8

        // Play area: anything leaving it is spilled.
        const val MIN_X = -150f
        const val MAX_X = 1230f
        const val MIN_Y = -600f
        const val MAX_Y = 2040f

        /** The density a particle sees in a hexagonal packing at [spacing]. */
        fun restDensityFor(spacing: Float, h: Float): Float {
            var sum = 0f
            val rowH = spacing * sqrt(3f) / 2f
            for (r in -8..8) for (c in -8..8) {
                if (r == 0 && c == 0) continue
                val ox = c * spacing + if (r % 2 != 0) spacing / 2f else 0f
                val oy = r * rowH
                val q = 1f - sqrt(ox * ox + oy * oy) / h
                if (q > 0f) sum += q * q
            }
            return sum
        }
    }
}
