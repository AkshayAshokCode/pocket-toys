package com.akshayashokcode.pockettoys.ringtoss

import com.akshayashokcode.pockettoys.audio.Sfx
import com.akshayashokcode.pockettoys.audio.SoundSink
import com.akshayashokcode.pockettoys.engine.Tuning
import com.akshayashokcode.pockettoys.engine.ringtoss.RingEvents
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTank
import com.akshayashokcode.pockettoys.platform.HapticKind
import com.akshayashokcode.pockettoys.platform.HapticsOut
import kotlin.random.Random
import kotlin.time.TimeSource

/**
 * Ring toss sound and haptics: the rush of the jets (the mixer's noise channel), bubbles
 * blooping while they run, soft plastic ticks and knocks, and a hollow "tok" plus a pulse
 * when a ring drops over a peg. Same rules as the ball puzzle: quiet bumps stay silent,
 * and each sound has a minimum gap.
 */
class RingFeedback(
    private val tuning: Tuning,
    private val sound: SoundSink?,
    private val haptics: HapticsOut?,
    private val random: Random = Random.Default,
) : RingEvents {
    private val start = TimeSource.Monotonic.markNow()
    private val lastSound = DoubleArray(Sfx.entries.size) { -1.0 }
    private val lastPulse = DoubleArray(HapticKind.entries.size) { -1.0 }
    private var winAt = -1.0
    private var winStep = 0

    private fun now() = start.elapsedNow().inWholeMicroseconds / 1e6

    private fun play(sfx: Sfx, volume: Float, pitch: Float = 1f, gap: Double = 0.05) {
        val v = volume.coerceIn(0f, 1f) * tuning.sfxVolume
        if (v <= 0.01f) return
        val t = now()
        if (t - lastSound[sfx.ordinal] < gap) return
        lastSound[sfx.ordinal] = t
        sound?.play(sfx, v, pitch * (0.97f + random.nextFloat() * 0.06f))
    }

    private fun pulse(kind: HapticKind, ms: Int, strength: Float, gap: Double) {
        if (!tuning.haptics) return
        val t = now()
        if (t - lastPulse[kind.ordinal] < gap) return
        lastPulse[kind.ordinal] = t
        haptics?.pulse(kind, strength.coerceIn(0.05f, 1f), ms)
    }

    /** A jet button went down: a burst of bubbles and a tap under the thumb. */
    fun pressed() {
        play(Sfx.BUBBLE, 0.6f, 0.8f, 0.0)
        pulse(HapticKind.WALL, 12, 0.5f, 0.04)
    }

    override fun ringHit(strength: Float) {
        if (strength < 0.1f) return
        play(Sfx.RING_TICK, 0.15f + 0.6f * strength * strength, 0.95f + 0.1f * strength)
    }

    override fun wallHit(strength: Float) {
        if (strength < 0.1f) return
        play(Sfx.RING_THUD, 0.15f + 0.6f * strength * strength, 0.95f + 0.1f * strength, 0.06)
    }

    override fun pegHit(strength: Float) {
        if (strength < 0.1f) return
        play(Sfx.RING_TICK, 0.1f + 0.4f * strength, 1.2f)
    }

    override fun fishHit(strength: Float) {
        play(Sfx.BUBBLE, 0.3f + 0.4f * strength, 0.6f, 0.15)
        play(Sfx.RING_TICK, 0.2f + 0.4f * strength, 0.8f)
    }

    override fun bounced(strength: Float) {
        play(Sfx.BUMPER, 0.35f + 0.3f * strength, 1.1f, 0.1)
        pulse(HapticKind.WALL, 14, 0.5f, 0.1)
    }

    override fun batted(strength: Float) {
        play(Sfx.RING_THUD, 0.25f + 0.5f * strength, 0.8f, 0.1)
        pulse(HapticKind.WALL, 12, 0.3f + 0.4f * strength, 0.12)
    }

    override fun whirled() {
        play(Sfx.WARN, 0.5f, 0.8f, 0.2)
        pulse(HapticKind.WARN, 20, 0.4f, 0.2)
    }

    override fun spatOut() {
        play(Sfx.RELEASE, 0.7f, 1f, 0.2)
        pulse(HapticKind.RELEASE, 40, 0.8f, 0.2)
    }

    override fun teleported() {
        play(Sfx.DROP, 0.6f, 1.3f, 0.2)
        pulse(HapticKind.SEAT, 18, 0.5f, 0.2)
    }

    override fun erupted() {
        play(Sfx.BUBBLE, 0.8f, 0.5f, 0.2)
        pulse(HapticKind.RELEASE, 30, 0.35f, 0.2)
    }

    override fun threaded() {
        play(Sfx.PEG_TOK, 0.8f, 1f, 0.08)
        pulse(HapticKind.SEAT, 18, 0.7f, 0.08)
    }

    override fun solved(seconds: Float) {
        play(Sfx.SOLVED, 0.9f, 1f, 0.0)
        pulse(HapticKind.WIN, 30, 1f, 0.0)
        winAt = now()
        winStep = 1
    }

    /** Once per frame: the jet rush, bubble bloops, and the rest of the win pattern. */
    fun update(tank: RingTank, dt: Float) {
        val p = tank.jetPower[0] + tank.jetPower[1]
        sound?.setRoll((p * 0.22f).coerceAtMost(0.4f) * tuning.rollVolume * tuning.sfxVolume, 600f + 700f * p.coerceAtMost(1f))
        if (random.nextFloat() < p * dt * 18f) {
            play(Sfx.BUBBLE, 0.12f + 0.3f * random.nextFloat(), 0.75f + random.nextFloat() * 0.9f, 0.02)
        }
        if (winStep > 0) {
            val t = now() - winAt
            if (winStep == 1 && t >= 0.11) { pulse(HapticKind.WIN, 30, 1f, 0.0); winStep = 2 }
            if (winStep == 2 && t >= 0.22) { pulse(HapticKind.WIN, 70, 0.8f, 0.0); winStep = 0 }
        }
    }
}

/** Sends every tank event to two listeners. */
class BothRingEvents(private val a: RingEvents, private val b: RingEvents) : RingEvents {
    override fun ringHit(strength: Float) { a.ringHit(strength); b.ringHit(strength) }
    override fun wallHit(strength: Float) { a.wallHit(strength); b.wallHit(strength) }
    override fun pegHit(strength: Float) { a.pegHit(strength); b.pegHit(strength) }
    override fun threaded() { a.threaded(); b.threaded() }
    override fun fishHit(strength: Float) { a.fishHit(strength); b.fishHit(strength) }
    override fun bounced(strength: Float) { a.bounced(strength); b.bounced(strength) }
    override fun batted(strength: Float) { a.batted(strength); b.batted(strength) }
    override fun whirled() { a.whirled(); b.whirled() }
    override fun spatOut() { a.spatOut(); b.spatOut() }
    override fun teleported() { a.teleported(); b.teleported() }
    override fun erupted() { a.erupted(); b.erupted() }
    override fun scoredChanged(count: Int, total: Int) { a.scoredChanged(count, total); b.scoredChanged(count, total) }
    override fun solved(seconds: Float) { a.solved(seconds); b.solved(seconds) }
}
