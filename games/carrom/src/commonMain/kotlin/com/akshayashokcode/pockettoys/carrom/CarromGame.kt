package com.akshayashokcode.pockettoys.carrom

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.akshayashokcode.pockettoys.BackHandlers
import com.akshayashokcode.pockettoys.EndCard
import com.akshayashokcode.pockettoys.GameTopBar
import com.akshayashokcode.pockettoys.LevelPicker
import com.akshayashokcode.pockettoys.Progress
import com.akshayashokcode.pockettoys.TuningStore
import com.akshayashokcode.pockettoys.Units
import com.akshayashokcode.pockettoys.audio.Mixer
import com.akshayashokcode.pockettoys.audio.Sfx
import com.akshayashokcode.pockettoys.audio.SoundSink
import com.akshayashokcode.pockettoys.board.BoardTheme
import com.akshayashokcode.pockettoys.engine.Tuning
import com.akshayashokcode.pockettoys.engine.carrom.CarromBoard
import com.akshayashokcode.pockettoys.engine.carrom.CarromBoard.Companion.BASELINE_Y
import com.akshayashokcode.pockettoys.engine.carrom.CarromBoard.Companion.BASE_MAX
import com.akshayashokcode.pockettoys.engine.carrom.CarromBoard.Companion.BASE_MIN
import com.akshayashokcode.pockettoys.engine.carrom.CarromBoard.Companion.COIN_R
import com.akshayashokcode.pockettoys.engine.carrom.CarromBoard.Companion.POCKET_INSET
import com.akshayashokcode.pockettoys.engine.carrom.CarromBoard.Companion.POCKET_R
import com.akshayashokcode.pockettoys.engine.carrom.CarromBoard.Companion.SIZE
import com.akshayashokcode.pockettoys.engine.carrom.CarromBoard.Companion.STRIKER_R
import com.akshayashokcode.pockettoys.engine.carrom.CarromEvents
import com.akshayashokcode.pockettoys.engine.carrom.CarromLevels
import com.akshayashokcode.pockettoys.engine.carrom.Piece
import com.akshayashokcode.pockettoys.platform.HapticKind
import com.akshayashokcode.pockettoys.platform.HapticsOut
import com.akshayashokcode.pockettoys.platform.PlatformServices
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.time.TimeSource

