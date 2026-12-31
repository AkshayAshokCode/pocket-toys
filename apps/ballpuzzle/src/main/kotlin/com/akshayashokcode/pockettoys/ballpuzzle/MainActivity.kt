package com.akshayashokcode.pockettoys.ballpuzzle

import com.akshayashokcode.pockettoys.BallPuzzleApp
import com.akshayashokcode.pockettoys.GameActivity
import com.akshayashokcode.pockettoys.board.RenderLayers

class MainActivity : GameActivity(darkBackdrop = true, content = { services, x ->
    // Debug: switch drawn layers off to measure their cost, e.g. `--ez sheen false`.
    fun on(key: String) = x?.getBoolean(key, true) ?: true
    val layers = RenderLayers(
        background = on("background"), balls = on("balls"), streaks = on("streaks"),
        sheen = on("sheen"), edge = on("edge"), perfGraph = on("perfGraph"),
    )
    BallPuzzleApp(services, layers)
})
