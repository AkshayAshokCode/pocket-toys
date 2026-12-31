package com.akshayashokcode.pockettoys

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.akshayashokcode.pockettoys.board.BoardRenderer
import com.akshayashokcode.pockettoys.board.BoardTheme
import com.akshayashokcode.pockettoys.engine.Depth
import com.akshayashokcode.pockettoys.engine.DexterityBoard
import com.akshayashokcode.pockettoys.engine.FixedTilt
import com.akshayashokcode.pockettoys.engine.Floor
import com.akshayashokcode.pockettoys.engine.HoleSpec
import com.akshayashokcode.pockettoys.engine.Level
import com.akshayashokcode.pockettoys.engine.Obstacles
import com.akshayashokcode.pockettoys.engine.River
import com.akshayashokcode.pockettoys.engine.Tornado
import com.akshayashokcode.pockettoys.engine.Tuning
import com.akshayashokcode.pockettoys.ui.AppStyle
import com.akshayashokcode.pockettoys.ui.ToyButtons
import com.akshayashokcode.pockettoys.ui.ToyMaterial
import com.akshayashokcode.pockettoys.Unlock
import com.akshayashokcode.pockettoys.UnlockSet
import com.akshayashokcode.pockettoys.ui.HowToPage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ── Colours ──────────────────────────────────────────────────────────────────

private val CREAM = Color(0xFFFFF3DF)
private val BROWN = Color(0xFF3A2414)
private val SUN = Color(0xFFFFC93C)
private val TOY_RED = Color(0xFFC8372D)
private val TOY_RED_DARK = Color(0xFF9E2A22)
private val CARD = Color(0xFFEFE5CF)
private val DIMPLE = Color(0xFFCDBF9F)

/** The board as the toy: a red plastic case around a printed cream card. */
val BallPuzzleBoard = BoardTheme(
    background = Color(0xFF4A2E1C),
    frame = TOY_RED,
    board = CARD,
    boardLip = Color(0xFFC9B892),
    hole = Color(0xFF4A3A28),
    holeRim = Color(0xFFFFFBF1),
    text = CREAM,
    accent = SUN,
)

/** Grain lines for the desk: y position, wobble phase, thickness, darkness. Fixed, so the desk doesn't shimmer. */
private val GRAIN = FloatArray(4 * 90).also { g ->
    val r = Random(4)
    for (i in 0 until 90) {
        g[4 * i] = r.nextFloat()
        g[4 * i + 1] = r.nextFloat() * 6.28f
        g[4 * i + 2] = 1f + r.nextFloat() * 4f
        g[4 * i + 3] = 0.05f + r.nextFloat() * 0.12f
    }
}

/** A warm wooden desk under a lamp: planks, grain, and light pooling in the middle. */
@Composable
fun DeskBackdrop() {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFF8A5A36), Color(0xFF6E4427), Color(0xFF5A361F))))
        // Grain: long gentle waves running across the planks.
        for (i in 0 until 90) {
            val y0 = GRAIN[4 * i] * h
            val ph = GRAIN[4 * i + 1]
            val path = Path()
            var x = 0f
            path.moveTo(0f, y0)
            while (x <= w) {
                x += w / 24f
                path.lineTo(x, y0 + sin(x / w * 5f + ph) * h * 0.006f + sin(x / w * 17f + ph * 2f) * h * 0.002f)
            }
            drawPath(path, Color(0xFF2A160A).copy(alpha = GRAIN[4 * i + 3]), style = Stroke(GRAIN[4 * i + 2]))
        }
        // Plank seams.
        for (k in 1..4) {
            val y = h * k / 5f
            drawRect(Color(0x55241208), Offset(0f, y - 2f), Size(w, 4f))
            drawRect(Color(0x22FFE2B8), Offset(0f, y + 2f), Size(w, 2f))
        }
        // Lamp light and a dark vignette at the edges.
        drawRect(Brush.radialGradient(listOf(Color(0x40FFE0A8), Color(0x00FFE0A8)), Offset(w * 0.5f, h * 0.45f), h * 0.55f))
        drawRect(Brush.radialGradient(listOf(Color(0x00000000), Color(0x99000000)), Offset(w * 0.5f, h * 0.5f), h * 0.75f))
    }
}

