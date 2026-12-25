package com.akshayashokcode.pockettoys.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Dp
import com.akshayashokcode.pockettoys.ui.pressable

/**
 * Liquid glass: buttons and cards that blur and bend whatever is behind them.
 *
 * Wrap a screen in a [GlassScene]: `behind` is what shows through, `front` holds the glass.
 * In front, use [GlassButton], or [Modifier.glass] on anything else. Keep glass to controls
 * floating over the toy; glass on glass, or glass under long text, is hard to read.
 *
 * | Where | What draws the glass |
 * |---|---|
 * | iOS 26+ | buttons: Apple's own Liquid Glass ([NativeGlass]); cards: the lens shader |
 * | older iOS, Android 13+ | the lens shader ([LENS_SHADER]) |
 * | Android 12 | blur, with the lens drawn in steps |
 * | Android 8 to 11 | the lens drawn in steps, no blur |
 */
@Composable
fun GlassScene(
    behind: @Composable BoxScope.() -> Unit,
    /**
     * Something opaque or dimming is showing in front. Apple's glass always sits above what
     * Compose draws, so while covered, buttons in `behind` are drawn by our own glass.
     */
    covered: Boolean = false,
    front: @Composable BoxScope.() -> Unit,
) {
    val state = remember { GlassState() }
    val native = LocalNativeGlass.current
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalNativeGlass provides if (covered) null else native) {
            // Its own layer: a frame that only changes the front doesn't redraw the back.
            Box(Modifier.fillMaxSize().graphicsLayer().glassSource(state), content = behind)
        }
        CompositionLocalProvider(LocalGlass provides state) { front() }
    }
}

/** What the glass in a [GlassScene] sees: the scene's back, kept as a layer. */
@Stable
class GlassState internal constructor() {
    /** Compose state, so glass drawn before the back is kept draws again once it is. */
    internal var layer by mutableStateOf<GraphicsLayer?>(null)
    internal var coordinates: LayoutCoordinates? = null
    internal val glass = mutableListOf<GlassNode>()
    /** Pieces of glass on screen. With none, the back is drawn straight to the screen. */
    internal var count by mutableIntStateOf(0)
}

/** The scene whose glass this is, or null outside one (buttons are then plain). */
val LocalGlass = compositionLocalOf<GlassState?> { null }

/** Leaves glass off for [content], e.g. for the buttons on a card that is glass itself. */
@Composable
fun NoGlass(content: @Composable () -> Unit) = CompositionLocalProvider(LocalGlass provides null, content = content)

/** The system's own glass buttons, where it has them (iOS 26). */
interface NativeGlass {
    /**
     * A glass button filling [modifier]'s size. [radius] is its corners', null for fully round
     * ends; [tint] colours it, its alpha how strongly; [dark] suits light content.
     */
    @Composable
    fun Button(
        label: String, radius: Dp?, tint: Color?, dark: Boolean, modifier: Modifier,
        onClick: () -> Unit, content: @Composable BoxScope.() -> Unit,
    )
}

/** Set by the iOS apps; null everywhere else. */
val LocalNativeGlass = compositionLocalOf<NativeGlass?> { null }

/**
 * A button made of glass, inside a [GlassScene]. [modifier] must set its size.
 *
 * @param label what screen readers say, where the system draws the button
 * @param radius the corners', or null for fully round ends
 * @param tint the glass's colour; its alpha is how much of the background it hides
 * @param accent the button is coloured, not clear: the system's glass gets more of [tint]
 * @param dark the content is light, so the system's glass should be dark
 */
@Composable
fun GlassButton(
    label: String,
    radius: Dp?,
    tint: Color,
    modifier: Modifier,
    accent: Boolean = false,
    dark: Boolean = false,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val native = LocalNativeGlass.current
    if (native != null) {
        // Apple's clear glass mutes a colour more than ours does, so a coloured button gets more of it.
        val colour = if (accent) tint.copy(alpha = 1f - (1f - tint.alpha) * 0.6f) else tint
        native.Button(label, radius, colour, dark, modifier, onClick, content)
    } else {
        Box(modifier.pressable(onClick = onClick).glass(radius, tint), Alignment.Center, content = content)
    }
}
