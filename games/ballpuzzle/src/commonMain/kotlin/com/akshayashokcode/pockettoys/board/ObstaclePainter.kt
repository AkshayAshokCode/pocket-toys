package com.akshayashokcode.pockettoys.board

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntSize
import com.akshayashokcode.pockettoys.engine.Blinker
import com.akshayashokcode.pockettoys.engine.DEG
import com.akshayashokcode.pockettoys.engine.DexterityBoard
import com.akshayashokcode.pockettoys.engine.Door
import com.akshayashokcode.pockettoys.engine.Flipper
import com.akshayashokcode.pockettoys.engine.Floor
import com.akshayashokcode.pockettoys.engine.FoosballRod
import com.akshayashokcode.pockettoys.engine.Ground
import com.akshayashokcode.pockettoys.engine.Hill
import com.akshayashokcode.pockettoys.engine.Keeper
import com.akshayashokcode.pockettoys.engine.Level
import com.akshayashokcode.pockettoys.engine.Magnet
import com.akshayashokcode.pockettoys.engine.Obstacles
import com.akshayashokcode.pockettoys.engine.Pin
import com.akshayashokcode.pockettoys.engine.Pit
import com.akshayashokcode.pockettoys.engine.Portal
import com.akshayashokcode.pockettoys.engine.Spinner
import com.akshayashokcode.pockettoys.engine.Tornado
import com.akshayashokcode.pockettoys.engine.fraction
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Draws everything in Obstacles.kt. What never moves (water, ice, rails) goes into the
 * board's cached picture through [drawStatic]; the rest is drawn every frame from the
 * board's clock, under the balls ([drawUnder]) or over them ([drawOver]). Paths, strokes
 * and scatter are made once, so a frame allocates next to nothing.
 */
internal class ObstaclePainter {

    // ── Cached picture ───────────────────────────────────────────────────────