/** HUD state plus sound and haptics. */
private class CarromHud(
    private val tuning: Tuning,
    private val sound: SoundSink?,
    private val haptics: HapticsOut?,
) : CarromEvents {
    val whites = mutableIntStateOf(0)
    val target = mutableIntStateOf(0)
    val strikesLeft = mutableIntStateOf(0)
    val queenDue = mutableStateOf(false)
    val queenCovered = mutableStateOf(false)
    val message = mutableStateOf("")
    val solvedSeconds = mutableFloatStateOf(-1f)
    val failed = mutableStateOf(false)
    val newBest = mutableStateOf(false)
    val levelIndex = mutableIntStateOf(0)
    val pickerOpen = mutableStateOf(false)
    var onSolved: (Float) -> Boolean = { false }

    private val start = TimeSource.Monotonic.markNow()
    private val lastSound = DoubleArray(Sfx.entries.size) { -1.0 }
    private val random = Random.Default
    private fun now() = start.elapsedNow().inWholeMicroseconds / 1e6

    private fun play(sfx: Sfx, volume: Float, pitch: Float = 1f, gap: Double = 0.03) {
        val v = volume.coerceIn(0f, 1f) * tuning.sfxVolume
        if (v <= 0.01f) return
        val t = now()
        if (t - lastSound[sfx.ordinal] < gap) return
        lastSound[sfx.ordinal] = t
        sound?.play(sfx, v, pitch * (0.96f + random.nextFloat() * 0.08f))
    }

    private fun pulse(kind: HapticKind, ms: Int, strength: Float) {
        if (tuning.haptics) haptics?.pulse(kind, strength.coerceIn(0.05f, 1f), ms)
    }

    override fun struck(power: Float) {
        message.value = ""
        play(Sfx.CLACK, 0.4f + 0.5f * power, 0.8f, 0.0)
        pulse(HapticKind.WALL, 12 + (20 * power).toInt(), 0.4f + 0.5f * power)
    }

    override fun clack(strength: Float) {
        if (strength < 0.03f) return
        // Wooden discs: bright, short clicks, louder for harder hits.
        play(Sfx.CLACK, 0.15f + 0.8f * strength, 1.15f + 0.2f * strength, 0.02)
        if (strength > 0.25f) pulse(HapticKind.WALL, 8 + (14 * strength).toInt(), strength)
    }

    override fun cushion(strength: Float) {
        if (strength < 0.05f) return
        play(Sfx.WALL, 0.15f + 0.6f * strength, 0.8f, 0.05)
    }

    override fun potted(piece: Piece) {
        play(Sfx.DROP, 0.75f, if (piece == Piece.QUEEN) 1.3f else 1f, 0.0)
        pulse(HapticKind.SEAT, 22, 0.8f)
        if (piece == Piece.QUEEN) message.value = "queen down! now pot a white to cover her"
    }

    override fun foul() {
        message.value = "foul: one strike lost"
        play(Sfx.BUZZ, 0.5f, 1f, 0.0)
        pulse(HapticKind.RELEASE, 60, 0.8f)
    }

    override fun queenCovered() {
        message.value = "queen covered!"
        play(Sfx.NOTE, 0.8f, 1.5f, 0.0)
    }

    override fun queenReturned() {
        message.value = "not covered: the queen goes back"
    }

    override fun status(whites: Int, of: Int, strikesLeft: Int, queenDue: Boolean, queenCovered: Boolean) {
        this.whites.intValue = whites
        this.target.intValue = of
        this.strikesLeft.intValue = strikesLeft
        this.queenDue.value = queenDue
        this.queenCovered.value = queenCovered
    }

    override fun solved(seconds: Float) {
        newBest.value = onSolved(seconds)
        solvedSeconds.floatValue = seconds
        play(Sfx.SOLVED, 0.9f, 1f, 0.0)
        pulse(HapticKind.WIN, 60, 1f)
    }

    override fun failed() {
        failed.value = true
        solvedSeconds.floatValue = 0f
    }
}

/** Where the board and slider are on screen, and the aim in progress. */
private class CarromLayout {
    var x = 0f
    var y = 0f
    var scale = 1f
    var sliderTop = 0f
    var sliderBottom = 0f
    var aiming = false
    var aimAngle = 0f
    var aimPower = 0f

    fun boardX(sx: Float) = (sx - x) / scale
    fun boardY(sy: Float) = (sy - y) / scale
}

/**
 * Carrom: slide the striker along the baseline with the bar under the board, pull back
 * anywhere on the board to aim, and let go to flick it.
 */
