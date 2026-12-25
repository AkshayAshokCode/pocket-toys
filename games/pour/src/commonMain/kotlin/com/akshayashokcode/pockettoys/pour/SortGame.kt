package com.akshayashokcode.pockettoys.pour

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.akshayashokcode.pockettoys.BackHandlers
import com.akshayashokcode.pockettoys.Units
import com.akshayashokcode.pockettoys.audio.Mixer
import com.akshayashokcode.pockettoys.engine.pour.Hold
import com.akshayashokcode.pockettoys.engine.pour.SortLevels
import com.akshayashokcode.pockettoys.engine.pour.SortTable
import com.akshayashokcode.pockettoys.platform.HapticKind
import com.akshayashokcode.pockettoys.platform.PlatformServices
import com.akshayashokcode.pockettoys.platform.SensorSample
import com.akshayashokcode.pockettoys.ui.glass.GlassScene
import com.akshayashokcode.pockettoys.ui.AppStyle
import com.akshayashokcode.pockettoys.ui.CompleteCard
import com.akshayashokcode.pockettoys.ui.Label
import com.akshayashokcode.pockettoys.ui.PlayBar
import kotlin.math.min

/** HUD values the frame loop updates. */
private class SortHud {
    val tenths = mutableIntStateOf(0)
    val pours = mutableIntStateOf(0)
    val spilled = mutableIntStateOf(0)
    val hold = mutableStateOf(Hold.NONE)
    val solved = mutableStateOf(false)
    /** A sorted tube is waiting for its lid; a lid just popped off an unsorted one. */
    val ready = mutableStateOf(false)
    val popped = mutableStateOf(false)
    val runs = mutableIntStateOf(0)
}

private class SortLoop(val table: SortTable, val services: PlatformServices, val hud: SortHud) {
    val tick = mutableLongStateOf(0L)
    private var last = 0L
    private val sample = SensorSample()

    val onFrame: (Long) -> Unit = { now ->
        val dt = if (last == 0L) 0f else min((now - last) / 1e9f, 1f / 30f)
        last = now
        val source = if (services.touchTilt) null else services.tilt
        var gx = 0f
        var gy = 9.80665f
        if (source != null && source.read(sample)) { gx = sample.gx; gy = sample.gy }
        val was = table.solved
        val caps = table.caps
        val pops = table.pops
        table.update(dt, gx, gy)
        if (!was && table.solved) services.haptics?.pulse(HapticKind.WIN, 1f, 60)
        if (table.caps > caps) services.haptics?.pulse(HapticKind.SEAT, 0.9f, 35)
        if (table.pops > pops) services.haptics?.pulse(HapticKind.WARN, 0.6f, 50)
        val ready = table.tubes.indices.any { table.readyToCap(it) }
        if (ready != hud.ready.value) hud.ready.value = ready
        val popped = table.tubes.indices.any { table.popTime[it] < 1.6f }
        if (popped != hud.popped.value) hud.popped.value = popped
        val tenths = (table.elapsed * 10f).toInt()
        if (tenths != hud.tenths.intValue) hud.tenths.intValue = tenths
        if (table.pours != hud.pours.intValue) hud.pours.intValue = table.pours
        if (table.spilled != hud.spilled.intValue) hud.spilled.intValue = table.spilled
        if (table.hold != hud.hold.value) hud.hold.value = table.hold
        if (table.solved != hud.solved.value) hud.solved.value = table.solved
        tick.longValue = now
    }
}

/**
 * Pour & Sort prototype: tubes of coloured liquids that don't mix. Drag a tube onto
 * another, tilt the phone to pour off its top colour, tap to put it back. Sort every
 * colour into a tube of its own.
 */
