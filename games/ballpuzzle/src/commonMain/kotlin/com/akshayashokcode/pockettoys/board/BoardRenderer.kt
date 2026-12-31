package com.akshayashokcode.pockettoys.board

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.akshayashokcode.pockettoys.engine.DexterityBoard
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.BALL_RADIUS
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.HOLE_RADIUS
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.LIP
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.SIZE
import com.akshayashokcode.pockettoys.engine.Depth
import com.akshayashokcode.pockettoys.engine.Floor
import com.akshayashokcode.pockettoys.engine.Obstacles
import com.akshayashokcode.pockettoys.engine.Level
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Draws the dexterity puzzle in one Canvas, matching the Godot prototype's look
 * (Board._draw and the glass glare shader).
 *
 * The parts that never move (frame, shadow, board, grain, dimples) are rendered once
 * per screen size into a cached image. Each frame then draws that image, the balls
 * and the glass glare, in board units under one scale transform.
 *
 * Per-frame drawing allocates nothing: images are painted as rectangles filled with
 * prebuilt image brushes, because Compose's drawImage allocates on Skia (iOS, desktop)
 * on every call. Kotlin/Native on iOS is where GC hitches would hurt.
 */
class BoardRenderer(private val baseTheme: BoardTheme, private val layers: RenderLayers = RenderLayers()) {

    /** [baseTheme] on the current level's floor. */
    private var theme = baseTheme
    private var builtFloor = Floor.CARD
    private val obstacles = ObstaclePainter()

    /** An image and the brush that paints it, from (0, 0) at its own pixel size. */
    private class Texture(val brush: ShaderBrush, val width: Float, val height: Float)

    private fun texture(image: ImageBitmap) = Texture(smoothImageBrush(image), image.width.toFloat(), image.height.toFloat())

    // Built by prepare() for the current scale.
    private var builtScale = -1f
    private var builtLevel: Level? = null
    private lateinit var background: Texture
    private var backgroundPad = 0 // screen px between the cached image's corner and the board's
    /** Frame, shadow, board and grain: the same for every level. */
    private var baseImage: ImageBitmap? = null
    private lateinit var holeTextures: Array<Texture>
    private lateinit var ball: Texture
    private lateinit var softDot: Texture
    private lateinit var glareStrip: Texture

    private val shadowFilter = ColorFilter.tint(Color.Black, BlendMode.SrcIn)
    private val glareFilter = ColorFilter.tint(theme.glareTint, BlendMode.SrcIn)
    private val ballFilter: ColorFilter? =
        if (theme.ballTint == Color.White) null else ColorFilter.lighting(theme.ballTint, tintLift(theme.ballTint))
    private val sunkBallFilter = ColorFilter.lighting(
        Color(theme.ballTint.red * 0.88f, theme.ballTint.green * 0.88f, theme.ballTint.blue * 0.88f), Color.Black,
    )

    /** Lifts a tinted ball's shadow side a little, so gold reads as gold rather than olive. */
    private fun tintLift(t: Color) = Color(t.red * 0.2f, t.green * 0.2f, t.blue * 0.2f)
    private val glareEdge = Stroke(width = GLARE_EDGE)

    /** Where the room light's reflections sit; slides against the tilt, as if the light stayed put. */
    var lightX = 0f; private set
    var lightY = 0f; private set

    /** Eases the reflections toward the current tilt. Call once per frame. */
    fun updateLight(tiltX: Float, tiltY: Float, frameSeconds: Float) {
        val k = 1f - exp(-frameSeconds * 12f)
        lightX += (-tiltX - lightX) * k
        lightY += (-tiltY - lightY) * k
    }

