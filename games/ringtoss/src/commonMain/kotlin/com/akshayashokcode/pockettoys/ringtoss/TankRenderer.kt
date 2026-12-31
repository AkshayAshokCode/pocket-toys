package com.akshayashokcode.pockettoys.ringtoss

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.END_R
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.HEIGHT
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.PEG_R
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.SPAN
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank.Companion.WIDTH
import kotlin.math.PI

/** Where the toy sits on screen, in screen pixels. Set by [TankRenderer.layout]. */
class TankLayout {
    var tankX = 0f; var tankY = 0f; var scale = 1f
    var shellLeft = 0f; var shellTop = 0f; var shellW = 0f; var shellH = 0f
    val buttonX = FloatArray(2)
    var buttonY = 0f
    var buttonR = 0f

    /** Which jet button (0 or 1) is under a touch at ([x], [y]), or -1. Generous: thumbs miss. */
    fun buttonAt(x: Float, y: Float): Int {
        for (i in 0..1) {
            val dx = x - buttonX[i]
            val dy = y - buttonY
            if (dx * dx + dy * dy < buttonR * buttonR * 1.8f) return i
        }
        // Anywhere low on the toy, left or right half, also counts.
        if (y > buttonY - buttonR * 1.4f && y < shellTop + shellH + buttonR) return if (x < shellLeft + shellW / 2) 0 else 1
        return -1
    }
}

/**
 * Draws the water ring-toss toy: a chunky plastic case, the water window with pegs, rings
 * and bubbles, and two big round buttons. The tank is drawn in tank units under one
 * scale transform. Brushes and strokes are built once.
 */
/** The toy's colours the player can change: the ring set and the plastic case. */
class TankSkin(val rings: List<Color>, val shellLight: Color, val shellDark: Color) {
    /** The buttons' rim: the case colour, darker. */
    val rim = Color(shellDark.red * 0.6f, shellDark.green * 0.6f, shellDark.blue * 0.6f, 1f)

    companion object {
        val DEFAULT = TankSkin(TankRenderer.RING_COLORS, Color(0xFFF2B33D), Color(0xFFD98A1E))
    }
}

class TankRenderer(private val skin: TankSkin = TankSkin.DEFAULT) {
    val layout = TankLayout()
    private val pressed = BooleanArray(2)

    private val hazards = HazardPainter()
    private val waters = SCENES.map { it.water() }
    private val shell = Brush.verticalGradient(0f to skin.shellLight, 1f to skin.shellDark)
    private val ringStroke = Stroke(width = END_R * 2f * 0.92f)
    private val ringShine = Stroke(width = END_R * 0.45f)
    private val bubbleStroke = Stroke(width = 2.2f)
    private val rays = Path().apply {
        moveTo(180f, 0f); lineTo(330f, 0f); lineTo(140f, HEIGHT); lineTo(-60f, HEIGHT); close()
        moveTo(560f, 0f); lineTo(640f, 0f); lineTo(520f, HEIGHT); lineTo(400f, HEIGHT); close()
    }

    /** Places the toy in a [w] × [h] screen-pixel area, below [top]. [unit] is screen px per design px. */
    fun layout(w: Float, h: Float, top: Float, bottom: Float, unit: Float) {
        val pad = 44f * unit
        val buttonsH = 300f * unit
        val maxTankW = 880f * unit
        val availH = h - top - bottom - 2 * pad - buttonsH
        val s = minOf(maxTankW / WIDTH, availH / VIEW_H)
        val tankW = WIDTH * s
        val tankH = VIEW_H * s
        val l = layout
        l.scale = s
        l.shellW = tankW + 2 * pad
        l.shellH = tankH + 2 * pad + buttonsH - pad
        l.shellLeft = (w - l.shellW) / 2f
        // Centre the toy in the space left, leaning a little toward the top.
        val spare = (h - bottom - top - l.shellH).coerceAtLeast(0f)
        l.shellTop = top + spare * 0.4f
        l.tankX = l.shellLeft + pad
        l.tankY = l.shellTop + pad
        l.buttonR = 100f * unit
        l.buttonY = l.tankY + tankH + buttonsH / 2f
        l.buttonX[0] = l.tankX + tankW * 0.2f
        l.buttonX[1] = l.tankX + tankW * 0.8f
    }

