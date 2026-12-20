package com.akshayashokcode.pockettoys

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.akshayashokcode.pockettoys.engine.BallPuzzleLevels
import com.akshayashokcode.pockettoys.board.BoardTheme
import com.akshayashokcode.pockettoys.board.RenderLayers
import com.akshayashokcode.pockettoys.platform.PlatformServices
import com.akshayashokcode.pockettoys.ringtoss.RingTossGame
import com.akshayashokcode.pockettoys.copyme.CopyMeGame
import com.akshayashokcode.pockettoys.carrom.CarromGame
import com.akshayashokcode.pockettoys.marbles.MarblesGame
import com.akshayashokcode.pockettoys.top.SpinningTopGame
import kotlin.math.min

/** Every toy in the playground. Store names are decided per app at release. */
enum class Game(val title: String, val blurb: String) {
    BALL_PUZZLE("Ball Puzzle", "Tilt the balls into the dimples, past the holes"),
    RING_TOSS("Ring Toss", "Pump the water jets, tilt to land the rings"),
    COPY_ME("Copy Me", "Watch the lights, play the tune back"),
    CARROM("Carrom", "Flick the striker, pot the coins, cover the queen"),
    MARBLES("Marbles", "Knock them out of the ring, or into the pit"),
    SPINNING_TOP("Spinning Top", "Wind it, throw it, tilt it into the rivals"),
}

/**
 * The playground: every toy behind a menu, for trying them out before they become apps
 * of their own. Audio, sensors and settings are shared; only the game on screen runs.
 *
 * @param services the platform's sensors, audio, haptics and storage
 * @param layers debug switches for measuring what each drawn layer costs (ball puzzle)
 * @param startGame debug: open this game straight away
 */
@Composable
fun App(
    services: PlatformServices = PlatformServices(),
    layers: RenderLayers = RenderLayers(),
    startGame: Game? = null,
) = GameHost(services) { mixer, theme, back ->
    var game by remember { mutableStateOf(startGame) }
    val exit = { game = null }
    when (game) {
        null -> GameMenu(theme) { game = it }
        Game.BALL_PUZZLE -> BallPuzzleGame(
            services, mixer, layers, back, levels = BallPuzzleLevels.ALL, progressPrefix = "ball.", showPerf = false, onExit = exit,
        )
        Game.RING_TOSS -> RingTossGame(services, mixer, theme, back, onExit = exit)
        Game.COPY_ME -> CopyMeGame(services, mixer, theme, back, onExit = exit)
        Game.CARROM -> CarromGame(services, mixer, theme, back, onExit = exit)
        Game.MARBLES -> MarblesGame(services, mixer, theme, back, onExit = exit)
        Game.SPINNING_TOP -> SpinningTopGame(services, mixer, theme, back, onExit = exit)
    }
}

/** The first screen: one big card per game. */
@Composable
private fun GameMenu(theme: BoardTheme, onPick: (Game) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(theme.background)) {
        val density = LocalDensity.current
        val unit = min(constraints.maxWidth / 1080f, constraints.maxHeight / 1920f)
        fun sp(px: Float): TextUnit = with(density) { (px * unit).toSp() }
        fun dp(px: Float): Dp = with(density) { (px * unit).toDp() }
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // No collection name yet: that comes after the naming research.
            Spacer(Modifier.height(dp(60f)))
            HudText("PICK A TOY", sp(72f), theme.accent)
            Spacer(Modifier.height(dp(50f)))
            for (g in Game.entries) {
                Box(
                    Modifier.padding(dp(14f)).size(dp(880f), dp(220f))
                        .background(CARD_COLORS[g.ordinal % CARD_COLORS.size], RoundedCornerShape(dp(40f)))
                        .clickable { onPick(g) }
                        .padding(dp(30f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        HudText(g.title.uppercase(), sp(64f), Color(0xFFFFF8EC))
                        Spacer(Modifier.height(dp(12f)))
                        HudText(g.blurb, sp(34f), Color(0xFFFFF8EC).copy(alpha = 0.85f))
                    }
                }
            }
        }
    }
}

/** Toy-box plastics for the menu cards. */
private val CARD_COLORS = listOf(Color(0xFF3F6E8C), Color(0xFFD2573F), Color(0xFF4E8B57), Color(0xFFB98A2E), Color(0xFF8A5A33), Color(0xFF7A4E9A), Color(0xFF2E8A86))
