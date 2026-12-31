package com.akshayashokcode.pockettoys.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.get
import kotlinx.cinterop.pointed
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioEngineConfigurationChangeNotification
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSourceNode
import platform.AVFAudio.sampleRate
import platform.AVFAudio.setActive
import platform.AVFAudio.setPreferredIOBufferDuration
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplicationDidBecomeActiveNotification

/**
 * Low-latency mono float output through AVAudioEngine. A source node's render block,
 * on the real-time audio thread, pulls samples from the game's mixer. Ambient session:
 * respects the silent switch and mixes with music, like a toy should.
 */
@OptIn(ExperimentalForeignApi::class)
class IosAudioOut : AudioOut {
    private val session = AVAudioSession.sharedInstance()
    override val sampleRate: Int
    private val engine = AVAudioEngine()
    private var node: AVAudioSourceNode? = null
    private var renderer: AudioRenderer? = null
    private val scratch = FloatArray(MAX_FRAMES)
    private var wanted = false

    init {
        session.setCategory(AVAudioSessionCategoryAmbient, error = null)
        session.setPreferredIOBufferDuration(0.005, error = null) // ~240 frames at 48 kHz
        session.setActive(true, error = null)
        sampleRate = session.sampleRate.toInt().takeIf { it > 0 } ?: 48_000
        // iOS stops the engine for a phone call or alarm, and when headphones come or go, and
        // leaves starting it again to the app.
        for (name in listOf(AVAudioSessionInterruptionNotification, AVAudioEngineConfigurationChangeNotification, UIApplicationDidBecomeActiveNotification)) {
            NSNotificationCenter.defaultCenter.addObserverForName(name, `object` = null, queue = NSOperationQueue.mainQueue) { revive() }
        }
    }

    override fun setRenderer(renderer: AudioRenderer) {
        this.renderer = renderer
    }

    override fun start() {
        val r = renderer ?: return
        if (node == null) {
            val format = AVAudioFormat(standardFormatWithSampleRate = sampleRate.toDouble(), channels = 1u)
            val source = AVAudioSourceNode(format = format) { _, _, frameCount, data ->
                val out = data!!.pointed.mBuffers[0].mData!!.reinterpret<FloatVar>()
                var done = 0
                val total = frameCount.toInt()
                while (done < total) {
                    val n = minOf(total - done, MAX_FRAMES)
                    r.render(scratch, n)
                    for (i in 0 until n) out[done + i] = scratch[i]
                    done += n
                }
                0
            }
            engine.attachNode(source)
            engine.connect(source, to = engine.mainMixerNode, format = format)
            node = source
        }
        wanted = true
        engine.prepare()
        engine.startAndReturnError(null)
    }

    /** Starts the sound again if something other than [stop] ended it. During a call this fails, and the next notice tries again. */
    private fun revive() {
        if (!wanted || engine.running) return
        session.setActive(true, error = null)
        engine.prepare()
        engine.startAndReturnError(null)
    }

    override fun stop() {
        wanted = false
        engine.pause()
    }

    private companion object {
        const val MAX_FRAMES = 1024
    }
}
