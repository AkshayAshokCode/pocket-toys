package com.akshayashokcode.pockettoys.top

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
import com.akshayashokcode.pockettoys.engine.top.TopArena
import com.akshayashokcode.pockettoys.engine.top.TopArena.Companion.CENTER
import com.akshayashokcode.pockettoys.engine.top.TopArena.Companion.MAX_WRAPS
import com.akshayashokcode.pockettoys.engine.top.TopArena.Companion.SIZE
import com.akshayashokcode.pockettoys.engine.top.TopEvents
import com.akshayashokcode.pockettoys.engine.top.TopLevels
import com.akshayashokcode.pockettoys.platform.HapticKind
import com.akshayashokcode.pockettoys.platform.HapticsOut
import com.akshayashokcode.pockettoys.platform.PlatformServices
import com.akshayashokcode.pockettoys.platform.SensorSample
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.time.TimeSource

/** Sparks from clashes, in a fixed pool so nothing allocates mid-battle. */
private class Sparks {
    val x = FloatArray(N)
    val y = FloatArray(N)
    val vx = FloatArray(N)
    val vy = FloatArray(N)
    val life = FloatArray(N)
    private var next = 0
    private val random = Random(5)

    fun burst(cx: Float, cy: Float, strength: Float) {
        val n = 3 + (strength * 8f).toInt()
        repeat(n) {
            val a = random.nextFloat() * 2f * PI.toFloat()
            val s = 150f + random.nextFloat() * 500f * strength
            x[next] = cx; y[next] = cy
            vx[next] = cos(a) * s; vy[next] = sin(a) * s
            life[next] = 0.25f + random.nextFloat() * 0.2f
            next = (next + 1) % N
        }
    }

    fun update(dt: Float) {
        for (i in 0 until N) {
            if (life[i] <= 0f) continue
            life[i] -= dt
            x[i] += vx[i] * dt; y[i] += vy[i] * dt
            vx[i] *= 1f - 5f * dt; vy[i] *= 1f - 5f * dt
        }
    }

    fun clear() = life.fill(0f)

    companion object { const val N = 64 }
}

/** HUD state plus sound and haptics. */
private class TopHud(
    private val tuning: Tuning,
    private val sound: SoundSink?,
    private val haptics: HapticsOut?,
    private val sparks: Sparks,
) : TopEvents {
    val wraps = mutableIntStateOf(0)
    val battling = mutableStateOf(false)
    val standing = mutableIntStateOf(0)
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
        sound?.play(sfx, v, pitch * (0.95f + random.nextFloat() * 0.1f))
    }

    private fun pulse(kind: HapticKind, ms: Int, strength: Float) {
        if (tuning.haptics) haptics?.pulse(kind, strength.coerceIn(0.05f, 1f), ms)
    }

    /** The whirr of your top on the dish: higher and louder the faster it spins. */
    fun whirr(spin: Float) {
        val s = spin.coerceIn(0f, 1f)
        sound?.setRoll(if (s > 0f) (0.05f + 0.18f * s) * tuning.rollVolume * tuning.sfxVolume else 0f, 500f + 1400f * s)
    }

    override fun wound(wraps: Int) {
        this.wraps.intValue = wraps
        play(Sfx.TILE, 0.45f, 0.8f + 0.12f * wraps, 0.0)
        pulse(HapticKind.SEAT, 10, 0.3f + 0.1f * wraps)
    }

    override fun thrown(power: Float) {
        battling.value = true
        message.value = ""
        play(Sfx.RELEASE, 0.7f, 1f, 0.0)
        pulse(HapticKind.RELEASE, 20, 0.6f + 0.4f * power)
    }

    override fun clash(strength: Float, x: Float, y: Float) {
        sparks.burst(x, y, strength)
        play(Sfx.CLACK, 0.25f + 0.75f * strength, 1.3f + 0.4f * strength, 0.03)
        pulse(HapticKind.CLACK, 10 + (20 * strength).toInt(), strength)
    }

    override fun rim(strength: Float) {
        if (strength < 0.05f) return
        play(Sfx.WALL, 0.2f + 0.6f * strength, 1.2f, 0.05)
    }

    override fun down(i: Int, out: Boolean) {
        if (i == 0) {
            message.value = if (out) "knocked out of the ring" else "your top stopped spinning"
        } else {
            standing.intValue = (standing.intValue - 1).coerceAtLeast(0)
        }
        play(if (out) Sfx.DROP else Sfx.RING_THUD, 0.6f, if (i == 0) 0.8f else 1.1f, 0.0)
        pulse(HapticKind.WALL, 25, 0.7f)
    }

    override fun won(seconds: Float) {
        newBest.value = onSolved(seconds)
        solvedSeconds.floatValue = seconds
        play(Sfx.SOLVED, 0.9f, 1f, 0.0)
        pulse(HapticKind.WIN, 60, 1f)
    }

    override fun lost() {
        failed.value = true
        solvedSeconds.floatValue = 0f
        play(Sfx.BUZZ, 0.5f, 0.9f, 0.0)
    }
}

