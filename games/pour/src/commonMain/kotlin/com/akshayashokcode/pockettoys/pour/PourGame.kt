package com.akshayashokcode.pockettoys.pour

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.akshayashokcode.pockettoys.BackHandlers
import com.akshayashokcode.pockettoys.Units
import com.akshayashokcode.pockettoys.audio.Mixer
import com.akshayashokcode.pockettoys.engine.pour.PourLevels
import com.akshayashokcode.pockettoys.engine.pour.PourState
import com.akshayashokcode.pockettoys.engine.pour.PourTable
import com.akshayashokcode.pockettoys.platform.HapticKind
import com.akshayashokcode.pockettoys.platform.PlatformServices
import com.akshayashokcode.pockettoys.platform.SensorSample
import com.akshayashokcode.pockettoys.ui.glass.GlassScene
import com.akshayashokcode.pockettoys.ui.AppStyle
import com.akshayashokcode.pockettoys.ui.CompleteCard
import com.akshayashokcode.pockettoys.ui.Label
import com.akshayashokcode.pockettoys.ui.PillButton
import com.akshayashokcode.pockettoys.ui.PlayBar
import com.akshayashokcode.pockettoys.ui.glass.NoGlass
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private val INK = Color(0xFF4A2C1D)
private val CORAL = Color(0xFFE8664A)
private val CREAM = Color(0xFFFFF6EA)

/** Design pixels the bar, the stats and the hint take at the top. */
private const val HUD_HEIGHT = 300f

/** A warm kitchen: cream tiles above a wooden shelf. */
@Composable
fun KitchenBackdrop() {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(0f to Color(0xFFFFF4E3), 1f to Color(0xFFF7DDBE)))
        // Big soft tiles, every other one a shade warmer, with grout the glass can bend.
        val tile = w / 6f
        for (row in 0..(h / tile).toInt()) for (col in 0 until 6) {
            if ((row + col) % 2 == 0) drawRect(Color(0x24E0A060), Offset(col * tile, row * tile), Size(tile, tile))
        }
        var y = 0f
        while (y < h) {
            drawRect(Color(0x99FFFFFF), Offset(0f, y), Size(w, 4f))
            y += tile
        }
        var x = 0f
        while (x < w) {
            drawRect(Color(0x99FFFFFF), Offset(x, 0f), Size(4f, h))
            x += tile
        }
    }
}

val PourStyle = AppStyle(
    ink = INK,
    inkSoft = INK.copy(alpha = 0.62f),
    accent = CORAL,
    onAccent = Color.White,
    chip = Color(0xE6FFFFFF),
    onChip = INK,
    glass = Color(0x4D7FBCE0),
    panel = CREAM,
    onPanel = INK,
    onPanelSoft = INK.copy(alpha = 0.6f),
    scrim = Color(0x664A2C1D),
    backdrop = { KitchenBackdrop() },
)

/** HUD values the frame loop updates; Compose reads them. */
private class PourHud {
    val tenths = mutableIntStateOf(0)
    val inGlass = mutableIntStateOf(0)
    val spilled = mutableIntStateOf(0)
    val state = mutableStateOf(PourState.POURING)
    /** The phone is lying too flat for the liquid to feel any pull. */
    val tooFlat = mutableStateOf(false)
    val runs = mutableIntStateOf(0)
}

/** Reads the phone (or a drag), steps the liquid and updates the HUD once per frame. */
private class PourLoop(
    val table: PourTable,
    val services: PlatformServices,
    val hud: PourHud,
) {
    val tick = mutableLongStateOf(0L)
    private var last = 0L
    private val sample = SensorSample()
    /** Drag-to-tilt angle in degrees, when there are no sensors. */
    var dragAngle = 0f

    val onFrame: (Long) -> Unit = { now ->
        val dt = if (last == 0L) 0f else min((now - last) / 1e9f, 1f / 30f)
        last = now
        val source = if (services.touchTilt) null else services.tilt
        var gx: Float
        var gy: Float
        if (source != null && source.read(sample)) {
            gx = sample.gx; gy = sample.gy
        } else {
            val a = dragAngle * PI.toFloat() / 180f
            gx = sin(a) * G; gy = cos(a) * G
        }
        val inPlane = sqrt(gx * gx + gy * gy)
        hud.tooFlat.value = inPlane < FLAT_PULL
        val before = table.state
        table.update(dt, gx, gy)
        if (before == PourState.POURING && table.state == PourState.SOLVED) {
            services.haptics?.pulse(HapticKind.WIN, 1f, 60)
        }
        val tenths = (table.elapsed * 10f).toInt()
        if (tenths != hud.tenths.intValue) hud.tenths.intValue = tenths
        if (table.inGlass != hud.inGlass.intValue) hud.inGlass.intValue = table.inGlass
        if (table.spilled != hud.spilled.intValue) hud.spilled.intValue = table.spilled
        if (table.state != hud.state.value) hud.state.value = table.state
        tick.longValue = now
    }

    companion object {
        const val G = 9.80665f
        /** Below this much pull along the screen (m/s²) the phone is nearly flat. */
        const val FLAT_PULL = 4f
    }
}

