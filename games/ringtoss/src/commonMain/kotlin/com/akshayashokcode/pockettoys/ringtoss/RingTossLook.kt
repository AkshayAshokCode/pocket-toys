package com.akshayashokcode.pockettoys.ringtoss

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.akshayashokcode.pockettoys.Unlock
import com.akshayashokcode.pockettoys.UnlockSet
import com.akshayashokcode.pockettoys.ui.AppStyle
import com.akshayashokcode.pockettoys.ui.HowToPage
import kotlin.math.PI
import kotlin.math.sin

// ── Colours ──────────────────────────────────────────────────────────────────

private val NAVY = Color(0xFF173049)
private val CORAL = Color(0xFFE5483B)
private val CREAM = Color(0xFFFFF8EC)
private val CASE_LIGHT = Color(0xFFF2B33D)
private val CASE_DARK = Color(0xFFD98A1E)
private val WATER_TOP = Color(0xFF7FD3EC)
private val WATER_BOTTOM = Color(0xFF1C5F8F)
private val PEG = Color(0xFFF7F1E3)
private val RING_COLORS = listOf(Color(0xFFE84A5F), Color(0xFFFFC93C), Color(0xFF4CC38A), Color(0xFF3D7BFD), Color(0xFFA66CFF))

/** A sunny day at the seaside: sky, sun, a few clouds, and sand at the bottom. */
@Composable
fun SeasideBackdrop() {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(
            Brush.verticalGradient(
                0f to Color(0xFF7CCBF2), 0.55f to Color(0xFFBDE7F8), 0.8f to Color(0xFFFFE6BA), 1f to Color(0xFFF4CF8E),
            ),
        )
        // Sun with a soft glow, below the top-right chips so it never sits behind them.
        val sun = Offset(w * 0.86f, h * 0.135f)
        drawCircle(Brush.radialGradient(listOf(Color(0x88FFF3B0), Color(0x00FFF3B0)), sun, w * 0.32f), w * 0.32f, sun)
        drawCircle(Color(0xFFFFE98A), w * 0.06f, sun)
        // Clouds: overlapping soft circles.
        fun cloud(cx: Float, cy: Float, s: Float, a: Float) {
            val c = Color.White.copy(alpha = a)
            drawCircle(c, s * 0.5f, Offset(cx, cy))
            drawCircle(c, s * 0.38f, Offset(cx - s * 0.55f, cy + s * 0.12f))
            drawCircle(c, s * 0.42f, Offset(cx + s * 0.55f, cy + s * 0.1f))
            drawRoundRect(c, Offset(cx - s * 0.9f, cy + s * 0.05f), Size(s * 1.8f, s * 0.45f), CornerRadius(s * 0.22f))
        }
        // Kept clear of the top bar, the title and the hint line.
        cloud(w * 0.13f, h * 0.15f, w * 0.08f, 0.85f)
        cloud(w * 0.86f, h * 0.37f, w * 0.09f, 0.6f)
        cloud(w * 0.12f, h * 0.52f, w * 0.07f, 0.5f)
        // Sea line and sand.
        val sea = h * 0.82f
        drawRect(Color(0xFF5DB8E0), Offset(0f, sea - h * 0.03f), Size(w, h * 0.03f))
        drawRect(Color(0x66FFFFFF), Offset(0f, sea - h * 0.03f), Size(w, h * 0.004f))
        drawRect(Brush.verticalGradient(listOf(Color(0xFFF6D9A0), Color(0xFFE9BE78)), sea, h), Offset(0f, sea), Size(w, h - sea))
        for (k in 0 until 40) {
            val x = (k * 97.3f % 1f + k * 0.0371f) % 1f * w
            val y = sea + ((k * 53 % 100) / 100f) * (h - sea)
            drawCircle(Color(0x33A9783B), 2.5f + (k % 3), Offset(x, y))
        }
    }
}

/** Ring Toss's colours outside the tank. */
val RingTossStyle = AppStyle(
    ink = NAVY,
    inkSoft = NAVY.copy(alpha = 0.65f),
    accent = CORAL,
    onAccent = Color.White,
    chip = Color(0xD9FFFFFF),
    onChip = NAVY,
    glass = Color(0x59FFFFFF),
    panel = CREAM,
    onPanel = NAVY,
    onPanelSoft = NAVY.copy(alpha = 0.6f),
    scrim = Color(0x66173049),
    backdrop = { SeasideBackdrop() },
)

// ── Pictures ─────────────────────────────────────────────────────────────────

