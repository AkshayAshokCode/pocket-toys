package com.akshayashokcode.pockettoys

import androidx.compose.runtime.Composable
import com.akshayashokcode.pockettoys.board.RenderLayers
import com.akshayashokcode.pockettoys.engine.BallPuzzleLevels
import com.akshayashokcode.pockettoys.platform.PlatformServices

/**
 * Ball Puzzle on its own, as a whole app: no menu, back leaves the app.
 * [layers] are debug switches for measuring what each drawn layer costs.
 */
@Composable
fun BallPuzzleApp(services: PlatformServices, layers: RenderLayers = RenderLayers()) = GameHost(services) { mixer, _, back ->
    BallPuzzleGame(services, mixer, layers, back, levels = BallPuzzleLevels.ALL, progressPrefix = "ball.", showPerf = false)
}