/**
 * The pouring prototype: a jug of liquid and a glass. Hold the phone upright and tip
 * it to pour; fill the glass to the line and spill as little as you can.
 */
@Composable
fun PourGame(
    services: PlatformServices,
    @Suppress("UNUSED_PARAMETER") mixer: Mixer?,
    back: BackHandlers,
    style: AppStyle = PourStyle,
    /** Back to the menu; null hides the home button. */
    onExit: (() -> Unit)? = null,
) {
    val level = PourLevels.FIRST
    val table = remember { PourTable(level) }
    val hud = remember { PourHud() }
    val renderer = remember { PourRenderer() }
    val loop = remember { PourLoop(table, services, hud) }
    val store = services.store
    val bestKey = "pour.best.0"

    fun restart() {
        table.restart()
        loop.dragAngle = 0f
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
            covered = hud.state.value != PourState.POURING,
            behind = {
                GlassScene({ style.backdrop() }) {
                    Canvas(
                        Modifier.fillMaxSize().pointerInput(Unit) {
                            // Without sensors (or in tests): drag sideways to tip the phone.
                            detectHorizontalDragGestures { _, dx ->
                                loop.dragAngle = (loop.dragAngle + dx / size.width * 120f).coerceIn(-80f, 80f)
                            }
                        },
                    ) {
                        loop.tick.longValue // redraw every frame; nothing recomposes
                        renderer.layout(size.width, size.height, topInset + HUD_HEIGHT * unit)
                        renderer.draw(this, table)
                    }

                    Column(
                        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PlayBar(u, style, 1, level.name, onExit, onRestart = ::restart, onLevels = null, caption = "POUR · PROTOTYPE")
                        val tenths = hud.tenths.intValue
                        val fill = hud.inGlass.intValue * 100 / level.target
                        val spilled = hud.spilled.intValue
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u.dp(40f))) {
                            Stat("${tenths / 10}.${tenths % 10}", "s", u, style)
                            Stat("$fill", "% full", u, style, if (fill > 100 + level.tolerance * 100 / level.target) CORAL else style.ink)
                            Stat("$spilled", "spilt", u, style)
                        }
                        val over = hud.inGlass.intValue > level.target + level.tolerance
                        val hint = when {
                            hud.tooFlat.value -> "hold your phone upright"
                            over -> "too full! tip a little back out"
                            else -> level.hint
                        }
                        Label(hint, u.sp(34f), if (over || hud.tooFlat.value) CORAL else style.inkSoft, FontWeight.SemiBold)
                    }
                }
            },
        ) {
            when (hud.state.value) {
                PourState.SOLVED -> {
                    hud.runs.intValue
                    val time = table.elapsed
                    val prev = store?.getFloat(bestKey)
                    val newBest = remember(hud.runs.intValue) {
                        val better = prev == null || time < prev
                        if (better) store?.putFloat(bestKey, time)
                        better && prev != null
                    }
                    val stars = table.stars()
                    val allowed = (level.drops * PourTable.THREE_STAR_SPILL).toInt()
                    CompleteCard(
                        u, style, "FILLED!", time, store?.getFloat(bestKey), newBest,
                        stars = stars,
                        goal = if (stars == 3) "Barely a drop spilt!" else "3 ★: spill $allowed drops or fewer",
                        note = "Spilt ${table.spilled} ${if (table.spilled == 1) "drop" else "drops"}",
                        nextLabel = "AGAIN",
                        onRetry = ::restart,
                        onNext = ::restart,
                    )
                }
                PourState.OUT -> OutCard(u, style, ::restart)
                PourState.POURING -> {}
            }
        }
    }
}

@Composable
private fun Stat(value: String, unit: String, u: Units, style: AppStyle, color: Color = style.ink) {
    Row(verticalAlignment = Alignment.Bottom) {
        Label(value, u.sp(64f), color, FontWeight.Black)
        Label(" $unit", u.sp(36f), style.inkSoft, FontWeight.Bold)
    }
}

/** Too much spilt to reach the line: try again. */
@Composable
private fun OutCard(u: Units, style: AppStyle, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize().background(style.scrim).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(u.dp(820f)).background(style.panel, RoundedCornerShape(u.dp(56f))).padding(u.dp(56f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Label("NOT ENOUGH LEFT", u.sp(58f), style.accent, FontWeight.Black)
            Spacer(Modifier.height(u.dp(18f)))
            Label("Too much spilt to reach the line.\nPour gently: tip just until it flows.", u.sp(38f), style.onPanelSoft, FontWeight.SemiBold)
            Spacer(Modifier.height(u.dp(40f)))
            NoGlass { PillButton("TRY AGAIN", u, style, width = 560f, height = 140f, onClick = onRetry) }
        }
    }
}
