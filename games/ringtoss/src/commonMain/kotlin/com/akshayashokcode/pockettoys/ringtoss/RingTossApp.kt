package com.akshayashokcode.pockettoys.ringtoss

import androidx.compose.runtime.Composable
import com.akshayashokcode.pockettoys.engine.ringtoss.RingLevels
import com.akshayashokcode.pockettoys.platform.PlatformServices
import com.akshayashokcode.pockettoys.ui.GameShell

/** Ring Toss as a whole app: title screen, how to play, level list and the game. */
@Composable
fun RingTossApp(services: PlatformServices) = GameShell(
    services,
    style = RingTossStyle,
    progressPrefix = "rings.",
    levelNames = RingLevels.ALL.map { it.name },
    titleLines = listOf("RING", "TOSS"),
    tagline = "The water toy from the summer holidays",
    hero = { RingTossHero(it) },
    howTo = RingTossHowTo,
) { mixer, back, onHome ->
    RingTossGame(services, mixer, back, onExit = onHome)
}