    fun setPressed(side: Int, down: Boolean) { pressed[side] = down }

    fun draw(scope: DrawScope, tank: RingTank, bubbles: Bubbles) = with(scope) {
        val l = layout
        drawShell(l)
        withTransform({
            translate(l.tankX, l.tankY)
            scale(l.scale, l.scale, pivot = Offset.Zero)
        }) {
            clipRect(0f, 0f, WIDTH, VIEW_H) {
                val look = SCENES[tank.level.scene.ordinal]
                drawRect(waters[tank.level.scene.ordinal], size = Size(WIDTH, VIEW_H))
                // The floor of the tank, seen from slightly above.
                drawRect(look.floor, topLeft = Offset(0f, HEIGHT - 6f), size = Size(WIDTH, VIEW_H - HEIGHT + 6f))
                drawRect(FLOOR_EDGE, topLeft = Offset(0f, HEIGHT - 6f), size = Size(WIDTH, 4f))
                drawPath(rays, look.ray)
                with(hazards) { behind(tank) }
                drawSeaweed(tank, look.weed)
                drawNozzles(tank)
                drawShelves(tank)
                drawRings(tank, front = false)
                drawPegs(tank)
                drawRings(tank, front = true)
                drawFish(tank)
                with(hazards) { inFront(tank) }
                drawBubbles(bubbles)
                // The window's glass: a soft streak.
                drawRect(GLASS, topLeft = Offset(WIDTH * 0.06f, 0f), size = Size(WIDTH * 0.05f, VIEW_H))
            }
        }
        drawButtons(l)
    }

    private fun DrawScope.drawShell(l: TankLayout) {
        val r = CornerRadius(70f * l.scale * 1.6f)
        drawRoundRect(Color(0x66000000), topLeft = Offset(l.shellLeft + 6f, l.shellTop + 14f), size = Size(l.shellW, l.shellH), cornerRadius = r)
        translate(l.shellLeft, l.shellTop) {
            drawRoundRect(shell, size = Size(l.shellW, l.shellH), cornerRadius = r)
        }
        drawRoundRect(
            SHELL_EDGE, topLeft = Offset(l.shellLeft + 4f, l.shellTop + 4f), size = Size(l.shellW - 8f, l.shellH - 8f),
            cornerRadius = r, style = Stroke(width = 5f),
        )
        // A recessed rim around the window.
        val s = l.scale
        drawRoundRect(
            Color(0x55000000), topLeft = Offset(l.tankX - 10f * s, l.tankY - 10f * s),
            size = Size(WIDTH * s + 20f * s, VIEW_H * s + 20f * s), cornerRadius = CornerRadius(30f * s),
        )
    }

