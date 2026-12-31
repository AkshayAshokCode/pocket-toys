package com.akshayashokcode.pockettoys.ringtoss

import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank
import kotlin.math.sin
import kotlin.random.Random

/**
 * Decorative bubbles: streams from the jets, and the odd one from the floor. They rise
 * against the tank's "down", so they lean when the phone tips. A fixed pool; no
 * allocation per frame.
 */
class Bubbles(private val capacity: Int = 240, private val random: Random = Random.Default) {
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val r = FloatArray(capacity)
    private val vx = FloatArray(capacity)
    private val vy = FloatArray(capacity)
    private val phase = FloatArray(capacity)
    var count = 0; private set
    private val spawnDebt = FloatArray(2)

    fun clear() { count = 0 }

    fun update(tank: RingTank, dt: Float) {
        for (side in 0..1) {
            val p = tank.jetPower[side]
            spawnDebt[side] += p * JET_RATE * dt
            while (spawnDebt[side] >= 1f) {
                spawnDebt[side] -= 1f
                val size = 3f + random.nextFloat() * random.nextFloat() * 13f
                spawn(
                    RingTank.NOZZLE_X[side] + (random.nextFloat() - 0.5f) * 36f, RingTank.NOZZLE_Y - 14f, size,
                    (random.nextFloat() - 0.5f) * 120f, -(380f + 700f * p * random.nextFloat()),
                )
            }
        }
        // Vents: a simmer before they blow, then a column.
        val geysers = tank.level.geysers
        for (k in geysers.indices) {
            val g = geysers[k]
            val p = g.powerAt(tank.clock)
            val rate = g.rumbleAt(tank.clock) * 22f + p * JET_RATE * 1.3f
            var due = rate * dt + random.nextFloat()
            while (due >= 1f) {
                due -= 1f
                spawn(
                    g.x + (random.nextFloat() - 0.5f) * 40f, RingTank.NOZZLE_Y - 14f, 3f + random.nextFloat() * (5f + 9f * p),
                    (random.nextFloat() - 0.5f) * 90f, -(120f + 1000f * p * random.nextFloat()),
                )
            }
        }
        if (random.nextFloat() < dt * 0.8f) {
            spawn(40f + random.nextFloat() * (RingTank.WIDTH - 80f), RingTank.HEIGHT - 4f, 2.5f + random.nextFloat() * 4f, 0f, -60f)
        }
        val ux = -tank.gravityX
        val uy = -tank.gravityY
        val k = 1f - kotlin.math.exp(-dt * 2.2f)
        var i = 0
        while (i < count) {
            // Big bubbles rise faster; jet speed fades into that.
            val rise = 150f + r[i] * 16f
            vx[i] += (ux * rise - vx[i]) * k
            vy[i] += (uy * rise - vy[i]) * k
            phase[i] += dt * (6f + r[i] * 0.3f)
            x[i] += (vx[i] + sin(phase[i]) * 30f) * dt
            y[i] += vy[i] * dt
            if (y[i] < -20f || x[i] < -20f || x[i] > RingTank.WIDTH + 20f || y[i] > RingTank.HEIGHT + 20f) {
                count--
                x[i] = x[count]; y[i] = y[count]; r[i] = r[count]
                vx[i] = vx[count]; vy[i] = vy[count]; phase[i] = phase[count]
            } else {
                i++
            }
        }
    }

    private fun spawn(px: Float, py: Float, size: Float, svx: Float, svy: Float) {
        if (count == capacity) return
        x[count] = px; y[count] = py; r[count] = size
        vx[count] = svx; vy[count] = svy
        phase[count] = random.nextFloat() * 6.283f
        count++
    }

    private companion object {
        /** Bubbles a second from a jet at full power. */
        const val JET_RATE = 160f
    }
}
