package com.akshayashokcode.pockettoys.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** What a [ToyButton] is made of. */
class ToyMaterial(
    /** The top face, from its top edge to its bottom edge. */
    val face: List<Color>,
    /** The side you see under the face: how thick the button is. */
    val side: Color,
    /** Words and icons cut into the face. */
    val ink: Color,
    /** The lit (or, on dark wood, shaded) lower lip of the cut. */
    val cut: Color,
    val finish: Finish,
) {
    enum class Finish { WOOD, METAL }
}

/** A game's buttons as solid pieces, in place of glass: [main] for PLAY and NEXT, [small] for the rest. */
class ToyButtons(val main: ToyMaterial, val small: ToyMaterial)

/**
 * A chunky button standing on the backdrop. Pressing pushes it down into the desk.
 * [radius] is its corners', null for fully round ends; [label] is what screen readers say
 * when the content has no words of its own.
 */
@Composable
fun ToyButton(
    material: ToyMaterial,
    radius: Dp?,
    width: Dp,
    height: Dp,
    label: String? = null,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val push by animateFloatAsState(if (pressed) 0.8f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessHigh))
    val thick = height * 0.1f
    Box(
        Modifier.size(width, height)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick),
    ) {
        // Each part in its own layer: a frame of the game behind doesn't draw them again.
        Box(Modifier.matchParentSize().graphicsLayer().drawWithCache { base(material, radius, thick.toPx()) })
        Box(
            Modifier.matchParentSize().padding(bottom = thick)
                .graphicsLayer { translationY = push * thick.toPx() }
                .drawWithCache { face(material, radius) },
            Alignment.Center, content = content,
        )
    }
}

private fun CacheDrawScope.corner(radius: Dp?, height: Float) = min(radius?.toPx() ?: Float.MAX_VALUE, height / 2f)

/** The button's shadow on the desk and its side. */
private fun CacheDrawScope.base(m: ToyMaterial, radius: Dp?, thick: Float): DrawResult {
    val r = corner(radius, size.height - thick)
    return onDrawBehind {
        for (k in 4 downTo 1) {
            val out = thick * 0.22f * k
            drawRoundRect(
                Color.Black.copy(alpha = 0.09f), Offset(-out, thick * 1.3f - out),
                Size(size.width + 2 * out, size.height - thick + 2 * out), CornerRadius(r + out),
            )
        }
        drawRoundRect(m.side, Offset(0f, thick), Size(size.width, size.height - thick), CornerRadius(r))
    }
}

private fun CacheDrawScope.face(m: ToyMaterial, radius: Dp?): DrawResult {
    val r = corner(radius, size.height)
    val line = (size.height * 0.018f).coerceAtLeast(1f)
    val outline = Path().apply { addRoundRect(RoundRect(size.toRect(), CornerRadius(r))) }
    val fill = Brush.verticalGradient(m.face)
    val grain = if (m.finish == ToyMaterial.Finish.WOOD) grain(size) else emptyList()
    // Metal catches the light in a slanted streak.
    val streak = Brush.linearGradient(
        0.28f to Color.Transparent, 0.38f to Color.White.copy(alpha = 0.32f), 0.44f to Color.White.copy(alpha = 0.10f),
        0.48f to Color.White.copy(alpha = 0.22f), 0.56f to Color.Transparent,
        start = Offset.Zero, end = Offset(size.width, size.height),
    )
    val rim = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.55f), 0.45f to Color.White.copy(alpha = 0.08f), 1f to Color.Black.copy(alpha = 0.28f))
    return onDrawBehind {
        drawPath(outline, fill)
        when (m.finish) {
            ToyMaterial.Finish.WOOD -> clipPath(outline) {
                for ((i, g) in grain.withIndex()) drawPath(g, m.side.copy(alpha = 0.16f + 0.08f * (i % 3)), style = Stroke(line * (0.7f + 0.5f * (i % 2))))
            }
            ToyMaterial.Finish.METAL -> {
                drawPath(outline, streak)
                // A groove turned into the metal, just inside the edge.
                val g = line * 4.5f
                drawRoundRect(m.side.copy(alpha = 0.45f), Offset(g, g), Size(size.width - 2 * g, size.height - 2 * g), CornerRadius((r - g).coerceAtLeast(0f)), style = Stroke(line))
                drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(g, g + line), Size(size.width - 2 * g, size.height - 2 * g), CornerRadius((r - g).coerceAtLeast(0f)), style = Stroke(line * 0.6f))
            }
        }
        drawRoundRect(rim, Offset(line / 2f, line / 2f), Size(size.width - line, size.height - line), CornerRadius(r - line / 2f), style = Stroke(line))
    }
}

/** Long, gently waving lines along the button. The size seeds them, so they never shimmer. */
private fun grain(size: Size): List<Path> {
    val rnd = Random(size.width.toInt() * 31 + size.height.toInt())
    val gap = size.minDimension / 9f
    return List((size.height / gap).toInt() + 1) { i ->
        val y = gap * (i + rnd.nextFloat() * 0.6f)
        val phase = rnd.nextFloat() * 6.28f
        val bow = gap * (0.2f + rnd.nextFloat() * 0.5f)
        Path().apply {
            moveTo(0f, y + sin(phase) * bow)
            for (k in 1..16) lineTo(size.width * k / 16f, y + sin(phase + k * 0.38f) * bow)
        }
    }
}

/** An icon cut into the face: its lower lip first, then the cut itself. */
fun DrawScope.drawCutGlyph(glyph: Glyph, m: ToyMaterial) {
    translate(top = size.minDimension * 0.018f) { drawGlyph(glyph, m.cut) }
    drawGlyph(glyph, m.ink)
}