private class DishLayout {
    var x = 0f
    var y = 0f
    var scale = 1f
    /** Seconds of play, for the wobble. */
    var time = 0f
    var aiming = false
    var aimAngle = -PI.toFloat() / 2f
    var aimPower = 0f
    /** Steering by drag when there are no tilt sensors. */
    var dragSteerX = 0f
    var dragSteerY = 0f
    var hasTilt = false
    var neutralX = 0f
    var neutralY = 0f
    var needNeutral = true
}

/**
 * Spinning tops (lattu / bambaram): circle your finger round your top to wind the string,
 * pull back and let go to throw it into the dish, then tilt the phone to steer it into the
 * rivals. The last top spinning wins.
 */
@Composable
fun SpinningTopGame(
    services: PlatformServices,
    mixer: Mixer?,
    theme: BoardTheme,
    back: BackHandlers,
    /** Back to the game menu; null in a single-game app. */
    onExit: (() -> Unit)? = null,
) {
    val levels = TopLevels.ALL
    val tuning = remember { Tuning().also { TuningStore.load(services.store, it) } }
    val progress = remember { Progress(services.store, levels.size, services.unlockAll, prefix = "top.") }
    val sparks = remember { Sparks() }
    val hud = remember {
        TopHud(tuning, mixer, services.haptics, sparks).also { h ->
            h.levelIndex.intValue = services.startLevel.takeIf { it in levels.indices } ?: progress.current
            h.onSolved = { s -> progress.solved(h.levelIndex.intValue, s) }
        }
    }
    val arena = remember { TopArena(hud, levels[hud.levelIndex.intValue]) }
    val layout = remember { DishLayout() }
    val tick = remember { mutableLongStateOf(0L) }
    val sample = remember { SensorSample() }

    fun play(index: Int) {
        hud.solvedSeconds.floatValue = -1f
        hud.failed.value = false
        hud.pickerOpen.value = false
        hud.message.value = ""
        hud.levelIndex.intValue = index
        progress.current = index
        if (arena.level === levels[index]) arena.restart() else arena.load(levels[index])
        hud.wraps.intValue = 0
        hud.battling.value = false
        hud.standing.intValue = levels[index].rivals.size
        sparks.clear()
        layout.aiming = false
        layout.dragSteerX = 0f
        layout.dragSteerY = 0f
    }

    DisposableEffect(Unit) {
        hud.standing.intValue = arena.level.rivals.size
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
            layout.time += dt
            val source = if (services.touchTilt) null else services.tilt
            layout.hasTilt = source != null && source.read(sample)
            if (arena.phase == TopArena.Phase.BATTLE) {
                if (layout.hasTilt) {
                    if (layout.needNeutral) {
                        layout.neutralX = sample.gx; layout.neutralY = sample.gy
                        layout.needNeutral = false
                    }
                    // About 20° of tilt is full steer.
                    arena.steer((sample.gx - layout.neutralX) / TILT_FULL, (sample.gy - layout.neutralY) / TILT_FULL)
                } else {
                    arena.steer(layout.dragSteerX, layout.dragSteerY)
                }
            } else {
                layout.needNeutral = true
            }
            arena.advance(dt)
            sparks.update(dt)
            hud.whirr(if (arena.phase == TopArena.Phase.BATTLE && arena.alive[0]) arena.spin[0] else 0f)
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
                    val p0 = down.position
                    if (arena.phase == TopArena.Phase.BATTLE) {
                        // No sensors: steer by dragging from where the finger went down.
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull() ?: break
                            layout.dragSteerX = ((c.position.x - p0.x) / layout.scale / DRAG_FULL).coerceIn(-1f, 1f)
                            layout.dragSteerY = ((c.position.y - p0.y) / layout.scale / DRAG_FULL).coerceIn(-1f, 1f)
                            c.consume()
                            if (!c.pressed) break
                        }
                        layout.dragSteerX = 0f
                        layout.dragSteerY = 0f
                        return@awaitEachGesture
                    }
                    if (arena.phase != TopArena.Phase.WIND) return@awaitEachGesture
                    // Winding: angle swept round your top. Throwing: a straight pull back.
                    val tx = layout.x + arena.x[0] * layout.scale
                    val ty = layout.y + arena.y[0] * layout.scale
                    var lastA = atan2(p0.y - ty, p0.x - tx)
                    // A straight drag is a throw; once the path curves it's winding for good.
                    var winding = false
                    var pending = 0f
                    var path = 0f
                    var lx = p0.x
                    var ly = p0.y
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull() ?: break
                        val px = c.position.x
                        val py = c.position.y
                        path += sqrt((px - lx) * (px - lx) + (py - ly) * (py - ly)) / layout.scale
                        lx = px; ly = py
                        val r = sqrt((px - tx) * (px - tx) + (py - ty) * (py - ty)) / layout.scale
                        if (r > WIND_MIN_R) {
                            val a = atan2(py - ty, px - tx)
                            var d = a - lastA
                            if (d > PI) d -= 2f * PI.toFloat()
                            if (d < -PI) d += 2f * PI.toFloat()
                            if (winding) arena.wind(d) else pending += abs(d)
                            lastA = a
                        } else {
                            lastA = atan2(py - ty, px - tx)
                        }
                        val disp = sqrt((px - p0.x) * (px - p0.x) + (py - p0.y) * (py - p0.y)) / layout.scale
                        if (!winding && path > 60f && disp < 0.8f * path) {
                            winding = true
                            arena.wind(pending)
                        }
                        val dx = (p0.x - px) / layout.scale
                        val dy = (p0.y - py) / layout.scale
                        val len = sqrt(dx * dx + dy * dy)
                        layout.aiming = arena.wraps > 0 && !winding && len > 40f
                        if (layout.aiming) {
                            // Always into the dish: the upper half of the circle.
                            val raw = atan2(dy, dx)
                            layout.aimAngle = when {
                                raw <= -0.25f && raw >= -PI.toFloat() + 0.25f -> raw
                                raw > -0.25f && raw < PI.toFloat() / 2f -> -0.25f
                                else -> -PI.toFloat() + 0.25f
                            }
                            layout.aimPower = (len / PULL_FULL).coerceIn(0f, 1f)
                        }
                        c.consume()
                        if (!c.pressed) break
                    }
                    if (layout.aiming && layout.aimPower > 0.15f) arena.throwTop(layout.aimAngle, layout.aimPower)
                    layout.aiming = false
                }
            },
        ) {
            tick.longValue
            val top = topInset + 330f * unit
            val avail = size.height - top - bottomInset - 220f * unit
            val scale = min(size.width * 0.98f / SIZE, avail / SIZE)
            layout.scale = scale
            layout.x = (size.width - SIZE * scale) / 2f
            layout.y = top + (avail - SIZE * scale) * 0.35f
            drawDish(arena, layout, sparks)
            drawControls(arena, layout, unit, size.height - bottomInset - 200f * unit)
        }

        val index = hud.levelIndex.intValue
        val level = levels[index]
        val status = if (!hud.battling.value) {
            "String ${hud.wraps.intValue}/$MAX_WRAPS · Rivals ${level.rivals.size}"
        } else {
            "Rivals spinning ${hud.standing.intValue}/${level.rivals.size}"
        }
        GameTopBar(
            u, theme, "${index + 1} · ${level.name.uppercase()}", status,
            hud.message.value.ifEmpty { level.hint },
            onExit = onExit, onRestart = { play(hud.levelIndex.intValue) }, onLevels = { hud.pickerOpen.value = true },
            statusColor = theme.text,
            badge = if (level.walls) "" else "no rim",
            badgeColor = Color(0xFFFF8A3D),
        )

        val solved = hud.solvedSeconds.floatValue
        if (solved >= 0f && !hud.pickerOpen.value) {
            EndCard(
                u, theme, progress, index, levels.size, solved, hud.newBest.value,
                headline = if (hud.failed.value) "KNOCKED DOWN" else "LAST ONE SPINNING!",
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

private fun DrawScope.drawDish(a: TopArena, l: DishLayout, sparks: Sparks) {
    val level = a.level
    val c = Offset(CENTER, CENTER)
    val r = level.radius
    withTransform({
        translate(l.x, l.y)
        scale(l.scale, l.scale, pivot = Offset.Zero)
    }) {
        if (level.walls) {
            // A tin basin: shiny rim, dull floor.
            drawCircle(Color(0x55000000), r + 34f, c + Offset(10f, 16f))
            drawCircle(Brush.sweepGradient(listOf(Color(0xFFB9C0C6), Color(0xFF7D868E), Color(0xFFD5DADF), Color(0xFF8C949B), Color(0xFFB9C0C6)), c), r + 30f, c)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFA8AFB5), Color(0xFF8D959C), Color(0xFF6F777E)), c, r), r, c)
            for (k in 1..3) drawCircle(Color(0x22FFFFFF), r * k / 4f, c, style = Stroke(3f))
            drawCircle(Color(0x66FFFFFF), r + 15f, c, style = Stroke(4f))
        } else {
            // A chalk circle on packed earth: knock them over the line.
            drawCircle(Brush.radialGradient(listOf(Color(0xFFC59D70), Color(0xFFA57D52), Color(0x00A57D52)), c, r * 1.25f), r * 1.25f, c)
            for (i in GRIT.indices step 3) {
                val gx = GRIT[i] * r * 1.15f
                val gy = GRIT[i + 1] * r * 1.15f
                drawCircle(if (i % 2 == 0) Color(0x30FFF1DC) else Color(0x30402A16), GRIT[i + 2], c + Offset(gx, gy))
            }
            drawCircle(Color(0xDDF6F1E6), r, c, style = Stroke(8f))
            drawCircle(Color(0x44F6F1E6), r + 5f, c + Offset(2f, -2f), style = Stroke(3f))
        }
        for (p in level.posts) {
            drawCircle(Color(0x55000000), p.r, Offset(p.x + 6f, p.y + 10f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFB0784A), Color(0xFF6E4425)), Offset(p.x - p.r * 0.3f, p.y - p.r * 0.3f), p.r * 1.4f), p.r, Offset(p.x, p.y))
            drawCircle(Color(0x33FFFFFF), p.r * 0.55f, Offset(p.x, p.y), style = Stroke(3f))
        }

        // Fallen tops first, so the spinning ones ride over them.
        for (i in 0 until a.count) if (!a.alive[i]) drawFallen(a, i)
        for (i in 0 until a.count) if (a.alive[i]) drawTop(a, i, l.time, i == 0 && a.phase == TopArena.Phase.WIND)

        if (a.phase == TopArena.Phase.WIND) drawWinding(a, l)

        for (i in 0 until Sparks.N) {
            val life = sparks.life[i]
            if (life <= 0f) continue
            val t = (life / 0.4f).coerceIn(0f, 1f)
            drawLine(
                Color(0xFFFFE08A).copy(alpha = t), Offset(sparks.x[i], sparks.y[i]),
                Offset(sparks.x[i] - sparks.vx[i] * 0.03f, sparks.y[i] - sparks.vy[i] * 0.03f), strokeWidth = 5f, cap = StrokeCap.Round,
            )
        }
    }
}