@Composable
fun SortGame(
    services: PlatformServices,
    @Suppress("UNUSED_PARAMETER") mixer: Mixer?,
    back: BackHandlers,
    style: AppStyle = PourStyle,
    onExit: (() -> Unit)? = null,
) {
    val level = SortLevels.FIRST
    val table = remember { SortTable(level) }
    val hud = remember { SortHud() }
    val renderer = remember { SortRenderer() }
    val loop = remember { SortLoop(table, services, hud) }
    val store = services.store
    val bestKey = "sort.best.0"

    fun restart() {
        table.restart()
        hud.runs.intValue++
    }

    DisposableEffect(Unit) {
        back.handler = { if (onExit != null) { onExit(); true } else false }
        onDispose { back.handler = null }
    }
    LaunchedEffect(Unit) {
        while (true) withFrameNanos(loop.onFrame)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val unit = min(wPx / 1080f, hPx / 1920f)
        fun sp(px: Float): TextUnit = with(density) { (px * unit).toSp() }
        fun dp(px: Float): Dp = with(density) { (px * unit).toDp() }
        val u = Units(::sp, ::dp)
        val topInset = WindowInsets.safeDrawing.getTop(density).toFloat()

        // The cards in front are glass over the whole game; the bar is glass over the backdrop.
        GlassScene(
            covered = hud.solved.value,
            behind = {
                GlassScene({ style.backdrop() }) {
                    Canvas(
                        Modifier.fillMaxSize().pointerInput(Unit) {
                            awaitPointerEventScope {
                                var down = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val c = event.changes.firstOrNull() ?: continue
                                    val x = renderer.toDesignX(c.position.x)
                                    val y = renderer.toDesignY(c.position.y)
                                    when {
                                        c.pressed && !down -> { down = true; table.press(x, y) }
                                        c.pressed && down -> table.drag(x)
                                        !c.pressed && down -> { down = false; table.release() }
                                    }
                                }
                            }
                        },
                    ) {
                        loop.tick.longValue
                        renderer.layout(size.width, size.height, topInset + 300f * unit)
                        renderer.draw(this, table)
                    }

                    Column(
                        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PlayBar(u, style, 1, level.name, onExit, onRestart = ::restart, onLevels = null, caption = "POUR & SORT · PROTOTYPE")
                        val tenths = hud.tenths.intValue
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u.dp(40f))) {
                            SortStat("${tenths / 10}.${tenths % 10}", "s", u, style)
                            SortStat("${hud.pours.intValue}", "pours", u, style)
                            SortStat("${hud.spilled.intValue}", "spilt", u, style)
                        }
                        val hint = when (hud.hold.value) {
                            Hold.NONE if hud.popped.value -> "a lid only fits a tube of one colour"
                            Hold.NONE if hud.ready.value -> "sorted! tap it to put the lid on"
                            Hold.NONE -> level.hint
                            Hold.CARRY -> "drop it on another tube"
                            Hold.POUR -> "tilt to pour. stop at the colour line. tap when done"
                            Hold.HOME -> ""
                        }
                        Label(hint, u.sp(34f), style.inkSoft, FontWeight.SemiBold)
                    }
                }
            },
        ) {
            if (hud.solved.value) {
                hud.runs.intValue
                val time = table.elapsed
                val prev = store?.getFloat(bestKey)
                val newBest = remember(hud.runs.intValue) {
                    val better = prev == null || time < prev
                    if (better) store?.putFloat(bestKey, time)
                    better && prev != null
                }
                CompleteCard(
                    u, style, "SORTED!", time, store?.getFloat(bestKey), newBest,
                    stars = table.stars(),
                    goal = "3 ★: ${table.par()} pours, almost nothing spilt, no lid popped",
                    note = "${table.pours} pours · spilt ${table.spilled} · ${table.pops} popped",
                    nextLabel = "AGAIN",
                    onRetry = ::restart,
                    onNext = ::restart,
                )
            }
        }
    }
}

@Composable
private fun SortStat(value: String, unit: String, u: Units, style: AppStyle) {
    Row(verticalAlignment = Alignment.Bottom) {
        Label(value, u.sp(64f), style.ink, FontWeight.Black)
        Label(" $unit", u.sp(36f), style.inkSoft, FontWeight.Bold)
    }
}
