package com.akshayashokcode.pockettoys.ui.glass

import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import android.graphics.RenderEffect as AndroidEffect

internal actual fun lensEffect(spec: LensSpec): RenderEffect? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) shaderEffect(spec) else null

/** Before Android 12L a layer drawn inside another doesn't pass its changes on. */
internal actual val glassNeedsManualRedraw = Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun shaderEffect(l: LensSpec): RenderEffect {
    val shader = RuntimeShader(LENS_SHADER).apply {
        setFloatUniform("center", l.center.x, l.center.y)
        setFloatUniform("halfSize", l.size.width / 2f, l.size.height / 2f)
        setFloatUniform("radius", l.radius)
        setFloatUniform("bevel", l.bevel)
        setFloatUniform("depth", l.depth)
        setFloatUniform("rim", l.rim)
        setFloatUniform("tint", l.tint.red, l.tint.green, l.tint.blue, l.tint.alpha)
    }
    return AndroidEffect.createChainEffect(
        AndroidEffect.createRuntimeShaderEffect(shader, "background"),
        AndroidEffect.createBlurEffect(l.blur, l.blur, Shader.TileMode.CLAMP),
    ).asComposeRenderEffect()
}
