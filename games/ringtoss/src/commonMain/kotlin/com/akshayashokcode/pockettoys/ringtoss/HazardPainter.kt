package com.akshayashokcode.pockettoys.ringtoss

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.HEIGHT
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.WIDTH
import com.akshayashokcode.pockettoys.engine.ringtoss.Scene
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** The colours of one [Scene]'s water. */
internal class SceneLook(
    private val top: Long, private val mid: Long, private val low: Long,
    val floor: Color, val weed: Color, val ray: Color = Color(1f, 1f, 1f, 0.06f),
) {
    fun water() = Brush.verticalGradient(
        0f to Color(top), 0.55f to Color(mid), 1f to Color(low), startY = 0f, endY = HEIGHT + 44f,
    )
}

/** By [Scene] order. */
internal val SCENES = listOf(
    SceneLook(0xFF7FD3EC, 0xFF3A9CC9, 0xFF1C5F8F, Color(0xFF175072), Color(0xFF2E8B57)),
    SceneLook(0xFFA8E6B8, 0xFF3FA58A, 0xFF14594F, Color(0xFF0F453C), Color(0xFF6FAF3A)),
    SceneLook(0xFFFFC38A, 0xFFD9728A, 0xFF5B3A80, Color(0xFF452A66), Color(0xFF8E3B6E), Color(1f, 0.95f, 0.7f, 0.12f)),
    SceneLook(0xFF2B3F86, 0xFF1A2560, 0xFF0B1033, Color(0xFF080B26), Color(0xFF2BB3A3), Color(0.7f, 0.8f, 1f, 0.05f)),
    SceneLook(0xFFB9E3F2, 0xFF62A9D2, 0xFF2F6296, Color(0xFFDDF1FA), Color(0xFF7FB6D6), Color(1f, 1f, 1f, 0.16f)),
    SceneLook(0xFF9A6A6A, 0xFF5E3347, 0xFF2A1524, Color(0xFF1C0D16), Color(0xFFE0632E), Color(1f, 0.6f, 0.3f, 0.06f)),
).also { check(it.size == Scene.entries.size) }

/** Draws what's in the water besides rings, pegs, ledges and fish; everything where the tank's clock puts it. */
internal class HazardPainter {
    private val thin = Stroke(width = 5f, cap = StrokeCap.Round)
    private val rim = Stroke(width = 16f)
    private val rimShine = Stroke(width = 4f)

    /** Behind the rings: moving water, and the backs of the pipe mouths. */
    fun DrawScope.behind(tank: RingTank) {
        if (tank.level.scene == Scene.NIGHT) plankton(tank.clock)
        currents(tank)
        whirlpools(tank)
        vents(tank)
        portals(tank)
    }

    fun DrawScope.inFront(tank: RingTank) {
        wheels(tank)
        puffers(tank)
        jellies(tank)
    }

    /** Glowing specks, drifting. */
    private fun DrawScope.plankton(t: Float) {
        for (k in 0 until 26) {
            val x = (k * 379f + 14f * sin(t * 0.5f + k)) % WIDTH
            val y = (k * 547f + 10f * sin(t * 0.7f + k * 2f)) % HEIGHT
            drawCircle(GLOW, 3f + k % 3, Offset(x, y), alpha = 0.35f + 0.35f * sin(t * 1.4f + k * 1.9f))
        }
    }

    /** Streaks running with the water; arrowheads say which way. */
    private fun DrawScope.currents(tank: RingTank) {
        for (c in tank.level.currents) {
            val h = c.bottom - c.top
            val flow = c.flowAt(tank.clock)
            val strength = (abs(flow) / 250f).coerceAtMost(1f)
            drawRect(STREAM, Offset(0f, c.top), Size(WIDTH, h))
            drawLine(STREAK, Offset(0f, c.top), Offset(WIDTH, c.top), 3f, alpha = 0.3f)
            drawLine(STREAK, Offset(0f, c.bottom), Offset(WIDTH, c.bottom), 3f, alpha = 0.3f)
            val drift = c.driftAt(tank.clock)
            val dir = if (flow >= 0f) 1f else -1f
            for (k in 0 until 14) {
                val x = (k * 317f + drift).mod(WIDTH + 200f) - 100f
                val y = c.top + h * (0.12f + 0.76f * ((k * 5) % 14) / 13f)
                val len = (40f + 22f * (k % 3)) * strength
                drawLine(STREAK, Offset(x - dir * len, y), Offset(x, y), 5f, StrokeCap.Round, alpha = 0.55f)
                if (k % 3 == 0 && strength > 0.3f) {
                    drawLine(STREAK, Offset(x, y), Offset(x - dir * 16f, y - 12f), 5f, StrokeCap.Round, alpha = 0.8f)
                    drawLine(STREAK, Offset(x, y), Offset(x - dir * 16f, y + 12f), 5f, StrokeCap.Round, alpha = 0.8f)
                }
            }
        }
    }

