package com.akshayashokcode.pockettoys.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.akshayashokcode.pockettoys.Progress
import com.akshayashokcode.pockettoys.Units
import com.akshayashokcode.pockettoys.seconds
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ── Basics ────────────────────────────────────────────────────────────────────

/** Text in the app's voice: rounded weight, centred. [shadow] lifts it off a busy backdrop. */
@Composable
fun Label(
    text: String,
    size: TextUnit,
    color: Color,
    weight: FontWeight = FontWeight.Bold,
    shadow: Color? = null,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Center,
) {
    BasicText(
        text,
        modifier,
        style = TextStyle(
            color = color, fontSize = size, fontWeight = weight, textAlign = align,
            shadow = shadow?.let { Shadow(it, Offset(0f, size.value * 0.12f), size.value * 0.1f) },
        ),
    )
}

/** Shrinks a little while pressed, like a toy button. */
fun Modifier.pressable(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessHigh))
    graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(source, indication = null, enabled = enabled, onClick = onClick)
}

/** A round icon button. */
@Composable
fun IconChip(glyph: Glyph, size: Dp, style: AppStyle, tint: Color = style.onChip, background: Color = style.chip, onClick: () -> Unit) {
    Box(Modifier.size(size).pressable(onClick = onClick).background(background, CircleShape)) {
        Canvas(Modifier.fillMaxSize()) { drawGlyph(glyph, tint) }
    }
}

/** A big pill button: primary ones in the accent colour. An optional [caption] sits under the label. */
@Composable
fun PillButton(
    label: String,
    u: Units,
    style: AppStyle,
    primary: Boolean = true,
    width: Float = 700f,
    height: Float = 150f,
    caption: String = "",
    onClick: () -> Unit,
) {
    val bg = if (primary) style.accent else style.chip
    val fg = if (primary) style.onAccent else style.onChip
    Box(
        Modifier.size(u.dp(width), u.dp(height)).pressable(onClick = onClick)
            .background(Color(0x33000000), RoundedCornerShape(u.dp(height / 2f)))
            .padding(bottom = u.dp(8f))
            .background(bg, RoundedCornerShape(u.dp(height / 2f))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(label, u.sp(height * 0.34f), fg, FontWeight.Black)
            if (caption.isNotEmpty()) Label(caption, u.sp(height * 0.18f), fg.copy(alpha = 0.8f), FontWeight.SemiBold)
        }
    }
}

// ── In-game bar ──────────────────────────────────────────────────────────────

/**
 * The top of every game screen: home on the left, the level in the middle, restart and
 * the level list on the right. The game puts its own status (time, rings) below.
 */
@Composable
fun PlayBar(
    u: Units,
    style: AppStyle,
    number: Int,
    name: String,
    onHome: (() -> Unit)?,
    onRestart: () -> Unit,
    onLevels: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = u.dp(36f), vertical = u.dp(12f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onHome != null) IconChip(Glyph.HOME, u.dp(120f), style, onClick = onHome) else Spacer(Modifier.width(u.dp(120f)))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Label("LEVEL $number", u.sp(30f), style.inkSoft, FontWeight.Black)
            Label(name, u.sp(46f), style.ink, FontWeight.ExtraBold)
        }
        IconChip(Glyph.RESTART, u.dp(120f), style, onClick = onRestart)
        Spacer(Modifier.width(u.dp(20f)))
        IconChip(Glyph.LEVELS, u.dp(120f), style, onClick = onLevels)
    }
}

/** Filled and empty pips: balls seated, rings on. */
@Composable
fun Pips(done: Int, total: Int, u: Units, color: Color, empty: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(u.dp(14f)), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until total) {
            val on = i < done
            val scale by animateFloatAsState(if (on) 1f else 0.8f, spring(Spring.DampingRatioMediumBouncy))
            Box(
                Modifier.size(u.dp(40f)).graphicsLayer { scaleX = scale; scaleY = scale }
                    .then(if (on) Modifier.background(color, CircleShape) else Modifier.border(u.dp(5f), empty, CircleShape)),
            )
        }
    }
}

