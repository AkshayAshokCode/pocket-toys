package com.akshayashokcode.pockettoys.ui.glass

import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

private val effect by lazy { RuntimeEffect.makeForShader(LENS_SHADER) }

internal actual fun lensEffect(spec: LensSpec): RenderEffect? {
    val builder = RuntimeShaderBuilder(effect).apply {
        uniform("center", spec.center.x, spec.center.y)
        uniform("halfSize", spec.size.width / 2f, spec.size.height / 2f)
        uniform("radius", spec.radius)
        uniform("bevel", spec.bevel)
        uniform("depth", spec.depth)
        uniform("rim", spec.rim)
        uniform("tint", spec.tint.red, spec.tint.green, spec.tint.blue, spec.tint.alpha)
    }
    // Skia takes a blur as a sigma, Android as a radius: this is Android's conversion.
    val sigma = spec.blur * 0.57735f + 0.5f
    val blur = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
    return ImageFilter.makeRuntimeShader(builder, "background", blur).asComposeRenderEffect()
}

internal actual val glassNeedsManualRedraw = false