@Composable
fun CarromGame(
    services: PlatformServices,
    mixer: Mixer?,
    theme: BoardTheme,
    back: BackHandlers,
    /** Back to the game menu; null in a single-game app. */
    onExit: (() -> Unit)? = null,
) {
    val levels = CarromLevels.ALL
    val tuning = remember { Tuning().also { TuningStore.load(services.store, it) } }
    val progress = remember { Progress(services.store, levels.size, services.unlockAll, prefix = "carrom.") }
    val hud = remember {
        CarromHud(tuning, mixer, services.haptics).also { h ->
            h.levelIndex.intValue = services.startLevel.takeIf { it in levels.indices } ?: progress.current
            h.onSolved = { s -> progress.solved(h.levelIndex.intValue, s) }
        }
    }
    val board = remember { CarromBoard(hud, levels[hud.levelIndex.intValue]) }
    val layout = remember { CarromLayout() }
    val tick = remember { mutableLongStateOf(0L) }

    fun play(index: Int) {
        hud.solvedSeconds.floatValue = -1f
        hud.failed.value = false
        hud.pickerOpen.value = false
        hud.message.value = ""
        hud.levelIndex.intValue = index
        progress.current = index
        if (board.level === levels[index]) board.restart() else board.load(levels[index])
    }

    DisposableEffect(Unit) {
        back.handler = {
            when {
                hud.pickerOpen.value -> { hud.pickerOpen.value = false; true }
                onExit != null -> { onExit(); true }
                else -> false
            }
        }
        onDispose { back.handler = null }
    }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { now ->
            val dt = if (last == 0L) 0f else min((now - last) / 1e9f, 0.1f)
            last = now
            board.advance(dt)
            tick.longValue = now
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(BACKDROP)) {
        val density = LocalDensity.current
        val unit = min(constraints.maxWidth / 1080f, constraints.maxHeight / 1920f)
        fun sp(px: Float): TextUnit = with(density) { (px * unit).toSp() }
        fun dp(px: Float): Dp = with(density) { (px * unit).toDp() }
        val u = Units(::sp, ::dp)
        val topInset = WindowInsets.safeDrawing.getTop(density).toFloat()
        val bottomInset = WindowInsets.safeDrawing.getBottom(density).toFloat()

        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (board.phase != CarromBoard.Phase.AIM) return@awaitEachGesture
                    val p0 = down.position
                    val onSlider = p0.y >= layout.sliderTop - 40f && p0.y <= layout.sliderBottom + 60f
                    if (onSlider) {
                        // The slider moves the striker along the baseline.
                        board.placeStriker(layout.boardX(p0.x))
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull() ?: break
                            board.placeStriker(layout.boardX(c.position.x))
                            c.consume()
                            if (!c.pressed) break
                        }
                        return@awaitEachGesture
                    }
                    // Anywhere else: pull back like a catapult. Direction is opposite the pull.
                    layout.aiming = true
                    layout.aimPower = 0f
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull() ?: break
                        val dx = (p0.x - c.position.x) / layout.scale
                        val dy = (p0.y - c.position.y) / layout.scale
                        val len = sqrt(dx * dx + dy * dy)
                        if (len > 4f) layout.aimAngle = atan2(dy, dx)
                        layout.aimPower = (len / PULL_FULL).coerceIn(0f, 1f)
                        c.consume()
                        if (!c.pressed) break
                    }
                    layout.aiming = false
                    if (layout.aimPower > 0.05f) board.strike(layout.aimAngle, layout.aimPower)
                }
            },
        ) {
            tick.longValue
            val top = topInset + 330f * unit
            val sliderH = 120f * unit
            val avail = size.height - top - bottomInset - sliderH - 80f * unit
            val scale = min(size.width * 0.96f / (SIZE + 2 * FRAME), avail / (SIZE + 2 * FRAME))
            layout.scale = scale
            layout.x = (size.width - SIZE * scale) / 2f
            layout.y = top + (avail - (SIZE + 2 * FRAME) * scale) * 0.3f + FRAME * scale
            layout.sliderTop = layout.y + (SIZE + FRAME) * scale + 40f * unit
            layout.sliderBottom = layout.sliderTop + sliderH
            drawBoard(board, layout)
            drawSlider(board, layout)
        }

        val index = hud.levelIndex.intValue
        val level = levels[index]
        val queenText = when {
            !level.queen -> ""
            hud.queenCovered.value -> "♛ ✓"
            hud.queenDue.value -> "♛ cover!"
            else -> "♛"
        }
        GameTopBar(
            u, theme, "${index + 1} · ${level.name.uppercase()}",
            "Whites ${hud.whites.intValue}/${hud.target.intValue} · Strikes ${hud.strikesLeft.intValue}",
            hud.message.value.ifEmpty { level.hint },
            onExit = onExit, onRestart = { play(hud.levelIndex.intValue) }, onLevels = { hud.pickerOpen.value = true },
            statusColor = if (hud.strikesLeft.intValue <= 1) Color(0xFFFF8A3D) else theme.text,
            badge = queenText,
            badgeColor = Color(0xFFE5484D),
        )

        val solved = hud.solvedSeconds.floatValue
        if (solved >= 0f && !hud.pickerOpen.value) {
            EndCard(
                u, theme, progress, index, levels.size, solved, hud.newBest.value,
                headline = if (hud.failed.value) "OUT OF STRIKES" else "BOARD CLEARED",
                failed = hud.failed.value,
                onRetry = { play(index) }, onNext = { play(index + 1) }, onLevels = { hud.pickerOpen.value = true },
            )
        }

        if (hud.pickerOpen.value) {
            LevelPicker(levels.map { it.name }, progress, hud.levelIndex.intValue, theme, ::sp, ::dp, onPick = ::play) {
                hud.pickerOpen.value = false
            }
        }
    }
}

