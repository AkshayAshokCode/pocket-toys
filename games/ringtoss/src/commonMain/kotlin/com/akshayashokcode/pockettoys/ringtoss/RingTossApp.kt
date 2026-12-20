package com.akshayashokcode.pockettoys.ringtoss

import androidx.compose.runtime.Composable
import com.akshayashokcode.pockettoys.GameHost
import com.akshayashokcode.pockettoys.platform.PlatformServices

/** RingToss on its own, as a whole app: no menu, back leaves the app. */
@Composable
fun RingTossApp(services: PlatformServices) = GameHost(services) { mixer, theme, back ->
    RingTossGame(services, mixer, theme, back)
}
