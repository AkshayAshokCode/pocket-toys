package com.akshayashokcode.pockettoys

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.akshayashokcode.pockettoys.board.RenderLayers
import com.akshayashokcode.pockettoys.engine.BallPuzzleLevels
import com.akshayashokcode.pockettoys.engine.BallTargets
import com.akshayashokcode.pockettoys.engine.DailyBoards
import com.akshayashokcode.pockettoys.platform.PlatformServices
import com.akshayashokcode.pockettoys.ui.GameShell

/**
 * Ball Puzzle as a whole app: title screen, how to play, level list, daily puzzle,
 * collection and the game. [layers] are debug switches for measuring what each drawn
 * layer costs.
 */
@Composable
fun BallPuzzleApp(services: PlatformServices, layers: RenderLayers = RenderLayers()) {
    remember { BallPuzzleLevels.carryOver(services.store, "ball.") }
    Shell(services, layers)
}

@Composable
private fun Shell(services: PlatformServices, layers: RenderLayers) = GameShell(
    services,
    style = BallPuzzleStyle,
    progressPrefix = "ball.",
    levelNames = BallPuzzleLevels.ALL.map { it.name },
    targets = BallPuzzleLevels.ALL.map { BallTargets.of(it) },
    dailyTargets = { day -> BallTargets.of(DailyBoards.level(day)) },
    unlocks = BallPuzzleUnlocks,
    unlockPreview = { set, i, m -> BallPuzzleUnlockPreview(set, i, m) },
    titleLines = listOf("BALL", "PUZZLE"),
    tagline = "The pocket puzzle with the steel balls",
    hero = { BallPuzzleHero(it) },
    howTo = BallPuzzleHowTo,
) { mixer, back, session, onHome ->
    BallPuzzleGame(
        services, mixer, layers, back, levels = BallPuzzleLevels.ALL, progressPrefix = "ball.", showPerf = false,
        onExit = onHome, session = session,
    )
}