private fun DrawScope.drawBoard(b: CarromBoard, l: CarromLayout) {
    withTransform({
        translate(l.x, l.y)
        scale(l.scale, l.scale, pivot = Offset.Zero)
    }) {
        // Frame: dark polished wood, with a soft shadow.
        drawRoundRect(Color(0x66000000), Offset(-FRAME + 10f, -FRAME + 22f), Size(SIZE + 2 * FRAME, SIZE + 2 * FRAME), CornerRadius(40f))
        drawRoundRect(
            Brush.linearGradient(listOf(Color(0xFF6B3A1E), Color(0xFF3E1F0E), Color(0xFF5A2F17)), Offset(-FRAME, -FRAME), Offset(SIZE + FRAME, SIZE + FRAME)),
            Offset(-FRAME, -FRAME), Size(SIZE + 2 * FRAME, SIZE + 2 * FRAME), CornerRadius(40f),
        )
        drawRoundRect(Color(0x33FFFFFF), Offset(-FRAME + 8f, -FRAME + 8f), Size(SIZE + 2 * FRAME - 16f, SIZE + 2 * FRAME - 16f), CornerRadius(34f), style = Stroke(3f))
        // Playing surface: pale plywood with faint grain.
        drawRect(Brush.linearGradient(listOf(Color(0xFFF1D9A6), Color(0xFFE6C88E), Color(0xFFF0D59E)), Offset.Zero, Offset(SIZE, SIZE)), size = Size(SIZE, SIZE))
        for (k in 0 until 26) {
            val yy = 20f + k * 38f + 9f * sin(k * 1.7f)
            drawLine(Color(0x10804A1A), Offset(0f, yy), Offset(SIZE, yy + 14f * sin(k * 0.9f)), strokeWidth = 3f)
        }
        drawRect(Color(0x55000000), Offset.Zero, Size(SIZE, SIZE), style = Stroke(6f))

        val ink = Color(0xFF2B1A10)
        val red = Color(0xFFC0392B)
        // Baselines on all four sides: two lines with a red circle at each end.
        for (side in 0 until 4) {
            rotate(side * 90f, pivot = Offset(SIZE / 2f, SIZE / 2f)) {
                val y1 = BASELINE_Y - STRIKER_R + 3f
                val y2 = BASELINE_Y + STRIKER_R - 3f
                drawLine(ink, Offset(BASE_MIN, y1), Offset(BASE_MAX, y1), strokeWidth = 3f)
                drawLine(ink, Offset(BASE_MIN, y2), Offset(BASE_MAX, y2), strokeWidth = 3f)
                for (ex in listOf(BASE_MIN, BASE_MAX)) {
                    drawCircle(red, STRIKER_R - 3f, Offset(ex, BASELINE_Y))
                    drawCircle(ink, STRIKER_R - 3f, Offset(ex, BASELINE_Y), style = Stroke(3f))
                }
                // Arrow from the corner toward the centre.
                val a = Offset(140f, 860f)
                val z = Offset(330f, 670f)
                drawLine(ink, a, z, strokeWidth = 3f)
                drawCircle(ink, 22f, a, style = Stroke(3f))
                drawLine(ink, z, z + Offset(-6f, 26f), strokeWidth = 3f)
                drawLine(ink, z, z + Offset(-26f, 6f), strokeWidth = 3f)
            }
        }
        // Centre circle and star.
        val c = Offset(SIZE / 2f, SIZE / 2f)
        drawCircle(ink, 150f, c, style = Stroke(3f))
        drawCircle(ink, 140f, c, style = Stroke(2f))
        for (k in 0 until 8) {
            val a = k * PI.toFloat() / 4f
            drawLine(red.copy(alpha = 0.6f), c + Offset(cos(a) * 30f, sin(a) * 30f), c + Offset(cos(a) * 120f, sin(a) * 120f), strokeWidth = 4f, cap = StrokeCap.Round)
        }
        drawCircle(red, 24f, c)
        drawCircle(ink, 24f, c, style = Stroke(3f))

        // Pockets.
        for (p in 0..3) {
            val pc = pocket(p)
            drawCircle(Color(0xFF1A1008), POCKET_R + 4f, pc)
            drawCircle(Brush.radialGradient(listOf(Color(0xFF000000), Color(0xFF2A1A10)), pc, POCKET_R), POCKET_R, pc)
        }

        // Coins sinking into pockets, then coins on the board.
        for (i in 1 until b.count) {
            if (!b.onBoard[i] && b.sinkTime[i] < SINK) {
                val t = b.sinkTime[i] / SINK
                drawCoin(b.piece[i]!!, pocket(b.sinkPocket[i]), COIN_R * (1f - 0.6f * t), 1f - t)
            }
        }
        for (i in 1 until b.count) if (b.onBoard[i]) drawCoin(b.piece[i]!!, Offset(b.x[i], b.y[i]), COIN_R, 1f)

        // Striker, with the aim line while pulling back.
        if (b.onBoard[0]) {
            val s = Offset(b.x[0], b.y[0])
            if (l.aiming && b.phase == CarromBoard.Phase.AIM) drawAim(b, s, l.aimAngle, l.aimPower)
            drawStriker(s, b.strikerBlocked && b.phase == CarromBoard.Phase.AIM)
        } else if (b.sinkTime[0] < SINK) {
            val t = b.sinkTime[0] / SINK
            drawStriker(pocket(b.sinkPocket[0]), false, STRIKER_R * (1f - 0.6f * t), 1f - t)
        }
    }
}

