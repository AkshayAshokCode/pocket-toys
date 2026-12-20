package com.akshayashokcode.pockettoys.marbles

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
import androidx.compose.ui.graphics.drawscope.clipRect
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
import com.akshayashokcode.pockettoys.engine.marbles.Goal
import com.akshayashokcode.pockettoys.engine.marbles.MarbleEvents
import com.akshayashokcode.pockettoys.engine.marbles.MarbleField
import com.akshayashokcode.pockettoys.engine.marbles.MarbleField.Companion.HEIGHT
import com.akshayashokcode.pockettoys.engine.marbles.MarbleField.Companion.LINE_MAX
import com.akshayashokcode.pockettoys.engine.marbles.MarbleField.Companion.LINE_MIN
import com.akshayashokcode.pockettoys.engine.marbles.MarbleField.Companion.PIT_R
import com.akshayashokcode.pockettoys.engine.marbles.MarbleField.Companion.START_Y
import com.akshayashokcode.pockettoys.engine.marbles.MarbleField.Companion.WIDTH
import com.akshayashokcode.pockettoys.engine.marbles.MarbleLevels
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
private class MarbleHud(
    private val tuning: Tuning,
    private val sound: SoundSink?,
    private val haptics: HapticsOut?,
) : MarbleEvents {
    val taken = mutableIntStateOf(0)
    val target = mutableIntStateOf(0)
    val shotsLeft = mutableIntStateOf(0)
    val goldTaken = mutableStateOf(false)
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

    fun play(sfx: Sfx, volume: Float, pitch: Float = 1f, gap: Double = 0.025) {
        val v = volume.coerceIn(0f, 1f) * tuning.sfxVolume
        if (v <= 0.01f) return
        val t = now()
        if (t - lastSound[sfx.ordinal] < gap) return
        lastSound[sfx.ordinal] = t
        sound?.play(sfx, v, pitch * (0.94f + random.nextFloat() * 0.12f))
    }

    private fun pulse(kind: HapticKind, ms: Int, strength: Float) {
        if (tuning.haptics) haptics?.pulse(kind, strength.coerceIn(0.05f, 1f), ms)
    }

    fun roll(level: Float) {
        sound?.setRoll((level * 0.25f).coerceAtMost(0.3f) * tuning.rollVolume * tuning.sfxVolume, 380f + 500f * level.coerceAtMost(1f))
    }

    override fun shot(power: Float) {
        message.value = ""
        play(Sfx.GLASS, 0.3f + 0.3f * power, 0.7f, 0.0)
        pulse(HapticKind.WALL, 10 + (16 * power).toInt(), 0.4f + 0.5f * power)
    }

    override fun clink(strength: Float) {
        if (strength < 0.02f) return
        play(Sfx.GLASS, 0.15f + 0.85f * strength, 0.9f + 0.25f * strength, 0.015)
        if (strength > 0.2f) pulse(HapticKind.WALL, 8 + (12 * strength).toInt(), strength)
    }

    override fun bump(strength: Float) {
        if (strength < 0.05f) return
        play(Sfx.WALL, 0.15f + 0.5f * strength, 1.3f, 0.05)
    }

    override fun rattle() {
        play(Sfx.RING_TICK, 0.35f, 1.4f, 0.12)
    }

    override fun taken(gold: Boolean) {
        play(Sfx.NOTE, 0.6f, if (gold) 2f else 1.5f, 0.05)
        pulse(HapticKind.SEAT, if (gold) 40 else 18, if (gold) 1f else 0.6f)
    }

    override fun foul() {
        message.value = "your marble fell in: one shot lost"
        play(Sfx.BUZZ, 0.5f, 1f, 0.0)
    }

    override fun status(taken: Int, of: Int, shotsLeft: Int, goldTaken: Boolean) {
        this.taken.intValue = taken
        this.target.intValue = of
        this.shotsLeft.intValue = shotsLeft
        this.goldTaken.value = goldTaken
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

private class FieldLayout {
    var x = 0f
    var y = 0f
    var scale = 1f
    var aiming = false
    var aimAngle = -PI.toFloat() / 2f
    var aimPower = 0f
}

/**
 * Playground marbles: drag your big shooter along the line, pull back anywhere to aim,
 * let go to shoot. Knock marbles out of the ring, or into the pit.
 */
@Composable
fun MarblesGame(
    services: PlatformServices,
    mixer: Mixer?,
    theme: BoardTheme,
    back: BackHandlers,
    /** Back to the game menu; null in a single-game app. */
    onExit: (() -> Unit)? = null,
) {
    val levels = MarbleLevels.ALL
    val tuning = remember { Tuning().also { TuningStore.load(services.store, it) } }
    val progress = remember { Progress(services.store, levels.size, services.unlockAll, prefix = "marbles.") }
    val hud = remember {
        MarbleHud(tuning, mixer, services.haptics).also { h ->
            h.levelIndex.intValue = services.startLevel.takeIf { it in levels.indices } ?: progress.current
            h.onSolved = { s -> progress.solved(h.levelIndex.intValue, s) }
        }
    }
    val field = remember { MarbleField(hud, levels[hud.levelIndex.intValue]) }
    val layout = remember { FieldLayout() }
    val tick = remember { mutableLongStateOf(0L) }

    fun play(index: Int) {
        hud.solvedSeconds.floatValue = -1f
        hud.failed.value = false
        hud.pickerOpen.value = false
        hud.message.value = ""
        hud.levelIndex.intValue = index
        progress.current = index
        if (field.level === levels[index]) field.restart() else field.load(levels[index])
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
        var last = 0L
        while (true) withFrameNanos { now ->
            val dt = if (last == 0L) 0f else min((now - last) / 1e9f, 0.1f)
            last = now
            field.advance(dt)
            // Glass rolling on dirt: a soft rumble with the total speed.
            var sp = 0f
            for (i in 0 until field.count) if (field.inPlay[i]) sp += sqrt(field.vx[i] * field.vx[i] + field.vy[i] * field.vy[i])
            hud.roll(sp / 1500f)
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
                    if (field.phase != MarbleField.Phase.AIM) return@awaitEachGesture
                    val p0 = down.position
                    val bx = (p0.x - layout.x) / layout.scale
                    val by = (p0.y - layout.y) / layout.scale
                    val dx0 = bx - field.x[0]
                    val dy0 = by - field.y[0]
                    if (field.onLine && dx0 * dx0 + dy0 * dy0 < GRAB * GRAB) {
                        // Slide the shooter along the line.
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull() ?: break
                            field.placeShooter((c.position.x - layout.x) / layout.scale)
                            c.consume()
                            if (!c.pressed) break
                        }
                        return@awaitEachGesture
                    }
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
                    if (layout.aimPower > 0.04f) field.shoot(layout.aimAngle, layout.aimPower)
                }
            },
        ) {
            tick.longValue
            val top = topInset + 330f * unit
            val avail = size.height - top - bottomInset - 24f * unit
            val scale = min(size.width * 0.96f / WIDTH, avail / HEIGHT)
            layout.scale = scale
            layout.x = (size.width - WIDTH * scale) / 2f
            layout.y = top + (avail - HEIGHT * scale) * 0.3f
            drawField(field, layout)
        }

        val index = hud.levelIndex.intValue
        val level = levels[index]
        val verb = if (level.goal == Goal.RING) "Out" else "In the pit"
        GameTopBar(
            u, theme, "${index + 1} · ${level.name.uppercase()}",
            "$verb ${hud.taken.intValue}/${hud.target.intValue} · Shots ${hud.shotsLeft.intValue}",
            hud.message.value.ifEmpty { level.hint },
            onExit = onExit, onRestart = { play(hud.levelIndex.intValue) }, onLevels = { hud.pickerOpen.value = true },
            statusColor = if (hud.shotsLeft.intValue <= 1) Color(0xFFFF8A3D) else theme.text,
            badge = if (level.goldNeeded) (if (hud.goldTaken.value) "gold ✓" else "gold") else "",
            badgeColor = Color(0xFFF2C14E),
        )

        val solved = hud.solvedSeconds.floatValue
        if (solved >= 0f && !hud.pickerOpen.value) {
            EndCard(
                u, theme, progress, index, levels.size, solved, hud.newBest.value,
                headline = if (hud.failed.value) "OUT OF SHOTS" else "ALL YOURS!",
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

private fun DrawScope.drawField(f: MarbleField, l: FieldLayout) {
    val level = f.level
    withTransform({
        translate(l.x, l.y)
        scale(l.scale, l.scale, pivot = Offset.Zero)
    }) {
        // Packed dirt, darker at the edges, speckled with grit.
        drawRoundRect(
            Brush.radialGradient(listOf(Color(0xFFC4976A), Color(0xFFAF8257), Color(0xFF8E6542)), Offset(WIDTH / 2f, HEIGHT * 0.45f), HEIGHT * 0.75f),
            Offset.Zero, Size(WIDTH, HEIGHT), CornerRadius(36f),
        )
        clipRect(0f, 0f, WIDTH, HEIGHT) {
            for (i in GRIT.indices step 3) {
                drawCircle(if (i % 2 == 0) Color(0x30FFF1DC) else Color(0x30402A16), GRIT[i + 2], Offset(GRIT[i], GRIT[i + 1]))
            }
            // Grass along the edges.
            for (k in 0 until 40) {
                val gx = (k * 97f) % WIDTH
                val gy = if (k % 2 == 0) 6f else HEIGHT - 6f
                val up = if (k % 2 == 0) 1f else -1f
                for (b in -1..1) drawLine(Color(0xFF5E8C3A), Offset(gx + b * 7f, gy), Offset(gx + b * 12f, gy + up * (22f + 8f * (k % 3))), strokeWidth = 4f, cap = StrokeCap.Round)
            }
            for (s in level.sand) {
                drawCircle(Brush.radialGradient(listOf(Color(0xFFEAD3A2), Color(0xFFE0C48D), Color(0x00E0C48D)), Offset(s.x, s.y), s.r * 1.15f), s.r * 1.15f, Offset(s.x, s.y))
                for (k in 0 until 14) {
                    val a = k * 2.4f
                    val rr = s.r * (0.2f + 0.7f * ((k * 37) % 10) / 10f)
                    drawCircle(Color(0x40A88050), 2.5f, Offset(s.x + cos(a) * rr, s.y + sin(a) * rr))
                }
            }
        }
        // Chalk: the ring, or the pit, and the start line.
        val chalk = Color(0xDDF6F1E6)
        if (level.goal == Goal.RING) {
            drawCircle(chalk, level.ringR, Offset(level.ringX, level.ringY), style = Stroke(7f))
            drawCircle(Color(0x55F6F1E6), level.ringR + 4f, Offset(level.ringX + 2f, level.ringY - 1f), style = Stroke(3f))
        } else {
            val pc = Offset(level.pitX, level.pitY)
            drawCircle(Color(0xFF7A5434), PIT_R + 10f, pc)
            drawCircle(Brush.radialGradient(listOf(Color(0xFF1C120A), Color(0xFF3A2614)), pc, PIT_R), PIT_R, pc)
            drawCircle(Color(0x33FFFFFF), PIT_R + 10f, pc, style = Stroke(2f))
        }
        drawLine(chalk, Offset(LINE_MIN - 20f, START_Y + 34f), Offset(LINE_MAX + 20f, START_Y + 34f), strokeWidth = 6f, cap = StrokeCap.Round)

        for (s in level.stones) {
            drawCircle(Color(0x44000000), s.r, Offset(s.x + 5f, s.y + 8f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFA9A49C), Color(0xFF77726B)), Offset(s.x - s.r * 0.3f, s.y - s.r * 0.3f), s.r * 1.3f), s.r, Offset(s.x, s.y))
        }

        // Taken marbles leaving: down the pit, or fading where they rolled out.
        for (i in 1 until f.count) {
            if (f.inPlay[i] || f.takenTime[i] >= 0.4f) continue
            val t = f.takenTime[i] / 0.4f
            val r = f.radius(i) * (if (f.pitted[i]) 1f - 0.7f * t else 1f)
            drawMarble(Offset(f.x[i], f.y[i]), r, f.spin[i], colorOf(i, f.gold[i]), 1f - t)
        }
        for (i in 1 until f.count) if (f.inPlay[i]) drawMarble(Offset(f.x[i], f.y[i]), f.radius(i), f.spin[i], colorOf(i, f.gold[i]), 1f)

        if (f.inPlay[0]) {
            val s = Offset(f.x[0], f.y[0])
            if (l.aiming && f.phase == MarbleField.Phase.AIM) drawAim(f, s, l.aimAngle, l.aimPower)
            if (f.onLine && f.phase == MarbleField.Phase.AIM && !l.aiming) {
                // Little arrows: this one slides.
                for (side in listOf(-1f, 1f)) {
                    val tip = s + Offset(side * 58f, 0f)
                    drawLine(Color(0xAAF6F1E6), tip, tip + Offset(-side * 14f, -10f), strokeWidth = 5f, cap = StrokeCap.Round)
                    drawLine(Color(0xAAF6F1E6), tip, tip + Offset(-side * 14f, 10f), strokeWidth = 5f, cap = StrokeCap.Round)
                }
            }
            drawMarble(s, f.radius(0), f.spin[0], SHOOTER, 1f)
        } else if (f.takenTime[0] < 0.4f) {
            drawMarble(Offset(f.x[0], f.y[0]), f.radius(0) * (1f - 0.7f * f.takenTime[0] / 0.4f), f.spin[0], SHOOTER, 1f - f.takenTime[0] / 0.4f)
        }
    }
}

private fun colorOf(i: Int, gold: Boolean) = if (gold) GOLD else PALETTE[i % PALETTE.size]

/** A glass marble: a tinted body, a twisted swirl that turns as it rolls, and a window glint. */
private fun DrawScope.drawMarble(c: Offset, r: Float, spin: Float, tint: Color, alpha: Float) {
    if (alpha <= 0f) return
    drawCircle(Color.Black.copy(alpha = 0.28f * alpha), r * 0.95f, c + Offset(r * 0.25f, r * 0.4f))
    drawCircle(
        Brush.radialGradient(listOf(tint.copy(alpha = 0.55f), tint.copy(alpha = 0.85f), tint), c + Offset(-r * 0.2f, -r * 0.2f), r * 1.2f),
        r, c, alpha = alpha,
    )
    // The swirl: two petals, foreshortened as they turn.
    val a = spin
    val ca = cos(a)
    val sa = sin(a)
    for (k in 0..1) {
        val sgn = if (k == 0) 1f else -1f
        val px = c.x + sgn * ca * r * 0.35f
        val py = c.y + sgn * sa * r * 0.18f
        drawOval(
            Color.White.copy(alpha = 0.55f * alpha * (0.5f + 0.5f * kotlin.math.abs(ca))),
            Offset(px - r * 0.28f, py - r * 0.12f), Size(r * 0.56f, r * 0.24f),
        )
    }
    drawCircle(Color.White.copy(alpha = 0.85f * alpha), r * 0.2f, c + Offset(-r * 0.38f, -r * 0.42f))
    drawCircle(Color.White.copy(alpha = 0.3f * alpha), r * 0.42f, c + Offset(r * 0.25f, r * 0.3f), style = Stroke(r * 0.08f))
}

private fun DrawScope.drawAim(f: MarbleField, s: Offset, angle: Float, power: Float) {
    val dx = cos(angle)
    val dy = sin(angle)
    var reach = 1600f
    for (i in 1 until f.count) {
        if (!f.inPlay[i]) continue
        val ox = f.x[i] - s.x
        val oy = f.y[i] - s.y
        val along = ox * dx + oy * dy
        if (along <= 0f) continue
        val side2 = ox * ox + oy * oy - along * along
        val r = f.radius(0) + f.radius(i)
        if (side2 < r * r) reach = min(reach, along - sqrt(r * r - side2))
    }
    for (st in f.level.stones) {
        val ox = st.x - s.x
        val oy = st.y - s.y
        val along = ox * dx + oy * dy
        if (along <= 0f) continue
        val side2 = ox * ox + oy * oy - along * along
        val r = f.radius(0) + st.r
        if (side2 < r * r) reach = min(reach, along - sqrt(r * r - side2))
    }
    // Show only as far as this power would roughly carry, so soft shots look short.
    reach = min(reach, 120f + 900f * power)
    var t = f.radius(0) + 10f
    while (t < reach) {
        drawCircle(Color(0xCCF6F1E6), 4.5f, Offset(s.x + dx * t, s.y + dy * t))
        t += 24f
    }
    drawCircle(Color(0x99F6F1E6), f.radius(0), Offset(s.x + dx * reach, s.y + dy * reach), style = Stroke(3f))
    val rr = f.radius(0) + 12f
    drawArc(
        if (power > 0.85f) Color(0xFFE5484D) else Color(0xFFF6F1E6), -90f, 360f * power, false,
        s - Offset(rr, rr), Size(2 * rr, 2 * rr), style = Stroke(7f, cap = StrokeCap.Round),
    )
}

private const val GRAB = 90f
private const val PULL_FULL = 420f
private val BACKDROP = Color(0xFF2A2118)
private val SHOOTER = Color(0xFF5FA8D3)
private val GOLD = Color(0xFFE8B730)
private val PALETTE = listOf(
    Color(0xFFE4572E), Color(0xFF29A36A), Color(0xFF7B5EA7), Color(0xFFF3A712), Color(0xFF2E86AB), Color(0xFFD7263D),
)

/** Grit on the ground: x, y, radius triples, fixed so the ground doesn't shimmer. */
private val GRIT = FloatArray(3 * 260).also { a ->
    val r = Random(9)
    for (i in 0 until 260) {
        a[3 * i] = r.nextFloat() * WIDTH
        a[3 * i + 1] = r.nextFloat() * HEIGHT
        a[3 * i + 2] = 1.5f + r.nextFloat() * 3.5f
    }
}
