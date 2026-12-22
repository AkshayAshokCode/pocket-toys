package com.akshayashokcode.pockettoys.pour

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.akshayashokcode.pockettoys.engine.pour.Hold
import com.akshayashokcode.pockettoys.engine.pour.SortTable
import com.akshayashokcode.pockettoys.engine.pour.Tube
import kotlin.math.min
import kotlin.math.roundToInt

/** Liquid colours for the sorting game, by kind. */
val SORT_COLOURS = listOf(Color(0xFFE8455A), Color(0xFF2F8CF5), Color(0xFFF5B82F), Color(0xFF3CC27A), Color(0xFF9B5CF0))

/**
 * Draws the shelf, the glass tubes and the coloured liquids. Each colour is its own
 * merged-blob layer (see [PourRenderer]), so colours meet in a clean edge.
 */
class SortRenderer {
    var scale = 1f; private set
    var originX = 0f; private set
    var originY = 0f; private set

    private var blobPx = 0
    private val blobs = arrayOfNulls<ImageBitmap>(SORT_COLOURS.size)
    private val layerPaint = Paint().apply {
        colorFilter = ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    1f, 0f, 0f, 0f, 0f,
                    0f, 1f, 0f, 0f, 0f,
                    0f, 0f, 1f, 0f, 0f,
                    0f, 0f, 0f, 14f, -6.5f * 255f,
                ),
            ),
        )
    }
    private val path = Path()
    private val glass = Color(0xFF8FB8CF)

    /** Fits the scene into [w] × [h] below [top] pixels. */
    fun layout(w: Float, h: Float, top: Float) {
        val s = min(w / 1080f, (h - top) / (SCENE_BOTTOM - SCENE_TOP))
        scale = s
        originX = (w - 1080f * s) / 2f
        originY = top + (h - top) / 2f - (SCENE_TOP + SCENE_BOTTOM) / 2f * s
        val px = (BLOB_RADIUS * 2 * s).roundToInt().coerceAtLeast(4)
        if (px != blobPx) {
            blobPx = px
            for (k in SORT_COLOURS.indices) blobs[k] = blob(px, SORT_COLOURS[k])
        }
    }

    fun toDesignX(sx: Float) = (sx - originX) / scale
    fun toDesignY(sy: Float) = (sy - originY) / scale

    fun draw(scope: DrawScope, table: SortTable) = with(scope) {
        translate(originX, originY) {
            shelf()
            for (i in table.tubes.indices) {
                val t = table.tubes[i]
                outline(t)
                drawPath(path, glass.copy(alpha = 0.08f))
                // A soft glow under a capped tube.
                if (table.capped[i]) {
                    val gw = t.width * 1.5f * scale
                    val gh = 46f * scale
                    drawOval(Color(0x663CC27A), Offset(t.x * scale - gw / 2f, (t.y + t.height + 4f) * scale - gh / 2f), Size(gw, gh))
                }
            }
            liquid(table)
            for (t in table.tubes) {
                outline(t)
                val w = t.half * 2 * scale
                drawPath(path, glass.copy(alpha = 0.8f), style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, Color.White.copy(alpha = 0.85f), style = Stroke(w * 0.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            for (i in table.tubes.indices) lid(table, i)
        }
    }

    /**
     * Tube [i]'s lid: dropping on and settling with a squash, or a ghost bobbing above a
     * sorted tube to say "cap me", or a grey lid bouncing off an unsorted one.
     */
    private fun DrawScope.lid(table: SortTable, i: Int) {
        val t = table.tubes[i]
        val time = table.lidTime[i]
        if (table.capped[i]) {
            val colour = SORT_COLOURS.getOrElse(table.colourOf(i)) { Color.Gray }
            val drop = (time / LID_DROP).coerceIn(0f, 1f)
            val fall = 1f - drop * drop // accelerating down
            // A squash as it lands, springing back.
            val after = ((time - LID_DROP) / 0.25f).coerceIn(0f, 1f)
            val squash = if (time < LID_DROP) 0f else sin(after * PI.toFloat()) * (1f - after) * 0.25f
            lidShape(t.x, t.y - fall * 160f, 0f, colour, 1f, squash)
        } else if (table.popTime[i] < POP_TIME) {
            val p = table.popTime[i] / POP_TIME
            // Knocks on the rim, then springs up and off to the side, spinning and fading.
            val up = 4f * p * (1f - p)
            val y = t.y - 40f - up * 260f + p * p * 120f
            val x = t.x + p * 160f
            lidShape(x, y, p * 70f, Color(0xFF9AA6B2), 1f - p * p, 0f)
        } else if (table.readyToCap(i)) {
            val colour = SORT_COLOURS.getOrElse(table.colourOf(i)) { Color.Gray }
            val clock = table.elapsed + i * 0.4f
            val bob = sin(clock * 5f) * 8f
            val a = 0.35f + 0.25f * (0.5f + 0.5f * sin(clock * 5f))
            lidShape(t.x, t.y - 70f + bob, 0f, colour, a, 0f)
        }
    }

    /** A lid whose bottom edge is centred on ([x], [y]) in design units, turned [deg]. */
    private fun DrawScope.lidShape(x: Float, y: Float, deg: Float, colour: Color, alpha: Float, squash: Float) {
        val s = scale
        val w = (170f + 2 * 9f + 16f) * (1f + squash)
        val h = LID_HEIGHT * (1f - squash)
        val cx = x * s
        val by = (y + 9f) * s // overlaps the rim
        rotate(deg, Offset(cx, by - h * s / 2f)) {
            val left = cx - w * s / 2f
            val top = by - h * s
            val dark = lerp(colour, Color.Black, 0.25f)
            drawRoundRect(dark.copy(alpha = alpha), Offset(left, top + 4f * s), Size(w * s, h * s), CornerRadius(12f * s))
            drawRoundRect(colour.copy(alpha = alpha), Offset(left, top), Size(w * s, h * s - 6f * s), CornerRadius(12f * s))
            // Grip ridges and a shine.
            for (k in 1..7) {
                val rx = left + w * s * k / 8f
                drawLine(dark.copy(alpha = alpha * 0.5f), Offset(rx, top + 10f * s), Offset(rx, top + h * s - 14f * s), 3f * s)
            }
            drawRoundRect(
                Color.White.copy(alpha = alpha * 0.45f), Offset(left + 12f * s, top + 6f * s),
                Size(w * s - 24f * s, 7f * s), CornerRadius(4f * s),
            )
        }
    }

    private fun DrawScope.shelf() {
        val y = (SortTable.SHELF_Y + 10f) * scale
        drawRect(Color(0xFFB98552), Offset(-originX, y), Size(size.width, 34f * scale))
        drawRect(Color(0xFF8C5E36), Offset(-originX, y + 34f * scale), Size(size.width, 22f * scale))
        drawRect(Color(0x22000000), Offset(-originX, y + 56f * scale), Size(size.width, 26f * scale))
    }

    private fun DrawScope.liquid(table: SortTable) {
        val f = table.fluid
        val half = blobPx / 2f
        drawIntoCanvas { c ->
            for (k in 0 until table.level.colours) {
                val img = blobs[k] ?: continue
                c.saveLayer(Rect(-originX, -originY, size.width, size.height), layerPaint)
                for (i in 0 until f.count) {
                    if (f.kind[i] != k) continue
                    drawImage(img, Offset(f.x[i] * scale - half, f.y[i] * scale - half))
                }
                c.restore()
            }
        }
    }

    private fun outline(t: Tube) {
        path.reset()
        path.moveTo(t.worldX(0) * scale, t.worldY(0) * scale)
        for (i in 1 until t.points) path.lineTo(t.worldX(i) * scale, t.worldY(i) * scale)
    }

    private fun blob(px: Int, color: Color): ImageBitmap {
        val img = ImageBitmap(px, px)
        val r = px / 2f
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(px.toFloat(), px.toFloat())) {
            drawCircle(
                Brush.radialGradient(
                    0f to color, 0.35f to color.copy(alpha = 0.85f), 1f to color.copy(alpha = 0f),
                    center = Offset(r, r), radius = r,
                ),
                radius = r, center = Offset(r, r),
            )
        }
        return img
    }

    companion object {
        const val SCENE_TOP = 360f
        const val SCENE_BOTTOM = 1580f
        const val BLOB_RADIUS = 21f
        const val LID_HEIGHT = 46f
        /** Seconds for a lid to drop on, and for a rejected one to bounce away. */
        const val LID_DROP = 0.16f
        const val POP_TIME = 0.6f
    }
}
