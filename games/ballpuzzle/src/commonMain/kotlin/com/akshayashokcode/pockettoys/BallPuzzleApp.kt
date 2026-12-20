package com.akshayashokcode.pockettoys

import androidx.compose.runtime.Composable
import com.akshayashokcode.pockettoys.board.RenderLayers
import com.akshayashokcode.pockettoys.engine.BallPuzzleLevels
import com.akshayashokcode.pockettoys.platform.PlatformServices
import com.akshayashokcode.pockettoys.ui.GameShell

/**
 * Ball Puzzle as a whole app: title screen, how to play, level list and the game.
 * [layers] are debug switches for measuring what each drawn layer costs.
 */
@Composable
fun BallPuzzleApp(services: PlatformServices, layers: RenderLayers = RenderLayers()) = GameShell(
    services,
    style = BallPuzzleStyle,
    progressPrefix = "ball.",
    levelNames = BallPuzzleLevels.ALL.map { it.name },
    titleLines = listOf("BALL", "PUZZLE"),
    tagline = "The pocket puzzle with the steel balls",
    hero = { BallPuzzleHero(it) },
    howTo = BallPuzzleHowTo,
) { mixer, back, onHome ->
    BallPuzzleGame(
        services, mixer, layers, back, levels = BallPuzzleLevels.ALL, progressPrefix = "ball.", showPerf = false, onExit = onHome,
    )
}