    fun drawStatic(scope: DrawScope, level: Level) = with(scope) {
        val o = level.obstacles
        if (o.hills.isNotEmpty()) relief(o)
        for (p in o.pits) pit(p)
        for (p in o.patches) {
            if (level.floor == Floor.RINK) continue // the whole floor is ice already
            val at = Offset(p.left, p.top)
            val size = Size(p.right - p.left, p.bottom - p.top)
            val r = Random(5)
            clipRect(p.left, p.top, p.right, p.bottom) {
                if (p.ground == Ground.ICE) {
                    drawRect(Brush.linearGradient(listOf(Color(0xFFBFE3F5), Color(0xFF94CBE8), Color(0xFFC8E9F8)), Offset.Zero, Offset(SIZE, SIZE)), at, size)
                    // Skate marks and glints.
                    repeat(34) {
                        val c = Offset(r.nextFloat() * SIZE, r.nextFloat() * SIZE)
                        val a = r.nextFloat() * 6.28f
                        val l = 30f + r.nextFloat() * 90f
                        drawLine(Color(0x66FFFFFF), c, c + Offset(cos(a) * l, sin(a) * l), 2f, StrokeCap.Round)
                    }
                    var x = -SIZE
                    while (x < SIZE) {
                        drawLine(Color(0x2EFFFFFF), Offset(x, SIZE), Offset(x + SIZE, 0f), 26f)
                        x += 210f
                    }
                } else if (p.ground == Ground.SAND) {
                    drawRoundRect(Color(0xFF9C7A3E), at, size, CornerRadius(58f))
                    drawRoundRect(Color(0xFFF0DBA0), at + Offset(0f, 7f), Size(size.width, size.height - 7f), CornerRadius(58f))
                    repeat(90) {
                        val c = Offset(p.left + 22f + r.nextFloat() * (size.width - 44f), p.top + 22f + r.nextFloat() * (size.height - 44f))
                        drawCircle(Color(0x66A5823F), 1.6f, c)
                    }
                    // Raked furrows.
                    var y = p.top + 34f
                    while (y < p.bottom - 14f) {
                        drawLine(Color(0x40A5823F), Offset(p.left + 34f, y), Offset(p.right - 34f, y + 6f), 2.5f, StrokeCap.Round)
                        y += 16f
                    }
                } else {
                    drawRoundRect(Color(0x55704000), at + Offset(0f, 5f), size, CornerRadius(70f))
                    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF7B731), Color(0xFFE08E12)), at, Offset(p.right, p.bottom)), at, size, CornerRadius(70f))
                    // Honeycomb, sunk in it.
                    var j = 0
                    var y = p.top + 34f
                    while (y < p.bottom) {
                        var hx = p.left + (if (j % 2 == 0) 34f else 66f)
                        while (hx < p.right) {
                            translate(hx, y) { drawPath(hexagon, Color(0x40A85F00), style = thin) }
                            hx += 64f
                        }
                        y += 55f
                        j++
                    }
                    drawRoundRect(Color(0x80FFE9A8), at + Offset(26f, 18f), Size(size.width * 0.4f, 13f), CornerRadius(7f))
                }
            }
        }
        for (v in o.rivers) {
            val at = Offset(v.left, v.top)
            val size = Size(v.right - v.left, v.bottom - v.top)
            val down = abs(v.flowY) > abs(v.flowX)
            // Sandy banks, then water that is deeper in the middle.
            if (down) drawRect(BANK, at - Offset(9f, 0f), Size(size.width + 18f, size.height))
            else drawRect(BANK, at - Offset(0f, 9f), Size(size.width, size.height + 18f))
            val water = listOf(Color(0xFF6CC5DF), Color(0xFF3A9CC8), Color(0xFF2F8DBE), Color(0xFF3A9CC8), Color(0xFF6CC5DF))
            drawRect(
                if (down) Brush.horizontalGradient(water, v.left, v.right) else Brush.verticalGradient(water, v.top, v.bottom),
                at, size,
            )
        }
        for (f in o.fans) {
            // The path of the wind, and the grille it comes out of.
            drawRect(Color(0x1F2B6C99), Offset(f.left, f.top), Size(f.right - f.left, f.bottom - f.top))
            val down = f.pushY > 0f
            if (abs(f.pushY) > abs(f.pushX)) grille(Offset(f.left, if (down) f.top + 4f else f.bottom - 22f), Size(f.right - f.left, 18f), true)
            else grille(Offset(if (f.pushX > 0f) f.left + 4f else f.right - 22f, f.top), Size(18f, f.bottom - f.top), false)
        }
        for (s in o.sliders) {
            // The slot each block runs in.
            val cx = (s.left + s.right) / 2f
            val cy = (s.top + s.bottom) / 2f
            val a = Offset(cx - s.dx, cy - s.dy)
            val b = Offset(cx + s.dx, cy + s.dy)
            drawLine(Color(0x66000000), a, b, 10f, StrokeCap.Round)
            drawLine(Color(0x33FFFFFF), a + Offset(1f, 3f), b + Offset(1f, 3f), 3f, StrokeCap.Round)
        }
        for (s in o.spinners) drawCircle(Color(0x22000000), s.length + Spinner.HALF, Offset(s.x, s.y), style = sweep)
        for (d in o.doors) {
            drawCircle(Color(0x44000000), Door.BUTTON_RADIUS + 9f, Offset(d.buttonX, d.buttonY + 3f))
            drawCircle(Color(0xFF3B4046), Door.BUTTON_RADIUS + 5f, Offset(d.buttonX, d.buttonY))
        }
    }

    /**
     * The lie of the land: lit from the top left like the rest of the board, high ground
     * paler, low ground darker, with a contour line every so often.
     */
    private fun DrawScope.relief(o: Obstacles) {
        val n = 320
        val cell = SIZE / n
        val h = FloatArray((n + 1) * (n + 1)) { o.heightAt((it % (n + 1)) * cell, (it / (n + 1)) * cell) }
        val pixels = IntArray(n * n) {
            val k = it / n * (n + 1) + it % n
            val here = h[k]
            val gx = (h[k + 1] - here) / cell
            val gy = (h[k + n + 1] - here) / cell
            // Facing the light is bright, facing away dark.
            val light = (gx + gy * 1.25f) * RELIEF + here * 0.5f
            val slope = kotlin.math.sqrt(gx * gx + gy * gy)
            val off = abs(here / CONTOUR - kotlin.math.round(here / CONTOUR)) * CONTOUR / (slope + 1e-5f)
            val line = if (abs(here) > 0.02f) (1f - (off - 1f) / 2.5f).coerceIn(0f, 1f) * 0.16f else 0f
            // Eases off toward black and white, so a steep slope keeps its shape.
            val v = light / (1f + abs(light)) * 0.85f - line
            val a = (abs(v) * 255f).toInt()
            if (v >= 0f) (a shl 24) or 0xFFFFD8 else (a shl 24) or 0x0B2A10
        }
        drawImage(imageFromArgb(pixels, n, n), dstSize = IntSize(SIZE.toInt(), SIZE.toInt()), filterQuality = FilterQuality.Low)
    }

    private fun DrawScope.pit(p: Pit) {
        val at = Offset(p.left, p.top)
        val size = Size(p.right - p.left, p.bottom - p.top)
        if (p.water) {
            drawOval(Color(0xFF55803A), at - Offset(8f, 8f), Size(size.width + 16f, size.height + 16f))
            drawOval(Color(0xFF123F5C), at, size)
            clipPath(Path().apply { addOval(Rect(at, size)) }) {
                drawOval(Brush.verticalGradient(listOf(Color(0xFF2E86B8), Color(0xFF55B4DC)), p.top, p.bottom), at + Offset(0f, 9f), size)
            }
            return
        }
        // A gutter: a dark trough, rounded in section, with a lip along the lane.
        drawRect(Brush.horizontalGradient(listOf(Color(0xFF17110B), Color(0xFF4A3B2C), Color(0xFF17110B)), p.left, p.right), at, size)
        val edge = if (p.left <= 0f) p.right else p.left
        drawLine(Color(0xFF6E4A22), Offset(edge, p.top), Offset(edge, p.bottom), 9f)
        drawLine(Color(0x99FFE2B0.toInt()), Offset(edge, p.top), Offset(edge, p.bottom), 2.5f)
    }

    private fun DrawScope.grille(at: Offset, size: Size, wide: Boolean) {
        drawRoundRect(Color(0xFF55636E), at, size, CornerRadius(7f))
        var p = 12f
        while (p < (if (wide) size.width else size.height) - 6f) {
            if (wide) drawLine(Color(0xFF22292F), at + Offset(p, 4f), at + Offset(p, size.height - 4f), 5f)
            else drawLine(Color(0xFF22292F), at + Offset(4f, p), at + Offset(size.width - 4f, p), 5f)
            p += 13f
        }
    }

    // ── Every frame, under the balls ─────────────────────────────────────────

    fun drawUnder(scope: DrawScope, board: DexterityBoard) = with(scope) {
        val o = board.level.obstacles
        val t = board.clock
        for (i in 0 until o.rivers.size) {
            val v = o.rivers[i]
            water(v.left, v.top, v.right, v.bottom, v.flowX, v.flowY, t)
        }
        for (i in 0 until o.fans.size) {
            val f = o.fans[i]
            val s = f.strength(t)
            if (s > 0f) wind(f.left, f.top, f.right, f.bottom, f.pushX, f.pushY, s, t)
        }
        // Holes in the water or the wind stay dark: the ripples pass under them.
        val traps = board.level.traps
        if (o.rivers.isNotEmpty() || o.fans.isNotEmpty()) for (i in 0 until traps.size) {
            drawCircle(HOLE, DexterityBoard.TRAP_RADIUS, Offset(traps[i].x, traps[i].y))
        }
        for (i in 0 until o.hills.size) slope(o.hills[i], t)
        for (i in 0 until o.pits.size) if (o.pits[i].water) ripples(o.pits[i], t)
        for (i in 0 until o.pins.size) pin(board, i, t)
        for (i in 0 until o.keepers.size) {
            val k = o.keepers[i]
            keeper(k.x, board.keeperY[i], k.half, k.goalie)
        }
        for (i in 0 until o.flippers.size) flipper(o.flippers[i], t)
        for (i in 0 until o.portals.size) {
            val p = o.portals[i]
            portal(p.ax, p.ay, PORTALS[i % PORTALS.size], t)
            portal(p.bx, p.by, PORTALS[i % PORTALS.size], -t)
        }
        for (i in 0 until o.blinkers.size) blinker(o.blinkers[i], t)
        for (i in 0 until o.doors.size) {
            val d = o.doors[i]
            val c = DOORS[i % DOORS.size]
            val at = board.doorOpenedAt[i]
            val open = if (at < 0f) 0f else ((t - at) / DOOR_TIME).coerceIn(0f, 1f)
            // The button: proud until pressed, and in its door's colour.
            val lift = 6f * (1f - open)
            drawCircle(Color(0x66000000), Door.BUTTON_RADIUS, Offset(d.buttonX, d.buttonY + 2f))
            drawCircle(c, Door.BUTTON_RADIUS - 3f, Offset(d.buttonX, d.buttonY - lift), alpha = 1f - 0.45f * open)
            drawCircle(Color.White, Door.BUTTON_RADIUS - 11f, Offset(d.buttonX, d.buttonY - lift), alpha = 0.55f - 0.3f * open, style = thick)
            // The door sinks into the board.
            if (open < 1f) {
                val w = d.wall
                val size = Size(w.right - w.left, w.bottom - w.top)
                drawRect(Color(0x44000000), Offset(w.left + 4f, w.top + 7f), size, alpha = 1f - open)
                drawRect(c, Offset(w.left, w.top), size, alpha = 1f - open)
                drawRect(Color.White, Offset(w.left + 3f, w.top), Size(minOf(5f, size.width), size.height), alpha = 0.5f * (1f - open))
            }
        }
        for (i in 0 until o.magnets.size) magnet(o.magnets[i], t)
        for (i in 0 until o.sliders.size) {
            val s = o.sliders[i]
            val at = Offset(s.left + s.offsetX(t), s.top + s.offsetY(t))
            val size = Size(s.right - s.left, s.bottom - s.top)
            drawRoundRect(Color(0x55000000), at + Offset(5f, 11f), size, CORNER)
            drawRoundRect(Color(0xFF8E2F16), at + Offset(0f, 4f), size, CORNER)
            drawRoundRect(Color(0xFFE8632F), at - Offset(0f, 3f), size, CORNER)
            drawRoundRect(Color(0x66FFFFFF), at + Offset(8f, 3f), Size(size.width - 16f, 5f), CORNER)
            // Hazard bars.
            val along = size.width > size.height
            val n = 4
            for (k in 1 until n) {
                val c = if (along) at + Offset(size.width * k / n, size.height / 2f) else at + Offset(size.width / 2f, size.height * k / n)
                drawLine(Color(0x99401408), c + Offset(-7f, 8f), c + Offset(7f, -8f), 7f, StrokeCap.Round)
            }
        }
        for (i in 0 until o.spinners.size) spinner(o.spinners[i], t)
        for (i in 0 until o.tornadoes.size) dust(o.tornadoes[i], t)
        for (i in 0 until o.rods.size) feet(o.rods[i], t)
    }

    /** Ripples drifting with the current, so its way and speed can be read at a glance. */
    private fun DrawScope.water(l: Float, tp: Float, r: Float, b: Float, fx: Float, fy: Float, t: Float) {
        val down = abs(fy) > abs(fx)
        val across = if (down) r - l else b - tp
        val run = if (down) b - tp else r - l
        val flow = if (down) fy else fx
        val dir = if (flow > 0f) 1f else -1f
        val n = (across * run / 5200f).toInt().coerceAtMost(SCATTER)
        clipRect(l, tp, r, b) {
            for (i in 0 until n) {
                val off = 14f + scatterA[i] * (across - 28f)
                val len = 34f + scatterC[i] * 54f
                val pos = fraction(scatterB[i] + t * flow * (0.75f + 0.35f * scatterC[i]) / (run + 100f)) * (run + 100f) - 50f
                val sway = sin(t * 2.2f + i) * 5f
                val x = if (down) l + off + sway else l + pos
                val y = if (down) tp + pos else tp + off + sway
                val a = 0.22f + 0.33f * scatterC[i]
                if (down) drawLine(Color.White, Offset(x, y - len / 2f), Offset(x, y + len / 2f), 3.5f, StrokeCap.Round, alpha = a)
                else drawLine(Color.White, Offset(x - len / 2f, y), Offset(x + len / 2f, y), 3.5f, StrokeCap.Round, alpha = a)
            }
            // Arrowheads riding the middle of the stream.
            val m = (run / 240f).toInt().coerceAtLeast(1)
            for (i in 0 until m) {
                val pos = fraction((i + 0.5f) / m + t * flow * 0.55f / run) * run
                val edge = (minOf(pos, run - pos) / 70f).coerceIn(0f, 1f)
                translate(if (down) (l + r) / 2f else l + pos, if (down) tp + pos else (tp + b) / 2f) {
                    rotate(if (down) 90f * dir else if (dir > 0f) 0f else 180f, Offset.Zero) {
                        drawPath(chevron, Color.White, alpha = 0.75f * edge, style = ring)
                    }
                }
            }
        }
    }

    /** Little arrows sliding downhill all round a slope: in for a hollow, out for a hill. */
    private fun DrawScope.slope(k: Hill, t: Float) {
        val run = k.radius - k.flat
        val mid = k.flat + run * 0.5f
        val n = (mid * 6.283f / 95f).toInt().coerceAtLeast(5)
        val down = k.steep > 0f
        for (i in 0 until n) {
            val u = fraction(t * 0.4f + (i % 2) * 0.5f)
            val a = 6.283f * i / n
            val d = k.flat + run * (0.18f + 0.64f * (if (down) u else 1f - u))
            translate(k.x + cos(a) * d, k.y + sin(a) * d) {
                rotate(a / DEG + (if (down) 0f else 180f), Offset.Zero) {
                    drawPath(tick, Color.White, alpha = 0.6f * sin(u * 3.1416f), style = thick)
                }
            }
        }
    }

    private fun DrawScope.ripples(p: Pit, t: Float) {
        val cx = (p.left + p.right) / 2f
        val cy = (p.top + p.bottom) / 2f
        for (i in 0 until 6) {
            val u = scatterA[i] * 2f - 1f
            val x = cx + u * (p.right - p.left) * 0.3f + sin(t * 0.9f + i) * 6f
            val y = cy + (scatterB[i] * 2f - 1f) * (p.bottom - p.top) * 0.3f
            val w = 12f + 9f * scatterC[i]
            drawLine(Color.White, Offset(x - w, y), Offset(x + w, y), 3f, StrokeCap.Round, alpha = 0.35f + 0.2f * sin(t * 1.7f + i * 2f))
        }
    }

    /** A pin seen from a little in front: standing, or falling over the way it was hit and sliding off. */
    private fun DrawScope.pin(board: DexterityBoard, i: Int, t: Float) {
        val at = board.pinDownAt[i]
        val age = if (at < 0f) 0f else t - at
        if (age >= Pin.LIFE) return
        val x = board.pinX[i]
        val y = board.pinY[i]
        val fade = 1f - ((age - Pin.LIFE * 0.6f) / (Pin.LIFE * 0.4f)).coerceIn(0f, 1f)
        val down = if (at < 0f) 0f else (age / Pin.FALL).coerceAtMost(1f)
        // Its head turns from straight up to the way it fell; always a little aslant, so it reads as lying.
        var turn = 0f
        if (at >= 0f) {
            turn = atan2(board.pinFallX[i], -board.pinFallY[i]) / DEG
            if (abs(turn) < 25f) turn = if (i % 2 == 0) 25f else -25f
        }
        drawCircle(Color.Black, Pin.RADIUS + 3f, Offset(x + 5f, y + 7f), alpha = 0.28f * fade * (1f - 0.6f * down))
        translate(x, y) {
            rotate(turn * down, Offset.Zero) {
                drawPath(pinShape, Color(0xFFB9B4AA), alpha = fade, style = thick)
                drawPath(pinShape, Color(0xFFFFFDF6), alpha = fade)
                drawLine(Color(0xFFD92F2F), Offset(-6.5f, -21f), Offset(6.5f, -21f), 4f, alpha = fade)
                drawLine(Color(0xFFD92F2F), Offset(-7f, -14f), Offset(7f, -14f), 4f, alpha = fade)
            }
        }
    }

    /** A hockey player from above, facing the ball: stick or pads in front, shoulders, helmet. */
    private fun DrawScope.keeper(x: Float, y: Float, half: Float, goalie: Boolean) {
        val w = Keeper.HALF_X
        val shirt = if (goalie) Color(0xFF1F9E77) else RED_TEAM
        val dark = if (goalie) Color(0xFF0E5C44) else RED_DARK
        drawLine(Color(0x33203040), Offset(x + 7f, y - half + w + 10f), Offset(x + 7f, y + half - w + 10f), 2f * w, StrokeCap.Round)
        drawLine(dark, Offset(x + 24f, y - 25f), Offset(x + 24f, y + 27f), 40f, StrokeCap.Round)
        drawLine(shirt, Offset(x + 24f, y - 26f), Offset(x + 24f, y + 24f), 36f, StrokeCap.Round)
        // What the ball hits.
        drawLine(Color(0xFF3A2A1A), Offset(x, y - half + w), Offset(x, y + half - w), 2f * w, StrokeCap.Round)
        drawLine(if (goalie) Color(0xFFF4EBD5) else Color(0xFFD8A45C), Offset(x - 1f, y - half + w), Offset(x - 1f, y + half - w), 2f * w - 6f, StrokeCap.Round)
        if (goalie) for (k in -1..1) drawLine(Color(0xFF7A6A4A), Offset(x - 8f, y + k * 22f), Offset(x + 7f, y + k * 22f), 3f)
        else drawLine(Color(0xFF2A2A2A), Offset(x - 1f, y - half + w), Offset(x - 1f, y - half + w + 26f), 2f * w - 6f, StrokeCap.Round)
        drawCircle(dark, 18f, Offset(x + 22f, y))
        drawCircle(if (goalie) Color(0xFFF4F4F4) else shirt, 15f, Offset(x + 21f, y - 1f))
        if (goalie) for (k in -1..1) drawLine(Color(0xFF55606A), Offset(x + 8f, y - 1f + k * 6f), Offset(x + 18f, y - 1f + k * 6f), 2f)
    }

    private fun DrawScope.flipper(f: Flipper, t: Float) {
        val a = f.angle(t)
        val c = Offset(f.x, f.y)
        val tip = c + Offset(cos(a) * f.length, sin(a) * f.length)
        val w = 2f * Flipper.HALF
        drawLine(Color(0x55000000), c + Offset(5f, 10f), tip + Offset(5f, 10f), w, StrokeCap.Round)
        drawLine(Color(0xFF9A6A00), c + Offset(0f, 2f), tip + Offset(0f, 2f), w, StrokeCap.Round)
        drawLine(Color(0xFFFFC928), c - Offset(0f, 1f), tip - Offset(0f, 1f), w - 4f, StrokeCap.Round)
        drawLine(Color(0xAAFFFFFF.toInt()), c - Offset(0f, 5f), tip - Offset(0f, 5f), 3f, StrokeCap.Round)
        drawCircle(Color(0xFFE8402E), 9f, c)
    }

    /** The flag in a golf hole, over the ball. */
    private fun DrawScope.golfFlag(x: Float, y: Float, t: Float) {
        drawLine(Color(0x44000000), Offset(x, y), Offset(x + 46f, y + 34f), 5f, StrokeCap.Round)
        drawLine(Color(0xFFF7F7F2), Offset(x, y), Offset(x, y - 104f), 5f, StrokeCap.Round)
        translate(x, y - 104f) {
            scale(1f + 0.07f * sin(t * 4f), 1f, Offset.Zero) { drawPath(pennant, Color(0xFFE8402E)) }
        }
    }

    private fun DrawScope.wind(l: Float, tp: Float, r: Float, b: Float, px: Float, py: Float, s: Float, t: Float) {
        val down = abs(py) > abs(px)
        val across = if (down) r - l else b - tp
        val run = if (down) b - tp else r - l
        val dir = if ((if (down) py else px) > 0f) 1f else -1f
        clipRect(l, tp, r, b) {
            for (i in 0 until 26) {
                val off = scatterA[i] * across
                val pos = fraction(scatterB[i] + dir * t * (1.1f + 0.7f * scatterC[i])) * (run + 240f) - 120f
                val len = 70f + 90f * scatterC[i]
                val a = s * (0.35f + 0.45f * scatterC[i])
                val sway = sin(pos * 0.012f + i) * 10f
                if (down) drawLine(WIND, Offset(l + off + sway, tp + pos), Offset(l + off, tp + pos - dir * len), 4f, StrokeCap.Round, alpha = a)
                else drawLine(WIND, Offset(l + pos, tp + off + sway), Offset(l + pos - dir * len, tp + off), 4f, StrokeCap.Round, alpha = a)
            }
        }
    }

    private fun DrawScope.portal(x: Float, y: Float, c: Color, t: Float) {
        val at = Offset(x, y)
        val r = Portal.RADIUS
        drawCircle(c, r + 8f + 3f * sin(t * 3f), at, alpha = 0.25f)
        drawCircle(Color(0xFF0C0B1E), r, at)
        translate(x, y) {
            rotate(t * 140f, Offset.Zero) { drawPath(swirl, c, style = thick) }
            rotate(t * 140f + 180f, Offset.Zero) { drawPath(swirl, c, style = thick) }
        }
        drawCircle(c, r, at, style = ring)
        drawCircle(Color.White, 5f, at, alpha = 0.9f)
    }

    private fun DrawScope.blinker(k: Blinker, t: Float) {
        val at = Offset(k.x, k.y)
        val r = DexterityBoard.TRAP_RADIUS
        val open = k.aperture(t)
        val warn = k.warning(t)
        drawCircle(Color(0x44000000), r + 6f, at + Offset(0f, 2f))
        drawCircle(Color(0xFF7A5E36), r + 5f, at)
        drawCircle(Color(0xFF0D0B09), r, at)
        // Two half lids that part; they flash before they do.
        if (open < 1f) {
            clipRect(k.x - r, k.y - r, k.x + r, k.y + r) {
                val shift = open * r
                clipRect(k.x - r, k.y - r, k.x - shift, k.y + r) { lid(at, r, warn, t) }
                clipRect(k.x + shift, k.y - r, k.x + r, k.y + r) { lid(at, r, warn, t) }
            }
            if (open == 0f) drawLine(Color(0x88402A10), Offset(k.x, k.y - r + 3f), Offset(k.x, k.y + r - 3f), 2.5f)
        }
        if (warn > 0f || open > 0f) drawCircle(ALARM, r + 4f, at, alpha = if (open > 0f) 0.9f else 0.35f + 0.65f * flash(t), style = ring)
    }

    private fun flash(t: Float) = 0.5f + 0.5f * sin(t * 32f)

    private fun DrawScope.lid(at: Offset, r: Float, warn: Float, t: Float) {
        drawCircle(LID, r, at)
        if (warn > 0f) drawCircle(ALARM, r, at, alpha = 0.5f * flash(t))
        drawCircle(Color(0x33FFFFFF), r - 9f, at, style = thin)
    }

    private fun DrawScope.magnet(m: Magnet, t: Float) {
        val at = Offset(m.x, m.y)
        val s = m.strength(t)
        if (s > 0f) {
            drawCircle(FIELD, m.reach, at, alpha = 0.10f * s)
            // Rings closing in: it pulls.
            for (k in 0 until 3) {
                val u = fraction(t * 0.9f + k / 3f)
                drawCircle(FIELD, m.reach - (m.reach - Magnet.RADIUS) * u, at, alpha = 0.75f * s * u, style = thick)
            }
        }
        val r = Magnet.RADIUS
        drawCircle(Color(0x55000000), r + 2f, at + Offset(4f, 8f))
        drawCircle(Color(0xFF30363C), r, at)
        // A horseshoe on the cap.
        translate(m.x, m.y) {
            drawPath(horseshoe, if (s > 0.3f) Color(0xFFFF4B3A) else Color(0xFF99625B), style = shoe)
            drawLine(Color(0xFFE9EEF2), Offset(-9.5f, 8f), Offset(-9.5f, 13f), 8f)
            drawLine(Color(0xFFE9EEF2), Offset(9.5f, 8f), Offset(9.5f, 13f), 8f)
        }
        drawCircle(if (s > 0.3f) Color(0xFFFF8A7D) else Color(0xFF6B747C), r - 1.5f, at, style = thin)
    }

    private fun DrawScope.spinner(s: Spinner, t: Float) {
        val c = Offset(s.x, s.y)
        for (arm in 0 until s.arms) {
            val a = s.angle(t, arm)
            val tip = c + Offset(cos(a) * s.length, sin(a) * s.length)
            drawLine(Color(0x44000000), c + Offset(5f, 10f), tip + Offset(5f, 10f), 2f * Spinner.HALF, StrokeCap.Round)
        }
        for (arm in 0 until s.arms) {
            val a = s.angle(t, arm)
            val tip = c + Offset(cos(a) * s.length, sin(a) * s.length)
            drawLine(Color(0xFF14506B), c + Offset(0f, 2f), tip + Offset(0f, 2f), 2f * Spinner.HALF, StrokeCap.Round)
            drawLine(Color(0xFF2E9CC9), c - Offset(0f, 2f), tip - Offset(0f, 2f), 2f * Spinner.HALF - 3f, StrokeCap.Round)
            drawLine(Color(0x88FFFFFF), c - Offset(0f, 5f), tip - Offset(0f, 5f), 3f, StrokeCap.Round)
        }
        drawCircle(Color(0xFF7A5A1E), Spinner.HUB, c + Offset(0f, 2f))
        drawCircle(Color(0xFFDDB45A), Spinner.HUB - 2f, c - Offset(0f, 1f))
        drawCircle(Color(0xFFF6DFA4), 8f, c - Offset(4f, 6f))
    }

    /** The players' boots, at the ball's height, and their shadows. */
    private fun DrawScope.feet(rod: FoosballRod, t: Float) {
        val x = rod.x + rod.foot(t)
        val w = FoosballRod.HALF_X
        val h = FoosballRod.HALF_Y
        drawLine(Color(0x33000000), Offset(rod.x + 10f, 0f), Offset(rod.x + 10f, SIZE), 9f)
        for (i in 0 until rod.men) {
            val y = rod.manY(t, i)
            drawLine(Color(0x55000000), Offset(x + 6f, y - h + w + 9f), Offset(x + 6f, y + h - w + 9f), 2f * w, StrokeCap.Round)
            drawLine(Color(0xFF23262B), Offset(x, y - h + w), Offset(x, y + h - w), 2f * w, StrokeCap.Round)
            drawLine(Color(0xFFF3F3EE), Offset(x - 4f, y - h + w), Offset(x - 4f, y + h - w), 3f, StrokeCap.Round)
        }
    }

    /** The rod with its handle, and the players on it, over the ball rolling underneath. */
    private fun DrawScope.rod(rod: FoosballRod, t: Float) {
        val x = rod.x
        val off = rod.offset(t)
        val shirt = if (rod.facing < 0f) RED_TEAM else BLUE_TEAM
        val dark = if (rod.facing < 0f) RED_DARK else BLUE_DARK
        // The bar runs out through the frame and slides with the players.
        drawLine(Color(0xFF6C757D), Offset(x, -62f), Offset(x, SIZE + 84f + off * 0.2f), 12f)
        drawLine(Color(0xFFD5DBE0), Offset(x - 2f, -62f), Offset(x - 2f, SIZE + 84f + off * 0.2f), 5f)
        drawLine(Color(0xFF1E2226), Offset(x, SIZE + 80f + off * 0.2f), Offset(x, SIZE + 128f + off * 0.2f), 30f, StrokeCap.Round)
        drawLine(Color(0x55FFFFFF), Offset(x - 7f, SIZE + 80f + off * 0.2f), Offset(x - 7f, SIZE + 128f + off * 0.2f), 4f, StrokeCap.Round)
        val foot = rod.foot(t)
        for (i in 0 until rod.men) {
            val y = rod.manY(t, i)
            // Leg from hip to boot, then shoulders tipping the other way, then a head.
            drawLine(Color(0xFFF3F3EE), Offset(x, y), Offset(x + foot, y), 20f, StrokeCap.Round)
            val lean = -foot * 0.3f
            drawLine(dark, Offset(x + lean, y - 19f), Offset(x + lean, y + 23f), 30f, StrokeCap.Round)
            drawLine(shirt, Offset(x + lean, y - 20f), Offset(x + lean, y + 20f), 26f, StrokeCap.Round)
            drawLine(Color.White, Offset(x + lean, y - 27f), Offset(x + lean, y - 21f), 20f, alpha = 0.55f)
            drawLine(Color.White, Offset(x + lean, y + 21f), Offset(x + lean, y + 27f), 20f, alpha = 0.55f)
            // Hair behind, face toward the way they kick.
            drawCircle(Color(0xFF4A2F1B), 12.5f, Offset(x + lean, y))
            drawCircle(Color(0xFFF0C39A), 9.5f, Offset(x + lean + rod.facing * 4f, y))
        }
    }

    /** Dust racing round a tornado's foot, out to where it starts to pull. */
    private fun DrawScope.dust(k: Tornado, t: Float) {
        val x = k.x(t)
        val y = k.y(t)
        drawCircle(DUST, k.reach, Offset(x, y), alpha = 0.16f)
        drawCircle(DUST, k.reach * 0.62f, Offset(x, y), alpha = 0.18f)
        withTransform({
            translate(x, y)
            scale(k.reach / 100f, k.reach / 100f, Offset.Zero)
        }) {
            for (arm in 0 until 3) rotate(t * 260f + 120f * arm, Offset.Zero) { drawPath(spiral, DUST, alpha = 0.5f, style = thick) }
        }
        drawCircle(Color(0xFF5B4630), Tornado.CORE * 0.8f, Offset(x, y), alpha = 0.45f)
    }

    // ── Every frame, over the balls ──────────────────────────────────────────

    /** What stands taller than a ball: table-football rods, and the tornadoes' funnels. */
    fun drawOver(scope: DrawScope, board: DexterityBoard) = with(scope) {
        val o = board.level.obstacles
        val t = board.clock
        for (i in 0 until o.rods.size) rod(o.rods[i], t)
        if (board.level.floor == Floor.GOLF && board.goalOpen) for (i in 0 until board.holes.size) golfFlag(board.holes[i].x, board.holes[i].y, t)
        for (i in 0 until o.tornadoes.size) {
            val k = o.tornadoes[i]
            val x = k.x(t)
            val y = k.y(t)
            for (j in 0 until FUNNEL) {
                val u = j / (FUNNEL - 1f)
                val rx = 17f + 66f * u * (0.55f + 0.45f * u)
                val ry = rx * 0.42f
                val cx = x + sin(t * 4.5f + j * 0.55f) * (3f + 9f * u)
                val cy = y - 135f * u
                drawOval(FUNNEL_DARK, Offset(cx - rx, cy - ry + 4f), Size(2f * rx, 2f * ry), alpha = 0.5f)
                drawOval(FUNNEL_LIGHT, Offset(cx - rx, cy - ry), Size(2f * rx, 2f * ry), alpha = 0.6f)
                // A bright streak whipping round each ring.
                val a = (t * (560f - 260f * u) + j * 50f)
                drawArc(Color.White, a, 100f, false, Offset(cx - rx, cy - ry), Size(2f * rx, 2f * ry), alpha = 0.65f, style = thin)
            }
        }
    }

    // ── Shapes, made once ────────────────────────────────────────────────────

    private val chevron = Path().apply {
        for (x in 0..1) { moveTo(-20f + 22f * x, -24f); lineTo(4f + 22f * x, 0f); lineTo(-20f + 22f * x, 24f) }
    }
    private val tick = Path().apply { moveTo(-6f, -10f); lineTo(5f, 0f); lineTo(-6f, 10f) }
    private val pennant = Path().apply { moveTo(2f, 0f); lineTo(48f, 15f); lineTo(2f, 31f); close() }
    /** Foot a little below the middle, head at -40. */
    private val pinShape = Path().apply {
        moveTo(-8f, 17f)
        cubicTo(-19f, 0f, -13f, -8f, -6.5f, -17f)
        cubicTo(-6f, -24f, -10f, -28f, -9f, -34f)
        cubicTo(-8f, -44f, 8f, -44f, 9f, -34f)
        cubicTo(10f, -28f, 6f, -24f, 6.5f, -17f)
        cubicTo(13f, -8f, 19f, 0f, 8f, 17f)
        close()
    }
    private val hexagon = Path().apply {
        for (k in 0 until 6) {
            val a = (60f * k + 30f) * DEG
            if (k == 0) moveTo(cos(a) * 32f, sin(a) * 32f) else lineTo(cos(a) * 32f, sin(a) * 32f)
        }
        close()
    }
    private val horseshoe = Path().apply {
        moveTo(-9.5f, 9f)
        lineTo(-9.5f, -4f)
        cubicTo(-9.5f, -17f, 9.5f, -17f, 9.5f, -4f)
        lineTo(9.5f, 9f)
    }
    /** From the rim of a portal to its middle. */
    private val swirl = spiralPath(Portal.RADIUS - 5f, 5f, 1.1f)
    /** From 100 out to the foot of a tornado. */
    private val spiral = spiralPath(98f, 26f, 0.7f)

    private fun spiralPath(from: Float, to: Float, turns: Float) = Path().apply {
        for (i in 0..24) {
            val u = i / 24f
            val a = u * turns * 6.283f
            val r = from + (to - from) * u
            if (i == 0) moveTo(cos(a) * r, sin(a) * r) else lineTo(cos(a) * r, sin(a) * r)
        }
    }

    private val thin = Stroke(2.5f, cap = StrokeCap.Round)
    private val thick = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val ring = Stroke(6f)
    private val shoe = Stroke(8f)
    private val sweep = Stroke(2.5f)

    private val scatterA = FloatArray(SCATTER)
    private val scatterB = FloatArray(SCATTER)
    private val scatterC = FloatArray(SCATTER)

    init {
        val r = Random(9)
        for (i in 0 until SCATTER) {
            // Evenly spread, then nudged, so the water has no bald patches.
            scatterA[i] = fraction(i * 0.618034f)
            scatterB[i] = fraction(i * 0.754878f + r.nextFloat() * 0.05f)
            scatterC[i] = r.nextFloat()
        }
    }

    private companion object {
        const val SIZE = DexterityBoard.SIZE
        const val SCATTER = 64
        const val FUNNEL = 9
        /** Seconds a door takes to sink away. */
        const val DOOR_TIME = 0.35f
        /** How strongly slopes are lit, and the height between contour lines. */
        const val RELIEF = 60f
        const val CONTOUR = 0.17f
        val CORNER = CornerRadius(8f)
        val HOLE = Color(0xFF0D0B09)
        val RED_TEAM = Color(0xFFE23D32)
        val RED_DARK = Color(0xFF8E1F18)
        val BLUE_TEAM = Color(0xFF2F7DE1)
        val BLUE_DARK = Color(0xFF17457F)
        val BANK = Color(0xFFD9C48D)
        val WIND = Color(0xFF6FA6C9)
        val FIELD = Color(0xFFE5402F)
        val ALARM = Color(0xFFF0601F)
        val LID = Color(0xFFC79A5B)
        val DUST = Color(0xFF7D5426)
        val FUNNEL_DARK = Color(0xFF4E3720)
        val FUNNEL_LIGHT = Color(0xFFB08A58)
        val PORTALS = arrayOf(Color(0xFF35D6E6), Color(0xFFFF8A3D), Color(0xFFC77BFF))
        val DOORS = arrayOf(Color(0xFFE0483A), Color(0xFF2FA86A))
    }
}