private fun pocket(p: Int) = Offset(
    if (p % 2 == 0) POCKET_INSET else SIZE - POCKET_INSET,
    if (p < 2) POCKET_INSET else SIZE - POCKET_INSET,
)

private fun DrawScope.drawCoin(piece: Piece, c: Offset, r: Float, alpha: Float) {
    val (face, rim) = when (piece) {
        Piece.WHITE -> Color(0xFFF6EBD3) to Color(0xFFCDB991)
        Piece.BLACK -> Color(0xFF2B2420) to Color(0xFF5A4A40)
        Piece.QUEEN -> Color(0xFFD63447) to Color(0xFF8E1B29)
        Piece.STRIKER -> Color.White to Color.Gray
    }
    drawCircle(Color.Black.copy(alpha = 0.3f * alpha), r, c + Offset(3f, 5f))
    drawCircle(face, r, c, alpha = alpha)
    drawCircle(rim, r * 0.72f, c, alpha = alpha, style = Stroke(r * 0.12f))
    drawCircle(rim, r * 0.35f, c, alpha = alpha, style = Stroke(r * 0.08f))
    drawCircle(Color.White.copy(alpha = 0.25f * alpha), r * 0.3f, c + Offset(-r * 0.35f, -r * 0.4f))
}

private fun DrawScope.drawStriker(c: Offset, blocked: Boolean, r: Float = STRIKER_R, alpha: Float = 1f) {
    drawCircle(Color.Black.copy(alpha = 0.35f * alpha), r, c + Offset(4f, 7f))
    drawCircle(if (blocked) Color(0xFFF0A0A0) else Color(0xFFF4F1EA), r, c, alpha = alpha)
    drawCircle(Color(0xFF2E6FB0), r * 0.78f, c, alpha = alpha, style = Stroke(r * 0.1f))
    for (k in 0 until 6) {
        val a = k * PI.toFloat() / 3f
        drawLine(Color(0xFF2E6FB0).copy(alpha = alpha), c, c + Offset(cos(a) * r * 0.55f, sin(a) * r * 0.55f), strokeWidth = r * 0.08f, cap = StrokeCap.Round)
    }
    drawCircle(Color(0xFFC0392B), r * 0.16f, c, alpha = alpha)
}

