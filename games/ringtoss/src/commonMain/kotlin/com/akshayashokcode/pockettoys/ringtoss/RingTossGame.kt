package com.akshayashokcode.pockettoys.ringtoss

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.akshayashokcode.pockettoys.BackHandlers
import com.akshayashokcode.pockettoys.HudButton
import com.akshayashokcode.pockettoys.HudText
import com.akshayashokcode.pockettoys.LevelPicker
import com.akshayashokcode.pockettoys.Progress
import com.akshayashokcode.pockettoys.TuningStore
import com.akshayashokcode.pockettoys.audio.Mixer
import com.akshayashokcode.pockettoys.board.BoardTheme
import com.akshayashokcode.pockettoys.engine.Tuning
import com.akshayashokcode.pockettoys.engine.ringtoss.RingEvents
import com.akshayashokcode.pockettoys.engine.ringtoss.RingLevels
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank
import com.akshayashokcode.pockettoys.platform.PlatformServices
import com.akshayashokcode.pockettoys.platform.SensorSample
import com.akshayashokcode.pockettoys.seconds
import kotlin.math.min

/** HUD state, from tank events and the frame loop. */
private class RingHud : RingEvents {
    val scored = mutableIntStateOf(0)
    val total = mutableIntStateOf(0)
    val tenths = mutableIntStateOf(0)
    val solvedSeconds = mutableFloatStateOf(-1f)
    val newBest = mutableStateOf(false)
    val levelIndex = mutableIntStateOf(0)
    val pickerOpen = mutableStateOf(false)
    var onSolved: (Float) -> Boolean = { false }

    override fun scoredChanged(count: Int, total: Int) {
        scored.intValue = count
        this.total.intValue = total
    }

    override fun solved(seconds: Float) {
        newBest.value = onSolved(seconds)
        solvedSeconds.floatValue = seconds
    }
}

/** The phone held upright steers the tank; physics, bubbles and sound once per frame. */
private class RingLoop(
    val tank: RingTank,
    val bubbles: Bubbles,
    val services: PlatformServices,
    val feedback: RingFeedback,
    val hud: RingHud,
) {
    val tick = mutableLongStateOf(0L)
    private var last = 0L
    private val sample = SensorSample()

    val onFrame: (Long) -> Unit = { now ->
        val dt = if (last == 0L) 0f else min((now - last) / 1e9f, 0.1f)
        last = now
        val source = if (services.touchTilt) null else services.tilt
        if (source != null && source.read(sample)) tank.setGravity(sample.gx, sample.gy) else tank.setGravity(0f, 9.8f)
        tank.advance(dt)
        bubbles.update(tank, dt)
        feedback.update(tank, dt)
        val tenths = (tank.elapsed * 10f).toInt()
        if (tenths != hud.tenths.intValue) hud.tenths.intValue = tenths
        tick.longValue = now
    }
}

/**
 * The water ring-toss toy. Hold the phone upright; the two big buttons fire water jets
 * that blow the rings up; tipping the phone steers them as they sink onto the pegs.
 */
