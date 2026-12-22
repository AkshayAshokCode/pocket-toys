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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.akshayashokcode.pockettoys.engine.pour.PourTable
import com.akshayashokcode.pockettoys.engine.pour.Vessel
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The colours of the pour scene. */
class PourSkin(
    val liquid: Color = Color(0xFF2F9BF5),
    val froth: Color = Color(0xFFB8E4FF),
    val jug: Color = Color(0xFFE8664A),
    val jugShade: Color = Color(0xFFB9472F),
    val glass: Color = Color(0xFF8FB8CF),
    val glassShine: Color = Color(0xFFFFFFFF),
    val line: Color = Color(0xFF1E8E4E),
    val shelf: Color = Color(0xFFB98552),
    val shelfEdge: Color = Color(0xFF8C5E36),
)

/**
 * Draws the jug, the glass and the liquid. The liquid is one soft blob per particle
 * drawn into a layer whose alpha is then sharpened, so neighbouring blobs merge into
 * one smooth surface (a "metaball" look). Fast particles use a lighter blob: froth.
 */
class PourRenderer(val skin: PourSkin = PourSkin()) {
    /** Canvas pixels per design unit, and where the design canvas's corner sits. */
    var scale = 1f; private set
    var originX = 0f; private set
    var originY = 0f; private set