    /** Arms of foam winding into a dark eye. */
    private fun DrawScope.whirlpools(tank: RingTank) {
        for (w in tank.level.whirlpools) {
            val turn = if (w.clockwise) 1f else -1f
            val c = Offset(w.x, w.y)
            drawCircle(POOL, w.radius, c, alpha = 0.16f)
            drawCircle(POOL, w.radius * 0.66f, c, alpha = 0.18f)
            drawCircle(POOL, w.radius * 0.36f, c, alpha = 0.3f)
            for (arm in 0 until 4) {
                var px = 0f
                var py = 0f
                for (j in 0..14) {
                    val f = j / 14f
                    val r = w.radius * (0.1f + 0.88f * f)
                    val a = turn * (tank.clock * 2.4f - f * 3.4f) + arm * (PI / 2).toFloat()
                    val x = w.x + r * cos(a)
                    val y = w.y + r * sin(a)
                    if (j > 0) drawLine(STREAK, Offset(px, py), Offset(x, y), 9f - 5f * f, StrokeCap.Round, alpha = 0.75f - 0.6f * f)
                    px = x; py = y
                }
            }
            drawCircle(POOL_EYE, 24f, c)
        }
    }

    /** A little cone on the floor, hot when it's about to blow. */
    private fun DrawScope.vents(tank: RingTank) {
        for (g in tank.level.geysers) {
            val heat = g.rumbleAt(tank.clock)
            val p = g.powerAt(tank.clock)
            for (j in 0 until 4) {
                val hw = 62f - 12f * j
                drawRoundRect(if (j % 2 == 0) ROCK else ROCK_LIGHT, Offset(g.x - hw, HEIGHT - 2f - 12f * j), Size(2 * hw, 26f), CornerRadius(10f))
            }
            drawOval(HOT, Offset(g.x - 22f, HEIGHT - 44f), Size(44f, 14f), alpha = 0.25f + 0.75f * heat)
            if (p > 0f) {
                drawLine(STREAK, Offset(g.x, HEIGHT - 40f), Offset(g.x, HEIGHT - 40f - 620f * p), 70f, StrokeCap.Round, alpha = 0.18f * p)
                drawLine(STREAK, Offset(g.x, HEIGHT - 40f), Offset(g.x, HEIGHT - 40f - 480f * p), 30f, StrokeCap.Round, alpha = 0.3f * p)
            }
        }
    }

    /** Two pipe mouths in the same colour, bubbles turning inside. */
    private fun DrawScope.portals(tank: RingTank) {
        val portals = tank.level.portals
        for (k in portals.indices) {
            val p = portals[k]
            val color = PIPES[k % PIPES.size]
            for (end in 0..1) {
                val c = if (end == 0) Offset(p.ax, p.ay) else Offset(p.bx, p.by)
                drawCircle(PIPE_DARK, p.radius, c)
                for (j in 0 until 6) {
                    val a = tank.clock * 1.8f + j * (PI / 3).toFloat()
                    val r = p.radius * (0.65f - 0.4f * ((tank.clock * 0.5f + j / 6f) % 1f))
                    drawCircle(color, 6f, Offset(c.x + r * cos(a), c.y + r * sin(a)), alpha = 0.8f)
                }
                drawCircle(color, p.radius, c, style = rim)
                drawCircle(STREAK, p.radius + 3f, c, alpha = 0.5f, style = rimShine)
            }
        }
    }

    private fun DrawScope.wheels(tank: RingTank) {
        for (w in tank.level.wheels) {
            val a0 = w.angleAt(tank.clock)
            val c = Offset(w.x, w.y)
            drawCircle(STREAK, w.length, c, alpha = 0.12f, style = thin)
            for (arm in 0 until w.arms) {
                val a = a0 + 2f * PI.toFloat() * arm / w.arms
                val tip = Offset(w.x + w.length * cos(a), w.y + w.length * sin(a))
                drawLine(SHADOW, Offset(c.x + 4f, c.y + 7f), Offset(tip.x + 4f, tip.y + 7f), 2 * RingTank.PADDLE_R, StrokeCap.Round)
                drawLine(if (arm % 2 == 0) PADDLE else PADDLE_ALT, c, tip, 2 * RingTank.PADDLE_R, StrokeCap.Round)
                drawCircle(Color.White, RingTank.PADDLE_R * 0.6f, tip)
            }
            drawCircle(HUB, 20f, c)
            drawCircle(Color.White, 7f, c)
        }
    }

