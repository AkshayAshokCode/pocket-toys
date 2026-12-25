package com.akshayashokcode.pockettoys.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sqrt

/** Blur behind a button: just enough to calm what's under an icon. */
private val BUTTON_BLUR = 2.dp

/** Blur behind a card: enough to read text over a moving toy. */
val CARD_BLUR = 8.dp

/**
 * Makes this a piece of glass over the back of the [GlassScene] it's in. [radius] is the
 * corners', null for fully round ends; [tint]'s alpha is how much of the background it hides.
 * Outside a scene it is a plain fill of [tint].
 */
@Composable
fun Modifier.glass(radius: Dp?, tint: Color, blur: Dp = BUTTON_BLUR): Modifier =
    this then GlassElement(LocalGlass.current, radius, tint, blur)

/** Keeps what this draws for the glass in front to see. */
internal fun Modifier.glassSource(state: GlassState): Modifier = this then GlassSourceElement(state)

private data class GlassSourceElement(val state: GlassState) : ModifierNodeElement<GlassSourceNode>() {
    override fun create() = GlassSourceNode(state)
    override fun update(node: GlassSourceNode) { node.state = state }
}

private class GlassSourceNode(var state: GlassState) :
    Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode, CompositionLocalConsumerModifierNode {

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        state.coordinates = coordinates
    }

    override fun onDetach() {
        state.layer?.let { currentValueOf(LocalGraphicsContext).releaseGraphicsLayer(it) }
        state.layer = null
        state.coordinates = null
    }

    override fun ContentDrawScope.draw() {
        if (state.count == 0) {
            drawContent()
            return
        }
        val layer = state.layer
            ?: currentValueOf(LocalGraphicsContext).createGraphicsLayer().also { state.layer = it }
        layer.record { this@draw.drawContent() }
        drawLayer(layer)
        if (glassNeedsManualRedraw) for (g in state.glass) g.invalidateDraw()
    }
}

private data class GlassElement(
    val state: GlassState?, val radius: Dp?, val tint: Color, val blur: Dp,
) : ModifierNodeElement<GlassNode>() {
    override fun create() = GlassNode(state, radius, tint, blur)
    override fun update(node: GlassNode) = node.update(state, radius, tint, blur)
}

