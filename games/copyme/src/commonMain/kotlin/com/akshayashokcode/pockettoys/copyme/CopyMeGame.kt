package com.akshayashokcode.pockettoys.copyme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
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
import com.akshayashokcode.pockettoys.board.BoardTheme
import com.akshayashokcode.pockettoys.engine.Tuning
import com.akshayashokcode.pockettoys.engine.copyme.CopyEvents
import com.akshayashokcode.pockettoys.engine.copyme.CopyLevels
import com.akshayashokcode.pockettoys.engine.copyme.CopyMe
import com.akshayashokcode.pockettoys.platform.HapticKind
import com.akshayashokcode.pockettoys.platform.PlatformServices
import kotlin.math.min

/** Notes, buzzes and taps for Copy Me; and the HUD state. */
private class CopyHud(
    private val tuning: Tuning,
    private val mixer: Mixer?,
    private val services: PlatformServices,
) : CopyEvents {
    val lives = mutableIntStateOf(CopyMe.LIVES)
    val solvedSeconds = mutableFloatStateOf(-1f)
    val failed = mutableStateOf(false)
    val newBest = mutableStateOf(false)
    val levelIndex = mutableIntStateOf(0)
    val pickerOpen = mutableStateOf(false)
    var onSolved: (Float) -> Boolean = { false }

    override fun note(pad: Int) {
        mixer?.play(Sfx.NOTE, 0.85f * tuning.sfxVolume, PITCH[pad])
    }

    override fun wrong() {
        mixer?.play(Sfx.BUZZ, 0.8f * tuning.sfxVolume, 1f)
        if (tuning.haptics) services.haptics?.pulse(HapticKind.WALL, 1f, 120)
    }

    override fun roundDone(length: Int, of: Int) {
        if (tuning.haptics) services.haptics?.pulse(HapticKind.SEAT, 0.6f, 20)
    }

    override fun lifeLost(left: Int) { lives.intValue = left }

    override fun solved(seconds: Float) {
        newBest.value = onSolved(seconds)
        solvedSeconds.floatValue = seconds
        mixer?.play(Sfx.SOLVED, 0.9f * tuning.sfxVolume, 1f)
        if (tuning.haptics) services.haptics?.pulse(HapticKind.WIN, 1f, 60)
    }

    override fun failed() { failed.value = true }

    companion object {
        /** C D E G A C: a major pentatonic, so any sequence sounds like a tune. */
        val PITCH = floatArrayOf(1f, 9f / 8f, 5f / 4f, 3f / 2f, 5f / 3f, 2f)
    }
}

/**
 * The memory toy: a chunky plastic box with coloured pads. It plays a tune; tap it back.
 */