    private var blobPx = 0
    private var calm: ImageBitmap? = null
    private var foam: ImageBitmap? = null
    private val layerPaint = Paint().apply {
        // Alpha × 14 − 6.5: soft edges become a crisp one, overlaps fill in solid.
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
    private val jugPath = Path()
    private val glassPath = Path()
    private var builtFor: Any? = null
    private val dash = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))

    /**
     * Fits the scene (the design canvas's middle band, [SCENE_TOP] to [SCENE_BOTTOM]) into
     * [w] × [h] below [top] pixels, centred in what's left.
     */
    fun layout(w: Float, h: Float, top: Float) {
        val s = min(w / DESIGN_W, (h - top) / (SCENE_BOTTOM - SCENE_TOP))
        if (s != scale) builtFor = null
        scale = s
        originX = (w - DESIGN_W * s) / 2f
        originY = top + (h - top) / 2f - (SCENE_TOP + SCENE_BOTTOM) / 2f * s
        val px = (BLOB_RADIUS * 2 * s).roundToInt().coerceAtLeast(4)
        if (px != blobPx) {
            blobPx = px
            calm = blob(px, skin.liquid)
            foam = blob(px, skin.froth)
        }
    }

    /** Turns a design-canvas x into a screen x (and back with [toDesignX]). */
    fun toDesignX(sx: Float) = (sx - originX) / scale

    fun draw(scope: DrawScope, table: PourTable) = with(scope) {
        val lv = table.level
        if (builtFor !== lv) {
            outline(jugPath, lv.jug)
            outline(glassPath, lv.glass)
            builtFor = lv
        }
        translate(originX, originY) {
            shelf(table)
            glassBack(table)
            liquid(table)
            vessel(jugPath, lv.jug.halfThickness, skin.jug, skin.jugShade)
            glassFront(table)
        }
    }

    private fun DrawScope.shelf(table: PourTable) {
        val g = table.level.glass
        var bottom = 0f
        for (i in 0 until g.size) bottom = max(bottom, g.points[2 * i + 1])
        val y = (bottom + g.halfThickness) * scale
        drawRect(skin.shelf, Offset(-originX, y), Size(size.width, 34f * scale))
        drawRect(skin.shelfEdge, Offset(-originX, y + 34f * scale), Size(size.width, 22f * scale))
        drawRect(Color(0x22000000), Offset(-originX, y + 56f * scale), Size(size.width, 26f * scale))
    }

    private fun DrawScope.glassBack(table: PourTable) {
        drawPath(glassPath, skin.glass.copy(alpha = 0.08f))
        // The band that counts as "on the line", then the line itself.
        val g = table.level.glass
        val l = edgeX(g, table.bandTop, left = true) + g.halfThickness
        val r = edgeX(g, table.bandTop, left = false) - g.halfThickness
        drawRect(
            skin.line.copy(alpha = 0.18f),
            Offset(l * scale, table.bandTop * scale),
            Size((r - l) * scale, (table.bandBottom - table.bandTop) * scale),
        )
    }

    private fun DrawScope.liquid(table: PourTable) {
        val f = table.fluid
        val calm = calm ?: return
        val foam = foam ?: return
        val half = blobPx / 2f
        drawIntoCanvas { c ->
            c.saveLayer(Rect(-originX, -originY, size.width, size.height), layerPaint)
            for (i in 0 until f.count) {
                val sp2 = f.vx[i] * f.vx[i] + f.vy[i] * f.vy[i]
                val img = if (sp2 > FROTH_SPEED * FROTH_SPEED) foam else calm
                drawImage(img, Offset(f.x[i] * scale - half, f.y[i] * scale - half))
            }
            c.restore()
        }
    }

    private fun DrawScope.glassFront(table: PourTable) {
        val g = table.level.glass
        val w = g.halfThickness * 2 * scale
        drawPath(glassPath, skin.glass.copy(alpha = 0.75f), style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(glassPath, skin.glassShine.copy(alpha = 0.85f), style = Stroke(w * 0.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // The fill line: dashes across, a tick on each side.
        val y = table.lineY * scale
        val l = (edgeX(g, table.lineY, left = true) + g.halfThickness) * scale
        val r = (edgeX(g, table.lineY, left = false) - g.halfThickness) * scale
        drawLine(skin.line, Offset(l, y), Offset(r, y), strokeWidth = 6f * scale, pathEffect = dash)
        drawLine(skin.line, Offset(l - 26f * scale, y), Offset(l + 10f * scale, y), strokeWidth = 10f * scale, cap = StrokeCap.Round)
        drawLine(skin.line, Offset(r - 10f * scale, y), Offset(r + 26f * scale, y), strokeWidth = 10f * scale, cap = StrokeCap.Round)
    }

    private fun DrawScope.vessel(path: Path, half: Float, color: Color, shade: Color) {
        val w = half * 2 * scale
        drawPath(path, shade, style = Stroke(w * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, color, style = Stroke(w * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, Color.White.copy(alpha = 0.35f), style = Stroke(w * 0.22f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    private fun outline(path: Path, v: Vessel) {
        path.reset()
        path.moveTo(v.points[0] * scale, v.points[1] * scale)
        for (i in 1 until v.size) path.lineTo(v.points[2 * i] * scale, v.points[2 * i + 1] * scale)
    }

    /** Where one side of [v] crosses height [y]. */
    private fun edgeX(v: Vessel, y: Float, left: Boolean): Float {
        var best = if (left) Float.MAX_VALUE else -Float.MAX_VALUE
        for (i in 0 until v.size - 1) {
            val ay = v.points[2 * i + 1]; val by = v.points[2 * i + 3]
            if ((ay <= y && by >= y) || (by <= y && ay >= y)) {
                val ax = v.points[2 * i]; val bx = v.points[2 * i + 2]
                val x = if (ay == by) (ax + bx) / 2f else ax + (bx - ax) * (y - ay) / (by - ay)
                best = if (left) min(best, x) else max(best, x)
            }
        }
        return best
    }

    /** A soft round blob of [color]: solid in the middle, fading to nothing at the edge. */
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
        const val DESIGN_W = 1080f
        /** The part of the design canvas the levels use, with room around it. */
        const val SCENE_TOP = 380f
        const val SCENE_BOTTOM = 1560f
        /** Each particle's blob, in design units: a little over the rest spacing so they merge. */
        const val BLOB_RADIUS = 21f
        const val FROTH_SPEED = 900f
    }
}