    /**
     * Builds the images for [scale] screen pixels per board unit and [level]'s layout.
     * Cheap to call every frame: it only works when either changes.
     */
    fun prepare(scale: Float, level: Level) {
        if (scale == builtScale && level === builtLevel) return
        if (scale != builtScale || level.floor != builtFloor) {
            theme = baseTheme.on(level.floor)
            builtFloor = level.floor
            val ballPx = ceil(2f * BALL_RADIUS * scale).toInt().coerceAtLeast(8)
            ball = texture(imageFromArgb(TextureGen.steelBall(ballPx), ballPx, ballPx))
            softDot = texture(imageFromArgb(TextureGen.softDot(SOFT_DOT_PX), SOFT_DOT_PX, SOFT_DOT_PX))
            glareStrip = texture(imageFromArgb(TextureGen.glareStrip(GLARE_STRIP_PX), GLARE_STRIP_PX, 1))
            val holePx = ceil(2f * HOLE_DRAW * scale).toInt().coerceAtLeast(8)
            holeTextures = Array(Depth.entries.size) { i ->
                val pixels = TextureGen.dimple(holePx, theme.board, theme.hole, theme.holeRim, HOLE_DARKNESS[i])
                texture(imageFromArgb(pixels, holePx, holePx))
            }
            baseImage = null
        }
        builtScale = scale
        builtLevel = level
        buildBackground(scale, level)
    }

