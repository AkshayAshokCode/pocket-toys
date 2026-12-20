package com.akshayashokcode.pockettoys.copyme

import androidx.compose.runtime.Composable
import com.akshayashokcode.pockettoys.GameHost
import com.akshayashokcode.pockettoys.platform.PlatformServices

/** CopyMe on its own, as a whole app: no menu, back leaves the app. */
@Composable
fun CopyMeApp(services: PlatformServices) = GameHost(services) { mixer, theme, back ->
    CopyMeGame(services, mixer, theme, back)
}
