package com.akshayashokcode.pockettoys

import com.akshayashokcode.pockettoys.audio.SoundSink
import com.akshayashokcode.pockettoys.audio.Sfx
import com.akshayashokcode.pockettoys.engine.BoardEvents
import com.akshayashokcode.pockettoys.engine.Depth
import com.akshayashokcode.pockettoys.engine.DexterityBoard
import com.akshayashokcode.pockettoys.engine.Tuning
import com.akshayashokcode.pockettoys.platform.HapticKind
import com.akshayashokcode.pockettoys.platform.HapticsOut
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.time.TimeSource

/**
 * Turns board events into sounds and haptic pulses, with the prototype's rules
 * (scripts/main.gd _connect_feedback, audio_fx.gd, haptics.gd):
 * volumes on a square curve so small bumps are much quieter than hard hits, bumps
 * below a threshold silent, and a minimum gap per sound so piles of balls don't buzz.
 * Basic Android motors ignore amplitude and very short pulses: sound must carry the
 * feel on its own, and haptics add to it.
 */
class Feedback(
    private val tuning: Tuning,
    private val sound: SoundSink?,
    private val haptics: HapticsOut?,
    /** Rolling rumble: brightness range and level. Steel on card is brighter; on wood, lower. */
    private val rollLowHz: Float = 450f,
    private val rollHighHz: Float = 1300f,
    private val rollLevel: Float = 0.35f,
    private val now: () -> Double = monotonicSeconds(),
    private val random: Random = Random.Default,
) : BoardEvents {
    private val lastSound = DoubleArray(Sfx.entries.size) { -1.0 }
    private val lastPulse = DoubleArray(HapticKind.entries.size) { -1.0 }
    private var winAt = -1.0
    private var winStep = 0

    fun play(sfx: Sfx, volume: Float, pitch: Float = 1f) {
        val v = volume.coerceIn(0f, 1f) * tuning.sfxVolume
        if (v <= 0.01f) return
        val t = now()
        if (t - lastSound[sfx.ordinal] < MIN_GAP[sfx.ordinal]) return
        lastSound[sfx.ordinal] = t
        sound?.play(sfx, v, pitch * (0.98f + random.nextFloat() * 0.04f))
    }

    fun pulse(kind: HapticKind, ms: Int, strength: Float, minGap: Double = 0.03) {
        if (!tuning.haptics) return
        val t = now()
        if (t - lastPulse[kind.ordinal] < minGap) return
        lastPulse[kind.ordinal] = t
        haptics?.pulse(kind, strength.coerceIn(0.05f, 1f), ms)
    }

    override fun seated(depth: Depth) {
        val d = depth.ordinal
        play(Sfx.SEAT, 0.7f + 0.1f * d, 1.05f - 0.05f * d)
        pulse(HapticKind.SEAT, 14 + 6 * d, 0.55f + 0.2f * d, 0.05)
    }

    override fun released(depth: Depth) {
        play(Sfx.RELEASE, 0.5f, 1f - 0.06f * depth.ordinal)
        pulse(HapticKind.RELEASE, 10, 0.35f, 0.05)
    }

    override fun wallHit(strength: Float) {
        val s = strength
        if (s < 0.1f) return
        play(Sfx.WALL, 0.1f + 0.8f * s * s, 0.95f + 0.1f * s)
        if (s > 0.2f) pulse(HapticKind.WALL, (6 + 14 * s).toInt(), 0.3f + 0.6f * s, 0.04)
    }

    override fun ballHit(strength: Float) {
        val s = strength
        if (s < 0.08f) return
        play(Sfx.CLACK, 0.08f + 0.6f * s * s, 0.97f + 0.08f * s)
        if (s > 0.2f) pulse(HapticKind.CLACK, 6, 0.3f + 0.4f * s, 0.04)
    }

    override fun lipHit(strength: Float) {
        if (strength < 0.15f) return
        play(Sfx.LIP, 0.1f + 0.3f * strength)
        pulse(HapticKind.LIP, 4, 0.2f, 0.05)
    }

    override fun postHit(strength: Float, bumper: Boolean) {
        val s = strength
        if (bumper) {
            play(Sfx.BUMPER, 0.35f + 0.5f * s, 0.95f + 0.1f * s)
            pulse(HapticKind.WALL, 18, 0.5f + 0.4f * s, 0.05)
        } else {
            if (s < 0.08f) return
            play(Sfx.PEG, 0.1f + 0.7f * s * s, 0.97f + 0.06f * s)
            if (s > 0.2f) pulse(HapticKind.CLACK, 6, 0.3f + 0.5f * s, 0.04)
        }
    }

    override fun checkpoint() {
        play(Sfx.PEG, 0.7f, 1.5f)
        pulse(HapticKind.SEAT, 25, 0.5f, 0.0)
    }

    override fun trapped() {
        play(Sfx.DROP, 0.8f)
        pulse(HapticKind.RELEASE, 40, 0.7f, 0.1)
    }

    override fun whirled() {
        play(Sfx.WHOOSH, 0.8f)
        pulse(HapticKind.RELEASE, 60, 0.8f, 0.1)
    }

    override fun splashed(strength: Float) {
        play(Sfx.SPLASH, 0.35f + 0.4f * strength)
        pulse(HapticKind.LIP, 8, 0.25f, 0.1)
    }

    override fun teleported() {
        play(Sfx.WARP, 0.7f)
        pulse(HapticKind.SEAT, 20, 0.5f, 0.1)
    }

    override fun doorOpened() {
        play(Sfx.LATCH, 0.8f)
        pulse(HapticKind.SEAT, 25, 0.6f, 0.0)
    }

    override fun warning(intensity: Float) {
        play(Sfx.WARN, 0.15f + 0.35f * intensity)
        pulse(HapticKind.WARN, 5, 0.15f + 0.25f * intensity, 0.05)
    }

    override fun solved(seconds: Float) {
        play(Sfx.SOLVED, 0.9f)
        pulse(HapticKind.WIN, 30, 1f, 0.0)
        winAt = now()
        winStep = 1
    }

    /** Once per frame: the rolling sound (silent while [paused]) and the rest of the win pattern. Allocates nothing. */
    fun update(board: DexterityBoard, paused: Boolean = false) {
        // Rolling follows the fastest free ball (loudness) and the average speed (brightness).
        var fastest = 0f
        var total = 0f
        var moving = 0
        val balls = board.balls
        for (i in 0 until balls.size) {
            val b = balls[i]
            if (b.isSeated || b.isAway) continue
            val s = sqrt(b.vx * b.vx + b.vy * b.vy)
            if (s > fastest) fastest = s
            if (s > 15f) { total += s; moving++ }
        }
        val rollAmount = (fastest / 700f).coerceIn(0f, 1f)
        val rollSpeed = (total / maxOf(moving, 1) / 1100f).coerceIn(0f, 1f)
        // Quiet below a gentle roll, then rises smoothly: slow drifts stay silent.
        val amount = ((rollAmount - 0.06f) / 0.94f).coerceIn(0f, 1f)
        val target = amount.pow(1.6f) * rollLevel * tuning.rollVolume * tuning.sfxVolume * (if (paused) 0f else 1f)
        sound?.setRoll(target, rollLowHz + (rollHighHz - rollLowHz) * rollSpeed)

        // Win: three pulses, 110 ms apart, the last one longer.
        if (winStep > 0) {
            val t = now() - winAt
            if (winStep == 1 && t >= 0.11) { pulse(HapticKind.WIN, 30, 1f, 0.0); winStep = 2 }
            if (winStep == 2 && t >= 0.22) { pulse(HapticKind.WIN, 70, 0.8f, 0.0); winStep = 0 }
        }
    }

    private companion object {
        /** Shortest time between two plays of the same sound, in seconds, by [Sfx] order. */
        val MIN_GAP = doubleArrayOf(0.04, 0.06, 0.05, 0.08, 0.1, 0.05, 0.0, 0.05, 0.08, 0.2, 0.02, 0.05, 0.06, 0.08, 0.0, 0.2, 0.03, 0.025, 0.2, 0.25, 0.1, 0.1)

        fun monotonicSeconds(): () -> Double {
            val start = TimeSource.Monotonic.markNow()
            return { start.elapsedNow().inWholeMicroseconds / 1e6 }
        }
    }
}

