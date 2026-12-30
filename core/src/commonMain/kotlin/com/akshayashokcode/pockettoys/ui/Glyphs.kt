package com.akshayashokcode.pockettoys.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Small line icons, drawn rather than loaded, so they scale crisply and need no assets. */
enum class Glyph { HOME, RESTART, LEVELS, SOUND_ON, SOUND_OFF, VIBRATE_ON, VIBRATE_OFF, HELP, PLAY, LOCK, CHECK, CLOSE, NEXT, STAR, FLAME, CALENDAR, GIFT }

/** What a screen reader says for a button showing only this icon. */
val Glyph.spoken: String
    get() = when (this) {
        Glyph.SOUND_ON -> "Sound, on"
        Glyph.SOUND_OFF -> "Sound, off"
        Glyph.VIBRATE_ON -> "Vibration, on"
        Glyph.VIBRATE_OFF -> "Vibration, off"
        Glyph.HELP -> "How to play"
        else -> name.lowercase().replaceFirstChar { it.uppercase() }
    }

/** Draws [g] centred in this scope's size, in [color]. */
fun DrawScope.drawGlyph(g: Glyph, color: Color) {
    val s = size.minDimension
    val c = Offset(size.width / 2f, size.height / 2f)
    val w = s * 0.085f
    val line = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(c.x + x * s, c.y + y * s)
    fun path(vararg pts: Float, close: Boolean = false) = Path().apply {
        moveTo(p(pts[0], pts[1]).x, p(pts[0], pts[1]).y)
        var i = 2
        while (i < pts.size) { lineTo(p(pts[i], pts[i + 1]).x, p(pts[i], pts[i + 1]).y); i += 2 }
        if (close) close()
    }
    when (g) {
        Glyph.HOME -> {
            drawPath(path(-0.28f, -0.02f, 0f, -0.26f, 0.28f, -0.02f), color, style = line)
            drawPath(path(-0.2f, -0.06f, -0.2f, 0.24f, 0.2f, 0.24f, 0.2f, -0.06f), color, style = line)
        }
        Glyph.RESTART -> {
            val r = s * 0.22f
            drawArc(color, -60f, 290f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = line)
            // Arrow head at the arc's end (-60°).
            val a = (-60f * PI / 180f).toFloat()
            val tip = Offset(c.x + cos(a) * r, c.y + sin(a) * r)
            drawPath(Path().apply {
                moveTo(tip.x - s * 0.13f, tip.y - s * 0.02f)
                lineTo(tip.x + s * 0.02f, tip.y + s * 0.0f)
                lineTo(tip.x - s * 0.02f, tip.y + s * 0.14f)
            }, color, style = line)
        }
        Glyph.LEVELS -> {
            val q = s * 0.15f
            for (i in -1..1 step 2) for (j in -1..1 step 2) {
                val o = p(i * 0.13f, j * 0.13f)
                drawRoundRect(color, Offset(o.x - q / 2f, o.y - q / 2f), Size(q, q), androidx.compose.ui.geometry.CornerRadius(q * 0.25f))
            }
        }
        Glyph.SOUND_ON, Glyph.SOUND_OFF -> {
            drawPath(path(-0.28f, -0.08f, -0.16f, -0.08f, 0.0f, -0.22f, 0.0f, 0.22f, -0.16f, 0.08f, -0.28f, 0.08f, close = true), color, style = Fill)
            if (g == Glyph.SOUND_ON) {
                for (k in 1..2) {
                    val r = s * (0.1f + 0.1f * k)
                    drawArc(color, -45f, 90f, false, Offset(c.x - r + s * 0.02f, c.y - r), Size(2 * r, 2 * r), style = line)
                }
            } else {
                drawLine(color, p(0.1f, -0.1f), p(0.3f, 0.1f), w, StrokeCap.Round)
                drawLine(color, p(0.3f, -0.1f), p(0.1f, 0.1f), w, StrokeCap.Round)
            }
        }
        Glyph.VIBRATE_ON, Glyph.VIBRATE_OFF -> {
            drawRoundRect(color, p(-0.11f, -0.22f), Size(s * 0.22f, s * 0.44f), androidx.compose.ui.geometry.CornerRadius(s * 0.05f), style = line)
            if (g == Glyph.VIBRATE_ON) {
                for (side in listOf(-1f, 1f)) {
                    drawPath(path(side * 0.22f, -0.12f, side * 0.29f, -0.05f, side * 0.22f, 0.02f, side * 0.29f, 0.09f), color, style = line)
                }
            } else {
                drawLine(color, p(-0.28f, -0.28f), p(0.28f, 0.28f), w, StrokeCap.Round)
            }
        }
        Glyph.HELP -> {
            val r = s * 0.13f
            drawArc(color, 180f, 270f, false, Offset(c.x - r, c.y - s * 0.24f), Size(2 * r, 2 * r), style = line)
            drawLine(color, p(0f, 0.02f), p(0f, 0.09f), w, StrokeCap.Round)
            drawCircle(color, w * 0.7f, p(0f, 0.22f))
        }
        Glyph.PLAY -> drawPath(path(-0.14f, -0.24f, 0.24f, 0f, -0.14f, 0.24f, close = true), color, style = Fill)
        Glyph.LOCK -> {
            drawRoundRect(color, p(-0.2f, -0.04f), Size(s * 0.4f, s * 0.3f), androidx.compose.ui.geometry.CornerRadius(s * 0.06f))
            val r = s * 0.12f
            drawArc(color, 180f, 180f, false, Offset(c.x - r, c.y - s * 0.24f), Size(2 * r, 2 * r), style = line)
            drawLine(color, p(-0.12f, -0.12f), p(-0.12f, -0.04f), w, StrokeCap.Round)
            drawLine(color, p(0.12f, -0.12f), p(0.12f, -0.04f), w, StrokeCap.Round)
        }
        Glyph.CHECK -> drawPath(path(-0.22f, 0.0f, -0.06f, 0.16f, 0.24f, -0.16f), color, style = Stroke(w * 1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        Glyph.CLOSE -> {
            drawLine(color, p(-0.18f, -0.18f), p(0.18f, 0.18f), w, StrokeCap.Round)
            drawLine(color, p(0.18f, -0.18f), p(-0.18f, 0.18f), w, StrokeCap.Round)
        }
        Glyph.NEXT -> drawPath(path(-0.08f, -0.2f, 0.12f, 0f, -0.08f, 0.2f), color, style = line)
        Glyph.STAR -> drawPath(starPath(c, s * 0.46f), color, style = Fill)
        Glyph.FLAME -> {
            val outer = Path().apply {
                moveTo(p(0f, 0.3f).x, p(0f, 0.3f).y)
                cubicTo(p(-0.3f, 0.3f).x, p(-0.3f, 0.3f).y, p(-0.3f, 0.02f).x, p(-0.3f, 0.02f).y, p(-0.16f, -0.12f).x, p(-0.16f, -0.12f).y)
                cubicTo(p(-0.12f, -0.02f).x, p(-0.12f, -0.02f).y, p(-0.06f, 0f).x, p(-0.06f, 0f).y, p(-0.06f, 0f).x, p(-0.06f, 0f).y)
                cubicTo(p(-0.1f, -0.2f).x, p(-0.1f, -0.2f).y, p(0.02f, -0.3f).x, p(0.02f, -0.3f).y, p(0.06f, -0.34f).x, p(0.06f, -0.34f).y)
                cubicTo(p(0.06f, -0.18f).x, p(0.06f, -0.18f).y, p(0.3f, -0.1f).x, p(0.3f, -0.1f).y, p(0.28f, 0.08f).x, p(0.28f, 0.08f).y)
                cubicTo(p(0.27f, 0.22f).x, p(0.27f, 0.22f).y, p(0.16f, 0.3f).x, p(0.16f, 0.3f).y, p(0f, 0.3f).x, p(0f, 0.3f).y)
                close()
            }
            drawPath(outer, color, style = Fill)
        }
        Glyph.CALENDAR -> {
            drawRoundRect(color, p(-0.24f, -0.18f), Size(s * 0.48f, s * 0.42f), androidx.compose.ui.geometry.CornerRadius(s * 0.06f), style = line)
            drawLine(color, p(-0.24f, -0.05f), p(0.24f, -0.05f), w)
            drawLine(color, p(-0.12f, -0.27f), p(-0.12f, -0.15f), w, StrokeCap.Round)
            drawLine(color, p(0.12f, -0.27f), p(0.12f, -0.15f), w, StrokeCap.Round)
            for (i in -1..1) drawCircle(color, w * 0.55f, p(i * 0.12f, 0.1f))
        }
        Glyph.GIFT -> {
            drawRoundRect(color, p(-0.22f, -0.04f), Size(s * 0.44f, s * 0.3f), androidx.compose.ui.geometry.CornerRadius(s * 0.04f), style = line)
            drawRoundRect(color, p(-0.27f, -0.14f), Size(s * 0.54f, s * 0.11f), androidx.compose.ui.geometry.CornerRadius(s * 0.03f), style = Fill)
            drawLine(color, p(0f, -0.14f), p(0f, 0.26f), w)
            val r = s * 0.07f
            drawCircle(color, r, p(-0.08f, -0.21f), style = line)
            drawCircle(color, r, p(0.08f, -0.21f), style = line)
        }
    }
}

/** A five-pointed star of outer radius [r] around [c]. */
fun starPath(c: Offset, r: Float): Path = Path().apply {
    val inner = r * 0.48f
    for (k in 0 until 10) {
        val a = (-PI / 2 + k * PI / 5).toFloat()
        val rr = if (k % 2 == 0) r else inner
        val x = c.x + cos(a) * rr
        val y = c.y + sin(a) * rr * 1.0f + r * 0.08f
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
