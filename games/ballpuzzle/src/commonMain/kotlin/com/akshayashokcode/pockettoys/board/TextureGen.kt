package com.akshayashokcode.pockettoys.board

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/** Builds an image from non-premultiplied ARGB pixels, row by row. */
internal expect fun imageFromArgb(pixels: IntArray, width: Int, height: Int): ImageBitmap

/** A brush that paints [image] at its own size from (0, 0), filtered bilinearly, edges clamped. */
internal expect fun smoothImageBrush(image: ImageBitmap): androidx.compose.ui.graphics.ShaderBrush

/**
 * Procedural placeholder textures, so the spike needs no art files. Ported from the
 * Godot prototype (scripts/texture_gen.gd). Each returns ARGB pixels; they are made
 * once per screen size, never per frame.
 */
internal object TextureGen {

    /** Soft round blob with alpha falloff, white. Used for shadows, highlights and the glass sheen. */
    fun softDot(size: Int): IntArray = pixels(size) { x, y ->
        val d = dist(x, y, size)
        argb(1f, 1f, 1f, smooth01(1f - d))
    }

    /**
     * Polished steel sphere: it mirrors a bright "room" above a sharp horizon and a
     * dark floor below. The moving specular highlight is drawn on top at runtime.
     */
    fun steelBall(size: Int): IntArray {
        val half = size * 0.5f
        return pixels(size) { x, y ->
            val px = (x + 0.5f) / half - 1f
            val py = (y + 0.5f) / half - 1f
            val r2 = px * px + py * py
            val edge = ((1f - sqrt(r2)) * half + 0.5f).coerceIn(0f, 1f)
            if (edge <= 0f) return@pixels 0
            val nz = sqrt(max(0f, 1f - r2))
            // Reflection of a view ray straight into the screen: n · 2nz - (0, 0, 1).
            val reflY = py * 2f * nz
            val up = -reflY
            val env = if (up > 0.08f) 0.62f + 0.33f * smoothstep(0.08f, 0.85f, up)
            else 0.16f + 0.14f * smoothstep(-1f, 0.08f, up)
            // Warm bounce light from the board below.
            val bounce = smoothstep(0.2f, 1f, reflY) * 0.18f
            val fres = (1f - nz).pow(3)
            val v = lerp(env, 0.8f, fres * 0.35f) * (0.62f + 0.38f * nz.pow(0.35f))
            argb(v * 0.97f + bounce, v * 0.99f + bounce * 0.92f, v * 1.04f + bounce * 0.8f, edge)
        }
    }

    /**
     * A shallow dimple in the board, lit from the top-left. The hole edge sits at 80 %
     * of the texture radius; the outer ring is the bright lip.
     */
    fun dimple(size: Int, board: Color, hole: Color, rim: Color, darkness: Float): IntArray {
        val half = size * 0.5f
        val lx = -0.6f
        val ly = -0.8f
        return pixels(size) { x, y ->
            val px = (x + 0.5f) / half - 1f
            val py = (y + 0.5f) / half - 1f
            val d = sqrt(px * px + py * py)
            val facing = if (d > 0.0001f) (px * lx + py * ly) / d else 0f
            when {
                d < 0.8f -> {
                    val t = d / 0.8f
                    var c = mix(board, hole, darkness * (0.5f + 0.5f * (1f - t * t)))
                    // The rim shades the far side of the bowl from the light.
                    c = if (facing > 0f) darkened(c, facing * t * 0.35f * darkness)
                    else lightened(c, -facing * t * 0.12f)
                    // Blend the lip over the inside edge for an anti-aliased rim.
                    val lipIn = 1f - ((0.8f - d) / 0.05f).coerceIn(0f, 1f)
                    c = mix(c, rim, lipIn * max(0f, -facing) * 0.6f)
                    argb(c.red, c.green, c.blue, 1f)
                }
                d < 0.9f -> {
                    val k = 1f - (d - 0.8f) / 0.1f
                    val lit = max(0f, -facing)
                    val c = if (lit > 0f) rim else darkened(board, 0.25f)
                    val a = k * (0.25f + 0.6f * (if (lit > 0f) lit else max(0f, facing) * 0.6f))
                    argb(c.red, c.green, c.blue, a)
                }
                else -> 0
            }
        }
    }

