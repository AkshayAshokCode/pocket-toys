package com.akshayashokcode.pockettoys

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.akshayashokcode.pockettoys.board.BoardRenderer
import com.akshayashokcode.pockettoys.board.BoardTheme
import com.akshayashokcode.pockettoys.board.RenderLayers
import com.akshayashokcode.pockettoys.engine.BoardEvents
import com.akshayashokcode.pockettoys.engine.DexterityBoard
import com.akshayashokcode.pockettoys.engine.Level
import com.akshayashokcode.pockettoys.engine.Levels
import com.akshayashokcode.pockettoys.engine.TiltProcessor
import com.akshayashokcode.pockettoys.engine.Tuning
import com.akshayashokcode.pockettoys.audio.Mixer
import com.akshayashokcode.pockettoys.audio.SoundBank
import com.akshayashokcode.pockettoys.platform.PlatformServices
import com.akshayashokcode.pockettoys.platform.SensorSample
import com.akshayashokcode.pockettoys.platform.TiltSource
import com.akshayashokcode.pockettoys.perf.FrameStats
import kotlin.math.min
import kotlin.time.TimeSource

/** The layout is designed on a 1080 × 1920 portrait screen, like the Godot prototype. */
private const val DESIGN_W = 1080f
private const val DESIGN_H = 1920f

/** HUD state, updated from board events (rare) and the frame loop (10 times a second). */
private class Hud : BoardEvents {
    val seated: MutableIntState = mutableIntStateOf(0)
    val total = mutableIntStateOf(5)
    val tenths = mutableIntStateOf(0)
    val solvedSeconds = mutableFloatStateOf(-1f)
    val newBest = mutableStateOf(false)
    val levelIndex = mutableIntStateOf(0)
    val pickerOpen = mutableStateOf(false)
    /** Records the solve; set once the progress store exists. */
    var onSolved: (Float) -> Boolean = { false }
    val perfText = mutableStateOf("")
    val tuneOpen = mutableStateOf(false)
    /** Raw gravity and tilt, for checking sensor axes in the TUNE panel. */
    val readout = mutableStateOf("")

    override fun seatedCountChanged(count: Int, total: Int) {
        seated.intValue = count
        this.total.intValue = total
    }

    override fun solved(seconds: Float) {
        newBest.value = onSolved(seconds)
        solvedSeconds.floatValue = seconds
    }
}

/**
 * Runs physics and records frame times once per frame. The only Compose state it
 * writes every frame is [tick], which is read in the draw phase alone, so a frame
 * redraws the Canvas without recomposing or relaying out anything.
 */
private class GameLoop(
    val board: DexterityBoard,
    val touch: TouchTilt,
    val tiltSource: TiltSource?,
    val processor: TiltProcessor,
    val feedback: Feedback,
    val renderer: BoardRenderer,
    val stats: FrameStats,
    val hud: Hud,
) {
    val tick = mutableLongStateOf(0L)
    private var lastNanos = 0L
    private var sinceSummary = 0f
    private var sinceReadout = 0f
    private var sinceLog = 0f
    var logTilt = false
    private val sample = SensorSample()

    /** Whether sensors drove the last frame (else drag-to-tilt did). */
    var sensorsLive = false
        private set

    /** The LEVEL button: the current pose becomes flat. */
    fun level() {
        processor.calibrate()
        touch.release()
    }

    val onFrame: (Long) -> Unit = { now ->
        val dt = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1e9).toFloat()
        lastNanos = now
        // Gaps over half a second are launch or the app being paused, not dropped frames.
        if (dt > 0f && dt < 0.5f) stats.recordFrame(dt * 1000f)
        val step = min(dt, 0.1f)

        val mark = TimeSource.Monotonic.markNow()
        // Read the newest sensor sample as late as possible, right before physics. Without
        // one (simulator, no sensor, debug flag), dragging tilts the board instead.
        if (tiltSource != null && tiltSource.read(sample)) {
            processor.update(sample.gx, sample.gy, sample.gz, sample.ax, sample.ay, sample.az, sample.hasAccel, step)
            stats.recordSensorAge(sample.ageMs)
            sensorsLive = true
            board.tilt = processor
        } else {
            touch.update(step)
            sensorsLive = false
            board.tilt = touch.tilt
        }
        board.advance(step)
        feedback.update(board)
        renderer.updateLight(board.tilt.tiltX, board.tilt.tiltY, step)
        stats.recordSim(mark.elapsedNow().inWholeMicroseconds / 1000f)

        if (logTilt) {
            sinceLog += dt
            if (sinceLog >= 0.25f) {
                sinceLog = 0f
                var fastest = 0f
                for (i in 0 until board.balls.size) {
                    val b = board.balls[i]
                    fastest = maxOf(fastest, kotlin.math.sqrt(b.vx * b.vx + b.vy * b.vy))
                }
                println("TILT src=${if (sensorsLive) "sensor" else "touch"} raw=(${f2(processor.rawX)}, ${f2(processor.rawY)}, ${f2(processor.rawZ)}) " +
                    "tilt=(${f2(board.tilt.tiltX)}, ${f2(board.tilt.tiltY)}) deg=${f2(board.tilt.tiltDeg)} jolt=${f2(board.tilt.jolt)} " +
                    "seated=${board.seatedCount} fastest=${fastest.toInt()}px/s")
            }
        }
        if (hud.tuneOpen.value) {
            sinceReadout += dt
            if (sinceReadout >= 0.2f) {
                sinceReadout = 0f
                hud.readout.value = readoutText()
            }
        }

        val tenths = (board.elapsed * 10f).toInt()
        if (tenths != hud.tenths.intValue) hud.tenths.intValue = tenths
        sinceSummary += dt
        if (sinceSummary >= 0.5f) {
            sinceSummary = 0f
            hud.perfText.value = stats.summary()?.toString() ?: ""
        }
        tick.longValue = now
    }

    private fun readoutText(): String {
        val t = board.tilt
        val src = if (sensorsLive) "sensors" else "drag (no sensor data)"
        return "tilt from $src\n" +
            "gravity  x ${f2(processor.rawX)}  y ${f2(processor.rawY)}  z ${f2(processor.rawZ)}\n" +
            "tilt ${f2(t.tiltDeg)}°  (${f2(t.tiltX)}, ${f2(t.tiltY)})  jolt ${f2(t.jolt)}"
    }

    private fun f2(v: Float): String {
        val r = kotlin.math.round(v * 100f) / 100f
        return (if (r >= 0f) "+" else "") + r.toString()
    }
}

