package com.akshayashokcode.pockettoys.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * One game's look around its play field: text, buttons, cards and the backdrop behind it
 * all. The play field itself (board, tank) draws in its own colours.
 */
class AppStyle(
    /** Main text over the backdrop. */
    val ink: Color,
    /** Secondary text over the backdrop: hints, captions. */
    val inkSoft: Color,
    /** Primary buttons (PLAY, NEXT) and highlights. */
    val accent: Color,
    val onAccent: Color,
    /** Round icon buttons and secondary buttons. */
    val chip: Color,
    val onChip: Color,
    /** The tint of clear glass buttons: keep it faint, but enough for [onChip] to read. */
    val glass: Color,
    /** How much of the background a primary glass button hides. */
    val accentGlass: Float = 0.6f,
    /** Solid wood or metal buttons in place of glass; null for glass. */
    val buttons: ToyButtons? = null,
    /** Cards and sheets (level complete, how to play). */
    val panel: Color,
    val onPanel: Color,
    val onPanelSoft: Color,
    /** Dims the game behind a card. */
    val scrim: Color = Color(0x8C000000),
    /** Confetti colours. */
    val confetti: List<Color> = listOf(
        Color(0xFFE84A5F), Color(0xFFFFC93C), Color(0xFF4CC38A), Color(0xFF3D7BFD), Color(0xFFA66CFF), Color(0xFFFF8A3D),
    ),
    /** Stars: gold, unless a game wants its own. */
    val star: Color = Color(0xFFFFB627),
    /** Fills the screen behind everything: the toy's surroundings. */
    val backdrop: @Composable () -> Unit,
)