/** A dotted line from the striker to the first thing it would hit, longer for more power. */
private fun DrawScope.drawAim(b: CarromBoard, s: Offset, angle: Float, power: Float) {
    val dx = cos(angle)
    val dy = sin(angle)
    var reach = 1400f
    for (i in 1 until b.count) {
        if (!b.onBoard[i]) continue
        // Where the striker's centre would touch this coin.
        val ox = b.x[i] - s.x
        val oy = b.y[i] - s.y
        val along = ox * dx + oy * dy
        if (along <= 0f) continue
        val side2 = ox * ox + oy * oy - along * along
        val r = STRIKER_R + COIN_R
        if (side2 < r * r) reach = min(reach, along - sqrt(r * r - side2))
    }
    // ...or the cushion.
    if (dx > 0f) reach = min(reach, (SIZE - STRIKER_R - s.x) / dx)
    if (dx < 0f) reach = min(reach, (STRIKER_R - s.x) / dx)
    if (dy > 0f) reach = min(reach, (SIZE - STRIKER_R - s.y) / dy)
    if (dy < 0f) reach = min(reach, (STRIKER_R - s.y) / dy)
    var t = STRIKER_R + 10f
    while (t < reach) {
        drawCircle(Color(0xCC1A0F08), 4.5f, Offset(s.x + dx * t, s.y + dy * t))
        t += 22f
    }
    drawCircle(Color(0x991A0F08), STRIKER_R, Offset(s.x + dx * reach, s.y + dy * reach), style = Stroke(3f))
    // Power ring round the striker.
    drawArc(
        if (power > 0.85f) Color(0xFFE5484D) else Color(0xFF2E6FB0), -90f, 360f * power, false,
        s - Offset(STRIKER_R + 12f, STRIKER_R + 12f), Size(2 * (STRIKER_R + 12f), 2 * (STRIKER_R + 12f)),
        style = Stroke(7f, cap = StrokeCap.Round),
    )
}

/** The bar under the board: a track and a knob that follows the striker. */
private fun DrawScope.drawSlider(b: CarromBoard, l: CarromLayout) {
    val x0 = l.x + BASE_MIN * l.scale
    val x1 = l.x + BASE_MAX * l.scale
    val cy = (l.sliderTop + l.sliderBottom) / 2f
    val h = (l.sliderBottom - l.sliderTop) * 0.22f
    drawRoundRect(Color(0xFF3A2416), Offset(x0 - h, cy - h), Size(x1 - x0 + 2 * h, 2 * h), CornerRadius(h))
    val kx = l.x + b.x[0].coerceIn(BASE_MIN, BASE_MAX) * l.scale
    val kr = (l.sliderBottom - l.sliderTop) * 0.36f
    drawCircle(Color(0x55000000), kr, Offset(kx + 3f, cy + 6f))
    drawCircle(Color(0xFFF4F1EA), kr, Offset(kx, cy))
    drawCircle(Color(0xFF2E6FB0), kr * 0.7f, Offset(kx, cy), style = Stroke(kr * 0.12f))
}

private const val FRAME = 70f
private const val SINK = 0.3f
/** Board units of pull for a full-power shot. */
private const val PULL_FULL = 420f
private val BACKDROP = Color(0xFF241812)
