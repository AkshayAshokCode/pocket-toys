package com.akshayashokcode.pockettoys.engine.copyme

import kotlin.random.Random

/**
 * One Copy Me level. The toy plays a sequence; repeat it. Each correct round adds a
 * step, starting from [startLength], until you've repeated [length] steps.
 *
 * @property stepSeconds how long each step of the playback lights up (gaps are a third of it)
 * @property backwards repeat the sequence last step first
 * @property soundOnly the playback doesn't light the pads: listen for the notes
 * @property shuffle the pads swap places after every round
 */
class CopyLevel(
    val name: String,
    val pads: Int,
    val length: Int,
    val stepSeconds: Float,
    val startLength: Int = 2,
    val backwards: Boolean = false,
    val soundOnly: Boolean = false,
    val shuffle: Boolean = false,
    val hint: String = "",
)

object CopyLevels {
    val ALL: List<CopyLevel> = listOf(
        CopyLevel("Hello", pads = 4, length = 3, stepSeconds = 0.6f, startLength = 1, hint = "watch, then copy"),
        CopyLevel("Getting Warm", pads = 4, length = 5, stepSeconds = 0.55f),
        CopyLevel("Quick Fingers", pads = 4, length = 7, stepSeconds = 0.42f),
        CopyLevel("Five Pads", pads = 5, length = 6, stepSeconds = 0.5f, hint = "a new colour joins"),
        CopyLevel("Backwards", pads = 4, length = 5, stepSeconds = 0.5f, backwards = true, hint = "copy it last note first"),
        CopyLevel("Six Pads", pads = 6, length = 7, stepSeconds = 0.45f, startLength = 3),
        CopyLevel("Shuffle", pads = 4, length = 6, stepSeconds = 0.5f, shuffle = true, hint = "the pads move after each round"),
        CopyLevel("Listen Closely", pads = 4, length = 6, stepSeconds = 0.55f, soundOnly = true, hint = "no lights: follow the notes"),
        CopyLevel("Speed Up", pads = 4, length = 9, stepSeconds = 0.34f, startLength = 3),
        CopyLevel("Long Song", pads = 6, length = 10, stepSeconds = 0.36f, startLength = 4),
        CopyLevel("Mirror Six", pads = 6, length = 8, stepSeconds = 0.4f, startLength = 3, backwards = true, hint = "six pads, backwards"),
        CopyLevel("Grand Finale", pads = 6, length = 12, stepSeconds = 0.32f, startLength = 4, shuffle = true, hint = "fast, long, and the pads move"),
    )
}

/** What happened, for sound, light and haptics. */
interface CopyEvents {
    /** A pad sounds (and lights, unless the level is sound-only during playback). */
    fun note(pad: Int) {}
    fun wrong() {}
    /** A round repeated correctly; [length] steps done. */
    fun roundDone(length: Int, of: Int) {}
    fun lifeLost(left: Int) {}
    fun solved(seconds: Float) {}
    fun failed() {}

    companion object {
        val None: CopyEvents = object : CopyEvents {}
    }
}

/**
 * The memory-sequence toy. Plays a growing sequence of pads; the player repeats it.
 * A wrong press costs a life and replays the same round; three lives a level.
 */
