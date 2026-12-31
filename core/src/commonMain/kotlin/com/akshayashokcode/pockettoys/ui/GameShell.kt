package com.akshayashokcode.pockettoys.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import com.akshayashokcode.pockettoys.Collection
import com.akshayashokcode.pockettoys.DailyRecord
import com.akshayashokcode.pockettoys.Days
import com.akshayashokcode.pockettoys.Targets
import com.akshayashokcode.pockettoys.UnlockSet
import com.akshayashokcode.pockettoys.totalStars
import com.akshayashokcode.pockettoys.GameHost
import com.akshayashokcode.pockettoys.Progress
import com.akshayashokcode.pockettoys.Units
import com.akshayashokcode.pockettoys.audio.Mixer
import com.akshayashokcode.pockettoys.platform.PlatformServices
import kotlinx.coroutines.delay
import kotlin.math.min

private enum class Screen { TITLE, HOW_TO, LEVELS, DAILY, COLLECTION, GAME }

/** What the game screen plays: the level list (from [Progress]), or one day's daily puzzle. */
class Session(
    /** The day of the daily puzzle (see [Days]), or -1 for the levels. */
    val dailyDay: Int,
) {
    val isDaily: Boolean get() = dailyDay >= 0
}

/** Today, as the player's clock has it (plus the debug day shift). */
fun today(services: PlatformServices): Int = Days.today(services.utcOffsetSeconds()) + services.dayShift

/**
 * A whole single-game app: the title screen, how to play (once, before the first game,
 * and from the ? button), the level list, the daily puzzle, the collection, and the game.
 * Back steps out one screen at a time; from the title it leaves the app.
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
    targets: List<Targets>,
    dailyTargets: (day: Int) -> Targets,
    unlocks: List<UnlockSet>,
    unlockPreview: @Composable (set: UnlockSet, index: Int, modifier: Modifier) -> Unit,
    titleLines: List<String>,
    tagline: String,
    hero: @Composable (Modifier) -> Unit,
    howTo: List<HowToPage>,
    game: @Composable (mixer: Mixer?, back: BackHandlers, session: Session, onHome: () -> Unit) -> Unit,
) = GameHost(services) { mixer, _, back ->
    val store = services.store
    // Debug launches with a level go straight into the game.
    var screen by remember { mutableStateOf(if (services.startLevel >= 0) Screen.GAME else Screen.TITLE) }
    var session by remember { mutableStateOf(Session(-1)) }
    var page by remember { mutableIntStateOf(0) }
    var sound by remember { mutableStateOf(Settings.soundOn(store)) }
    var vibration by remember { mutableStateOf(Settings.vibrationOn(store)) }
    // Re-read on every screen change: the game writes progress, and midnight may have passed.
    val progress = remember(screen) { Progress(store, levelNames.size, services.unlockAll, prefix = progressPrefix) }
    var day by remember(screen) { mutableIntStateOf(today(services)) }
    LaunchedEffect(screen) {
        // A screen left open past midnight, or overnight in the background, moves on to the new puzzle.
        while (screen != Screen.GAME) {
            delay(1000L)
            day = today(services)
        }
    }
    val daily = remember(screen, day) { DailyRecord(store, progressPrefix, day) }
    val collection = remember(screen) { Collection(store, progressPrefix, unlocks, services.unlockAll) }
    val stars = totalStars(progress, targets, daily.totalStars)

    fun play(s: Session) {
        session = s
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
                    extras = TitleExtras(stars, Days.number(day), daily.solvedToday, daily.streak, collection.hasNew(stars)),
                    soundOn = sound, vibrationOn = vibration,
                    onPlay = { play(Session(-1)) },
                    onLevels = { screen = Screen.LEVELS },
                    onDaily = { screen = Screen.DAILY },
                    onCollection = { screen = Screen.COLLECTION },
                    onHelp = { page = 0; session = Session(-1); screen = Screen.HOW_TO },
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
                u, style, levelNames, progress, targets, progress.current,
                onPick = { i -> progress.current = i; play(Session(-1)) },
                onClose = { screen = Screen.TITLE },
            )
            Screen.DAILY -> DailyScreen(
                u, style, Days.number(day), daily, dailyTargets(day),
                secondsToNext = { Days.secondsToMidnight(services.utcOffsetSeconds()) },
                onPlay = { play(Session(day)) },
                onClose = { screen = Screen.TITLE },
            )
            Screen.COLLECTION -> CollectionScreen(u, style, collection, stars, unlockPreview) { screen = Screen.TITLE }
            Screen.GAME -> game(mixer, back, session) { screen = Screen.TITLE }
        }
    }
}
