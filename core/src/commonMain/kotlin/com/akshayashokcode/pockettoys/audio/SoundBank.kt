package com.akshayashokcode.pockettoys.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

enum class Sfx { SEAT, WALL, CLACK, LIP, WARN, RELEASE, SOLVED, PEG, BUMPER, DROP, BUBBLE, RING_TICK, RING_THUD, PEG_TOK, NOTE, BUZZ, TILE, GLASS, WHOOSH, SPLASH, WARP, LATCH }

/**
 * Synthesized placeholder sounds, ported from the Godot prototype (scripts/sound_synth.gd).
 * Design rules the user settled on: tonal, not noisy (no noise bursts), soft 1 ms attack
 * so nothing clicks, and energy between 400 Hz and 4 kHz, where phone speakers play.
 * Real steel-ball recordings are the planned upgrade.
 */
class SoundBank(val sampleRate: Int) {
    private val sounds: Array<FloatArray> = Array(Sfx.entries.size) { build(Sfx.entries[it]) }

    operator fun get(sfx: Sfx): FloatArray = sounds[sfx.ordinal]

    private fun build(sfx: Sfx): FloatArray = when (sfx) {
        // Ball settling into a dimple: a warm wooden "tok" with a faint steel ring on top.
        Sfx.SEAT -> tone(0.25f, p(1040f, 0.42f, 0.030f), p(2090f, 0.10f, 0.016f), p(3320f, 0.05f, 0.090f))
        // Ball against the frame: a soft, rounded knock.
        Sfx.WALL -> tone(0.12f, p(440f, 0.38f, 0.022f), p(880f, 0.12f, 0.012f), p(1320f, 0.04f, 0.008f), attack = 0.0015f)
        // Two steel balls touching: a small, high "tink".
        Sfx.CLACK -> tone(0.12f, p(2640f, 0.20f, 0.025f), p(3960f, 0.07f, 0.015f))
        // Ball rolling over a dimple's lip: a barely-there tick.
        Sfx.LIP -> tone(0.05f, p(1760f, 0.12f, 0.008f))
        // A seated ball rattling on the rim before it pops out: two soft ticks.
        Sfx.WARN -> tone(0.08f, p(2350f, 0.10f, 0.006f), p(2500f, 0.08f, 0.006f, 0.03f))
        // Ball popping out of a dimple: a short, gentle upward slide.
        Sfx.RELEASE -> release()
        // Puzzle solved: three soft bells, rising.
        Sfx.SOLVED -> tone(
            1.6f,
            p(1046.5f, 0.16f, 0.5f, 0f), p(2093f, 0.03f, 0.25f, 0f),
            p(1318.5f, 0.16f, 0.5f, 0.12f), p(2637f, 0.03f, 0.25f, 0.12f),
            p(1568f, 0.18f, 0.7f, 0.24f), p(3136f, 0.03f, 0.3f, 0.24f),
            attack = 0.004f,
        )
        // Ball against a brass peg: a bright, short "ting".
        Sfx.PEG -> tone(0.1f, p(1580f, 0.24f, 0.035f), p(3950f, 0.07f, 0.02f), attack = 0.0012f)
        // A rubber bumper kicking back: a quick downward "boing".
        Sfx.BUMPER -> slide(0.16f, 980f, 560f, 0.24f, 0.045f) + tone(0.16f, p(1960f, 0.05f, 0.02f))
        // Ball dropping through a trap: a falling whistle, then a dull knock far below.
        Sfx.DROP -> slide(0.3f, 1150f, 480f, 0.14f, 0.09f) +
            tone(0.3f, p(520f, 0.3f, 0.03f, 0.2f), p(1040f, 0.08f, 0.02f, 0.2f), attack = 0.002f)
        // Ring toss, all a little muffled, as if through water and a plastic case.
        // A bubble: a quick upward "bloop".
        Sfx.BUBBLE -> slide(0.05f, 520f, 1450f, 0.16f, 0.018f)
        // Plastic ring against plastic ring: a soft, dull tick.
        Sfx.RING_TICK -> tone(0.06f, p(1250f, 0.16f, 0.012f), p(2050f, 0.04f, 0.007f), attack = 0.0015f)
        // A ring against the tank wall or floor: a low knock.
        Sfx.RING_THUD -> tone(0.08f, p(520f, 0.3f, 0.02f), p(1040f, 0.07f, 0.01f), attack = 0.002f)
        // A ring dropping over a peg: a hollow plastic "tok".
        Sfx.PEG_TOK -> tone(0.12f, p(880f, 0.3f, 0.03f), p(1760f, 0.1f, 0.016f), p(2640f, 0.04f, 0.01f))
        // Copy Me: a soft bell at C5; each pad plays it at its own pitch (a pentatonic scale).
        Sfx.NOTE -> tone(
            1.0f, p(523.25f, 0.26f, 0.32f), p(1046.5f, 0.08f, 0.14f), p(1569.75f, 0.03f, 0.07f),
            attack = 0.004f,
        )
        // A wrong press: two notes a semitone apart, beating.
        // A plastic tile sliding home: a short, bright click.
        Sfx.TILE -> tone(0.06f, p(1450f, 0.22f, 0.014f), p(2900f, 0.07f, 0.008f), p(4350f, 0.02f, 0.005f), attack = 0.001f)
        Sfx.BUZZ -> tone(0.4f, p(440f, 0.22f, 0.16f), p(466.16f, 0.22f, 0.16f), p(880f, 0.06f, 0.08f), attack = 0.004f)
        // Glass marbles touching: a bright ping with inharmonic partials, gone in a blink.
        Sfx.GLASS -> tone(0.12f, p(2350f, 0.22f, 0.03f), p(3710f, 0.1f, 0.018f), p(1580f, 0.06f, 0.025f), attack = 0.0008f)
        // A tornado picking a ball up: two slides, winding upward together.
        Sfx.WHOOSH -> slide(0.6f, 420f, 1250f, 0.2f, 0.22f) + slide(0.6f, 560f, 1700f, 0.1f, 0.2f)
        // A ball rolling into water: a low "plip" with a drop after it.
        Sfx.SPLASH -> slide(0.2f, 480f, 900f, 0.2f, 0.03f) + tone(0.2f, p(1320f, 0.12f, 0.03f, 0.07f), p(1760f, 0.07f, 0.03f, 0.11f), attack = 0.003f)
        // Through a portal: a quick fall and a glassy ring at the other end.
        Sfx.WARP -> slide(0.35f, 1500f, 600f, 0.16f, 0.06f) + tone(0.35f, p(1175f, 0.16f, 0.09f, 0.09f), p(1760f, 0.08f, 0.08f, 0.09f), attack = 0.003f)
        // A button pressed and its door letting go: click, clunk.
        Sfx.LATCH -> tone(0.3f, p(1500f, 0.2f, 0.012f), p(480f, 0.34f, 0.03f, 0.1f), p(960f, 0.12f, 0.02f, 0.1f), attack = 0.0015f)
    }