/**
 * The tilt-to-sort ball puzzle.
 *
 * @param services the platform's sensors, audio, haptics and storage
 * @param layers debug switches for measuring what each drawn layer costs
 */
@Composable
fun BallPuzzleGame(
    services: PlatformServices,
    mixer: Mixer?,
    layers: RenderLayers,
    back: BackHandlers,
    levels: List<Level> = Levels.ALL,
    boardTheme: BoardTheme = BoardTheme(),
    progressPrefix: String = "",
    showPerf: Boolean = true,
    /** Back to the game menu; null in a single-game app. */
    onExit: (() -> Unit)? = null,
) {
    val theme = remember { boardTheme }
    val tuning = remember { Tuning().also { TuningStore.load(services.store, it) } }
    val touch = remember { TouchTilt(tuning) }
    val processor = remember { TiltProcessor(tuning) }
    val tiltSource = if (services.touchTilt) null else services.tilt
    val feedback = remember { Feedback(tuning, mixer, services.haptics) }
    val progress = remember { Progress(services.store, levels.size, services.unlockAll, prefix = progressPrefix) }
    val hud = remember {
        Hud().also { h ->
            h.levelIndex.intValue = services.startLevel.takeIf { it in levels.indices } ?: progress.current
            h.onSolved = { seconds -> progress.solved(h.levelIndex.intValue, seconds) }
        }
    }
    val board = remember {
        DexterityBoard(tuning, touch.tilt, BothEvents(hud, feedback), level = levels[hud.levelIndex.intValue])
    }
    val renderer = remember { BoardRenderer(theme, layers) }
    val stats = remember { FrameStats() }
    val loop = remember {
        GameLoop(board, touch, tiltSource, processor, feedback, renderer, stats, hud).also { it.logTilt = services.logTilt }
    }

    fun play(index: Int) {
        hud.solvedSeconds.floatValue = -1f
        hud.pickerOpen.value = false
        hud.levelIndex.intValue = index
        progress.current = index
        loop.level()
        if (board.level === levels[index]) board.restart() else board.load(levels[index])
        stats.reset() // a clean measuring window per run
    }

    DisposableEffect(Unit) {
        back.handler = {
            when {
                hud.tuneOpen.value -> { hud.tuneOpen.value = false; true }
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

    BoxWithConstraints(Modifier.fillMaxSize().background(theme.background)) {
        val density = LocalDensity.current
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        /** Screen pixels per design pixel. */
        val unit = min(wPx / DESIGN_W, hPx / DESIGN_H)
        fun sp(designPx: Float): TextUnit = with(density) { (designPx * unit).toSp() }
        fun dp(designPx: Float): Dp = with(density) { (designPx * unit).toDp() }

        Canvas(
            Modifier.fillMaxSize().pointerInput(unit) {
                detectDragGestures(
                    onDragEnd = { touch.release() },
                    onDragCancel = { touch.release() },
                ) { change, amount ->
                    change.consume()
                    touch.dragBy(amount.x / unit, amount.y / unit)
                }
            },
        ) {
            loop.tick.longValue // redraw every frame; read here only, so nothing recomposes
            val mark = TimeSource.Monotonic.markNow()
            val boardPx = DexterityBoard.SIZE * unit
            renderer.prepare(unit, board.level)
            renderer.draw(this, board, (size.width - boardPx) / 2f, size.height * 0.47f - boardPx / 2f, unit)
            stats.recordDraw(mark.elapsedNow().inWholeMicroseconds / 1000f)
        }

        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showPerf) PerfOverlay(loop, stats, hud, theme, sp(26f), layers) else Spacer(Modifier.height(dp(20f)))
            if (onExit != null) BackRow("GAMES", sp(36f), dp(16f), theme, onExit) else Spacer(Modifier.height(dp(60f)))
            val index = hud.levelIndex.intValue
            HudText("${index + 1} · ${levels[index].name.uppercase()}", sp(40f), theme.text.copy(alpha = 0.75f))
            val tenths = hud.tenths.intValue
            HudText("${tenths / 10}.${tenths % 10} s", sp(72f), theme.text)
            val seated = hud.seated.intValue
            HudText("●".repeat(seated) + "○".repeat(hud.total.intValue - seated), sp(52f), theme.accent)
            val hint = levels[index].hint
            if (hint.isNotEmpty()) HudText(hint, sp(32f), theme.text.copy(alpha = 0.6f))
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.padding(bottom = dp(60f)),
                horizontalArrangement = Arrangement.spacedBy(dp(20f)),
            ) {
                val w = dp(340f)
                val h = dp(110f)
                // RESTART also re-levels: the way the phone is held then becomes flat.
                HudButton("RESTART", w, h, sp(36f), theme) { play(hud.levelIndex.intValue) }
                HudButton("LEVELS", w, h, sp(36f), theme) { hud.pickerOpen.value = true }
            }
        }

        val solved = hud.solvedSeconds.floatValue
        if (solved >= 0f && !hud.pickerOpen.value) {
            val index = hud.levelIndex.intValue
            val last = index == levels.lastIndex
            Box(
                Modifier.fillMaxSize().background(Color(0x66000000)).clickable(enabled = false) {},
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.background(Color(0xE6101215), RoundedCornerShape(dp(28f))).padding(dp(48f)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    progress.version.intValue
                    HudText("SOLVED", sp(44f), theme.accent)
                    HudText(seconds(solved), sp(96f), theme.text)
                    val best = progress.best(index)
                    HudText(
                        if (hud.newBest.value) "New best!" else "Best ${best?.let { seconds(it) } ?: "—"}",
                        sp(38f), theme.text.copy(alpha = 0.75f),
                    )
                    if (last) HudText("Every puzzle solved.", sp(38f), theme.accent)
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
            LevelPicker(levels.map { it.name }, progress, hud.levelIndex.intValue, theme, ::sp, ::dp, onPick = ::play) { hud.pickerOpen.value = false }
        }

        if (hud.tuneOpen.value) {
            Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                TunePanel(
                    tuning, hud.readout.value, theme, sp(30f),
                    onChanged = { TuningStore.save(services.store, tuning) },
                    onClose = { hud.tuneOpen.value = false },
                )
            }
        }
    }
}

/** Frame-time graph (last 240 frames, newest on the right) and a summary twice a second. */
@Composable
private fun PerfOverlay(
    loop: GameLoop, stats: FrameStats, hud: Hud, theme: BoardTheme, fontSize: TextUnit, layers: RenderLayers,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        if (layers.perfGraph) Canvas(Modifier.fillMaxWidth().height(44.dp)) {
            loop.tick.longValue
            val n = stats.count
            val barW = size.width / stats.capacity
            val msToPx = size.height / 33.4f // full height = two 60 Hz frames
            for (ms in GUIDES_MS) {
                val y = size.height - ms * msToPx
                drawLine(GUIDE, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }
            for (age in 0 until n) {
                val ms = stats.frameAgo(age)
                val x = size.width - (age + 0.5f) * barW
                val h = min(ms * msToPx, size.height)
                drawLine(
                    if (ms > 25f) SLOW else if (ms > 17.5f) LATE else OK,
                    Offset(x, size.height), Offset(x, size.height - h), strokeWidth = barW * 0.8f,
                )
            }
        }
        val label = if (layers == RenderLayers()) "" else "\n$layers"
        BasicText(
            hud.perfText.value + label,
            style = TextStyle(color = theme.text.copy(alpha = 0.8f), fontSize = fontSize, fontFamily = FontFamily.Monospace),
        )
    }
}

private val GUIDES_MS = floatArrayOf(8.33f, 16.67f)
private val GUIDE = Color(0x55FFFFFF)
private val OK = Color(0xFF6FBF73)
private val LATE = Color(0xFFE0B45A)
private val SLOW = Color(0xFFE5534B)