// ── Level complete ───────────────────────────────────────────────────────────

/**
 * The card when a level is done: the time, a new best, then NEXT. After the last level it
 * says so ([finale]) and offers the level list. Confetti falls behind it.
 */
@Composable
fun CompleteCard(
    u: Units,
    style: AppStyle,
    headline: String,
    solvedSeconds: Float,
    best: Float?,
    newBest: Boolean,
    last: Boolean,
    finale: String,
    onRetry: () -> Unit,
    onNext: () -> Unit,
    onLevels: () -> Unit,
) {
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) }
    Box(Modifier.fillMaxSize().background(style.scrim).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Confetti(style.confetti, if (last) 160 else 90)
        Column(
            Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = ((pop.value - 0.6f) / 0.4f).coerceIn(0f, 1f) }
                .width(u.dp(860f))
                .background(style.panel, RoundedCornerShape(u.dp(56f)))
                .padding(horizontal = u.dp(56f), vertical = u.dp(60f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Label(headline, u.sp(64f), style.accent, FontWeight.Black)
            Spacer(Modifier.height(u.dp(18f)))
            Label(seconds(solvedSeconds), u.sp(120f), style.onPanel, FontWeight.Black)
            Spacer(Modifier.height(u.dp(10f)))
            if (newBest) {
                Box(Modifier.background(style.accent, RoundedCornerShape(u.dp(30f))).padding(horizontal = u.dp(30f), vertical = u.dp(8f))) {
                    Label("NEW BEST!", u.sp(34f), style.onAccent, FontWeight.Black)
                }
            } else {
                Label("Best ${best?.let { seconds(it) } ?: "—"}", u.sp(38f), style.onPanelSoft, FontWeight.SemiBold)
            }
            if (last) {
                Spacer(Modifier.height(u.dp(24f)))
                Label(finale, u.sp(40f), style.onPanel, FontWeight.Bold)
            }
            Spacer(Modifier.height(u.dp(44f)))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u.dp(28f))) {
                IconChip(Glyph.RESTART, u.dp(140f), style, onClick = onRetry)
                if (last) PillButton("LEVELS", u, style, width = 460f, height = 140f, onClick = onLevels)
                else PillButton("NEXT", u, style, width = 460f, height = 140f, onClick = onNext)
            }
        }
    }
}