internal class GlassNode(
    private var state: GlassState?,
    private var radius: Dp?,
    private var tint: Color,
    private var blur: Dp,
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode, CompositionLocalConsumerModifierNode {
    /** Where this is on the scene's back; unspecified until placed. */
    private var topLeft = Offset.Unspecified
    private var placed: LayoutCoordinates? = null
    /** The part of the back that shows through, blurred (and bent, where shaders run). */
    private var seen: GraphicsLayer? = null
    /** The finished glass, where the lens is drawn in steps, so the steps run only on a change. */
    private var finished: GraphicsLayer? = null
    private var spec: LensSpec? = null
    private var lens: RenderEffect? = null
    private val shape = Path()

    override fun onAttach() = join()

    override fun onDetach() {
        leave()
        val context = currentValueOf(LocalGraphicsContext)
        seen?.let(context::releaseGraphicsLayer)
        finished?.let(context::releaseGraphicsLayer)
        seen = null
        finished = null
    }

    private fun join() { state?.let { it.glass += this; it.count++ } }
    private fun leave() { state?.let { it.glass -= this; it.count-- } }

    fun update(state: GlassState?, radius: Dp?, tint: Color, blur: Dp) {
        if (state !== this.state) {
            leave()
            this.state = state
            topLeft = Offset.Unspecified
            join()
        }
        this.radius = radius
        this.tint = tint
        this.blur = blur
        invalidateDraw()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        placed = coordinates
        val before = topLeft
        locate()
        if (topLeft != before) invalidateDraw()
    }

    private fun locate() {
        val back = state?.coordinates?.takeIf { it.isAttached } ?: return
        val here = placed?.takeIf { it.isAttached } ?: return
        // From the middle, so shrinking while pressed or popping in doesn't count as moving.
        val half = Offset(here.size.width / 2f, here.size.height / 2f)
        topLeft = back.localPositionOf(here, half) - half
    }

    override fun ContentDrawScope.draw() {
        val back = state?.layer
        // The back may have been placed after this was.
        if (topLeft == Offset.Unspecified) locate()
        val r = min(radius?.toPx() ?: Float.MAX_VALUE, size.minDimension / 2f)
        if (back == null || topLeft == Offset.Unspecified || size.minDimension < 1f) {
            drawRoundRect(tint, cornerRadius = CornerRadius(r))
        } else {
            // Buttons only: a card pops in on a layer that would cut its shadow off.
            if (blur <= BUTTON_BLUR) drawShadow(r)
            drawGlass(back, r)
        }
        drawContent()
    }

    /** A soft shadow under the glass, so it stands off a pale background. The glass covers its middle. */
    private fun DrawScope.drawShadow(r: Float) {
        val spread = SHADOW.toPx()
        for (k in SHADOW_STEPS downTo 1) {
            val out = spread * k / SHADOW_STEPS
            drawRoundRect(
                Color.Black.copy(alpha = 0.022f), Offset(-out, -out + spread * 0.25f),
                Size(size.width + 2 * out, size.height + 2 * out), CornerRadius(r + out),
            )
        }
    }

    private fun DrawScope.drawGlass(back: GraphicsLayer, r: Float) {
        val context = currentValueOf(LocalGraphicsContext)
        val blurPx = blur.toPx()
        // The blur needs to see a little past the edge.
        val pad = ceil(blurPx * 2f)
        val bevel = min(BEVEL.toPx(), size.minDimension * 0.4f)
        val now = LensSpec(
            Offset(size.width / 2f + pad, size.height / 2f + pad), size, r, bevel,
            depth = min(DEPTH.toPx(), size.minDimension * 0.5f), blurPx, tint, rim = 1.1.dp.toPx(),
        )
        val changed = now != spec
        if (changed) {
            spec = now
            lens = if (forceSteppedLens) null else lensEffect(now)
        }
        val s = seen ?: context.createGraphicsLayer().also { seen = it }
        s.record(size = IntSize(ceil(size.width + 2 * pad).toInt(), ceil(size.height + 2 * pad).toInt())) {
            translate(pad - topLeft.x, pad - topLeft.y) { drawLayer(back) }
        }
        val shader = lens
        if (shader != null) {
            s.renderEffect = shader
            // Skia would run the shader over the whole screen.
            s.clip = true
            translate(-pad, -pad) { drawLayer(s) }
        } else {
            val blurred = BlurEffect(blurPx, blurPx, TileMode.Clamp)
            s.renderEffect = blurred
            // Drawn many times below: worth keeping as a picture.
            s.compositingStrategy = CompositingStrategy.Offscreen
            val f = finished ?: context.createGraphicsLayer().also { finished = it }
            f.compositingStrategy = CompositingStrategy.Offscreen
            f.record { drawSteppedLens(s, now, pad, canBlur = blurred.isSupported()) }
            drawLayer(f)
        }
    }

    /**
     * The lens without a shader: the picture is drawn once per step from the edge inwards, each
     * step inside the last and magnified a little less, following the shader's curve.
     */
    private fun DrawScope.drawSteppedLens(seen: GraphicsLayer, l: LensSpec, pad: Float, canBlur: Boolean) {
        fun outline(inset: Float): Path = shape.apply {
            rewind()
            val c = CornerRadius((l.radius - inset).coerceAtLeast(0f))
            addRoundRect(RoundRect(size.toRect().deflate(inset), c))
        }
        // Scaling can't bend as far as the shader does without tearing.
        val depth = min(l.depth, size.minDimension * 0.28f)
        for (k in 0..STEPS) {
            val t = 1f - k / STEPS.toFloat()
            val shift = depth * (1f - sqrt(1f - t * t * 0.96f))
            val w = size.width / 2f
            val h = size.height / 2f
            clipPath(outline(l.bevel * (1f - t))) {
                scale(w / (w - shift) / (1f - LENS_MAGNIFY), h / (h - shift) / (1f - LENS_MAGNIFY)) {
                    translate(-pad, -pad) { drawLayer(seen) }
                }
            }
        }
        // Without blur, text on a card needs a nearly solid one.
        val hide = if (!canBlur && l.blur > BUTTON_BLUR.toPx()) maxOf(l.tint.alpha, 0.94f) else l.tint.alpha
        val corner = CornerRadius(l.radius)
        drawRoundRect(l.tint.copy(alpha = hide), cornerRadius = corner)
        drawRoundRect(
            Brush.verticalGradient(0f to Color.White.copy(alpha = 0.10f), 0.5f to Color.Transparent), cornerRadius = corner,
        )
        // Light from the top left, glinting off the opposite corner too.
        val line = l.rim * 1.6f
        drawRoundRect(
            Brush.linearGradient(
                0f to Color.White.copy(alpha = 0.75f), 0.35f to Color.White.copy(alpha = 0.18f),
                0.7f to Color.White.copy(alpha = 0.12f), 1f to Color.White.copy(alpha = 0.45f),
            ),
            Offset(line / 2f, line / 2f), Size(size.width - line, size.height - line),
            CornerRadius((l.radius - line / 2f).coerceAtLeast(0f)), style = Stroke(line),
        )
    }

    private companion object {
        val BEVEL = 22.dp
        val DEPTH = 30.dp
        const val STEPS = 10
        val SHADOW = 7.dp
        const val SHADOW_STEPS = 6
    }
}