class CopyMe(
    var events: CopyEvents = CopyEvents.None,
    private val random: Random = Random.Default,
    level: CopyLevel = CopyLevels.ALL[0],
) {
    enum class Phase { READY, SHOWING, INPUT, GOOD, BAD, SOLVED, FAILED }

    var level: CopyLevel = level; private set
    var phase = Phase.READY; private set
    /** The whole song for this level; the first [roundLength] steps are in play. */
    private var song = IntArray(0)
    var roundLength = 0; private set
    /** How many steps the player has entered this round. */
    var entered = 0; private set
    var lives = LIVES; private set
    var elapsed = 0f; private set

    /** Which pad is lit right now (-1 none). During sound-only playback nothing lights. */
    var lit = -1; private set
    /** Pad → slot on the toy (they move in shuffle levels). */
    val slotOf = IntArray(MAX_PADS) { it }

    private var timer = 0f
    private var showIndex = 0
    private var litTimer = 0f

    init {
        load(level)
    }

    fun load(level: CopyLevel) {
        this.level = level
        restart()
    }

    fun restart() {
        song = IntArray(level.length)
        // No pad three times in a row: that's dull, not hard.
        for (i in song.indices) {
            var p: Int
            do p = random.nextInt(level.pads) while (i >= 2 && song[i - 1] == p && song[i - 2] == p)
            song[i] = p
        }
        for (i in slotOf.indices) slotOf[i] = i
        roundLength = level.startLength.coerceAtMost(level.length)
        lives = LIVES
        elapsed = 0f
        entered = 0
        lit = -1
        phase = Phase.READY
        timer = READY_TIME
    }

    /** The step the player must press [k]-th this round (accounts for backwards levels). */
    fun expected(k: Int): Int = if (level.backwards) song[roundLength - 1 - k] else song[k]

    /** The pad shown [k]-th in playback. */
    fun shown(k: Int): Int = song[k]

    val isPlayersTurn: Boolean get() = phase == Phase.INPUT

    fun advance(dt: Float) {
        if (phase != Phase.SOLVED && phase != Phase.FAILED && phase != Phase.READY) elapsed += dt
        if (litTimer > 0f) {
            litTimer -= dt
            if (litTimer <= 0f && phase == Phase.INPUT) lit = -1
        }
        when (phase) {
            Phase.READY -> { timer -= dt; if (timer <= 0f) startShowing() }
            Phase.SHOWING -> {
                timer -= dt
                if (timer > 0f) return
                if (inGap || showIndex == 0 && !started) {
                    // Next step lights for stepSeconds.
                    started = true
                    inGap = false
                    if (showIndex >= roundLength) {
                        lit = -1
                        phase = Phase.INPUT
                        entered = 0
                        return
                    }
                    val pad = song[showIndex]
                    lit = if (level.soundOnly) -1 else pad
                    events.note(pad)
                    timer = level.stepSeconds
                } else {
                    // Step over: a short dark gap.
                    lit = -1
                    showIndex++
                    inGap = true
                    timer = level.stepSeconds / 3f
                }
            }
            Phase.GOOD, Phase.BAD -> {
                timer -= dt
                if (timer <= 0f) startShowing()
            }
            else -> {}
        }
    }

    private var inGap = false
    private var started = false

    private fun startShowing() {
        if (level.shuffle && phase == Phase.GOOD) shuffleSlots()
        phase = Phase.SHOWING
        showIndex = 0
        lit = -1
        inGap = false
        started = false
        timer = LEAD_IN
    }

    private fun shuffleSlots() {
        val n = level.pads
        for (i in n - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val t = slotOf[i]; slotOf[i] = slotOf[j]; slotOf[j] = t
        }
    }

    /** The player pressed [pad]. Ignored except on the player's turn. */
    fun press(pad: Int) {
        if (phase != Phase.INPUT) return
        lit = pad
        litTimer = PRESS_LIGHT
        if (pad != expected(entered)) {
            events.wrong()
            lives--
            events.lifeLost(lives)
            if (lives <= 0) {
                phase = Phase.FAILED
                events.failed()
            } else {
                phase = Phase.BAD
                timer = BAD_TIME
            }
            return
        }
        events.note(pad)
        entered++
        if (entered < roundLength) return
        events.roundDone(roundLength, level.length)
        if (roundLength >= level.length) {
            phase = Phase.SOLVED
            events.solved(elapsed)
        } else {
            roundLength++
            phase = Phase.GOOD
            timer = GOOD_TIME
        }
    }

    companion object {
        const val MAX_PADS = 6
        const val LIVES = 3
        const val READY_TIME = 0.9f
        const val LEAD_IN = 0.35f
        const val GOOD_TIME = 0.7f
        const val BAD_TIME = 1.1f
        const val PRESS_LIGHT = 0.22f
    }
}