/** Paper confetti bursting up from the bottom and fluttering down. Runs once. */
@Composable
fun Confetti(colors: List<Color>, count: Int) {
    val n = count
    val px = remember { FloatArray(n) }
    val py = remember { FloatArray(n) }
    val vx = remember { FloatArray(n) }
    val vy = remember { FloatArray(n) }
    val spin = remember { FloatArray(n) }
    val angle = remember { FloatArray(n) }
    val tick = remember { mutableLongStateOf(0L) }
    val started = remember { booleanArrayOf(false) }
    val time = remember { floatArrayOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (time[0] < 6f) withFrameNanos { now ->
            val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
            last = now
            time[0] += dt
            for (i in 0 until n) {
                vy[i] += 900f * dt
                vx[i] *= 1f - 0.8f * dt
                vy[i] *= 1f - 1.6f * dt
                px[i] += vx[i] * dt
                py[i] += vy[i] * dt
                angle[i] += spin[i] * dt
            }
            tick.longValue = now
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        tick.longValue
        if (!started[0]) {
            started[0] = true
            val r = Random(7)
            for (i in 0 until n) {
                val fromLeft = i % 2 == 0
                px[i] = if (fromLeft) size.width * 0.05f else size.width * 0.95f
                py[i] = size.height * 0.85f
                val a = (if (fromLeft) -60f else -120f) + (r.nextFloat() - 0.5f) * 40f
                val sp = size.height * (0.9f + r.nextFloat() * 0.8f)
                vx[i] = cos(a * PI.toFloat() / 180f) * sp
                vy[i] = sin(a * PI.toFloat() / 180f) * sp
                spin[i] = (r.nextFloat() - 0.5f) * 14f
                angle[i] = r.nextFloat() * 6f
            }
        }
        val w = size.minDimension * 0.022f
        for (i in 0 until n) {
            if (py[i] > size.height + 40f) continue
            val flip = cos(angle[i])
            val c = colors[i % colors.size]
            drawRect(
                c, Offset(px[i] - w / 2f, py[i] - w * 0.35f * kotlin.math.abs(flip)),
                Size(w, w * 0.7f * kotlin.math.abs(flip) + 1f),
                alpha = (1f - ((time[0] - 4f) / 2f).coerceIn(0f, 1f)),
            )
        }
    }
}

// ── Level list ───────────────────────────────────────────────────────────────

/** Every level as a tile in a grid: solved ones ticked with the best time, locked ones dimmed. */
@Composable
fun LevelGrid(
    u: Units,
    style: AppStyle,
    names: List<String>,
    progress: Progress,
    current: Int,
    onPick: (Int) -> Unit,
    onClose: () -> Unit,
) {
    progress.version.intValue
    val solved = names.indices.count { progress.best(it) != null }
    Box(Modifier.fillMaxSize()) {
        style.backdrop()
        Box(Modifier.fillMaxSize().background(style.scrim.copy(alpha = 0.35f)))
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = u.dp(36f), vertical = u.dp(12f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconChip(Glyph.CLOSE, u.dp(120f), style, onClick = onClose)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Label("LEVELS", u.sp(60f), style.ink, FontWeight.Black)
                    Label("$solved of ${names.size} solved", u.sp(32f), style.inkSoft, FontWeight.SemiBold)
                }
                Spacer(Modifier.width(u.dp(120f)))
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = u.dp(24f)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(u.dp(26f)),
            ) {
                for (row in names.indices.chunked(4)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(u.dp(26f))) {
                        for (i in row) LevelTile(u, style, i, names[i], progress, i == current, onPick)
                    }
                }
                Spacer(Modifier.height(u.dp(40f)))
            }
        }
    }
}

@Composable
private fun LevelTile(u: Units, style: AppStyle, i: Int, name: String, progress: Progress, here: Boolean, onPick: (Int) -> Unit) {
    val open = progress.isOpen(i)
    val best = progress.best(i)
    Column(
        Modifier.size(u.dp(210f), u.dp(250f))
            .pressable(enabled = open) { onPick(i) }
            .then(if (here) Modifier.border(u.dp(8f), style.accent, RoundedCornerShape(u.dp(44f))) else Modifier)
            .background(if (open) style.panel else style.panel.copy(alpha = 0.5f).compositeOver(style.scrim.copy(alpha = 1f)), RoundedCornerShape(u.dp(44f)))
            .padding(u.dp(14f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (open) {
            Label("${i + 1}", u.sp(76f), if (best != null) style.accent else style.onPanel, FontWeight.Black)
            Label(name, u.sp(22f), style.onPanelSoft, FontWeight.SemiBold)
            Spacer(Modifier.height(u.dp(6f)))
            if (best != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(u.dp(34f))) { drawGlyph(Glyph.CHECK, style.accent) }
                    Label(seconds(best), u.sp(24f), style.onPanelSoft, FontWeight.Bold)
                }
            } else {
                Spacer(Modifier.height(u.dp(34f)))
            }
        } else {
            Label("${i + 1}", u.sp(56f), style.onPanelSoft.copy(alpha = 0.5f), FontWeight.Black)
            Canvas(Modifier.size(u.dp(70f))) { drawGlyph(Glyph.LOCK, style.onPanelSoft.copy(alpha = 0.6f)) }
        }
    }
}

// ── How to play ──────────────────────────────────────────────────────────────

/** One page of the how-to: an animated picture, a title and a line or two. */
class HowToPage(val title: String, val body: String, val art: @Composable (Modifier) -> Unit)