@Composable
fun RingTossGame(
    services: PlatformServices,
    mixer: Mixer?,
    theme: BoardTheme,
    back: BackHandlers,
    /** Back to the game menu; null in a single-game app. */
    onExit: (() -> Unit)? = null,
) {
    val tuning = remember { Tuning().also { TuningStore.load(services.store, it) } }
    val feedback = remember { RingFeedback(tuning, mixer, services.haptics) }
    val progress = remember { Progress(services.store, RingLevels.ALL.size, services.unlockAll, prefix = "rings.") }
    val hud = remember {
        RingHud().also { h ->
            h.levelIndex.intValue = services.startLevel.takeIf { it in 0 until RingLevels.ALL.size } ?: progress.current
            h.onSolved = { s -> progress.solved(h.levelIndex.intValue, s) }
        }
    }
    val tank = remember { RingTank(BothRingEvents(hud, feedback), level = RingLevels.ALL[hud.levelIndex.intValue]) }
    val bubbles = remember { Bubbles() }
    val renderer = remember { TankRenderer() }
    val loop = remember { RingLoop(tank, bubbles, services, feedback, hud) }

    fun play(index: Int) {
        hud.solvedSeconds.floatValue = -1f
        hud.pickerOpen.value = false
        hud.levelIndex.intValue = index
        progress.current = index
        bubbles.clear()
        if (tank.level === RingLevels.ALL[index]) tank.restart() else tank.load(RingLevels.ALL[index])
    }

    DisposableEffect(Unit) {
        back.handler = {
            when {
                hud.pickerOpen.value -> { hud.pickerOpen.value = false; true }
                onExit != null -> { onExit(); true }
                else -> false
            }
        }
        onDispose {
            back.handler = null
            mixer?.setRoll(0f, 1000f)
        }
    }
    LaunchedEffect(Unit) {
        while (true) withFrameNanos(loop.onFrame)
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(BACKDROP)) {
        val density = LocalDensity.current
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val unit = min(wPx / 1080f, hPx / 1920f)
        fun sp(px: Float): TextUnit = with(density) { (px * unit).toSp() }
        fun dp(px: Float): Dp = with(density) { (px * unit).toDp() }
        val insets = WindowInsets.safeDrawing
        val topInset = insets.getTop(density).toFloat()
        val bottomInset = insets.getBottom(density).toFloat()

        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                // Both thumbs at once: each touch presses whichever button it's on.
                awaitPointerEventScope {
                    val was = BooleanArray(2)
                    while (true) {
                        val event = awaitPointerEvent()
                        var left = false
                        var right = false
                        for (c in event.changes) {
                            if (!c.pressed) continue
                            when (renderer.layout.buttonAt(c.position.x, c.position.y)) {
                                0 -> left = true
                                1 -> right = true
                            }
                        }
                        for (side in 0..1) {
                            val down = if (side == 0) left else right
                            if (down && !was[side]) feedback.pressed()
                            was[side] = down
                            tank.setJet(side, down)
                            renderer.setPressed(side, down)
                        }
                    }
                }
            },
        ) {
            loop.tick.longValue // redraw every frame; nothing recomposes
            renderer.layout(size.width, size.height, topInset + 300f * unit, bottomInset + 24f * unit, unit)
            renderer.draw(this, tank, bubbles)
        }

        Column(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(top = dp(8f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = dp(24f)), verticalAlignment = Alignment.CenterVertically) {
                if (onExit != null) {
                    Box(Modifier.clickable(onClick = onExit).padding(dp(16f))) {
                        HudText("‹ GAMES", sp(36f), theme.text.copy(alpha = 0.8f))
                    }
                }
                Spacer(Modifier.weight(1f))
                HudButton("RESTART", dp(220f), dp(84f), sp(30f), theme) { play(hud.levelIndex.intValue) }
                Spacer(Modifier.padding(dp(8f)))
                HudButton("LEVELS", dp(200f), dp(84f), sp(30f), theme) { hud.pickerOpen.value = true }
            }
            val index = hud.levelIndex.intValue
            HudText("${index + 1} · ${RingLevels.ALL[index].name.uppercase()}", sp(40f), theme.text.copy(alpha = 0.75f))
            val tenths = hud.tenths.intValue
            Row(verticalAlignment = Alignment.CenterVertically) {
                HudText("${tenths / 10}.${tenths % 10} s", sp(60f), theme.text)
                Spacer(Modifier.padding(dp(18f)))
                val scored = hud.scored.intValue
                HudText("●".repeat(scored) + "○".repeat((hud.total.intValue - scored).coerceAtLeast(0)), sp(48f), theme.accent)
            }
            val lv = RingLevels.ALL[index]
            val hint = lv.hint.ifEmpty { if (lv.sorts) "each ring on its own colour" else "" }
            if (hint.isNotEmpty()) HudText(hint, sp(28f), theme.text.copy(alpha = 0.6f))
        }

        val solved = hud.solvedSeconds.floatValue
        if (solved >= 0f && !hud.pickerOpen.value) {
            val index = hud.levelIndex.intValue
            val last = index == RingLevels.ALL.lastIndex
            Box(
                Modifier.fillMaxSize().background(Color(0x66000000)).clickable(enabled = false) {},
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.background(Color(0xE6101215), RoundedCornerShape(dp(28f))).padding(dp(48f)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    progress.version.intValue
                    HudText("ALL RINGS ON!", sp(44f), theme.accent)
                    HudText(seconds(solved), sp(96f), theme.text)
                    val best = progress.best(index)
                    HudText(
                        if (hud.newBest.value) "New best!" else "Best ${best?.let { seconds(it) } ?: "—"}",
                        sp(38f), theme.text.copy(alpha = 0.75f),
                    )
                    if (last) HudText("Every tank cleared.", sp(38f), theme.accent)
                    Spacer(Modifier.height(dp(36f)))
                    Row(horizontalArrangement = Arrangement.spacedBy(dp(24f))) {
                        HudButton("RETRY", dp(300f), dp(110f), sp(38f), theme) { play(index) }
                        if (last) {
                            HudButton("LEVELS", dp(300f), dp(110f), sp(38f), theme, primary = true) { hud.pickerOpen.value = true }
                        } else {
                            HudButton("NEXT", dp(300f), dp(110f), sp(38f), theme, primary = true) { play(index + 1) }
                        }
                    }
                }
            }
        }

        if (hud.pickerOpen.value) {
            LevelPicker(RingLevels.ALL.map { it.name }, progress, hud.levelIndex.intValue, theme, ::sp, ::dp, onPick = ::play) {
                hud.pickerOpen.value = false
            }
        }
    }
}

private val BACKDROP = Color(0xFF1B2230)