/** A top seen from above: painted bands that turn with the spin, a crown knob, and a spin ring. */
private fun DrawScope.drawTop(a: TopArena, i: Int, time: Float, waiting: Boolean) {
    val r = a.radius[i]
    val s = a.spin[i].coerceIn(0f, 1f)
    // Precession: a slowing top wobbles in wider, slower circles.
    val wob = if (waiting) 0f else (1f - s) * 7f
    val wa = time * (4f + 10f * s) + i
    val c = Offset(a.x[i] + cos(wa) * wob, a.y[i] + sin(wa) * wob)
    val colors = TOP_COLORS[i % TOP_COLORS.size]
    drawCircle(Color(0x55000000), r, c + Offset(r * 0.25f, r * 0.4f))
    drawCircle(Brush.radialGradient(listOf(colors[0], colors[1]), c - Offset(r * 0.3f, r * 0.3f), r * 1.3f), r, c)
    rotate(a.angle[i] * 57.2958f, c) {
        // Painted stripes; blurred to rings when spinning fast.
        val blur = (s * 1.4f).coerceAtMost(1f)
        for (k in 0 until 6) {
            val ang = k * PI.toFloat() / 3f
            val o = Offset(cos(ang), sin(ang))
            drawLine(colors[2].copy(alpha = 0.9f - 0.6f * blur), c + o * (r * 0.35f), c + o * (r * 0.92f), strokeWidth = r * 0.16f, cap = StrokeCap.Round)
        }
    }
    drawCircle(colors[2].copy(alpha = 0.25f + 0.35f * s), r * 0.65f, c, style = Stroke(r * 0.12f))
    drawCircle(Color(0xFFEFE6D2), r * 0.25f, c)
    drawCircle(Color(0xFF8A6A45), r * 0.12f, c)
    drawCircle(Color.White.copy(alpha = 0.35f), r * 0.2f, c - Offset(r * 0.42f, r * 0.42f))
    if (!waiting || i != 0) {
        // Spin left, as a ring round the top.
        val rr = r + 9f
        drawArc(Color(0x33000000), -90f, 360f, false, c - Offset(rr, rr), Size(2 * rr, 2 * rr), style = Stroke(5f))
        drawArc(if (i == 0) Color.White else colors[2], -90f, 360f * s, false, c - Offset(rr, rr), Size(2 * rr, 2 * rr), style = Stroke(5f, cap = StrokeCap.Round))
    }
}

