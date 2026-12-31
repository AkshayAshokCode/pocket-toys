package com.akshayashokcode.pockettoys.ringtoss

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.akshayashokcode.pockettoys.BackHandlers
import com.akshayashokcode.pockettoys.Collection
import com.akshayashokcode.pockettoys.DailyRecord
import com.akshayashokcode.pockettoys.Days
import com.akshayashokcode.pockettoys.totalStars
import com.akshayashokcode.pockettoys.ui.glass.GlassScene
import com.akshayashokcode.pockettoys.ui.Session
import com.akshayashokcode.pockettoys.ui.TargetBadge
import com.akshayashokcode.pockettoys.ui.goalText
import com.akshayashokcode.pockettoys.engine.ringtoss.DailyTanks
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTargets
import com.akshayashokcode.pockettoys.Progress
import com.akshayashokcode.pockettoys.TuningStore
import com.akshayashokcode.pockettoys.Units
import com.akshayashokcode.pockettoys.ui.AppStyle
import com.akshayashokcode.pockettoys.ui.CompleteCard
import com.akshayashokcode.pockettoys.ui.Label
import com.akshayashokcode.pockettoys.ui.LevelGrid
import com.akshayashokcode.pockettoys.ui.Pips
import com.akshayashokcode.pockettoys.ui.PlayBar
import com.akshayashokcode.pockettoys.audio.Mixer
import com.akshayashokcode.pockettoys.engine.Tuning
import com.akshayashokcode.pockettoys.engine.ringtoss.RingEvents
import com.akshayashokcode.pockettoys.engine.ringtoss.RingLevel
import com.akshayashokcode.pockettoys.engine.ringtoss.RingLevels
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank
import com.akshayashokcode.pockettoys.platform.PlatformServices
import com.akshayashokcode.pockettoys.platform.SensorSample
import kotlin.math.min

