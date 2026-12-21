package com.akshayashokcode.pockettoys.platform

/**
 * One sensor reading, in the frame TiltProcessor expects (m/s², screen axes,
 * +x right edge, +y bottom edge, +z into the screen, true pull of gravity).
 */
class SensorSample {
    var gx = 0f; var gy = 0f; var gz = 0f
    /** Total acceleration (gravity included), same frame; valid when [hasAccel]. */
    var ax = 0f; var ay = 0f; var az = 0f
    var hasAccel = false
    /** How old the gravity reading was when it was read, in ms. */
    var ageMs = 0f
}

/** The phone's motion sensors. [read] is called once per frame on the UI thread. */
interface TiltSource {
    fun start()
    fun stop()
    /** Copies the latest reading into [out]. False until the first reading arrives. */
    fun read(out: SensorSample): Boolean
}

/** Fills audio buffers; called on the platform's audio thread. Must not allocate or block. */
interface AudioRenderer {
    fun render(out: FloatArray, frames: Int)
}

/** Low-latency mono float output. */
interface AudioOut {
    val sampleRate: Int
    fun setRenderer(renderer: AudioRenderer)
    fun start()
    fun stop()
}

enum class HapticKind { SEAT, RELEASE, WALL, CLACK, LIP, WARN, WIN }

/** A short haptic pulse: [strength] 0..1, [ms] for motors that only do durations. */
interface HapticsOut {
    fun pulse(kind: HapticKind, strength: Float, ms: Int)
}

/** Small persistent settings store (SharedPreferences, NSUserDefaults). */
interface KeyValueStore {
    fun getFloat(key: String): Float?
    fun putFloat(key: String, value: Float)
}

/** What the platform provides. Anything null falls back: drag-to-tilt, silence, no haptics. */
class PlatformServices(
    val tilt: TiltSource? = null,
    val audio: AudioOut? = null,
    val haptics: HapticsOut? = null,
    val store: KeyValueStore? = null,
    /** Debug: tilt by dragging even when sensors exist (for scripted tests). */
    val touchTilt: Boolean = false,
    /** Debug: print sensor and tilt values 4 times a second (logcat tag System.out). */
    val logTilt: Boolean = false,
    /** Debug: every level open, for testing. */
    val unlockAll: Boolean = false,
    /** Debug: start on this level index instead of the last one played. */
    val startLevel: Int = -1,
    /** The local time zone's offset from UTC now, in seconds: when the daily puzzle changes. */
    val utcOffsetSeconds: () -> Int = { 0 },
    /** Debug: pretend it's this many days later, to test daily puzzles and streaks. */
    val dayShift: Int = 0,
) {
    private var running = false

    /** Set by the app: handles the system back button, returning false to let the app close. */
    var onBack: (() -> Boolean)? = null

    /** Connects the game's mixer; starts the audio now if the app is already running. */
    fun attachAudio(renderer: AudioRenderer) {
        audio?.setRenderer(renderer)
        if (running) audio?.start()
    }

    fun resume() {
        if (running) return
        running = true
        if (!touchTilt) tilt?.start()
        audio?.start()
    }

    fun pause() {
        if (!running) return
        running = false
        tilt?.stop()
        audio?.stop()
    }
}