    /** Seaweed swaying along the floor: decoration only. */
    private fun DrawScope.drawSeaweed(tank: RingTank, weed: Color) {
        val t = tank.elapsed
        for (k in SEAWEED_X.indices) {
            val x0 = SEAWEED_X[k]
            val h = SEAWEED_H[k]
            var px = x0
            var py = HEIGHT
            val segs = 6
            for (j in 1..segs) {
                val f = j / segs.toFloat()
                val nx = x0 + kotlin.math.sin(t * 1.3f + k * 1.7f + f * 2.5f) * 18f * f
                val ny = HEIGHT - h * f
                drawLine(weed, Offset(px, py), Offset(nx, ny), strokeWidth = 14f * (1.1f - f), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                px = nx; py = ny
            }
        }
    }

    private fun DrawScope.drawShelves(tank: RingTank) {
        val shelves = tank.level.shelves
        for (k in shelves.indices) {
            val sh = shelves[k]
            val left = sh.left + tank.shelfShift(k)
            val w = sh.right - sh.left
            val h = sh.bottom - sh.top
            drawRoundRect(Color(0x33000000), topLeft = Offset(left + 4f, sh.top + 8f), size = Size(w, h), cornerRadius = CornerRadius(minOf(w, h) / 2))
            drawRoundRect(SHELF, topLeft = Offset(left, sh.top), size = Size(w, h), cornerRadius = CornerRadius(minOf(w, h) / 2))
            drawRoundRect(SHELF_TOP, topLeft = Offset(left + 6f, sh.top + 3f), size = Size(w - 12f, minOf(h * 0.3f, 9f)), cornerRadius = CornerRadius(h / 4))
        }
    }

    /** A cartoon fish: body, tail, fin, stripe and an eye, facing the way it swims. */
    private fun DrawScope.drawFish(tank: RingTank) {
        for (f in tank.fish) {
            val len = f.spec.size
            val body = FISH_COLORS[f.spec.color % FISH_COLORS.size]
            val dark = dark(body)
            scale(f.dir, 1f, pivot = Offset(f.x, f.y)) {
                val bx = f.x
                val by = f.y
                val hh = len * 0.24f
                // Tail.
                val tail = Path().apply {
                    moveTo(bx - len * 0.3f, by)
                    lineTo(bx - len * 0.55f, by - hh * 0.9f)
                    lineTo(bx - len * 0.5f, by)
                    lineTo(bx - len * 0.55f, by + hh * 0.9f)
                    close()
                }
                drawPath(tail, dark)
                drawOval(body, topLeft = Offset(bx - len * 0.38f, by - hh), size = Size(len * 0.76f, hh * 2))
                drawOval(Color(1f, 1f, 1f, 0.8f), topLeft = Offset(bx - len * 0.06f, by - hh * 0.95f), size = Size(len * 0.1f, hh * 1.9f))
                drawOval(dark, topLeft = Offset(bx - len * 0.12f, by - hh * 1.25f), size = Size(len * 0.22f, hh * 0.55f))
                drawCircle(Color.White, radius = hh * 0.28f, center = Offset(bx + len * 0.22f, by - hh * 0.25f))
                drawCircle(Color(0xFF1A1A1A), radius = hh * 0.15f, center = Offset(bx + len * 0.24f, by - hh * 0.25f))
            }
        }
    }

    private fun DrawScope.drawNozzles(tank: RingTank) {
        for (side in 0..1) {
            val x = RingTank.NOZZLE_X[side]
            val p = tank.jetPower[side]
            drawRoundRect(NOZZLE, topLeft = Offset(x - 26f, HEIGHT - 22f), size = Size(52f, 40f), cornerRadius = CornerRadius(10f))
            drawRect(NOZZLE_HOLE, topLeft = Offset(x - 9f, HEIGHT - 22f), size = Size(18f, 6f))
            if (p > 0.02f) drawCircle(Color(1f, 1f, 1f, 0.25f * p), radius = 30f + 30f * p, center = Offset(x, HEIGHT - 30f))
        }
    }

    private fun DrawScope.drawPegs(tank: RingTank) {
        val pegs = tank.level.pegs
        for (k in pegs.indices) {
            val p = pegs[k]
            val x = tank.pegX(k)
            val tip = tank.pegTip(k)
            val base = if (p.color >= 0) skin.rings[p.color] else PEG
            val w = PEG_R * 2f
            drawRoundRect(PEG_SHADE, topLeft = Offset(x - PEG_R + 3f, tip - PEG_R), size = Size(w, HEIGHT - tip + PEG_R), cornerRadius = CornerRadius(PEG_R))
            drawRoundRect(base, topLeft = Offset(x - PEG_R, tip - PEG_R), size = Size(w - 3f, HEIGHT - tip + PEG_R), cornerRadius = CornerRadius(PEG_R))
            drawRect(Color(1f, 1f, 1f, 0.45f), topLeft = Offset(x - PEG_R + 3f, tip), size = Size(3f, HEIGHT - tip))
            // Foot on the floor, coloured on sorting pegs.
            drawOval(base, topLeft = Offset(x - 34f, HEIGHT - 16f), size = Size(68f, 30f))
            drawOval(Color(0x33000000), topLeft = Offset(x - 34f, HEIGHT - 6f), size = Size(68f, 20f))
        }
    }

    /**
     * A ring seen from slightly above: an ellipse of plastic tube. The far half is drawn
     * before the pegs and the near half after, so a peg passes through the hole.
     */
    private fun DrawScope.drawRings(tank: RingTank, front: Boolean) {
        val rings = tank.rings
        for (i in rings.indices) {
            val r = rings[i]
            val c = skin.rings[r.color % skin.rings.size]
            val h = SPAN * PERSPECTIVE
            rotate(r.angle * RAD_TO_DEG, pivot = Offset(r.x, r.y)) {
                val topLeft = Offset(r.x - SPAN, r.y - h)
                val size = Size(2 * SPAN, 2 * h)
                if (!front) {
                    drawArc(dark(c), 180f, 180f, false, topLeft = topLeft, size = size, style = ringStroke)
                } else {
                    drawArc(c, 0f, 180f, false, topLeft = topLeft, size = size, style = ringStroke)
                    drawArc(SHINE, 20f, 140f, false, topLeft = Offset(topLeft.x + 2f, topLeft.y - END_R * 0.35f), size = size, style = ringShine)
                }
            }
        }
    }

    private fun DrawScope.drawBubbles(b: Bubbles) {
        for (i in 0 until b.count) {
            val c = Offset(b.x[i], b.y[i])
            val r = b.r[i]
            drawCircle(BUBBLE_FILL, radius = r, center = c)
            drawCircle(BUBBLE_EDGE, radius = r, center = c, style = bubbleStroke)
            drawCircle(BUBBLE_SHINE, radius = r * 0.3f, center = Offset(c.x - r * 0.35f, c.y - r * 0.35f))
        }
    }

    private fun DrawScope.drawButtons(l: TankLayout) {
        for (i in 0..1) {
            val c = Offset(l.buttonX[i], l.buttonY)
            val r = l.buttonR
            val down = pressed[i]
            drawCircle(Color(0x55000000), radius = r * 1.08f, center = Offset(c.x, c.y + r * 0.12f))
            drawCircle(skin.rim, radius = r * 1.06f, center = c)
            val press = if (down) r * 0.06f else 0f
            drawCircle(if (down) BUTTON_DOWN else BUTTON, radius = r * 0.92f, center = Offset(c.x, c.y + press))
            drawCircle(Color(1f, 1f, 1f, if (down) 0.15f else 0.35f), radius = r * 0.35f, center = Offset(c.x - r * 0.3f, c.y - r * 0.35f + press))
        }
    }

    private fun dark(c: Color) = Color(c.red * 0.62f, c.green * 0.62f, c.blue * 0.62f, 1f)

    companion object {
        /** Bright toy plastics, by ring colour index. */
        val RING_COLORS = listOf(
            Color(0xFFE84A5F), Color(0xFFFFC93C), Color(0xFF4CC38A), Color(0xFF3D7BFD), Color(0xFFA66CFF),
        )
        private const val PERSPECTIVE = 0.34f
        /** The window shows a strip of floor below the water's bottom edge, so flat rings fit. */
        private const val VIEW_H = HEIGHT + 44f
        private val FLOOR_EDGE = Color(0x33FFFFFF)
        private const val RAD_TO_DEG = (180.0 / PI).toFloat()
        private val FISH_COLORS = listOf(Color(0xFFFF8A3D), Color(0xFFFFD34E), Color(0xFF6FD6FF), Color(0xFFFF6FA8))
        private val SEAWEED_X = floatArrayOf(60f, 95f, 420f, 610f, 940f)
        private val SEAWEED_H = floatArrayOf(150f, 110f, 90f, 120f, 160f)
        private val SHELF = Color(0xFFE9E2D0)
        private val SHELF_TOP = Color(0x66FFFFFF)
        private val SHELL_EDGE = Color(0x55FFFFFF)
        private val GLASS = Color(1f, 1f, 1f, 0.1f)
        private val NOZZLE = Color(0xFF2C3A47)
        private val NOZZLE_HOLE = Color(0xFF0E151B)
        private val PEG = Color(0xFFF7F1E3)
        private val PEG_SHADE = Color(0x40000000)
        private val SHINE = Color(1f, 1f, 1f, 0.45f)
        private val BUBBLE_FILL = Color(1f, 1f, 1f, 0.1f)
        private val BUBBLE_EDGE = Color(1f, 1f, 1f, 0.6f)
        private val BUBBLE_SHINE = Color(1f, 1f, 1f, 0.75f)
        private val BUTTON = Color(0xFFE5483B)
        private val BUTTON_DOWN = Color(0xFFB8352B)
    }
}
