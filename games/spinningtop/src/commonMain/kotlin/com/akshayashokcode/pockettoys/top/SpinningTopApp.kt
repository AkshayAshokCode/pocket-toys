package com.akshayashokcode.pockettoys.top

import androidx.compose.runtime.Composable
import com.akshayashokcode.pockettoys.GameHost
import com.akshayashokcode.pockettoys.platform.PlatformServices

/** SpinningTop on its own, as a whole app: no menu, back leaves the app. */
@Composable
fun SpinningTopApp(services: PlatformServices) = GameHost(services) { mixer, theme, back ->
    SpinningTopGame(services, mixer, theme, back)
}
