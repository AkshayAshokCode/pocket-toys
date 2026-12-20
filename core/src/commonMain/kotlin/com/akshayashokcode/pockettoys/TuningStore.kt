package com.akshayashokcode.pockettoys

import com.akshayashokcode.pockettoys.engine.Tuning
import com.akshayashokcode.pockettoys.platform.KeyValueStore

/** Saves the TUNE panel's settings, so a tester's values survive restarts. */
object TuningStore {
    private const val P = "tuning."

    fun load(store: KeyValueStore?, t: Tuning) {
        store ?: return
        fun f(key: String, default: Float) = store.getFloat(P + key) ?: default
        fun b(key: String, default: Boolean) = (store.getFloat(P + key) ?: if (default) 1f else 0f) > 0.5f
        t.gravityGain = f("gravityGain", t.gravityGain)
        t.smoothing = f("smoothing", t.smoothing)
        t.deadZoneDeg = f("deadZoneDeg", t.deadZoneDeg)
        t.rollingFriction = f("rollingFriction", t.rollingFriction)
        t.damping = f("damping", t.damping)
        t.wallBounce = f("wallBounce", t.wallBounce)
        t.ballBounce = f("ballBounce", t.ballBounce)
        t.gripScale = f("gripScale", t.gripScale)
        t.sfxVolume = f("sfxVolume", t.sfxVolume)
        t.rollVolume = f("rollVolume", t.rollVolume)
        t.haptics = b("haptics", t.haptics)
        t.invertX = b("invertX", t.invertX)
        t.invertY = b("invertY", t.invertY)
    }

    fun save(store: KeyValueStore?, t: Tuning) {
        store ?: return
        fun put(key: String, v: Float) = store.putFloat(P + key, v)
        fun put(key: String, v: Boolean) = store.putFloat(P + key, if (v) 1f else 0f)
        put("gravityGain", t.gravityGain); put("smoothing", t.smoothing); put("deadZoneDeg", t.deadZoneDeg)
        put("rollingFriction", t.rollingFriction); put("damping", t.damping); put("wallBounce", t.wallBounce)
        put("ballBounce", t.ballBounce); put("gripScale", t.gripScale); put("sfxVolume", t.sfxVolume)
        put("rollVolume", t.rollVolume); put("haptics", t.haptics); put("invertX", t.invertX); put("invertY", t.invertY)
    }
}
