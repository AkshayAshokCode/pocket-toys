package com.akshayashokcode.pockettoys

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit

@Composable
fun HudText(text: String, size: TextUnit, color: Color) {
    BasicText(
        text,
        style = TextStyle(color = color, fontSize = size, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
    )
}

fun seconds(s: Float): String {
    val t = (s * 10f).toInt()
    return "${t / 10}.${t % 10} s"
}

/** The system back button goes to whichever screen is showing. */
class BackHandlers {
    /** Returns true if it handled back. */
    var handler: (() -> Boolean)? = null
}

/** Screen-size helpers: design pixels (1080 × 1920 portrait) to sp and dp. */
class Units(val sp: (Float) -> TextUnit, val dp: (Float) -> Dp)