/** HUD state, from tank events and the frame loop. */
private class RingHud : RingEvents {
    val scored = mutableIntStateOf(0)
    val total = mutableIntStateOf(0)
    val tenths = mutableIntStateOf(0)
    val solvedSeconds = mutableFloatStateOf(-1f)
    val newBest = mutableStateOf(false)
    /** Names of what the last solve unlocked, if anything. */
    val unlocked = mutableStateOf("")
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
        // The clock and the rings stand still while the level list covers them.
        val dt = if (last == 0L || hud.pickerOpen.value) 0f else min((now - last) / 1e9f, 0.1f)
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
    back: BackHandlers,
    style: AppStyle = RingTossStyle,
    /** Back to the title screen or the game menu; null hides the home button. */
    onExit: (() -> Unit)? = null,
    /** The level list, or one day's daily puzzle. */
    session: Session = Session(-1),
    levels: List<RingLevel> = RingLevels.ALL,
) {
    val store = services.store
    val prefix = "rings."
    val daily = session.isDaily
    // A daily is a one-tank list of its own; its record is kept apart from the levels'.
    val playLevels = remember { if (daily) listOf(DailyTanks.level(session.dailyDay)) else levels }
    val targets = remember { playLevels.map { RingTargets.of(it) } }
    val levelTargets = remember { levels.map { RingTargets.of(it) } }
    val record = remember { if (daily) DailyRecord(store, prefix, session.dailyDay) else null }
    val collection = remember { Collection(store, prefix, RingTossUnlocks, services.unlockAll) }
    val tuning = remember { Tuning().also { TuningStore.load(store, it) } }
    val feedback = remember { RingFeedback(tuning, mixer, services.haptics) }
    val progress = remember { Progress(store, levels.size, services.unlockAll, prefix = prefix) }
    fun starsNow() = totalStars(progress, levelTargets, DailyRecord.totalStars(store, prefix))
    val hud = remember {
        RingHud().also { h ->
            h.levelIndex.intValue = if (daily) 0 else services.startLevel.takeIf { it in levels.indices } ?: progress.current
            h.onSolved = { s ->
                val before = starsNow()
                val best = record?.record(s, targets[0].stars(s)) ?: progress.solved(h.levelIndex.intValue, s, opens = RingLevels.OPENS)
                h.unlocked.value = collection.openedBetween(before, starsNow()).joinToString(", ") { it.name }
                best
            }
        }
    }
    val tank = remember { RingTank(BothRingEvents(hud, feedback), level = playLevels[hud.levelIndex.intValue]) }
    val bubbles = remember { Bubbles() }
    val renderer = remember {
        val stars = starsNow()
        TankRenderer(ringTossSkin(collection.selected(RingSets, stars), collection.selected(ShellColours, stars)))
    }
    val loop = remember { RingLoop(tank, bubbles, services, feedback, hud) }

    fun play(index: Int) {
        hud.solvedSeconds.floatValue = -1f
        hud.pickerOpen.value = false
        hud.levelIndex.intValue = index
        if (!daily) progress.current = index
        bubbles.clear()
        if (tank.level === playLevels[index]) tank.restart() else tank.load(playLevels[index])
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

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val unit = min(wPx / 1080f, hPx / 1920f)
        fun sp(px: Float): TextUnit = with(density) { (px * unit).toSp() }
        fun dp(px: Float): Dp = with(density) { (px * unit).toDp() }
        val u = Units(::sp, ::dp)
        val insets = WindowInsets.safeDrawing
        val topInset = insets.getTop(density).toFloat()
        val bottomInset = insets.getBottom(density).toFloat()

        // The cards in front are glass over the whole game; the bar is glass over the backdrop.
        GlassScene(
            covered = hud.solvedSeconds.floatValue >= 0f || hud.pickerOpen.value,
            behind = {
                GlassScene({ style.backdrop() }) {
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
                        renderer.layout(size.width, size.height, topInset + 330f * unit, bottomInset + 40f * unit, unit)
                        renderer.draw(this, tank, bubbles)
                    }

                    Column(
                        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val index = hud.levelIndex.intValue
                        val lv = playLevels[index]
                        PlayBar(
                            u, style, index + 1, lv.name, onExit,
                            onRestart = { play(hud.levelIndex.intValue) },
                            onLevels = if (daily) null else ({ tank.releaseJets(); hud.pickerOpen.value = true }),
                            caption = if (daily) "DAILY #${Days.number(session.dailyDay)}" else "LEVEL ${index + 1}",
                        )
                        val tenths = hud.tenths.intValue
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Label("${tenths / 10}.${tenths % 10}", u.sp(64f), style.ink, FontWeight.Black)
                            Label(" s", u.sp(40f), style.inkSoft, FontWeight.Bold)
                            Spacer(Modifier.width(u.dp(36f)))
                            Pips(hud.scored.intValue, hud.total.intValue, u, style.accent, style.inkSoft.copy(alpha = 0.35f))
                            Spacer(Modifier.width(u.dp(36f)))
                            TargetBadge(targets[index], tenths / 10f, u, style)
                        }
                        val hint = lv.hint.ifEmpty { if (lv.sorts) "each ring on its own colour" else "" }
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
                val last = !daily && index == playLevels.lastIndex
                val unlocked = hud.unlocked.value
                CompleteCard(
                    u, style, if (daily) "DAILY DONE!" else "ALL RINGS ON!", solved, best, hud.newBest.value,
                    stars = t.stars(solved),
                    goal = goalText(t, t.stars(best)),
                    note = when {
                        unlocked.isNotEmpty() -> "Unlocked: $unlocked!"
                        record != null -> "Streak: ${record.streak} ${if (record.streak == 1) "day" else "days"}"
                        last -> "You've cleared every tank!"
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
                LevelGrid(u, style, levels.map { it.name }, progress, levelTargets, hud.levelIndex.intValue, onPick = ::play) {
                    hud.pickerOpen.value = false
                }
            }
        }
    }
}