/** Carved wood: pale maple for PLAY, walnut for the rest. */
private val WoodButtons = ToyButtons(
    main = ToyMaterial(
        listOf(Color(0xFFF3CB8B), Color(0xFFE2AC62), Color(0xFFCB8E45)), side = Color(0xFF7C4A1F),
        ink = Color(0xFF3B1F0C), cut = Color(0x80FFF0D0),
    ),
    small = ToyMaterial(
        listOf(Color(0xFFA86B3C), Color(0xFF8D552C), Color(0xFF74421F)), side = Color(0xFF3A1D0B),
        ink = CREAM, cut = Color(0x80200E04),
    ),
)

/** Ball Puzzle's colours outside the board. */
val BallPuzzleStyle = AppStyle(
    ink = CREAM,
    inkSoft = CREAM.copy(alpha = 0.7f),
    accent = SUN,
    onAccent = BROWN,
    chip = Color(0x55000000),
    onChip = CREAM,
    glass = Color(0x401A0A02),
    buttons = WoodButtons,
    panel = Color(0xFFFFF6E5),
    onPanel = BROWN,
    onPanelSoft = BROWN.copy(alpha = 0.6f),
    scrim = Color(0x8C1A0E06),
    backdrop = { DeskBackdrop() },
)

// ── Pictures ─────────────────────────────────────────────────────────────────

/** A steel ball with a window highlight. */
private fun DrawScope.ball(c: Offset, r: Float) {
    drawCircle(Color(0x44000000), r, c + Offset(r * 0.2f, r * 0.35f))
    drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFB9BEC4), Color(0xFF5A6068)), c - Offset(r * 0.35f, r * 0.4f), r * 1.5f), r, c)
    drawCircle(Color.White.copy(alpha = 0.9f), r * 0.22f, c - Offset(r * 0.35f, r * 0.38f))
}

private fun DrawScope.dimple(c: Offset, r: Float) {
    drawCircle(Brush.radialGradient(listOf(Color(0xFF8E7E62), DIMPLE), c + Offset(r * 0.15f, r * 0.2f), r), r, c)
    drawCircle(Color(0x99FFFFFF), r, c, style = Stroke(r * 0.12f))
}

/**
 * The toy, small: red case, cream card, dimples at [holes] (fractions of the card), and
 * balls at [balls]. Coordinates are 0..1 across the card.
 */