/** Sends every board event to two listeners. */
class BothEvents(private val a: BoardEvents, private val b: BoardEvents) : BoardEvents {
    override fun seated(depth: Depth) { a.seated(depth); b.seated(depth) }
    override fun released(depth: Depth) { a.released(depth); b.released(depth) }
    override fun wallHit(strength: Float) { a.wallHit(strength); b.wallHit(strength) }
    override fun ballHit(strength: Float) { a.ballHit(strength); b.ballHit(strength) }
    override fun lipHit(strength: Float) { a.lipHit(strength); b.lipHit(strength) }
    override fun postHit(strength: Float, bumper: Boolean) { a.postHit(strength, bumper); b.postHit(strength, bumper) }
    override fun trapped() { a.trapped(); b.trapped() }
    override fun checkpoint() { a.checkpoint(); b.checkpoint() }
    override fun whirled() { a.whirled(); b.whirled() }
    override fun splashed(strength: Float) { a.splashed(strength); b.splashed(strength) }
    override fun teleported() { a.teleported(); b.teleported() }
    override fun doorOpened() { a.doorOpened(); b.doorOpened() }
    override fun warning(intensity: Float) { a.warning(intensity); b.warning(intensity) }
    override fun seatedCountChanged(count: Int, total: Int) { a.seatedCountChanged(count, total); b.seatedCountChanged(count, total) }
    override fun solved(seconds: Float) { a.solved(seconds); b.solved(seconds) }
}