/** A toppled top lies on its side and fades; one off the edge shrinks away. */
private fun DrawScope.drawFallen(a: TopArena, i: Int) {
    val t = (a.downTime[i] / 1.6f).coerceIn(0f, 1f)
    if (t >= 1f) return
    val alpha = 1f - t
    val r = a.radius[i]
    val c = Offset(a.x[i], a.y[i])
    val colors = TOP_COLORS[i % TOP_COLORS.size]
    if (a.out[i]) {
        val k = 1f - 0.6f * t
        drawCircle(colors[1].copy(alpha = alpha), r * k, c)
        drawCircle(colors[2].copy(alpha = alpha), r * k * 0.6f, c, style = Stroke(r * 0.12f))
    } else {
        rotate(a.angle[i] * 57.2958f % 360f, c) {
            drawOval(Color(0x44000000).copy(alpha = 0.27f * alpha), c - Offset(r * 1.1f, r * 0.45f) + Offset(6f, 8f), Size(r * 2.2f, r * 0.9f))
            drawOval(colors[1].copy(alpha = alpha), c - Offset(r * 1.1f, r * 0.45f), Size(r * 2.2f, r * 0.9f))
            drawOval(colors[2].copy(alpha = alpha), c - Offset(r * 0.2f, r * 0.45f), Size(r * 0.25f, r * 0.9f))
            drawLine(Color(0xFF6B6B6B).copy(alpha = alpha), c + Offset(r * 1.05f, 0f), c + Offset(r * 1.4f, 0f), strokeWidth = 5f, cap = StrokeCap.Round)
        }
    }
}

