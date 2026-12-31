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
import com.akshayashokcode.pockettoys.ui.glass.GlassScene
import com.akshayashokcode.pockettoys.ui.AppStyle
import com.akshayashokcode.pockettoys.ui.CompleteCard
import com.akshayashokcode.pockettoys.ui.Label
import com.akshayashokcode.pockettoys.ui.LevelGrid
import com.akshayashokcode.pockettoys.ui.Pips
import com.akshayashokcode.pockettoys.ui.PlayBar
import com.akshayashokcode.pockettoys.ui.Session
import com.akshayashokcode.pockettoys.ui.TargetBadge
import com.akshayashokcode.pockettoys.ui.goalText
import com.akshayashokcode.pockettoys.engine.BallPuzzleLevels
import com.akshayashokcode.pockettoys.engine.BallTargets
import com.akshayashokcode.pockettoys.engine.DailyBoards
import androidx.compose.foundation.layout.width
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

/** This many setbacks on an unsolved level, and the hint offers the next one. */
private const val STUCK_AFTER = 8

/** How long the line about a lost third star stays up, in tenths of a second. */
private const val STAR_LOST_TENTHS = 50

/** HUD state, updated from board events (rare) and the frame loop (10 times a second). */
private class Hud : BoardEvents {
    val seated: MutableIntState = mutableIntStateOf(0)
    val total = mutableIntStateOf(5)
    val tenths = mutableIntStateOf(0)
    val solvedSeconds = mutableFloatStateOf(-1f)
    val newBest = mutableStateOf(false)
    /** Names of what the last solve unlocked, if anything. */
    val unlocked = mutableStateOf("")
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

    /** Falls and throw-backs on this level, restarts included. */
    val setbacks = mutableIntStateOf(0)

    /** Balls lost in this run: any at all, and it can't earn three stars. A restart is a new run. */
    val falls = mutableIntStateOf(0)
    /** The clock, in tenths, when a fall cost this run its third star; -1 if none has. */
    val starLostAt = mutableIntStateOf(-1)
    /** The three-star time of the level being played. */
    var threeStars = 0f

    fun newRun() {
        falls.intValue = 0
        starLostAt.intValue = -1
    }

    override fun trapped() {
        setbacks.intValue++
        if (falls.intValue++ == 0 && tenths.intValue / 10f <= threeStars) starLostAt.intValue = tenths.intValue
    }
    override fun whirled() { setbacks.intValue++ }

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

    /** A fresh start: lets go of any drag-to-tilt. Flat on the ground is always level. */
    fun level() {
        touch.release()
    }