    /** Round, spiny, and cross-eyed when full. */
    private fun DrawScope.puffers(tank: RingTank) {
        for (p in tank.level.puffers) {
            val r = p.radiusAt(tank.clock)
            val puff = p.puffAt(tank.clock)
            val c = Offset(p.x, p.y)
            for (j in 0 until 14) {
                val a = j * (2 * PI / 14).toFloat() + 0.2f
                val inner = r * 0.9f
                val outer = r * (1.05f + 0.09f * puff)
                drawLine(SPINE, Offset(c.x + inner * cos(a), c.y + inner * sin(a)), Offset(c.x + outer * cos(a), c.y + outer * sin(a)), 6f, StrokeCap.Round)
            }
            drawOval(SPINE, Offset(c.x - r * 1.35f, c.y - r * 0.25f), Size(r * 0.5f, r * 0.5f)) // tail
            drawCircle(PUFFER, r, c)
            drawArc(PUFFER_BELLY, 20f, 140f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r))
            for (side in 0..1) {
                val ex = c.x + r * (if (side == 0) 0.12f else 0.62f)
                val ey = c.y - r * 0.28f
                drawCircle(Color.White, r * 0.2f, Offset(ex, ey))
                drawCircle(INK, r * 0.1f, Offset(ex + r * 0.07f * (if (side == 0) puff else -puff), ey))
            }
            drawCircle(INK, r * (0.07f + 0.05f * puff), Offset(c.x + r * 0.38f, c.y + r * 0.12f))
        }
    }

    /** A springy bell over trailing arms. */
    private fun DrawScope.jellies(tank: RingTank) {
        val jellies = tank.level.jellies
        for (k in jellies.indices) {
            val j = jellies[k]
            val x = j.xAt(tank.clock)
            val y = j.yAt(tank.clock)
            val r = j.radius
            val color = JELLIES[k % JELLIES.size]
            for (arm in 0 until 5) {
                var px = x + r * (arm - 2) * 0.36f
                var py = y + r * 0.25f
                for (s in 1..5) {
                    val nx = x + r * (arm - 2) * 0.36f + sin(tank.clock * 3f + arm + s * 0.9f) * 4f * s
                    val ny = py + r * 0.22f
                    drawLine(color, Offset(px, py), Offset(nx, ny), 8f - s, StrokeCap.Round, alpha = 0.7f)
                    px = nx; py = ny
                }
            }
            // The physics is a ball: the bell fills it, a little flat underneath.
            drawCircle(color, r, Offset(x, y), alpha = 0.35f)
            drawArc(color, 180f, 180f, true, Offset(x - r, y - r), Size(2 * r, 2 * r))
            drawOval(color, Offset(x - r, y - r * 0.28f), Size(2 * r, r * 0.56f))
            rotate(-24f, Offset(x, y)) { drawOval(Color.White, Offset(x - r * 0.3f, y - r * 0.82f), Size(r * 0.6f, r * 0.2f), alpha = 0.55f) }
            drawCircle(INK, r * 0.08f, Offset(x - r * 0.25f, y - r * 0.12f))
            drawCircle(INK, r * 0.08f, Offset(x + r * 0.25f, y - r * 0.12f))
        }
    }

    private companion object {
        val STREAK = Color(0xFFF2FBFF)
        val STREAM = Color(0x26FFFFFF)
        val GLOW = Color(0xFF9CF6FF)
        val POOL = Color(0xFF123A63)
        val POOL_EYE = Color(0xFF071C33)
        val ROCK = Color(0xFF4A3540)
        val ROCK_LIGHT = Color(0xFF604652)
        val HOT = Color(0xFFFF8A3D)
        val PIPES = listOf(Color(0xFF49D67E), Color(0xFFFF9F43))
        val PIPE_DARK = Color(0xFF0A2A2C)
        val SHADOW = Color(0x33000000)
        val PADDLE = Color(0xFFFF6B57)
        val PADDLE_ALT = Color(0xFFFFD15C)
        val HUB = Color(0xFF2C3A47)
        val PUFFER = Color(0xFFFFC04D)
        val PUFFER_BELLY = Color(0xFFFFF1CF)
        val SPINE = Color(0xFFC9822B)
        val INK = Color(0xFF1A1A1A)
        val JELLIES = listOf(Color(0xFFFF8FD0), Color(0xFF8F9BFF))
    }
}
