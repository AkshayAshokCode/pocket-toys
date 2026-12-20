package com.akshayashokcode.pockettoys.board

/**
 * Debug switches for each drawn layer, to measure what each one costs on a device.
 * On Android, set them at launch with intent extras (see MainActivity), e.g.
 * `adb shell am start -n com.akshayashokcode.pockettoys/.MainActivity --ez sheen false`.
 */
data class RenderLayers(
    /** The cached frame, shadow, board, grain and dimples. */
    val background: Boolean = true,
    /** Balls, their shadows and highlights. */
    val balls: Boolean = true,
    /** The two diagonal glare streaks. */
    val streaks: Boolean = true,
    /** The large soft sheen on the glass. */
    val sheen: Boolean = true,
    /** The faint bright rim of the glass. */
    val edge: Boolean = true,
    /** The frame-time bar graph at the top. */
    val perfGraph: Boolean = true,
) {
    override fun toString(): String = buildList {
        if (!background) add("background")
        if (!balls) add("balls")
        if (!streaks) add("streaks")
        if (!sheen) add("sheen")
        if (!edge) add("edge")
        if (!perfGraph) add("perfGraph")
    }.let { if (it.isEmpty()) "all layers" else "off: " + it.joinToString(", ") }
}
