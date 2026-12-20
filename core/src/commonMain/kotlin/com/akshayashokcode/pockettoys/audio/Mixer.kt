package com.akshayashokcode.pockettoys.audio

import com.akshayashokcode.pockettoys.platform.AudioRenderer
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.random.Random

/** Where the game sends sounds. */
interface SoundSink {
    /** Plays [sfx] at linear [volume] (0..1) and playback-rate [pitch]. */
    fun play(sfx: Sfx, volume: Float, pitch: Float)
    /** The rolling rumble: target loudness and low-pass cutoff in Hz. */
    fun setRoll(amplitude: Float, cutoffHz: Float)
}

/**
 * Mixes one-shot sounds and the live rolling rumble (scripts/audio_fx.gd) into a mono
 * float buffer.
 *
 * Threads: [play] and [setRoll] are called by the game; [render] by the audio thread.
 * They meet only through a single-producer, single-consumer queue and atomics, so
 * the audio thread never waits for a lock. Nothing allocates after construction.
 */
@OptIn(ExperimentalAtomicApi::class)
class Mixer(val bank: SoundBank) : SoundSink, AudioRenderer {
    private val rate = bank.sampleRate

    // ── Game → audio queue ───────────────────────────────────────────────────
    private val qSound = IntArray(QUEUE)
    private val qVolume = FloatArray(QUEUE)
    private val qPitch = FloatArray(QUEUE)
    private val qWrite = AtomicInt(0)
    private val qRead = AtomicInt(0)
    private val rollAmp = AtomicInt(0f.toRawBits())
    private val rollCutoff = AtomicInt(450f.toRawBits())

    override fun play(sfx: Sfx, volume: Float, pitch: Float) {
        val w = qWrite.load()
        if (w - qRead.load() >= QUEUE) return // audio thread is behind: drop rather than block
        val i = w and (QUEUE - 1)
        qSound[i] = sfx.ordinal
        qVolume[i] = volume
        qPitch[i] = pitch
        qWrite.store(w + 1)
    }

    override fun setRoll(amplitude: Float, cutoffHz: Float) {
        rollAmp.store(amplitude.toRawBits())
        rollCutoff.store(cutoffHz.toRawBits())
    }

    // ── Audio thread state ───────────────────────────────────────────────────
    private val voiceSound = IntArray(VOICES) { -1 }
    private val voicePos = FloatArray(VOICES)
    private val voiceStep = FloatArray(VOICES)
    private val voiceGain = FloatArray(VOICES)
    private var nextVoice = 0

    private val noise = Random(11)
    private var amp = 0f
    private var lp1 = 0f
    private var lp2 = 0f
    private var hp = 0f
    private var brown = 0f
    // The prototype's rumble ran at 22 050 Hz; these keep its sound at any rate.
    private val ampSmooth = 1f - (1f - 0.0015f).pow(22050f / rate)
    private val brownLeak = 0.995f.pow(22050f / rate)
    private val brownStep = 0.06f * kotlin.math.sqrt(22050f / rate)
    private val hpCoef = (1.0 - exp(-2.0 * PI * 180.0 / rate)).toFloat()

    override fun render(out: FloatArray, frames: Int) {
        drainQueue()
        // Rolling rumble: brown noise (a rumble, not a hiss), two low-passes, and a
        // high-pass removing what a phone speaker can't play anyway.
        val target = Float.fromBits(rollAmp.load())
        val lpCoef = (1.0 - exp(-2.0 * PI * Float.fromBits(rollCutoff.load()) / rate)).toFloat()
        for (i in 0 until frames) {
            amp += (target - amp) * ampSmooth
            brown = (brown * brownLeak + (noise.nextFloat() * 2f - 1f) * brownStep).coerceIn(-1f, 1f)
            lp1 += (brown - lp1) * lpCoef
            lp2 += (lp1 - lp2) * lpCoef
            hp += (lp2 - hp) * hpCoef
            out[i] = (lp2 - hp) * amp * 3f
        }
        // One-shots, resampled for pitch with linear interpolation.
        for (v in 0 until VOICES) {
            val sound = voiceSound[v]
            if (sound < 0) continue
            val data = bank[Sfx.entries[sound]]
            val last = data.size - 1
            var pos = voicePos[v]
            val step = voiceStep[v]
            val gain = voiceGain[v]
            for (i in 0 until frames) {
                val idx = pos.toInt()
                if (idx >= last) { voiceSound[v] = -1; break }
                val f = pos - idx
                out[i] += (data[idx] + (data[idx + 1] - data[idx]) * f) * gain
                pos += step
            }
            voicePos[v] = pos
        }
        for (i in 0 until frames) out[i] = out[i].coerceIn(-1f, 1f)
    }

    private fun drainQueue() {
        var r = qRead.load()
        val w = qWrite.load()
        while (r != w) {
            val i = r and (QUEUE - 1)
            val v = nextVoice
            nextVoice = (nextVoice + 1) % VOICES // steal the oldest
            voiceSound[v] = qSound[i]
            voicePos[v] = 0f
            voiceStep[v] = qPitch[i]
            voiceGain[v] = qVolume[i]
            r++
        }
        qRead.store(r)
    }

    private companion object {
        const val VOICES = 10
        const val QUEUE = 64 // power of two
    }
}
