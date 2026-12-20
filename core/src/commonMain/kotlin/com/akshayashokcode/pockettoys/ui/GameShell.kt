package com.akshayashokcode.pockettoys.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.akshayashokcode.pockettoys.BackHandlers
import com.akshayashokcode.pockettoys.GameHost
import com.akshayashokcode.pockettoys.Progress
import com.akshayashokcode.pockettoys.Units
import com.akshayashokcode.pockettoys.audio.Mixer
import com.akshayashokcode.pockettoys.platform.PlatformServices
import kotlin.math.min

private enum class Screen { TITLE, HOW_TO, LEVELS, GAME }

/**
 * A whole single-game app: the title screen, how to play (once, before the first game,
 * and from the ? button), the level list, and the game. Back steps out one screen at a
 * time; from the title it leaves the app.
 *
 * The game must read its starting level from a [Progress] with the same [progressPrefix]
 * (`progress.current`), and call `onHome` to come back to the title.
 */
@Composable
fun GameShell(
    services: PlatformServices,
    style: AppStyle,
    progressPrefix: String,
    levelNames: List<String>,
    titleLines: List<String>,
    tagline: String,
    hero: @Composable (Modifier) -> Unit,
    howTo: List<HowToPage>,
    game: @Composable (mixer: Mixer?, back: BackHandlers, onHome: () -> Unit) -> Unit,
) = GameHost(services) { mixer, _, back ->
    val store = services.store
    // Debug launches with a level go straight into the game.
    var screen by remember { mutableStateOf(if (services.startLevel >= 0) Screen.GAME else Screen.TITLE) }
    var page by remember { mutableIntStateOf(0) }
    var sound by remember { mutableStateOf(Settings.soundOn(store)) }
    var vibration by remember { mutableStateOf(Settings.vibrationOn(store)) }
    val progress = remember(screen) { Progress(store, levelNames.size, services.unlockAll, prefix = progressPrefix) }

    fun play() {
        if (Settings.seen(store, progressPrefix + "howto")) {
            screen = Screen.GAME
        } else {
            page = 0
            screen = Screen.HOW_TO
        }
    }

    if (screen != Screen.GAME) {
        DisposableEffect(screen) {
            back.handler = {
                if (screen == Screen.TITLE) false else { screen = Screen.TITLE; true }
            }
            onDispose { back.handler = null }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val unit = min(constraints.maxWidth / 1080f, constraints.maxHeight / 1920f)
        fun sp(px: Float): TextUnit = with(density) { (px * unit).toSp() }
        fun dp(px: Float): Dp = with(density) { (px * unit).toDp() }
        val u = Units(::sp, ::dp)

        when (screen) {
            Screen.TITLE -> {
                val started = progress.current > 0 || progress.best(0) != null
                val cur = progress.current
                TitleScreen(
                    u, style, titleLines, tagline, hero,
                    continueCaption = if (started) "Level ${cur + 1} · ${levelNames[cur]}" else "",
                    soundOn = sound, vibrationOn = vibration,
                    onPlay = ::play,
                    onLevels = { screen = Screen.LEVELS },
                    onHelp = { page = 0; screen = Screen.HOW_TO },
                    onSound = { sound = !sound; Settings.setSound(store, sound) },
                    onVibration = { vibration = !vibration; Settings.setVibration(store, vibration) },
                )
            }
            Screen.HOW_TO -> HowTo(
                u, style, howTo, page,
                onNext = {
                    if (page < howTo.lastIndex) page++ else {
                        Settings.markSeen(store, progressPrefix + "howto")
                        screen = Screen.GAME
                    }
                },
                onSkip = {
                    Settings.markSeen(store, progressPrefix + "howto")
                    screen = Screen.GAME
                },
            )
            Screen.LEVELS -> LevelGrid(
                u, style, levelNames, progress, progress.current,
                onPick = { i -> progress.current = i; play() },
                onClose = { screen = Screen.TITLE },
            )
            Screen.GAME -> game(mixer, back) { screen = Screen.TITLE }
        }
    }
}