/** String wound round your top, and the throw line while pulling back. */
private fun DrawScope.drawWinding(a: TopArena, l: DishLayout) {
    val c = Offset(a.x[0], a.y[0])
    val r = a.radius[0]
    val string = Color(0xFFF3E9D2)
    for (k in 0 until a.wraps) {
        val rr = r + 16f + k * 9f
        drawCircle(string, rr, c, style = Stroke(4f))
    }
    if (a.wraps < MAX_WRAPS) {
        val rr = r + 16f + a.wraps * 9f
        drawArc(string, -90f, 360f * a.windProgress, false, c - Offset(rr, rr), Size(2 * rr, 2 * rr), style = Stroke(4f, cap = StrokeCap.Round))
        // A faint guide circle: trace this.
        drawCircle(Color(0x44FFFFFF), WIND_MIN_R + 40f, c, style = Stroke(3f))
    }
    if (l.aiming) {
        val dx = cos(l.aimAngle)
        val dy = sin(l.aimAngle)
        var t = r + 14f
        val reach = 120f + 600f * l.aimPower
        while (t < reach) {
            drawCircle(Color(0xCCF6F1E6), 5f, Offset(c.x + dx * t, c.y + dy * t))
            t += 26f
        }
        val rr = r + 16f + MAX_WRAPS * 9f + 10f
        drawArc(
            if (l.aimPower > 0.85f) Color(0xFFE5484D) else Color(0xFFF6F1E6), -90f, 360f * l.aimPower, false,
            c - Offset(rr, rr), Size(2 * rr, 2 * rr), style = Stroke(8f, cap = StrokeCap.Round),
        )
    }
}

