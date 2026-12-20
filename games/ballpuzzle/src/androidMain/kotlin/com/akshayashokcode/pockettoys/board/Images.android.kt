package com.akshayashokcode.pockettoys.board

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap

internal actual fun imageFromArgb(pixels: IntArray, width: Int, height: Int): ImageBitmap =
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

/** On Android, Compose's paint filters bitmaps bilinearly already. */
internal actual fun smoothImageBrush(image: ImageBitmap): ShaderBrush =
    ShaderBrush(ImageShader(image, TileMode.Clamp, TileMode.Clamp))