    val onFrame: (Long) -> Unit = { now ->
        val dt = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1e9).toFloat()
        lastNanos = now
        // Gaps over half a second are launch or the app being paused, not dropped frames.
        if (dt > 0f && dt < 0.5f) stats.recordFrame(dt * 1000f)
        // The clock and the balls stand still while the level list covers them.
        val step = if (hud.pickerOpen.value) 0f else min(dt, 0.1f)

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
        feedback.update(board, paused = hud.pickerOpen.value)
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
    boardTheme: BoardTheme = BallPuzzleBoard,
    style: AppStyle = BallPuzzleStyle,
    progressPrefix: String = "",
    showPerf: Boolean = true,
    /** Back to the game menu; null in a single-game app. */
    onExit: (() -> Unit)? = null,
    /** The level list, or one day's daily puzzle. */
    session: Session = Session(-1),
) {
    val store = services.store
    val daily = session.isDaily
    // A daily is a one-level list of its own; its record is kept apart from the levels'.
    val playLevels = remember { if (daily) listOf(DailyBoards.level(session.dailyDay)) else levels }
    val targets = remember { playLevels.map { BallTargets.of(it) } }
    val levelTargets = remember { levels.map { BallTargets.of(it) } }
    val record = remember { if (daily) DailyRecord(store, progressPrefix, session.dailyDay) else null }
    val collection = remember { Collection(store, progressPrefix, BallPuzzleUnlocks, services.unlockAll) }
    val tuning = remember { Tuning().also { TuningStore.load(services.store, it) } }
    val touch = remember { TouchTilt(tuning) }
    val processor = remember { TiltProcessor(tuning) }
    val tiltSource = if (services.touchTilt) null else services.tilt
    val feedback = remember { Feedback(tuning, mixer, services.haptics) }
    val progress = remember { Progress(store, levels.size, services.unlockAll, prefix = progressPrefix) }
    fun starsNow() = totalStars(progress, levelTargets, DailyRecord.totalStars(store, progressPrefix))
    // The player's ball finish and frame colour, when playing on the standard board.
    val theme = remember {
        if (boardTheme !== BallPuzzleBoard) boardTheme else {
            val stars = starsNow()
            ballPuzzleBoard(collection.selected(BallFinishes, stars), collection.selected(FrameColours, stars))
        }
    }
    val hud = remember {
        Hud().also { h ->
            h.levelIndex.intValue = if (daily) 0 else services.startLevel.takeIf { it in levels.indices } ?: progress.current
            h.threeStars = targets[h.levelIndex.intValue].three
            h.onSolved = { seconds ->
                val before = starsNow()
                val i = h.levelIndex.intValue
                val stars = targets[i].stars(seconds, h.falls.intValue > 0)
                val best = record?.record(seconds, stars) ?: progress.solved(i, seconds, stars, targets[i], BallPuzzleLevels.OPENS)
                h.unlocked.value = collection.openedBetween(before, starsNow()).joinToString(", ") { it.name }
                best
            }
        }
    }
    val board = remember {
        DexterityBoard(tuning, touch.tilt, BothEvents(hud, feedback), level = playLevels[hud.levelIndex.intValue])
    }
    val renderer = remember { BoardRenderer(theme, layers) }
    val stats = remember { FrameStats() }
    val loop = remember {
        GameLoop(board, touch, tiltSource, processor, feedback, renderer, stats, hud).also { it.logTilt = services.logTilt }
    }

    fun play(index: Int) {
        hud.solvedSeconds.floatValue = -1f
        hud.pickerOpen.value = false
        if (index != hud.levelIndex.intValue) hud.setbacks.intValue = 0
        hud.levelIndex.intValue = index
        if (!daily) progress.current = index
        hud.newRun()
        hud.threeStars = targets[index].three
        loop.level()
        if (board.level === playLevels[index]) board.restart() else board.load(playLevels[index])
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

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        /** Screen pixels per design pixel. */
        val unit = min(wPx / DESIGN_W, hPx / DESIGN_H)
        fun sp(designPx: Float): TextUnit = with(density) { (designPx * unit).toSp() }
        fun dp(designPx: Float): Dp = with(density) { (designPx * unit).toDp() }
        val u = Units(::sp, ::dp)

        // The cards in front are glass over the whole game; the bar is glass over the backdrop.
        GlassScene(
            covered = hud.solvedSeconds.floatValue >= 0f || hud.pickerOpen.value || hud.tuneOpen.value,
            behind = {
                GlassScene({ style.backdrop() }) {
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
                        renderer.draw(this, board, (size.width - boardPx) / 2f, size.height * 0.56f - boardPx / 2f, unit)
                        stats.recordDraw(mark.elapsedNow().inWholeMicroseconds / 1000f)
                    }

                    Column(
                        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (showPerf) PerfOverlay(loop, stats, hud, theme, sp(26f), layers)
                        val index = hud.levelIndex.intValue
                        // RESTART also re-levels: the way the phone is held then becomes flat.
                        PlayBar(
                            u, style, index + 1, playLevels[index].name, onExit,
                            onRestart = { play(hud.levelIndex.intValue) },
                            onLevels = if (daily) null else ({ hud.pickerOpen.value = true }),
                            caption = if (daily) "DAILY #${Days.number(session.dailyDay)}" else "LEVEL ${index + 1}",
                        )
                        val tenths = hud.tenths.intValue
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Label("${tenths / 10}.${tenths % 10}", u.sp(64f), style.ink, FontWeight.Black)
                            Label(" s", u.sp(40f), style.inkSoft, FontWeight.Bold)
                            Spacer(Modifier.width(u.dp(36f)))
                            Pips(hud.seated.intValue, hud.total.intValue, u, style.accent, style.inkSoft.copy(alpha = 0.35f))
                            Spacer(Modifier.width(u.dp(36f)))
                            TargetBadge(targets[index], tenths / 10f, u, style, fell = hud.falls.intValue > 0)
                        }
                        // After a run of bad luck, say there's another way on.
                        val stuck = !daily && hud.setbacks.intValue >= STUCK_AFTER && index < playLevels.lastIndex &&
                            progress.best(index) == null && progress.isOpen(index + 1)
                        // Right after the fall that cost the third star, say so, and how to get it back.
                        val lostAt = hud.starLostAt.intValue
                        val justLost = lostAt >= 0 && tenths - lostAt < STAR_LOST_TENTHS
                        val hint = when {
                            justLost -> "ball fell in: 2 ★ at most. Restart for 3 ★"
                            stuck -> "tricky one! level ${index + 2} is open too"
                            else -> playLevels[index].hint
                        }
                        if (hint.isNotEmpty()) Label(hint, u.sp(32f), style.inkSoft, FontWeight.SemiBold)
                    }
                }
            },
        ) {
            val solved = hud.solvedSeconds.floatValue
            if (solved >= 0f && !hud.pickerOpen.value) {
                val index = hud.levelIndex.intValue
                progress.version.intValue
                val t = targets[index]
                val best = if (record != null) record.best(record.today) else progress.best(index)
                val held = record?.stars(record.today) ?: progress.stars(index, t)
                val fell = hud.falls.intValue > 0
                val last = !daily && index == playLevels.lastIndex
                val unlocked = hud.unlocked.value
                CompleteCard(
                    u, style, if (daily) "DAILY DONE!" else "SOLVED!", solved, best, hud.newBest.value,
                    stars = t.stars(solved, fell),
                    goal = when {
                        !fell -> goalText(t, held)
                        held == 3 -> "Ball fell in: 2 ★ at most.\nYour best is still 3 ★"
                        else -> "Ball fell in: 2 ★ at most.\n${goalText(t, held)}"
                    },
                    note = when {
                        unlocked.isNotEmpty() -> "Unlocked: $unlocked!"
                        record != null -> "Streak: ${record.streak} ${if (record.streak == 1) "day" else "days"}"
                        last -> "You've solved every puzzle!"
                        else -> ""
                    },
                    nextLabel = if (daily) "DONE" else if (last) "LEVELS" else "NEXT",
                    big = last || unlocked.isNotEmpty(),
                    onRetry = { play(index) },
                    onNext = {
                        when {
                            daily -> onExit?.invoke() ?: play(0)
                            last -> hud.pickerOpen.value = true
                            else -> play(index + 1)
                        }
                    },
                )
            }

            if (hud.pickerOpen.value) {
                LevelGrid(u, style, levels.map { it.name }, progress, levelTargets, hud.levelIndex.intValue, onPick = ::play) { hud.pickerOpen.value = false }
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