/** A ring seen at a slight angle: a squashed doughnut. */
private fun DrawScope.ring(c: Offset, r: Float, color: Color, tilt: Float = 0f) {
    rotate(tilt, c) {
        drawOval(color.copy(alpha = 0.55f), Offset(c.x - r, c.y - r * 0.32f), Size(2 * r, r * 0.64f), style = Stroke(r * 0.3f))
        drawOval(color, Offset(c.x - r, c.y - r * 0.28f), Size(2 * r, r * 0.56f), style = Stroke(r * 0.26f))
    }
}

/**
 * The toy itself, small: orange case, water window, a peg, rings drifting in the water
 * at heights [rings] (0 bottom .. 1 top), and two red buttons; [press] lights one.
 */
private fun DrawScope.toy(
    rings: FloatArray, ringX: FloatArray, press: Int = -1, pegs: FloatArray = floatArrayOf(0.5f), stack: Int = 0,
    light: Color = CASE_LIGHT, dark: Color = CASE_DARK, palette: List<Color> = RING_COLORS,
) {
    val w = size.width
    val h = size.height
    val cw = w * 0.72f
    val ch = h * 0.94f
    val left = (w - cw) / 2f
    val top = (h - ch) / 2f
    drawRoundRect(Color(0x33000000), Offset(left + w * 0.015f, top + h * 0.02f), Size(cw, ch), CornerRadius(cw * 0.14f))
    drawRoundRect(Brush.verticalGradient(listOf(light, dark), top, top + ch), Offset(left, top), Size(cw, ch), CornerRadius(cw * 0.14f))
    val wx = left + cw * 0.09f
    val wy = top + cw * 0.09f
    val ww = cw * 0.82f
    val wh = ch * 0.66f
    drawRoundRect(Color(0xFF9C6A1C), Offset(wx - 6f, wy - 6f), Size(ww + 12f, wh + 12f), CornerRadius(18f))
    drawRect(Brush.verticalGradient(listOf(WATER_TOP, WATER_BOTTOM), wy, wy + wh), Offset(wx, wy), Size(ww, wh))
    drawRect(Color(0x22FFFFFF), Offset(wx + ww * 0.08f, wy), Size(ww * 0.06f, wh))
    val floor = wy + wh - wh * 0.06f
    for (p in pegs) {
        val px = wx + ww * p
        drawLine(PEG, Offset(px, floor), Offset(px, wy + wh * 0.45f), ww * 0.025f, StrokeCap.Round)
        for (k in 0 until stack) ring(Offset(px, floor - ww * 0.03f - k * ww * 0.045f), ww * 0.09f, palette[k % palette.size])
    }
    for (i in rings.indices) {
        val y = floor - ww * 0.04f - rings[i] * (wh * 0.82f)
        ring(Offset(wx + ww * ringX[i], y), ww * 0.09f, palette[i % palette.size], tilt = sin(rings[i] * 9f + i) * 12f)
    }
    val by = top + ch * 0.86f
    for (side in 0..1) {
        val bx = left + cw * (if (side == 0) 0.27f else 0.73f)
        val r = cw * 0.11f
        drawCircle(Color(0xFF8C5A14), r * 1.12f, Offset(bx, by + r * 0.08f))
        drawCircle(if (press == side) Color(0xFFB8352B) else CORAL, r, Offset(bx, by + if (press == side) r * 0.08f else 0f))
        if (press != side) drawCircle(Color(0x66FFFFFF), r * 0.35f, Offset(bx - r * 0.3f, by - r * 0.3f))
    }
}

/** The title screen's toy, rings bobbing in the water. */
@Composable
fun RingTossHero(modifier: Modifier) {
    val t by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing)))
    Canvas(modifier) {
        val a = t * 2f * PI.toFloat()
        toy(
            rings = floatArrayOf(0.62f + 0.08f * sin(a), 0.4f + 0.1f * sin(a * 2f + 1f), 0.8f + 0.06f * sin(a + 2f)),
            ringX = floatArrayOf(0.25f + 0.04f * sin(a * 2f), 0.72f + 0.05f * sin(a + 0.5f), 0.55f + 0.06f * sin(a * 3f)),
            stack = 2,
        )
    }
}

