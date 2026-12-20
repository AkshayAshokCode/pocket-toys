package com.akshayashokcode.pockettoys

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.akshayashokcode.pockettoys.audio.Mixer
import com.akshayashokcode.pockettoys.audio.SoundBank
import com.akshayashokcode.pockettoys.board.BoardTheme
import com.akshayashokcode.pockettoys.platform.PlatformServices

/**
 * What every app needs around its game: the sound mixer, the colour theme, the system
 * back button, and sensors and audio started while on screen. Single-game apps wrap their
 * one game in this; the playground wraps its menu of games.
 */
@Composable
fun GameHost(
    services: PlatformServices,
    content: @Composable (mixer: Mixer?, theme: BoardTheme, back: BackHandlers) -> Unit,
) {
    val theme = remember { BoardTheme() }
    val mixer = remember { services.audio?.let { Mixer(SoundBank(it.sampleRate)) } }
    val back = remember { BackHandlers() }

    DisposableEffect(services) {
        if (mixer != null) services.attachAudio(mixer)
        services.resume()
        services.onBack = { back.handler?.invoke() ?: false }
        onDispose {
            services.onBack = null
            services.pause()
        }
    }

    content(mixer, theme, back)
}