/** What to do now, under the dish. */
private fun DrawScope.drawControls(a: TopArena, l: DishLayout, unit: Float, y: Float) {
    // Steering hint: a little dial showing where you're pushing.
    if (a.phase != TopArena.Phase.BATTLE || !a.alive[0]) return
    val cx = size.width / 2f
    val cy = y + 90f * unit
    val rr = 70f * unit
    drawCircle(Color(0x22FFFFFF), rr, Offset(cx, cy))
    drawCircle(Color(0x44FFFFFF), rr, Offset(cx, cy), style = Stroke(3f * unit))
    val sx = a.x[0] - CENTER
    val sy = a.y[0] - CENTER
    val d = sqrt(sx * sx + sy * sy).coerceAtLeast(1f)
    val k = (d / a.level.radius).coerceAtMost(1f)
    drawCircle(Color.White, 14f * unit, Offset(cx + sx / d * k * rr, cy + sy / d * k * rr))
}

private const val WIND_MIN_R = 70f
private const val PULL_FULL = 380f
private const val DRAG_FULL = 180f
/** m/s² of sideways gravity for full steer: about 20° of tilt. */
private const val TILT_FULL = 3.4f
private val BACKDROP = Color(0xFF2B2420)

/** Body light, body dark, paint, per top. Yours first. */
private val TOP_COLORS = listOf(
    listOf(Color(0xFFF6C453), Color(0xFFC98A1E), Color(0xFFD7263D)),
    listOf(Color(0xFF7FB6E0), Color(0xFF2E6B9E), Color(0xFFF3F0E8)),
    listOf(Color(0xFF8FD18B), Color(0xFF2F8F47), Color(0xFFF2C14E)),
    listOf(Color(0xFFE08A8A), Color(0xFFA3302F), Color(0xFF1E1E1E)),
    listOf(Color(0xFFC7A5E8), Color(0xFF6A3FA0), Color(0xFFF6F1E6)),
)

/** Grit on the ground, unit-circle offsets and radii, fixed so it doesn't shimmer. */
private val GRIT = FloatArray(3 * 160).also { g ->
    val rnd = Random(11)
    var i = 0
    while (i < 160) {
        val x = rnd.nextFloat() * 2f - 1f
        val y = rnd.nextFloat() * 2f - 1f
        if (x * x + y * y > 1f) continue
        g[3 * i] = x; g[3 * i + 1] = y; g[3 * i + 2] = 1.5f + rnd.nextFloat() * 3.5f
        i++
    }
}