private fun DrawScope.toy(holes: FloatArray, balls: FloatArray, path: FloatArray? = null, pit: FloatArray? = null) {
    val s = size.minDimension
    val o = Offset((size.width - s) / 2f, (size.height - s) / 2f)
    drawRoundRect(Color(0x55000000), o + Offset(s * 0.02f, s * 0.035f), Size(s, s), CornerRadius(s * 0.12f))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFE0493D), TOY_RED, TOY_RED_DARK), o, o + Offset(s, s)), o, Size(s, s), CornerRadius(s * 0.12f))
    drawRoundRect(Color(0x33FFFFFF), o + Offset(s * 0.02f, s * 0.02f), Size(s * 0.96f, s * 0.96f), CornerRadius(s * 0.1f), style = Stroke(s * 0.008f))
    val m = s * 0.09f
    val cs = s - 2 * m
    val co = o + Offset(m, m)
    drawRoundRect(CARD, co, Size(cs, cs), CornerRadius(s * 0.05f))
    fun at(x: Float, y: Float) = co + Offset(x * cs, y * cs)
    if (path != null) {
        val p = Path()
        p.moveTo(at(path[0], path[1]).x, at(path[0], path[1]).y)
        var i = 2
        while (i < path.size) { p.lineTo(at(path[i], path[i + 1]).x, at(path[i], path[i + 1]).y); i += 2 }
        drawPath(p, Color(0xFF3A2A1A).copy(alpha = 0.55f), style = Stroke(cs * 0.012f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(cs * 0.03f, cs * 0.025f))))
    }
    if (pit != null) {
        var i = 0
        while (i < pit.size) {
            drawCircle(Color(0xFF0D0B09), cs * 0.055f, at(pit[i], pit[i + 1]))
            drawCircle(Color(0x66FFFFFF), cs * 0.055f, at(pit[i], pit[i + 1]), style = Stroke(cs * 0.006f))
            i += 2
        }
    }
    var i = 0
    while (i < holes.size) { dimple(at(holes[i], holes[i + 1]), cs * 0.07f); i += 2 }
    i = 0
    while (i < balls.size) { ball(at(balls[i], balls[i + 1]), cs * 0.055f); i += 2 }
    // The clear lid's glare.
    drawRect(
        Brush.linearGradient(listOf(Color(0x00FFFFFF), Color(0x40FFFFFF), Color(0x00FFFFFF)), co + Offset(cs * 0.2f, 0f), co + Offset(cs * 0.55f, cs * 0.35f)),
        co, Size(cs, cs),
    )
}

private val HOLES = floatArrayOf(0.5f, 0.34f, 0.3f, 0.66f, 0.7f, 0.66f)

/** The title screen's toy: balls rolling round and settling into their dimples, over and over. */
@Composable
fun BallPuzzleHero(modifier: Modifier) {
    val t by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing)))
    Canvas(modifier) {
        val balls = FloatArray(6)
        for (k in 0 until 3) {
            // Each ball circles in to its dimple, rests, then is shaken loose.
            val phase = (t + k * 0.12f) % 1f
            val settle = if (phase < 0.55f) 1f - phase / 0.55f else if (phase < 0.85f) 0f else (phase - 0.85f) / 0.15f
            val a = phase * 9f + k * 2f
            val r = settle * 0.22f
            balls[2 * k] = (HOLES[2 * k] + cos(a) * r).coerceIn(0.08f, 0.92f)
            balls[2 * k + 1] = (HOLES[2 * k + 1] + sin(a) * r).coerceIn(0.08f, 0.92f)
        }
        rotate(sin(t * 2f * PI.toFloat()) * 4f) { toy(HOLES, balls) }
    }
}

/** A phone lying flat, seen from above and a little in front, tipped by [tipX], [tipY] (-1..1). */
private fun DrawScope.phoneWithToy(tipX: Float, tipY: Float, balls: FloatArray) {
    withTransform({
        scale(1f - kotlin.math.abs(tipX) * 0.12f, 1f - kotlin.math.abs(tipY) * 0.12f)
        rotate(tipX * 6f)
    }) {
        val s = size.minDimension
        val pw = s * 0.62f
        val ph = s * 0.92f
        val o = Offset((size.width - pw) / 2f, (size.height - ph) / 2f)
        drawRoundRect(Color(0x44000000), o + Offset(s * 0.02f, s * 0.03f), Size(pw, ph), CornerRadius(s * 0.08f))
        drawRoundRect(Color(0xFF22252B), o, Size(pw, ph), CornerRadius(s * 0.08f))
        val inset = s * 0.03f
        withTransform({
            translate(o.x + inset, o.y + (ph - (pw - 2 * inset)) / 2f)
        }) {
            val inner = pw - 2 * inset
            withTransform({ scale(inner / size.minDimension, inner / size.minDimension, Offset.Zero) }) {
                toy(HOLES, balls)
            }
        }
    }
}

