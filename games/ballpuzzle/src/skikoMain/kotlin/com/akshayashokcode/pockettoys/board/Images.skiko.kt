package com.akshayashokcode.pockettoys.board

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

internal actual fun imageFromArgb(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    // Skia wants premultiplied BGRA bytes.
    val bytes = ByteArray(width * height * 4)
    for (i in pixels.indices) {
        val c = pixels[i]
        val a = c ushr 24
        bytes[4 * i] = ((c and 0xFF) * a / 255).toByte()
        bytes[4 * i + 1] = (((c shr 8) and 0xFF) * a / 255).toByte()
        bytes[4 * i + 2] = (((c shr 16) and 0xFF) * a / 255).toByte()
        bytes[4 * i + 3] = a.toByte()
    }
    val bitmap = Bitmap()
    bitmap.allocPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL))
    bitmap.installPixels(bytes)
    bitmap.setImmutable()
    return bitmap.asComposeImageBitmap()
}

/**
 * A brush that paints [image] with bilinear filtering. Compose's own ImageShader samples
 * nearest-neighbour on Skia, which makes moving balls snap to whole pixels.
 */
internal actual fun smoothImageBrush(image: ImageBitmap): ShaderBrush {
    val skImage = org.jetbrains.skia.Image.makeFromBitmap(image.asSkiaBitmap())
    return ShaderBrush(skImage.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null).asComposeShader())
}