@Composable
fun CopyMeGame(
    services: PlatformServices,
    mixer: Mixer?,
    theme: BoardTheme,
    back: BackHandlers,
    /** Back to the game menu; null in a single-game app. */
    onExit: (() -> Unit)? = null,
) {
    val tuning = remember { Tuning().also { TuningStore.load(services.store, it) } }
    val progress = remember { Progress(services.store, CopyLevels.ALL.size, services.unlockAll, prefix = "copy.") }
    val hud = remember {
        CopyHud(tuning, mixer, services).also { h ->
            h.levelIndex.intValue = services.startLevel.takeIf { it in 0 until CopyLevels.ALL.size } ?: progress.current
            h.onSolved = { s -> progress.solved(h.levelIndex.intValue, s) }
        }
    }
    val game = remember { CopyMe(hud, level = CopyLevels.ALL[hud.levelIndex.intValue]) }
    val tick = remember { mutableLongStateOf(0L) }
    val status = remember { mutableStateOf("") }
    val pads = remember { PadLayout() }

    fun play(index: Int) {
        hud.solvedSeconds.floatValue = -1f
        hud.failed.value = false
        hud.pickerOpen.value = false
        hud.levelIndex.intValue = index
        hud.lives.intValue = CopyMe.LIVES
        progress.current = index
        game.load(CopyLevels.ALL[index])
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
            game.advance(dt)
            val s = when (game.phase) {
                CopyMe.Phase.READY -> "Get ready…"
                CopyMe.Phase.SHOWING -> if (game.level.soundOnly) "Listen…" else "Watch…"
                CopyMe.Phase.INPUT -> "Your turn  ${game.entered} / ${game.roundLength}"
                CopyMe.Phase.GOOD -> "Yes!"
                CopyMe.Phase.BAD -> "Oops!"
                CopyMe.Phase.SOLVED -> "Solved!"
                CopyMe.Phase.FAILED -> "Out of tries"
            }
            if (s != status.value) status.value = s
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
                detectTapGestures(onPress = { pos ->
                    val slot = pads.slotAt(pos.x, pos.y)
                    if (slot >= 0 && game.isPlayersTurn) {
                        val pad = (0 until game.level.pads).first { game.slotOf[it] == slot }
                        game.press(pad)
                        if (tuning.haptics) services.haptics?.pulse(HapticKind.LIP, 0.3f, 8)
                    }
                })
            },
        ) {
            tick.longValue
            pads.layout(size.width, size.height, topInset + 380f * unit, bottomInset + 40f * unit, game.level.pads)
            drawToy(pads, game)
        }

        val index = hud.levelIndex.intValue
        val level = CopyLevels.ALL[index]
        GameTopBar(
            u, theme, "${index + 1} · ${level.name.uppercase()}", status.value, level.hint,
            onExit = onExit, onRestart = { play(hud.levelIndex.intValue) }, onLevels = { hud.pickerOpen.value = true },
            badge = "♥".repeat(hud.lives.intValue.coerceAtLeast(0)) + "♡".repeat((CopyMe.LIVES - hud.lives.intValue).coerceIn(0, CopyMe.LIVES)),
        )

        val solved = hud.solvedSeconds.floatValue
        if ((solved >= 0f || hud.failed.value) && !hud.pickerOpen.value) {
            EndCard(
                u, theme, progress, index, CopyLevels.ALL.size, solved, hud.newBest.value,
                headline = if (hud.failed.value) "OUT OF TRIES" else "PERFECT COPY!",
                failed = hud.failed.value,
                onRetry = { play(index) }, onNext = { play(index + 1) }, onLevels = { hud.pickerOpen.value = true },
            )
        }
        if (hud.pickerOpen.value) {
            LevelPicker(CopyLevels.ALL.map { it.name }, progress, hud.levelIndex.intValue, theme, ::sp, ::dp, onPick = ::play) {
                hud.pickerOpen.value = false
            }
        }
    }
}

/** Where the toy and its pad slots are on screen. */
private class PadLayout {
    var bodyX = 0f; var bodyY = 0f; var bodyW = 0f; var bodyH = 0f
    var padSize = 0f
    val slotX = FloatArray(CopyMe.MAX_PADS)
    val slotY = FloatArray(CopyMe.MAX_PADS)
    var count = 4

    fun layout(w: Float, h: Float, top: Float, bottom: Float, pads: Int) {
        count = pads
        bodyW = min(w * 0.9f, (h - top - bottom) * 0.72f)
        bodyH = min(h - top - bottom, bodyW * 1.3f)
        bodyX = (w - bodyW) / 2f
        bodyY = top + (h - top - bottom - bodyH) * 0.35f
        // Rows of two; five pads put one in the middle row.
        val rows = if (pads <= 4) 2 else 3
        val cellH = (bodyH - bodyW * 0.12f) / rows
        padSize = min(bodyW * 0.38f, cellH * 0.82f)
        val colX = floatArrayOf(bodyX + bodyW * 0.28f, bodyX + bodyW * 0.72f)
        val top0 = bodyY + bodyW * 0.08f + cellH / 2f
        var k = 0
        for (r in 0 until rows) {
            val cy = top0 + r * cellH
            if (pads == 5 && r == 1) {
                slotX[k] = bodyX + bodyW / 2f; slotY[k] = cy; k++
            } else {
                for (c in 0..1) { slotX[k] = colX[c]; slotY[k] = cy; k++ }
            }
        }
    }

