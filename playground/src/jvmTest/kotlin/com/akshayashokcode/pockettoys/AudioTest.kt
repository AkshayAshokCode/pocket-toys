package com.akshayashokcode.pockettoys

import com.akshayashokcode.pockettoys.audio.Mixer
import com.akshayashokcode.pockettoys.audio.Sfx
import com.akshayashokcode.pockettoys.audio.SoundBank
import com.akshayashokcode.pockettoys.audio.SoundSink
import com.akshayashokcode.pockettoys.engine.Depth
import com.akshayashokcode.pockettoys.engine.DexterityBoard
import com.akshayashokcode.pockettoys.engine.FixedTilt
import com.akshayashokcode.pockettoys.engine.Tuning
import com.akshayashokcode.pockettoys.platform.HapticKind
import com.akshayashokcode.pockettoys.platform.HapticsOut
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.lang.management.ManagementFactory
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioTest {
    private val threadBean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    private fun allocated() = threadBean.getThreadAllocatedBytes(Thread.currentThread().threadId())

    @Test
    fun soundsAreCleanAndWrittenForListening() {
        val bank = SoundBank(44_100)
        val dir = File("build/sounds").apply { mkdirs() }
        for (sfx in Sfx.entries) {
            val s = bank[sfx]
            val peak = s.maxOf { abs(it) }
            println("${sfx.name.lowercase()}: ${s.size} samples, peak ${"%.3f".format(peak)}")
            assertTrue(peak in 0.05f..0.8f, "$sfx peak $peak")
            assertTrue(abs(s[0]) < 0.01f, "$sfx must start silent (no click)")
            assertTrue(abs(s.last()) < 0.02f, "$sfx must end near silence")
            writeWav(File(dir, "${sfx.name.lowercase()}.wav"), s, 44_100)
        }
    }

    @Test
    fun mixerPlaysQueuedSoundsAndIsSilentOtherwise() {
        val mixer = Mixer(SoundBank(48_000))
        val buf = FloatArray(256)
        mixer.render(buf, 256)
        assertTrue(buf.all { it == 0f }, "idle mixer is silent")
        mixer.play(Sfx.SEAT, 1f, 1f)
        mixer.render(buf, 256)
        assertTrue(buf.maxOf { abs(it) } > 0.1f)
        assertTrue(buf.all { it in -1f..1f })
    }

    @Test
    fun rollingRumbleFollowsItsTarget() {
        val mixer = Mixer(SoundBank(48_000))
        val buf = FloatArray(4800)
        mixer.setRoll(0.3f, 900f)
        repeat(20) { mixer.render(buf, buf.size) } // let the level settle
        val rms = kotlin.math.sqrt(buf.map { it * it }.average())
        println("rolling rms at 0.3: $rms")
        assertTrue(rms > 0.005, "rumble audible")
        mixer.setRoll(0f, 900f)
        repeat(20) { mixer.render(buf, buf.size) }
        assertTrue(buf.maxOf { abs(it) } < 0.002f, "rumble fades out")
    }

    @Test
    fun mixerRenderAllocatesNothing() {
        val mixer = Mixer(SoundBank(48_000))
        val buf = FloatArray(192)
        mixer.setRoll(0.2f, 800f)
        fun burst(i: Int) {
            if (i % 5 == 0) mixer.play(Sfx.entries[i % Sfx.entries.size], 0.5f, 1.01f)
            mixer.render(buf, 192)
        }
        repeat(20_000) { burst(it) }
        val before = allocated()
        repeat(10_000) { burst(it) }
        val perBurst = (allocated() - before) / 10_000.0
        println("mixer: $perBurst bytes per burst")
        assertTrue(perBurst < 1.0, "mixer allocates $perBurst bytes per burst")
    }

    private class Recorder : SoundSink, HapticsOut {
        val sounds = mutableListOf<Pair<Sfx, Float>>()
        val pulses = mutableListOf<HapticKind>()
        var roll = 0f
        override fun play(sfx: Sfx, volume: Float, pitch: Float) { sounds += sfx to volume }
        override fun setRoll(amplitude: Float, cutoffHz: Float) { roll = amplitude }
        override fun pulse(kind: HapticKind, strength: Float, ms: Int) { pulses += kind }
    }

    @Test
    fun feedbackKeepsThePrototypesRules() {
        var t = 0.0
        val rec = Recorder()
        val fb = Feedback(Tuning(), rec, rec, now = { t })
        fb.wallHit(0.05f) // below the threshold: silent
        assertEquals(0, rec.sounds.size)
        fb.wallHit(0.5f)
        fb.wallHit(0.5f) // within 60 ms of the last: dropped
        assertEquals(1, rec.sounds.size)
        assertEquals(0.1f + 0.8f * 0.25f, rec.sounds[0].second * 1f / 0.8f, 0.001f) // square curve × sfx volume
        t += 0.07
        fb.wallHit(0.5f)
        assertEquals(2, rec.sounds.size)
        fb.ballHit(0.15f) // sound, but too soft for a pulse
        assertEquals(listOf(HapticKind.WALL, HapticKind.WALL), rec.pulses)
        fb.seated(Depth.DEEP)
        assertEquals(HapticKind.SEAT, rec.pulses.last())
    }

    @Test
    fun feedbackWinPatternAndRollingSound() {
        var t = 0.0
        val rec = Recorder()
        val tilt = FixedTilt()
        val board = DexterityBoard(Tuning(), tilt)
        val fb = Feedback(Tuning(), rec, rec, now = { t })
        fb.solved(10f)
        fb.update(board); t = 0.12; fb.update(board); t = 0.23; fb.update(board); t = 1.0; fb.update(board)
        assertEquals(3, rec.pulses.count { it == HapticKind.WIN })
        fb.update(board)
        assertEquals(0f, rec.roll, "resting balls are silent")
        tilt.set(10f, 0f)
        repeat(240) { board.step(DexterityBoard.STEP) }
        fb.update(board)
        assertTrue(rec.roll > 0.01f, "rolling balls rumble: ${rec.roll}")
    }

    private fun writeWav(file: File, samples: FloatArray, rate: Int) {
        DataOutputStream(FileOutputStream(file)).use { out ->
            fun le32(v: Int) = out.writeInt(Integer.reverseBytes(v))
            fun le16(v: Int) = out.writeShort(java.lang.Short.reverseBytes(v.toShort()).toInt())
            out.writeBytes("RIFF"); le32(36 + samples.size * 2); out.writeBytes("WAVEfmt ")
            le32(16); le16(1); le16(1); le32(rate); le32(rate * 2); le16(2); le16(16)
            out.writeBytes("data"); le32(samples.size * 2)
            for (s in samples) le16((s.coerceIn(-1f, 1f) * 32767f).toInt())
        }
    }
}
