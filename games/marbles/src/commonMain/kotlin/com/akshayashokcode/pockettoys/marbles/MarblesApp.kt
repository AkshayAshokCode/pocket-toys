package com.akshayashokcode.pockettoys.marbles

import androidx.compose.runtime.Composable
import com.akshayashokcode.pockettoys.GameHost
import com.akshayashokcode.pockettoys.platform.PlatformServices

/** Marbles on its own, as a whole app: no menu, back leaves the app. */
@Composable
fun MarblesApp(services: PlatformServices) = GameHost(services) { mixer, theme, back ->
    MarblesGame(services, mixer, theme, back)
}
