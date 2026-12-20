package com.akshayashokcode.pockettoys.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process

/**
 * Low-latency mono float output: an AudioTrack in the fast path, fed one hardware burst
 * at a time by a thread at urgent-audio priority. (SoundPool is avoided: its start
 * timing is too loose for clicks.)
 */
class AndroidAudioOut(context: Context) : AudioOut {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    override val sampleRate: Int =
        audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 48_000
    /** Frames per hardware burst: the natural block size of the fast path. */
    val burst: Int = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull() ?: 192

    /** Frames the track queues before the speaker: the audio end of the lag. */
    @Volatile var bufferFrames = 0
        private set
    private var renderer: AudioRenderer? = null
    @Volatile private var running = false
    private var thread: Thread? = null

    override fun setRenderer(renderer: AudioRenderer) {
        this.renderer = renderer
    }

    override fun start() {
        val r = renderer ?: return
        if (running) return
        running = true
        thread = Thread({ loop(r) }, "pockettoys-audio").also { it.start() }
    }

    override fun stop() {
        running = false
        thread?.join(500)
        thread = null
    }

    private fun loop(r: AudioRenderer) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val minBytes = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minBytes, burst * 2 * 4))
            .build()
        // The allocated buffer follows getMinBufferSize (~80 ms on a Galaxy M21). Only use
        // two bursts of it: enough to ride out scheduling jitter, without adding lag.
        track.bufferSizeInFrames = burst * BURSTS
        bufferFrames = track.bufferSizeInFrames
        val buffer = FloatArray(burst)
        try {
            track.play()
            while (running) {
                r.render(buffer, burst)
                track.write(buffer, 0, burst, AudioTrack.WRITE_BLOCKING)
            }
        } finally {
            track.stop()
            track.release()
        }
    }

    private companion object {
        const val BURSTS = 2
    }
}