    /** Renders frame, shadow, board, grain, dimples, traps, walls and pegs into one image at screen resolution. */
    private fun buildBackground(scale: Float, level: Level) {
        backgroundPad = ceil((FRAME_GROW + SHADOW_BLUR) * scale).toInt()
        val boardPx = ceil(SIZE * scale).toInt()
        val w = boardPx + 2 * backgroundPad
        val h = w + ceil(SHADOW_DROP * scale).toInt()
        val size = Size(w.toFloat(), h.toFloat())
        val base = baseImage ?: ImageBitmap(w, h).also { img ->
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), size) {
                withTransform({
                    translate(backgroundPad.toFloat(), backgroundPad.toFloat())
                    scale(scale, scale, pivot = Offset.Zero)
                }) { drawFrameAndBoard(scale) }
            }
            baseImage = img
        }
        val image = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), size) {
            drawImage(base)
            withTransform({
                translate(backgroundPad.toFloat(), backgroundPad.toFloat())
                scale(scale, scale, pivot = Offset.Zero)
            }) {
                clipRect(LIP, LIP, SIZE - LIP, SIZE - LIP) { obstacles.drawStatic(this, level) }
                drawGuide(level)
                drawHoles(level)
                drawTraps(level)
                clipRect(LIP, LIP, SIZE - LIP, SIZE - LIP) { drawWalls(level) }
                drawPosts(level)
            }
        }
        background = texture(image)
    }

    /**
     * Draws [board] with its top-left corner at ([originX], [originY]) screen pixels
     * (rounded down to whole pixels), [scale] screen pixels per board unit. Call
     * [prepare] with the same scale first.
     */
    fun draw(scope: DrawScope, board: DexterityBoard, originX: Float, originY: Float, scale: Float) = with(scope) {
        val ox = floor(originX)
        val oy = floor(originY)
        // The cached background is pixel-aligned, so it draws 1:1.
        if (layers.background) {
            translate(ox - backgroundPad, oy - backgroundPad) {
                drawRect(background.brush, size = Size(background.width, background.height))
            }
        }
        withTransform({
            translate(ox, oy)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            if (board.level.checkpoints != null || !board.goalOpen) drawFlags(board)
            val live = board.level.obstacles !== Obstacles.None
            if (live) clipRect(LIP, LIP, SIZE - LIP, SIZE - LIP) { obstacles.drawUnder(this, board) }
            if (layers.balls) drawBalls(board, flying = false)
            if (live) {
                obstacles.drawOver(this, board)
                if (layers.balls) drawBalls(board, flying = true)
            }
            drawGlare()
        }
    }

    /** A flag shape with its pole's foot at the origin. Built once; drawn translated. */
    private val flagPath = Path().apply { moveTo(-8f, -26f); lineTo(20f, -17f); lineTo(-8f, -8f); close() }
    private val flagRed = theme.flag
    private val flagGreen = theme.flagDone
    private val flagRedSpot = theme.flag.copy(alpha = 0.25f)
    private val flagGreenSpot = theme.flagDone.copy(alpha = 0.35f)
    private val goalRing = Stroke(width = 5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))

    /**
     * Checkpoint flags: red until the ball reaches them, then green. Until all are green
     * the goal is covered over, a dashed ring showing where it will open.
     */
    private fun DrawScope.drawFlags(board: DexterityBoard) {
        val cp = board.level.checkpoints ?: NO_FLAGS
        val reached = board.checkpointReached
        for (k in 0 until cp.size / 2) {
            val x = cp[2 * k]
            val y = cp[2 * k + 1]
            val done = k < reached.size && reached[k]
            drawCircle(if (done) flagGreenSpot else flagRedSpot, radius = 34f, center = Offset(x, y))
            drawLine(theme.guide, Offset(x - 8f, y + 18f), Offset(x - 8f, y - 26f), strokeWidth = 4f, cap = StrokeCap.Round)
            translate(x, y) { drawPath(flagPath, if (done) flagGreen else flagRed) }
        }
        if (!board.goalOpen) {
            val holes = board.holes
            for (i in 0 until holes.size) {
                val c = Offset(holes[i].x, holes[i].y)
                drawCircle(theme.board.copy(alpha = 0.72f), radius = HOLE_RADIUS + 6f, center = c)
                drawCircle(theme.guide.copy(alpha = 0.5f), radius = HOLE_RADIUS, center = c, style = goalRing)
            }
        }
    }

    // ── Static layers (drawn once into the background) ───────────────────────

    private fun DrawScope.drawFrameAndBoard(scale: Float) {
        // Frame with its soft drop shadow, then the board with its raised lip.
        val (shadowPixels, shadowSize) =
            TextureGen.roundedShadow(FRAME_SIZE, FRAME_SIZE, FRAME_CORNER, SHADOW_BLUR, SHADOW_SCALE)
        val shadow = imageFromArgb(shadowPixels, shadowSize[0], shadowSize[1])
        val s = FRAME_SIZE + 2 * SHADOW_BLUR
        drawImage(
            shadow,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(shadow.width, shadow.height),
            dstOffset = IntOffset((-FRAME_GROW - SHADOW_BLUR).toInt(), (-FRAME_GROW - SHADOW_BLUR + SHADOW_DROP).toInt()),
            dstSize = IntSize(s.toInt(), s.toInt()),
            alpha = SHADOW_ALPHA,
            filterQuality = FilterQuality.Low,
        )
        drawRoundRect(
            theme.frame, topLeft = Offset(-FRAME_GROW, -FRAME_GROW), size = Size(FRAME_SIZE, FRAME_SIZE),
            cornerRadius = CornerRadius(FRAME_CORNER),
        )
        drawRoundRect(theme.boardLip, size = Size(SIZE, SIZE), cornerRadius = CornerRadius(BOARD_CORNER))
        drawRoundRect(
            theme.board, topLeft = Offset(LIP, LIP), size = Size(SIZE - 2 * LIP, SIZE - 2 * LIP),
            cornerRadius = CornerRadius(BOARD_CORNER - LIP),
        )
        clipRect(LIP, LIP, SIZE - LIP, SIZE - LIP) { drawScenery(builtFloor) }
        // Grain: one texel per screen pixel, as in the prototype.
        val grain = imageFromArgb(TextureGen.grain(GRAIN_PX), GRAIN_PX, GRAIN_PX)
        val grainBrush = ShaderBrush(ImageShader(grain, TileMode.Repeated, TileMode.Repeated))
        clipRect(LIP, LIP, SIZE - LIP, SIZE - LIP) {
            scale(1f / scale, 1f / scale, pivot = Offset.Zero) {
                drawRect(grainBrush, size = Size(SIZE * scale, SIZE * scale), alpha = theme.grainStrength)
            }
        }
    }

    /** The painted line a maze follows: dashed, with a start ring and a flag at each checkpoint. */
    private fun DrawScope.drawGuide(level: Level) {
        val g = level.guide ?: return
        val path = Path().apply {
            moveTo(g[0], g[1])
            for (i in 1 until g.size / 2) lineTo(g[2 * i], g[2 * i + 1])
        }
        drawPath(
            path, theme.guide.copy(alpha = 0.55f),
            style = Stroke(width = 9f, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(26f, 20f))),
        )
        drawCircle(theme.guide.copy(alpha = 0.6f), radius = 34f, center = Offset(g[0], g[1]), style = Stroke(6f))
        // The checkpoint flags change colour, so they're drawn every frame (drawFlags).
    }

    private fun DrawScope.drawHoles(level: Level) {
        val images = holeTextures
        val pips = if (level.floor == Floor.NIGHT) theme.holeRim else theme.hole.copy(alpha = 0.45f)
        for (hole in level.holes) {
            val x = hole.x
            val y = hole.y
            val depth = hole.depth
            // On a busy floor a painted ring picks the goals out.
            if (level.floor != Floor.CARD) {
                drawCircle(theme.holeRim.copy(alpha = 0.75f), radius = HOLE_RADIUS + 11f, center = Offset(x, y), style = Stroke(4f))
            }
            drawTexture(images[depth.ordinal], x, y, HOLE_DRAW)
            // Depth pips under each dimple (1 to 3), so testers can learn the grips.
            val d = depth.ordinal
            for (p in 0..d) {
                val px = (p - d * 0.5f) * 14f
                drawCircle(pips, radius = 4f, center = Offset(x + px, y + HOLE_RADIUS + 22f))
            }
        }
    }

    /** Holes right through the board: a dark well, lit on the far rim, shaded on the near one. */
    private fun DrawScope.drawTraps(level: Level) {
        val r = TRAP_RADIUS
        for (t in level.traps) {
            val c = Offset(t.x, t.y)
            drawCircle(theme.boardLip, radius = r + 5f, center = c)
            drawCircle(theme.holeRim.copy(alpha = 0.55f), radius = r + 3f, center = c + Offset(0f, 2.5f))
            drawCircle(
                Brush.radialGradient(
                    0f to theme.trap, 0.7f to theme.trap, 1f to theme.hole,
                    center = c + Offset(0f, -4f), radius = r,
                ),
                radius = r, center = c,
            )
            // A sliver of the table far below.
            drawCircle(Color(1f, 1f, 1f, 0.05f), radius = r * 0.45f, center = c + Offset(-r * 0.15f, r * 0.2f))
        }
    }

    /**
     * Raised walls, lit from the top-left: all shadows, then all sides, then all tops,
     * so walls that meet join without seams.
     */
    private fun DrawScope.drawWalls(level: Level) {
        val walls = level.walls
        if (walls.isEmpty()) return
        val shadow = Color(0f, 0f, 0f, 0.22f)
        for (w in walls) {
            drawRoundRect(
                shadow, topLeft = Offset(w.left + 3f, w.top + 7f), size = Size(w.right - w.left + 4f, w.bottom - w.top + 4f),
                cornerRadius = CornerRadius(WALL_CORNER + 2f),
            )
        }
        for (w in walls) {
            drawRoundRect(
                theme.wallSide, topLeft = Offset(w.left, w.top + 3f), size = Size(w.right - w.left, w.bottom - w.top),
                cornerRadius = CornerRadius(WALL_CORNER),
            )
        }
        for (w in walls) {
            drawRoundRect(
                theme.wallTop, topLeft = Offset(w.left, w.top - 2f), size = Size(w.right - w.left, w.bottom - w.top),
                cornerRadius = CornerRadius(WALL_CORNER),
            )
        }
    }

    /** Brass pegs; bumpers get a rubber ring. */
    private fun DrawScope.drawPosts(level: Level) {
        for (p in level.posts) {
            val c = Offset(p.x, p.y)
            val r = p.radius
            drawCircle(Color(0f, 0f, 0f, 0.25f), radius = r * 1.05f, center = c + Offset(r * 0.18f, r * 0.32f))
            val capR = if (p.bumper) r * 0.62f else r
            if (p.bumper) {
                drawCircle(
                    Brush.radialGradient(
                        0f to theme.bumper, 0.8f to theme.bumper, 1f to darker(theme.bumper, 0.45f),
                        center = c + Offset(-r * 0.2f, -r * 0.25f), radius = r * 1.1f,
                    ),
                    radius = r, center = c,
                )
            }
            drawCircle(
                Brush.radialGradient(
                    0f to lighter(theme.post, 0.55f), 0.45f to theme.post, 1f to theme.postDark,
                    center = c + Offset(-capR * 0.35f, -capR * 0.4f), radius = capR * 1.5f,
                ),
                radius = capR, center = c,
            )
        }
    }

    private fun darker(c: Color, k: Float) = Color(c.red * (1 - k), c.green * (1 - k), c.blue * (1 - k), c.alpha)
    private fun lighter(c: Color, k: Float) =
        Color(c.red + (1 - c.red) * k, c.green + (1 - c.green) * k, c.blue + (1 - c.blue) * k, c.alpha)

    // ── Per frame ────────────────────────────────────────────────────────────

    /** The balls on the board, or those a tornado has thrown in the air. */
    private fun DrawScope.drawBalls(board: DexterityBoard, flying: Boolean) {
        val balls = board.balls
        val r = BALL_RADIUS
        // The light's reflections, at most 0.6 away from centre.
        var lx = lightX
        var ly = lightY
        val ll = sqrt(lx * lx + ly * ly)
        if (ll > 0.6f) { lx *= 0.6f / ll; ly *= 0.6f / ll }

        val pool = board.level.floor == Floor.BAIZE

        // Shadows first, so no ball's shadow falls on another ball.
        for (i in 0 until balls.size) {
            val b = balls[i]
            if (b.isFalling || b.isFlying != flying) continue
            val sunk = b.isSeated
            val k = r * (if (sunk) 0.45f else 1f)
            val ox = (0.18f - lx * 0.6f) * k
            val oy = (0.3f - ly * 0.6f) * k
            // A ball in the air leaves a wider, fainter shadow, further off.
            val up = b.height
            val sr = r * (if (sunk) 1.15f else 1.35f + 0.5f * up)
            drawTexture(
                softDot, b.x + ox + 26f * up, b.y + oy + 60f * up, sr,
                alpha = if (sunk) 0.28f else 0.42f - 0.18f * up, filter = shadowFilter,
            )
        }
        for (i in 0 until balls.size) {
            val b = balls[i]
            if (b.isFlying != flying) continue
            if (b.fall >= 1f) continue // gone through a trap, waiting to come back
            val sunk = b.isSeated
            // Dropping through a trap: shrinks and darkens as it falls away.
            val f = b.fall
            // Up on a hill it is a little nearer the eye.
            val s = if (sunk) 0.95f else 1f - 0.55f * f + 0.7f * b.height + 0.16f * board.level.obstacles.heightAt(b.x, b.y)
            val alpha = 1f - f * f
            drawTexture(ball, b.x, b.y, r * s, alpha = alpha, filter = if (pool) POOL[i % POOL.size] else if (sunk || f > 0f) sunkBallFilter else ballFilter)
            if (f > 0f) continue
            // Specular highlight of the room light; it slides as the phone tilts.
            var hx = -0.32f + lx * 0.5f
            var hy = -0.38f + ly * 0.5f
            val hl = sqrt(hx * hx + hy * hy)
            if (hl > 0.62f) { hx *= 0.62f / hl; hy *= 0.62f / hl }
            val cx = b.x + hx * r * s
            val cy = b.y + hy * r * s
            drawTexture(softDot, cx, cy, r * 0.42f, alpha = 0.75f)
            drawCircle(HIGHLIGHT, radius = r * 0.11f, center = Offset(cx, cy))
        }
    }

    /**
     * The glass lid: two diagonal streaks and a soft sheen that slide with the tilt, and
     * a bright rim. Unlike the Godot shader, the streaks don't fade out near the frame:
     * that needs a mask layer every frame, not worth it for the spike.
     */
    private fun DrawScope.drawGlare() {
        val strength = theme.glareStrength
        val gx = lightX
        val gy = lightY
        clipRect(0f, 0f, SIZE, SIZE) {
            // Streaks: diagonal position d = (u + v) / √2 + (offset.x + offset.y) · 0.35 / √2, in board
            // widths. Rotating 45° makes d run along x, so the strip just slides.
            val shift = (gx + gy) * 0.35f * INV_SQRT2
            if (layers.streaks) rotate(45f, pivot = Offset.Zero) {
                translate((TextureGen.GLARE_D0 - shift) * SIZE, -SIZE) {
                    scale((TextureGen.GLARE_D1 - TextureGen.GLARE_D0) * SIZE / glareStrip.width, 2 * SIZE, pivot = Offset.Zero) {
                        drawRect(
                            glareStrip.brush, size = Size(glareStrip.width, 1f), alpha = strength,
                            colorFilter = glareFilter, blendMode = BlendMode.Plus,
                        )
                    }
                }
            }
            // Sheen: a soft window reflection near the top-left.
            if (layers.sheen) drawTexture(
                softDot, (0.18f - gx * 0.25f) * SIZE, (0.12f - gy * 0.25f) * SIZE, 0.55f * SIZE,
                alpha = 0.18f * strength, filter = glareFilter, blend = BlendMode.Plus,
            )
            // A faint bright edge where the glass meets the frame.
            if (layers.edge) drawRect(
                theme.glareTint, topLeft = Offset(GLARE_EDGE / 2, GLARE_EDGE / 2),
                size = Size(SIZE - GLARE_EDGE, SIZE - GLARE_EDGE), alpha = 0.35f * strength,
                style = glareEdge, blendMode = BlendMode.Plus,
            )
        }
    }

    /** Paints [t] as a square of half-size [half] board units centred on ([cx], [cy]). */
    private fun DrawScope.drawTexture(
        t: Texture, cx: Float, cy: Float, half: Float,
        alpha: Float = 1f, filter: ColorFilter? = null, blend: BlendMode = BlendMode.SrcOver,
    ) {
        translate(cx - half, cy - half) {
            scale(2f * half / t.width, 2f * half / t.height, pivot = Offset.Zero) {
                drawRect(t.brush, size = Size(t.width, t.height), alpha = alpha, colorFilter = filter, blendMode = blend)
            }
        }
    }

    companion object {
        private const val INV_SQRT2 = 0.70710677f
        private const val SOFT_DOT_PX = 128
        private const val GRAIN_PX = 256
        private const val GLARE_STRIP_PX = 1024
        private const val GLARE_EDGE = 4.8f
        private const val HOLE_DRAW = HOLE_RADIUS * 1.25f
        private const val TRAP_RADIUS = DexterityBoard.TRAP_RADIUS
        private const val WALL_CORNER = 3f
        private val HOLE_DARKNESS = floatArrayOf(0.45f, 0.7f, 1f)
        private const val FRAME_GROW = 48f
        private const val FRAME_SIZE = SIZE + 2 * FRAME_GROW
        private const val FRAME_CORNER = 44f
        private const val BOARD_CORNER = 14f
        private const val SHADOW_BLUR = 40f
        private const val SHADOW_DROP = 18f
        private const val SHADOW_ALPHA = 0.55f
        private const val SHADOW_SCALE = 0.125f
        private val NO_FLAGS = FloatArray(0)
        /** Pool balls: yellow, red, blue, and a purple one. */
        private val POOL = arrayOf(0xFFFFC928, 0xFFE8402E, 0xFF3F7BE8, 0xFF9B4FD0).map {
            ColorFilter.lighting(Color(it), Color(it).let { c -> Color(c.red * 0.2f, c.green * 0.2f, c.blue * 0.2f) })
        }
        private val HIGHLIGHT = Color(1f, 1f, 1f, 0.95f)

        /** Board units the frame adds on each side, for layout. */
        const val MARGIN = FRAME_GROW
    }
}
