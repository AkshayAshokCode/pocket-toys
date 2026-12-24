package com.akshayashokcode.pockettoys.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import androidx.compose.ui.window.ComposeUIViewController
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.channels.Channel
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextCreateImage
import platform.CoreGraphics.CGColorSpaceCreateDeviceRGB
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageRelease
import platform.Foundation.NSNumber
import platform.Foundation.NSSelectorFromString
import platform.Foundation.numberWithDouble
import platform.UIKit.UIButton
import platform.UIKit.UIButtonTypeCustom
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIControlStateNormal
import platform.UIKit.UIImage
import platform.UIKit.UIImageOrientation
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIViewController
import platform.UIKit.UIVisualEffectView
import platform.UIKit.accessibilityLabel
import platform.darwin.NSObject

/**
 * Makes a view of Apple's Liquid Glass, given its tint (null: clear) and corner radius in
 * points (null: fully round ends). It comes from Swift (ios/shared/LiquidGlass.swift),
 * which can use iOS 26 classes and still run on older iOS; Swift passes null there.
 */
typealias MakeGlass = (tint: UIColor?, radius: NSNumber?) -> UIVisualEffectView

/** An iOS app's whole screen, with Apple's glass buttons if [makeGlass] is given. */
fun glassViewController(makeGlass: MakeGlass?, content: @Composable () -> Unit): UIViewController {
    val native = makeGlass?.let(::AppleGlass)
    return ComposeUIViewController { CompositionLocalProvider(LocalNativeGlass provides native, content = content) }
}

/**
 * Apple's Liquid Glass, as real UIKit buttons laid over the Compose screen, so the system
 * bends the game underneath and makes the glass flex and shine under a finger.
 *
 * A view over the screen hides what Compose draws below it, so a button's content is drawn
 * by Compose into an image, and the UIKit button shows that image on the glass.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class, ExperimentalComposeUiApi::class)
private class AppleGlass(private val make: MakeGlass) : NativeGlass {
    /** Touches go straight to the glass, over everything Compose draws. */
    private val overlay = UIKitInteropProperties(
        interactionMode = UIKitInteropInteractionMode.NonCooperative,
        isNativeAccessibilityEnabled = true,
        placedAsOverlay = true,
    )

    @Composable
    override fun Button(
        label: String, radius: Dp?, tint: Color?, dark: Boolean, modifier: Modifier,
        onClick: () -> Unit, content: @Composable BoxScope.() -> Unit,
    ) {
        val density = LocalDensity.current.density
        val layer = rememberGraphicsLayer()
        val drawn = remember { Channel<Unit>(Channel.CONFLATED) }
        var image by remember { mutableStateOf<UIImage?>(null) }
        LaunchedEffect(layer, density) {
            for (x in drawn) image = layer.toImageBitmap().toUIImage(density.toDouble())
        }
        val tap = remember { Tap() }
        SideEffect { tap.action = onClick }

        Box(modifier) {
            // Its own layer, so it is drawn (and made into an image) only when it changes,
            // not on every frame of the game.
            Box(
                Modifier.matchParentSize().graphicsLayer().drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawn.trySend(Unit)
                },
                Alignment.Center, content = content,
            )
            key(radius, tint, dark) {
                val button = remember {
                    UIButton.buttonWithType(UIButtonTypeCustom).apply {
                        autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
                        addTarget(tap, NSSelectorFromString("tapped"), UIControlEventTouchUpInside)
                    }
                }
                UIKitView(
                    factory = {
                        make(tint?.toUIColor(), radius?.let { NSNumber.numberWithDouble(it.value.toDouble()) }).apply {
                            // The content's colours are fixed, so the glass mustn't switch with dark mode.
                            overrideUserInterfaceStyle =
                                if (dark) UIUserInterfaceStyle.UIUserInterfaceStyleDark else UIUserInterfaceStyle.UIUserInterfaceStyleLight
                            button.setFrame(contentView.bounds)
                            contentView.addSubview(button)
                        }
                    },
                    modifier = Modifier.matchParentSize(),
                    update = {
                        button.setImage(image, UIControlStateNormal)
                        button.accessibilityLabel = label
                    },
                    properties = overlay,
                )
            }
        }
    }
}

/** Passes a UIKit button's taps on. */
@OptIn(BetaInteropApi::class)
internal class Tap : NSObject() {
    var action: () -> Unit = {}

    @ObjCAction
    fun tapped() = action()
}

private fun Color.toUIColor() =
    UIColor(red = red.toDouble(), green = green.toDouble(), blue = blue.toDouble(), alpha = alpha.toDouble())

@OptIn(ExperimentalForeignApi::class)
private fun ImageBitmap.toUIImage(scale: Double): UIImage? {
    val rowBytes = width * 4
    val pixels = asSkiaBitmap().readPixels(ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL), rowBytes) ?: return null
    return pixels.usePinned { pinned ->
        val space = CGColorSpaceCreateDeviceRGB()
        val context = CGBitmapContextCreate(
            pinned.addressOf(0), width.toULong(), height.toULong(), 8u, rowBytes.toULong(), space,
            CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value,
        )
        val picture = CGBitmapContextCreateImage(context)
        val image = picture?.let { UIImage.imageWithCGImage(it, scale, UIImageOrientation.UIImageOrientationUp) }
        CGImageRelease(picture)
        CGContextRelease(context)
        CGColorSpaceRelease(space)
        image
    }
}
