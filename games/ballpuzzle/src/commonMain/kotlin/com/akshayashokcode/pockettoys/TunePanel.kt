package com.akshayashokcode.pockettoys

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.akshayashokcode.pockettoys.board.BoardTheme
import com.akshayashokcode.pockettoys.engine.Tuning
import kotlin.math.round

/**
 * Live feel tuning, as in the prototype's TUNE panel. Every change is saved at once.
 * The readout at the top shows raw gravity and the computed tilt, to check the
 * sensor axes on a device.
 */
@Composable
internal fun TunePanel(
    tuning: Tuning,
    readout: String,
    theme: BoardTheme,
    fontSize: TextUnit,
    onChanged: () -> Unit,
    onClose: () -> Unit,
) {
    // Bumped by DEFAULTS so every slider re-reads its value.
    var generation by remember { mutableIntStateOf(0) }
    val textStyle = TextStyle(color = theme.text, fontSize = fontSize)
    Column(
        Modifier.fillMaxWidth().padding(12.dp)
            .background(Color(0xEB0D0F12), RoundedCornerShape(20.dp))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BasicText(readout, style = textStyle.copy(fontFamily = FontFamily.Monospace))
        val g = generation
        TuneSlider("Tilt strength", tuning.gravityGain, 0.05f, 1f, 0.01f, g, theme, textStyle) { tuning.gravityGain = it; onChanged() }
        TuneSlider("Smoothing (s)", tuning.smoothing, 0f, 0.2f, 0.005f, g, theme, textStyle) { tuning.smoothing = it; onChanged() }
        TuneSlider("Dead zone (°)", tuning.deadZoneDeg, 0f, 3f, 0.1f, g, theme, textStyle) { tuning.deadZoneDeg = it; onChanged() }
        TuneSlider("Rolling friction", tuning.rollingFriction, 0f, 1500f, 10f, g, theme, textStyle) { tuning.rollingFriction = it; onChanged() }
        TuneSlider("Drag", tuning.damping, 0f, 3f, 0.05f, g, theme, textStyle) { tuning.damping = it; onChanged() }
        TuneSlider("Wall bounce", tuning.wallBounce, 0f, 0.95f, 0.01f, g, theme, textStyle) { tuning.wallBounce = it; onChanged() }
        TuneSlider("Ball bounce", tuning.ballBounce, 0f, 0.95f, 0.01f, g, theme, textStyle) { tuning.ballBounce = it; onChanged() }
        TuneSlider("Hole grip", tuning.gripScale, 0.3f, 2.5f, 0.05f, g, theme, textStyle) { tuning.gripScale = it; onChanged() }
        TuneSlider("Sound volume", tuning.sfxVolume, 0f, 1f, 0.05f, g, theme, textStyle) { tuning.sfxVolume = it; onChanged() }
        TuneSlider("Rolling volume", tuning.rollVolume, 0f, 1f, 0.05f, g, theme, textStyle) { tuning.rollVolume = it; onChanged() }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
            Toggle("Haptics", tuning.haptics, g, theme, textStyle) { tuning.haptics = it; onChanged() }
            Toggle("Invert X", tuning.invertX, g, theme, textStyle) { tuning.invertX = it; onChanged() }
            Toggle("Invert Y", tuning.invertY, g, theme, textStyle) { tuning.invertY = it; onChanged() }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
            Chip("DEFAULTS", theme, textStyle) { tuning.resetDefaults(); onChanged(); generation++ }
            Chip("CLOSE", theme, textStyle, onClose)
        }
    }
}

@Composable
private fun TuneSlider(
    title: String, initial: Float, lo: Float, hi: Float, step: Float, generation: Int,
    theme: BoardTheme, style: TextStyle, onChange: (Float) -> Unit,
) {
    var value by remember(generation) { mutableFloatStateOf(initial) }
    fun set(fraction: Float) {
        val raw = lo + (hi - lo) * fraction.coerceIn(0f, 1f)
        val snapped = (round(raw / step) * step).coerceIn(lo, hi)
        if (snapped != value) { value = snapped; onChange(snapped) }
    }
    BasicText("$title   ${formatStep(value, step)}", style = style)
    Canvas(
        Modifier.fillMaxWidth().height(28.dp)
            .pointerInput(lo, hi) { detectTapGestures { set(it.x / size.width) } }
            .pointerInput(lo, hi) { detectHorizontalDragGestures { change, _ -> set(change.position.x / size.width) } },
    ) {
        val y = size.height / 2
        val f = (value - lo) / (hi - lo)
        drawRoundRect(theme.frame, Offset(0f, y - 4f), Size(size.width, 8f), CornerRadius(4f))
        drawRoundRect(theme.accent, Offset(0f, y - 4f), Size(size.width * f, 8f), CornerRadius(4f))
        drawCircle(theme.text, radius = size.height * 0.36f, center = Offset(size.width * f, y))
    }
}

@Composable
private fun Toggle(title: String, initial: Boolean, generation: Int, theme: BoardTheme, style: TextStyle, onChange: (Boolean) -> Unit) {
    var on by remember(generation) { mutableStateOf(initial) }
    Box(
        Modifier.background(if (on) theme.accent.copy(alpha = 0.35f) else theme.frame, RoundedCornerShape(10.dp))
            .clickable { on = !on; onChange(on) }.padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { BasicText((if (on) "■ " else "□ ") + title, style = style) }
}

@Composable
private fun Chip(title: String, theme: BoardTheme, style: TextStyle, onClick: () -> Unit) {
    Box(
        Modifier.background(theme.frame, RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) { BasicText(title, style = style) }
}

private fun formatStep(v: Float, step: Float): String {
    val decimals = when {
        step >= 1f -> 0
        step >= 0.1f -> 1
        step >= 0.01f -> 2
        else -> 3
    }
    if (decimals == 0) return round(v).toInt().toString()
    var m = 1f
    repeat(decimals) { m *= 10f }
    val s = (round(v * m) / m).toString()
    val dot = s.indexOf('.')
    return if (dot < 0) s + "." + "0".repeat(decimals) else s.padEnd(dot + 1 + decimals, '0').take(dot + 1 + decimals)
}
