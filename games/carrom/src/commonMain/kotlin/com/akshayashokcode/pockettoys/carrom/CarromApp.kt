package com.akshayashokcode.pockettoys.carrom

import androidx.compose.runtime.Composable
import com.akshayashokcode.pockettoys.GameHost
import com.akshayashokcode.pockettoys.platform.PlatformServices

/** Carrom on its own, as a whole app: no menu, back leaves the app. */
@Composable
fun CarromApp(services: PlatformServices) = GameHost(services) { mixer, theme, back ->
    CarromGame(services, mixer, theme, back)
}
