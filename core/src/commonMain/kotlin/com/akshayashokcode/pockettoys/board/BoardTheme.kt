package com.akshayashokcode.pockettoys.board

import androidx.compose.ui.graphics.Color

/**
 * Everything that makes a board look like a material. A new theme (wood, printed
 * card, enamel tin) is new data, not new code. Defaults are the Godot prototype's
 * neutral placeholder (scripts/board_theme.gd).
 */
data class BoardTheme(
    val background: Color = Color(0xFF15171B),
    val frame: Color = Color(0xFF2F343C),
    val board: Color = Color(0xFFD8D1C2),
    val boardLip: Color = Color(0xFFB3A993),
    val hole: Color = Color(0xFF3B342C),
    val holeRim: Color = Color(0xFFFBF7EE),
    val ballTint: Color = Color.White,
    /** Maze walls: a raised strip of the board's own material. */
    val wallTop: Color = Color(0xFFE9E3D6),
    val wallSide: Color = Color(0xFF9C9079),
    /** Pegs are brass; bumpers are a rubber ring around a brass cap. */
    val post: Color = Color(0xFFC9A04A),
    val postDark: Color = Color(0xFF7A5A1E),
    val bumper: Color = Color(0xFFB8463A),
    /** The dark inside of a hole right through the board. */
    val trap: Color = Color(0xFF0D0B09),
    val text: Color = Color(0xFFE9E4D8),
    val accent: Color = Color(0xFFE0B45A),
    val glareTint: Color = Color(1f, 0.98f, 0.94f),
    /** Strength of the tilt-reactive glass glare over the board. Stronger washed out the board. */
    val glareStrength: Float = 0.18f,
    /** Strength of the fine surface grain. */
    val grainStrength: Float = 0.05f,
    /** The painted path on maze boards, and its checkpoint flags. */
    val guide: Color = Color(0xFF3A2A1A),
    val flag: Color = Color(0xFFC8402E),
    /** A checkpoint flag once the ball has reached it. */
    val flagDone: Color = Color(0xFF2FA84F),
) {
    companion object {
        /** The wooden tilt-maze: pale maple board, dark walnut frame, brass-free. */
        val WOOD = BoardTheme(
            background = Color(0xFF1A140F),
            frame = Color(0xFF5A3520),
            board = Color(0xFFE2C393),
            boardLip = Color(0xFFB98D5A),
            hole = Color(0xFF4A3018),
            holeRim = Color(0xFFF6E4C4),
            wallTop = Color(0xFFCFA36B),
            wallSide = Color(0xFF8A5E33),
            trap = Color(0xFF0B0704),
            text = Color(0xFFF1E3CC),
            accent = Color(0xFFE6A84E),
            glareStrength = 0.14f,
            grainStrength = 0.09f,
        )
    }
}