/** How to play: press to pump, tilt to steer, ring them all. */
val RingTossHowTo = listOf(
    HowToPage("Press to pump", "Hold the phone upright and press\nthe red buttons to blow water up.") { m ->
        val t by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)))
        Canvas(m) {
            // Pressed for the first half: the ring above that button rises, then sinks.
            val pressed = t < 0.45f
            val rise = if (t < 0.45f) t / 0.45f else 1f - (t - 0.45f) / 0.55f
            toy(floatArrayOf(rise * 0.85f, 0.05f), floatArrayOf(0.28f, 0.7f), press = if (pressed) 0 else -1)
            if (pressed) {
                val bx = size.width * (0.14f + 0.72f * 0.27f)
                val by = size.height * (0.03f + 0.94f * 0.86f)
                for (k in 0 until 6) {
                    val y = by - size.height * (0.12f + ((t * 3f + k * 0.17f) % 1f) * 0.55f)
                    drawCircle(Color(0xAAFFFFFF), size.width * 0.012f, Offset(bx + sin(k * 2f + t * 20f) * 10f, y))
                }
            }
        }
    },
    HowToPage("Tilt to steer", "Tip the phone left and right to guide\nthe sinking rings onto the pegs.") { m ->
        val t by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Restart))
        Canvas(m) {
            val tip = sin(t * 2f * PI.toFloat()) * 10f
            rotate(tip) {
                val y = 0.85f - t * 0.75f
                toy(floatArrayOf(y.coerceAtLeast(0.12f)), floatArrayOf(0.5f + tip / 10f * 0.08f * (1f - y)))
            }
        }
    },
    HowToPage("Ring them all", "Land every ring on a peg. Coloured\npegs want rings of their own colour.") { m ->
        val t by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)))
        Canvas(m) {
            val drop = (1f - t).coerceIn(0f, 1f)
            toy(floatArrayOf(0.08f + drop * 0.6f), floatArrayOf(0.34f), pegs = floatArrayOf(0.34f, 0.7f), stack = 2)
        }
    },
)

// ── Collection ───────────────────────────────────────────────────────────────

/** Ring sets: five colours each, told apart easily, since some tanks sort by colour. */
val RingSets = UnlockSet(
    "rings", "Ring set",
    listOf(Unlock("Classic", 0), Unlock("Pastel", 6), Unlock("Neon", 15), Unlock("Jewel", 28), Unlock("Sunset", 45)),
)
private val RING_PALETTES = listOf(
    RING_COLORS,
    listOf(Color(0xFFFF8FA3), Color(0xFFFFE08A), Color(0xFF8EE3B8), Color(0xFF8FB8FF), Color(0xFFCDB2FF)),
    listOf(Color(0xFFFF2E63), Color(0xFFFFE600), Color(0xFF00F5A0), Color(0xFF00C2FF), Color(0xFFC04CFF)),
    listOf(Color(0xFFC2185B), Color(0xFFF9A825), Color(0xFF00897B), Color(0xFF1E4FD8), Color(0xFF6A1B9A)),
    listOf(Color(0xFFE63946), Color(0xFFFFA94D), Color(0xFFFFE066), Color(0xFFF06595), Color(0xFF7048E8)),
)

/** The toy's plastic case. */
val ShellColours = UnlockSet(
    "shell", "Toy colour",
    listOf(Unlock("Sunny", 0), Unlock("Ocean", 4), Unlock("Bubblegum", 12), Unlock("Lime", 22), Unlock("Grape", 35), Unlock("Silver", 55)),
)
private val SHELLS = listOf(
    CASE_LIGHT to CASE_DARK,
    Color(0xFF6CC3F2) to Color(0xFF2F86C9),
    Color(0xFFFFA3CB) to Color(0xFFE0619C),
    Color(0xFFA6DC5A) to Color(0xFF5FA62A),
    Color(0xFFB792F2) to Color(0xFF7C55C9),
    Color(0xFFE3E7EC) to Color(0xFF9AA3AE),
)

val RingTossUnlocks = listOf(RingSets, ShellColours)

/** The tank in the player's chosen rings and case. */
fun ringTossSkin(rings: Int, shell: Int): TankSkin {
    val (light, dark) = SHELLS[shell.coerceIn(SHELLS.indices)]
    return TankSkin(RING_PALETTES[rings.coerceIn(RING_PALETTES.indices)], light, dark)
}

/** One item of the collection, for its tile. */
@Composable
fun RingTossUnlockPreview(set: UnlockSet, index: Int, modifier: Modifier) {
    Canvas(modifier) {
        if (set.key == RingSets.key) {
            val pal = RING_PALETTES[index]
            val s = size.minDimension
            for (k in 0 until 5) {
                val a = (-PI / 2 + k * 2 * PI / 5).toFloat()
                val c = Offset(size.width / 2f + kotlin.math.cos(a) * s * 0.27f, size.height / 2f + sin(a) * s * 0.27f)
                ring(c, s * 0.15f, pal[k], tilt = k * 20f - 40f)
            }
        } else {
            val (light, dark) = SHELLS[index]
            toy(floatArrayOf(0.7f, 0.35f), floatArrayOf(0.3f, 0.7f), light = light, dark = dark)
        }
    }
}