    /** Fine neutral grain, drawn tiled over the board at low alpha. */
    fun grain(size: Int): IntArray {
        val rng = Random(7)
        return pixels(size) { _, _ ->
            val v = rng.nextFloat()
            argb(v, v, v, 1f)
        }
    }

    /**
     * The glass lid's glare streaks, as a 1-D strip across the board's diagonal
     * (scripts/glass_glare.gdshader): a broad soft streak and a thin sharp one.
     * Pixel i covers diagonal position [GLARE_D0] + i / width · ([GLARE_D1] - [GLARE_D0]),
     * in board widths. White, with the streak strength in alpha.
     */
    fun glareStrip(width: Int): IntArray = IntArray(width) { i ->
        val d = GLARE_D0 + (i + 0.5f) / width * (GLARE_D1 - GLARE_D0)
        val broad = exp(-sq((d - 0.42f) / 0.06f)) * 0.35f
        val thin = exp(-sq((d - 0.58f) / 0.01f)) * 0.6f
        argb(1f, 1f, 1f, (broad + thin).coerceIn(0f, 1f))
    }

    const val GLARE_D0 = 0.2f
    const val GLARE_D1 = 0.8f

    /**
     * The soft drop shadow under the frame: a rounded rectangle of [w]×[h] units with
     * corner [corner], fading out over [blur] units, rendered at [scale] pixels per unit
     * into a (w + 2·blur) × (h + 2·blur) image. Black, shadow strength in alpha.
     */
    fun roundedShadow(w: Float, h: Float, corner: Float, blur: Float, scale: Float): Pair<IntArray, IntArray> {
        val pw = ((w + 2 * blur) * scale).toInt().coerceAtLeast(1)
        val ph = ((h + 2 * blur) * scale).toInt().coerceAtLeast(1)
        val px = IntArray(pw * ph)
        for (y in 0 until ph) for (x in 0 until pw) {
            // Signed distance to the rounded rectangle, in units.
            val ux = (x + 0.5f) / scale - blur - w / 2
            val uy = (y + 0.5f) / scale - blur - h / 2
            val qx = kotlin.math.abs(ux) - (w / 2 - corner)
            val qy = kotlin.math.abs(uy) - (h / 2 - corner)
            val outside = sqrt(sq(max(qx, 0f)) + sq(max(qy, 0f))) + kotlin.math.min(max(qx, qy), 0f) - corner
            val a = 1f - smoothstep(-blur * 0.3f, blur, outside)
            px[y * pw + x] = argb(0f, 0f, 0f, a)
        }
        return px to intArrayOf(pw, ph)
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private inline fun pixels(size: Int, f: (Int, Int) -> Int): IntArray {
        val out = IntArray(size * size)
        for (y in 0 until size) for (x in 0 until size) out[y * size + x] = f(x, y)
        return out
    }

    private fun dist(x: Int, y: Int, size: Int): Float {
        val c = size * 0.5f
        val dx = x + 0.5f - c
        val dy = y + 0.5f - c
        return sqrt(dx * dx + dy * dy) / c
    }

    private fun sq(v: Float) = v * v
    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun smooth01(v: Float): Float {
        val t = v.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun smoothstep(e0: Float, e1: Float, x: Float) = smooth01((x - e0) / (e1 - e0))

    private fun mix(a: Color, b: Color, t: Float) =
        Color(lerp(a.red, b.red, t), lerp(a.green, b.green, t), lerp(a.blue, b.blue, t), lerp(a.alpha, b.alpha, t))

    /** Godot's Color.darkened / lightened. */
    private fun darkened(c: Color, k: Float) = Color(c.red * (1 - k), c.green * (1 - k), c.blue * (1 - k), c.alpha)
    private fun lightened(c: Color, k: Float) =
        Color(c.red + (1 - c.red) * k, c.green + (1 - c.green) * k, c.blue + (1 - c.blue) * k, c.alpha)

    private fun argb(r: Float, g: Float, b: Float, a: Float): Int {
        fun ch(v: Float) = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        return (ch(a) shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }
}