/** The how-to pages, one at a time, with dots and NEXT; the last button starts playing. */
@Composable
fun HowTo(u: Units, style: AppStyle, pages: List<HowToPage>, page: Int, onNext: () -> Unit, onSkip: () -> Unit) {
    val p = pages[page]
    val last = page == pages.lastIndex
    Box(Modifier.fillMaxSize()) {
        style.backdrop()
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = u.dp(60f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(vertical = u.dp(24f))) {
                Spacer(Modifier.weight(1f))
                Box(Modifier.pressable(onClick = onSkip).padding(u.dp(20f))) {
                    Label("SKIP", u.sp(36f), style.inkSoft, FontWeight.Black)
                }
            }
            Spacer(Modifier.weight(0.4f))
            Box(
                Modifier.size(u.dp(820f)).background(style.panel, RoundedCornerShape(u.dp(80f))).padding(u.dp(30f)),
                contentAlignment = Alignment.Center,
            ) { p.art(Modifier.fillMaxSize()) }
            Spacer(Modifier.height(u.dp(60f)))
            Label(p.title, u.sp(72f), style.ink, FontWeight.Black)
            Spacer(Modifier.height(u.dp(20f)))
            Label(p.body, u.sp(40f), style.inkSoft, FontWeight.SemiBold)
            Spacer(Modifier.weight(0.6f))
            Row(horizontalArrangement = Arrangement.spacedBy(u.dp(18f))) {
                for (i in pages.indices) {
                    Box(
                        Modifier.size(if (i == page) u.dp(56f) else u.dp(22f), u.dp(22f))
                            .background(if (i == page) style.accent else style.inkSoft.copy(alpha = 0.4f), CircleShape),
                    )
                }
            }
            Spacer(Modifier.height(u.dp(50f)))
            PillButton(if (last) "LET'S PLAY" else "NEXT", u, style, onClick = onNext)
            Spacer(Modifier.height(u.dp(70f)))
        }
    }
}

// ── Title screen ─────────────────────────────────────────────────────────────

/**
 * The first screen: the toy's name, a living picture of it, PLAY (or CONTINUE on the
 * level you were on), the level list, how to play, and sound and vibration switches.
 */
@Composable
fun TitleScreen(
    u: Units,
    style: AppStyle,
    titleLines: List<String>,
    tagline: String,
    hero: @Composable (Modifier) -> Unit,
    continueCaption: String,
    soundOn: Boolean,
    vibrationOn: Boolean,
    onPlay: () -> Unit,
    onLevels: () -> Unit,
    onHelp: () -> Unit,
    onSound: () -> Unit,
    onVibration: () -> Unit,
) {
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(700)) }
    Box(Modifier.fillMaxSize()) {
        style.backdrop()
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = u.dp(36f), vertical = u.dp(12f))) {
                IconChip(if (soundOn) Glyph.SOUND_ON else Glyph.SOUND_OFF, u.dp(120f), style, onClick = onSound)
                Spacer(Modifier.width(u.dp(20f)))
                IconChip(if (vibrationOn) Glyph.VIBRATE_ON else Glyph.VIBRATE_OFF, u.dp(120f), style, onClick = onVibration)
                Spacer(Modifier.weight(1f))
                IconChip(Glyph.HELP, u.dp(120f), style, onClick = onHelp)
            }
            Spacer(Modifier.weight(0.3f))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer { translationY = (1f - rise.value) * 60f; alpha = rise.value },
            ) {
                for (line in titleLines) Label(line, u.sp(150f), style.ink, FontWeight.Black, shadow = Color(0x55000000))
                Spacer(Modifier.height(u.dp(12f)))
                Label(tagline, u.sp(40f), style.inkSoft, FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(0.25f))
            hero(Modifier.size(u.dp(720f)))
            Spacer(Modifier.weight(0.35f))
            PillButton(if (continueCaption.isEmpty()) "PLAY" else "CONTINUE", u, style, height = 170f, caption = continueCaption, onClick = onPlay)
            Spacer(Modifier.height(u.dp(30f)))
            PillButton("LEVELS", u, style, primary = false, height = 130f, onClick = onLevels)
            Spacer(Modifier.height(u.dp(70f)))
        }
    }
}