/** The board on the last how-to page. */
private val SURPRISES = Level(
    "Surprises",
    listOf(HoleSpec(840f, 700f, Depth.DEEP)),
    starts = floatArrayOf(100f, 330f),
    obstacles = Obstacles(
        rivers = listOf(River(300f, 0f, 520f, DexterityBoard.SIZE, 0f, 533f)),
        tornadoes = listOf(Tornado(floatArrayOf(740f, 240f, 740f, 420f), 3.6f)),
    ),
    floor = Floor.MEADOW,
)

/** How to play: hold flat, tilt to roll, settle every ball, mind the holes. */
val BallPuzzleHowTo = listOf(
    HowToPage("Hold it flat", "Hold your phone flat, face up,\nlike the little puzzle in your palm.") { m ->
        val t by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing)))
        Canvas(m) {
            val a = t * 2f * PI.toFloat()
            phoneWithToy(sin(a) * 0.15f, cos(a) * 0.1f, floatArrayOf(0.2f, 0.2f, 0.8f, 0.25f, 0.5f, 0.85f))
        }
    },
    HowToPage("Tilt to roll", "Tip the phone gently and the\nsteel balls roll downhill.") { m ->
        val t by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(3000, easing = LinearEasing)))
        Canvas(m) {
            val tip = sin(t * 2f * PI.toFloat())
            val x = 0.5f + tip * 0.36f
            phoneWithToy(tip, 0f, floatArrayOf(x, 0.2f, x * 0.9f + 0.05f, 0.5f, x, 0.82f))
        }
    },
    HowToPage("Settle every ball", "Rest each ball in a dimple.\nA jolt knocks them out, so go easy.") { m ->
        val t by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing)))
        Canvas(m) {
            val balls = FloatArray(6)
            for (k in 0 until 3) {
                val p = ((t * 1.4f - k * 0.18f).coerceIn(0f, 1f))
                val from = floatArrayOf(0.15f, 0.12f, 0.85f, 0.15f, 0.5f, 0.9f)
                balls[2 * k] = from[2 * k] + (HOLES[2 * k] - from[2 * k]) * p
                balls[2 * k + 1] = from[2 * k + 1] + (HOLES[2 * k + 1] - from[2 * k + 1]) * p
            }
            toy(HOLES, balls)
        }
    },
    HowToPage("Mind the holes", "In the mazes, roll past every flag in order.\nThey turn green, then the goal opens.") { m ->
        val t by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing)))
        Canvas(m) {
            val path = floatArrayOf(0.12f, 0.2f, 0.88f, 0.2f, 0.88f, 0.8f, 0.3f, 0.8f)
            // Along the path: 0.76 + 0.6 + 0.58 long.
            val d = t * 1.94f
            val (bx, by) = when {
                d < 0.76f -> Pair(0.12f + d, 0.2f)
                d < 1.36f -> Pair(0.88f, 0.2f + (d - 0.76f))
                else -> Pair(0.88f - (d - 1.36f), 0.8f)
            }
            toy(floatArrayOf(0.3f, 0.8f), floatArrayOf(bx, by), path = path, pit = floatArrayOf(0.5f, 0.38f, 0.66f, 0.62f, 0.3f, 0.5f))
        }
    },
    HowToPage("Expect surprises", "Rivers sweep you along. Tornadoes throw\nyou back. New tricks keep turning up.") { m ->
        val t by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing)))
        val board = remember { DexterityBoard(Tuning(), FixedTilt(), level = SURPRISES) }
        val renderer = remember { BoardRenderer(BallPuzzleBoard) }
        Canvas(m) {
            // Rolls right, is carried down by the river, and settles.
            val x = 100f + 740f * (t * 1.25f).coerceAtMost(1f)
            val y = 330f + 300f * ((x - 300f) / 220f).coerceIn(0f, 1f) + 70f * ((x - 520f) / 320f).coerceIn(0f, 1f)
            board.showAt(x, y, t * 3.6f)
            val s = size.minDimension / (DexterityBoard.SIZE + 2 * BoardRenderer.MARGIN + 30f)
            renderer.prepare(s, board.level)
            renderer.draw(this, board, (size.width - DexterityBoard.SIZE * s) / 2f, (size.height - DexterityBoard.SIZE * s) / 2f, s)
        }
    },
)