    fun slotAt(x: Float, y: Float): Int {
        val half = padSize / 2f
        for (s in 0 until count) {
            if (x > slotX[s] - half && x < slotX[s] + half && y > slotY[s] - half && y < slotY[s] + half) return s
        }
        return -1
    }
}

private fun DrawScope.drawToy(l: PadLayout, game: CopyMe) {
    val corner = CornerRadius(l.bodyW * 0.12f)
    drawRoundRect(Color(0x66000000), topLeft = Offset(l.bodyX + 8f, l.bodyY + 18f), size = Size(l.bodyW, l.bodyH), cornerRadius = corner)
    drawRoundRect(
        Brush.verticalGradient(listOf(BODY_LIGHT, BODY_DARK), startY = l.bodyY, endY = l.bodyY + l.bodyH),
        topLeft = Offset(l.bodyX, l.bodyY), size = Size(l.bodyW, l.bodyH), cornerRadius = corner,
    )
    val turn = game.isPlayersTurn
    clipRect(l.bodyX, l.bodyY, l.bodyX + l.bodyW, l.bodyY + l.bodyH) { drawGlow(l, game) }
    for (pad in 0 until game.level.pads) {
        val s = game.slotOf[pad]
        val cx = l.slotX[s]
        val cy = l.slotY[s]
        val size = l.padSize
        val on = game.lit == pad
        val base = PAD_COLORS[pad]
        val r = CornerRadius(size * 0.22f)
        drawRoundRect(Color(0x55000000), topLeft = Offset(cx - size / 2 + 4f, cy - size / 2 + 12f), size = Size(size, size), cornerRadius = r)
        val face = if (on) lighten(base, 0.45f) else dim(base, if (turn) 0.78f else 0.6f)
        val press = if (on) 6f else 0f
        drawRoundRect(face, topLeft = Offset(cx - size / 2, cy - size / 2 + press), size = Size(size, size), cornerRadius = r)
        drawRoundRect(
            Color(1f, 1f, 1f, if (on) 0.5f else 0.22f),
            topLeft = Offset(cx - size * 0.38f, cy - size * 0.42f + press), size = Size(size * 0.5f, size * 0.16f),
            cornerRadius = CornerRadius(size * 0.08f),
        )
    }
}

/** A soft halo behind the lit pad, kept inside the toy. */
private fun DrawScope.drawGlow(l: PadLayout, game: CopyMe) {
    val pad = game.lit
    if (pad < 0) return
    val s = game.slotOf[pad]
    val c = Offset(l.slotX[s], l.slotY[s])
    drawCircle(
        Brush.radialGradient(listOf(PAD_COLORS[pad].copy(alpha = 0.7f), Color.Transparent), center = c, radius = l.padSize * 0.85f),
        radius = l.padSize * 0.85f, center = c,
    )
}

private fun lighten(c: Color, k: Float) = Color(c.red + (1 - c.red) * k, c.green + (1 - c.green) * k, c.blue + (1 - c.blue) * k)
private fun dim(c: Color, k: Float) = Color(c.red * k, c.green * k, c.blue * k)

private val BACKDROP = Color(0xFF1E1B2E)
private val BODY_LIGHT = Color(0xFF3FB6A8)
private val BODY_DARK = Color(0xFF2A8C80)
private val PAD_COLORS = listOf(
    Color(0xFFE84A5F), Color(0xFFFFC93C), Color(0xFF4CC38A), Color(0xFF3D7BFD), Color(0xFFA66CFF), Color(0xFFFF8A3D),
)
