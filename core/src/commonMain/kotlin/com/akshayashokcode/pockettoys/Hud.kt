package com.akshayashokcode.pockettoys

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.akshayashokcode.pockettoys.board.BoardTheme
import com.akshayashokcode.pockettoys.engine.TiltProcessor
import com.akshayashokcode.pockettoys.engine.Tuning
import com.akshayashokcode.pockettoys.audio.Mixer
import com.akshayashokcode.pockettoys.audio.SoundBank
import com.akshayashokcode.pockettoys.platform.PlatformServices
import com.akshayashokcode.pockettoys.platform.SensorSample
import com.akshayashokcode.pockettoys.platform.TiltSource
import kotlin.math.min
import kotlin.time.TimeSource

@Composable
fun HudText(text: String, size: TextUnit, color: Color) {
    BasicText(
        text,
        style = TextStyle(color = color, fontSize = size, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
    )
}

@Composable
fun HudButton(
    label: String, w: Dp, h: Dp, fontSize: TextUnit, theme: BoardTheme, primary: Boolean = false, onClick: () -> Unit,
) {
    Box(
        Modifier.size(w, h).background(if (primary) theme.accent else theme.frame, RoundedCornerShape(h / 4))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        HudText(label, fontSize, if (primary) theme.background else theme.text)
    }
}

fun seconds(s: Float): String {
    val t = (s * 10f).toInt()
    return "${t / 10}.${t % 10} s"
}

/** Every level as a tile: number, name, best time. Locked ones open as earlier ones are solved. */
@Composable
fun LevelPicker(
    names: List<String>,
    progress: Progress,
    current: Int,
    theme: BoardTheme,
    sp: (Float) -> TextUnit,
    dp: (Float) -> Dp,
    onPick: (Int) -> Unit,
    onClose: () -> Unit,
) {
    progress.version.intValue
    Box(
        Modifier.fillMaxSize().background(Color(0xF0101215)).clickable(onClick = onClose)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(vertical = dp(24f)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dp(18f)),
        ) {
            HudText("LEVELS", sp(52f), theme.accent)
            Spacer(Modifier.height(dp(8f)))
            for (row in names.indices.chunked(3)) {
                Row(horizontalArrangement = Arrangement.spacedBy(dp(18f))) {
                    for (i in row) {
                        val open = progress.isOpen(i)
                        val best = progress.best(i)
                        val here = i == current
                        Column(
                            Modifier.size(dp(310f), dp(180f))
                                .background(
                                    when {
                                        here -> theme.accent.copy(alpha = 0.22f)
                                        open -> theme.frame
                                        else -> theme.frame.copy(alpha = 0.35f)
                                    },
                                    RoundedCornerShape(dp(26f)),
                                )
                                .clickable(enabled = open) { onPick(i) }
                                .padding(dp(16f)),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            val a = if (open) 1f else 0.4f
                            HudText("${i + 1}", sp(48f), theme.accent.copy(alpha = a))
                            HudText(names[i], sp(30f), theme.text.copy(alpha = a))
                            HudText(
                                when {
                                    !open -> "locked"
                                    best != null -> "best ${seconds(best)}"
                                    else -> "not solved yet"
                                },
                                sp(24f), theme.text.copy(alpha = 0.6f * a),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(dp(8f)))
            HudButton("CLOSE", dp(300f), dp(100f), sp(36f), theme, onClick = onClose)
        }
    }
}

/** "‹ GAMES" at the top-left of a game, back to the menu. */
@Composable
fun BackRow(label: String, fontSize: TextUnit, pad: Dp, theme: BoardTheme, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = pad)) {
        Box(Modifier.clickable(onClick = onBack).padding(pad)) {
            HudText("‹ $label", fontSize, theme.text.copy(alpha = 0.8f))
        }
    }
}

/** The system back button goes to whichever screen is showing. */
class BackHandlers {
    /** Returns true if it handled back. */
    var handler: (() -> Boolean)? = null
}

/** Screen-size helpers: design pixels (1080 × 1920 portrait) to sp and dp. */
class Units(val sp: (Float) -> TextUnit, val dp: (Float) -> Dp)

/** The bar every game shares: back to the menu (when there is one), restart, levels; then the level title, a status line and a hint. */
@Composable
fun GameTopBar(
    u: Units,
    theme: BoardTheme,
    title: String,
    status: String,
    hint: String,
    /** Back to the game menu; null in a single-game app, which has no menu. */
    onExit: (() -> Unit)?,
    onRestart: () -> Unit,
    onLevels: () -> Unit,
    statusColor: Color = theme.text,
    /** Shown after the status, e.g. lives as hearts. */
    badge: String = "",
    badgeColor: Color = Color(0xFFE84A5F),
) {
    Column(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(top = u.dp(8f)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = u.dp(24f)), verticalAlignment = Alignment.CenterVertically) {
            if (onExit != null) {
                Box(Modifier.clickable(onClick = onExit).padding(u.dp(16f))) {
                    HudText("‹ GAMES", u.sp(36f), theme.text.copy(alpha = 0.8f))
                }
            }
            Spacer(Modifier.weight(1f))
            HudButton("RESTART", u.dp(220f), u.dp(84f), u.sp(30f), theme, onClick = onRestart)
            Spacer(Modifier.padding(u.dp(8f)))
            HudButton("LEVELS", u.dp(200f), u.dp(84f), u.sp(30f), theme, onClick = onLevels)
        }
        HudText(title, u.sp(40f), theme.text.copy(alpha = 0.75f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HudText(status, u.sp(60f), statusColor)
            if (badge.isNotEmpty()) {
                Spacer(Modifier.padding(u.dp(14f)))
                HudText(badge, u.sp(52f), badgeColor)
            }
        }
        if (hint.isNotEmpty()) HudText(hint, u.sp(28f), theme.text.copy(alpha = 0.6f))
    }
}

/**
 * The end-of-level card: solved with a time and best, or failed. NEXT moves on; on the
 * last level it opens the level list instead.
 */
@Composable
fun EndCard(
    u: Units,
    theme: BoardTheme,
    progress: Progress,
    index: Int,
    count: Int,
    solvedSeconds: Float,
    newBest: Boolean,
    headline: String,
    failed: Boolean = false,
    onRetry: () -> Unit,
    onNext: () -> Unit,
    onLevels: () -> Unit,
) {
    val last = index == count - 1
    Box(
        Modifier.fillMaxSize().background(Color(0x66000000)).clickable(enabled = false) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.background(Color(0xE6101215), RoundedCornerShape(u.dp(28f))).padding(u.dp(48f)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            progress.version.intValue
            HudText(headline, u.sp(44f), theme.accent)
            if (failed) {
                HudText("Try again", u.sp(80f), theme.text)
            } else {
                HudText(seconds(solvedSeconds), u.sp(96f), theme.text)
                val best = progress.best(index)
                HudText(
                    if (newBest) "New best!" else "Best ${best?.let { seconds(it) } ?: "—"}",
                    u.sp(38f), theme.text.copy(alpha = 0.75f),
                )
                if (last) HudText("That was the last level!", u.sp(38f), theme.accent)
            }
            Spacer(Modifier.height(u.dp(36f)))
            Row(horizontalArrangement = Arrangement.spacedBy(u.dp(24f))) {
                HudButton("RETRY", u.dp(300f), u.dp(110f), u.sp(38f), theme, primary = failed, onClick = onRetry)
                if (!failed) {
                    if (last) HudButton("LEVELS", u.dp(300f), u.dp(110f), u.sp(38f), theme, primary = true, onClick = onLevels)
                    else HudButton("NEXT", u.dp(300f), u.dp(110f), u.sp(38f), theme, primary = true, onClick = onNext)
                }
            }
        }
    }
}
