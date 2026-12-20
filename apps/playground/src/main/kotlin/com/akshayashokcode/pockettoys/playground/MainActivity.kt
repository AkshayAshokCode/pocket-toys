package com.akshayashokcode.pockettoys.playground

import com.akshayashokcode.pockettoys.App
import com.akshayashokcode.pockettoys.Game
import com.akshayashokcode.pockettoys.GameActivity
import com.akshayashokcode.pockettoys.board.RenderLayers

class MainActivity : GameActivity({ services, x ->
    // Debug: switch drawn layers off to measure their cost, e.g. `--ez sheen false`.
    fun on(key: String) = x?.getBoolean(key, true) ?: true
    val layers = RenderLayers(
        background = on("background"), balls = on("balls"), streaks = on("streaks"),
        sheen = on("sheen"), edge = on("edge"), perfGraph = on("perfGraph"),
    )
    // Debug: `--es game RING_TOSS` opens a game straight away.
    val startGame = x?.getString("game")?.let { name -> Game.entries.firstOrNull { it.name == name } }
    App(services, layers, startGame)
})