// ── Collection ───────────────────────────────────────────────────────────────

/** Ball finishes: a tint over the steel. */
val BallFinishes = UnlockSet(
    "balls", "Ball finish",
    listOf(Unlock("Steel", 0), Unlock("Brass", 8), Unlock("Copper", 18), Unlock("Gold", 30), Unlock("Black Chrome", 45), Unlock("Rose Gold", 65)),
)
private val FINISH_TINTS = listOf(
    Color.White, Color(0xFFEBCB7A), Color(0xFFE59C6E), Color(0xFFFFD84A), Color(0xFF7C838F), Color(0xFFF5B8AA),
)

/** The plastic case around the board. */
val FrameColours = UnlockSet(
    "frame", "Frame colour",
    listOf(Unlock("Cherry", 0), Unlock("Ocean", 5), Unlock("Mint", 14), Unlock("Grape", 24), Unlock("Midnight", 38), Unlock("Sunshine", 55)),
)
private val FRAME_COLOURS = listOf(
    TOY_RED, Color(0xFF2F6FD0), Color(0xFF2FA37A), Color(0xFF7D4FC4), Color(0xFF2A2F3A), Color(0xFFF0B429),
)

val BallPuzzleUnlocks = listOf(BallFinishes, FrameColours)

/** The board in the player's chosen ball finish and frame colour. */
fun ballPuzzleBoard(finish: Int, frame: Int): BoardTheme =
    BallPuzzleBoard.copy(ballTint = FINISH_TINTS[finish.coerceIn(FINISH_TINTS.indices)], frame = FRAME_COLOURS[frame.coerceIn(FRAME_COLOURS.indices)])

private fun Color.times(t: Color) = Color(red * t.red, green * t.green, blue * t.blue, alpha)

/** A steel ball with a window highlight, tinted. */
private fun DrawScope.tintedBall(c: Offset, r: Float, tint: Color) {
    drawCircle(Color(0x44000000), r, c + Offset(r * 0.2f, r * 0.35f))
    drawCircle(
        Brush.radialGradient(listOf(Color.White.times(tint), Color(0xFFB9BEC4).times(tint), Color(0xFF5A6068).times(tint)), c - Offset(r * 0.35f, r * 0.4f), r * 1.5f),
        r, c,
    )
    drawCircle(Color.White.copy(alpha = 0.9f), r * 0.22f, c - Offset(r * 0.35f, r * 0.38f))
}

/** One item of the collection, for its tile. */
@Composable
fun BallPuzzleUnlockPreview(set: UnlockSet, index: Int, modifier: Modifier) {
    Canvas(modifier) {
        val s = size.minDimension
        val c = Offset(size.width / 2f, size.height / 2f)
        if (set.key == BallFinishes.key) {
            tintedBall(c, s * 0.36f, FINISH_TINTS[index])
        } else {
            val frame = FRAME_COLOURS[index]
            val o = Offset(c.x - s * 0.44f, c.y - s * 0.44f)
            drawRoundRect(Color(0x55000000), o + Offset(s * 0.02f, s * 0.04f), Size(s * 0.88f, s * 0.88f), CornerRadius(s * 0.12f))
            drawRoundRect(frame, o, Size(s * 0.88f, s * 0.88f), CornerRadius(s * 0.12f))
            drawRoundRect(CARD, o + Offset(s * 0.1f, s * 0.1f), Size(s * 0.68f, s * 0.68f), CornerRadius(s * 0.04f))
            dimple(Offset(c.x, c.y - s * 0.13f), s * 0.07f)
            dimple(Offset(c.x - s * 0.15f, c.y + s * 0.14f), s * 0.07f)
            tintedBall(Offset(c.x + s * 0.16f, c.y + s * 0.12f), s * 0.06f, Color.White)
        }
    }
}