    /** A sine sweeping from [f0] to [f1] Hz over [length] seconds, decaying with time constant [decay]. */
    private fun slide(length: Float, f0: Float, f1: Float, amp: Float, decay: Float): FloatArray {
        val n = (length * sampleRate).toInt()
        var phase = 0.0
        return FloatArray(n) { i ->
            val t = i.toDouble() / sampleRate
            phase += 2.0 * PI * (f0 + (f1 - f0) * t / length) / sampleRate
            (sin(phase) * amp * min(1.0, t / 0.002) * exp(-t / decay)).toFloat()
        }
    }

    private operator fun FloatArray.plus(o: FloatArray): FloatArray = FloatArray(maxOf(size, o.size)) { i ->
        (if (i < size) this[i] else 0f) + (if (i < o.size) o[i] else 0f)
    }

    /** A decaying sine partial: frequency, amplitude, decay time and start offset in seconds. */
    private class Partial(val hz: Float, val amp: Float, val decay: Float, val start: Float)

    private fun p(hz: Float, amp: Float, decay: Float, start: Float = 0f) = Partial(hz, amp, decay, start)

    private fun tone(length: Float, vararg partials: Partial, attack: Float = 0.001f): FloatArray {
        val n = (length * sampleRate).toInt()
        return FloatArray(n) { i ->
            val t = i.toDouble() / sampleRate
            var s = 0.0
            for (p in partials) {
                val tt = t - p.start
                if (tt < 0.0) continue
                val env = min(1.0, tt / attack) * exp(-tt / p.decay)
                s += sin(2.0 * PI * p.hz * tt) * p.amp * env
            }
            s.toFloat()
        }
    }

    private fun release(): FloatArray {
        val n = (0.1f * sampleRate).toInt()
        var phase = 0.0
        return FloatArray(n) { i ->
            val t = i.toDouble() / sampleRate
            phase += 2.0 * PI * (620.0 + (1040.0 - 620.0) * t / 0.1) / sampleRate
            (sin(phase) * 0.18 * min(1.0, t / 0.002) * exp(-t / 0.03)).toFloat()
        }
    }
}
