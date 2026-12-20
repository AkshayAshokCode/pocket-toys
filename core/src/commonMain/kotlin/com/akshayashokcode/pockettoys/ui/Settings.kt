package com.akshayashokcode.pockettoys.ui

import com.akshayashokcode.pockettoys.engine.Tuning
import com.akshayashokcode.pockettoys.platform.KeyValueStore

/**
 * The player's switches, saved where TuningStore keeps them, so a game picks them up
 * when it starts: sound (the overall volume) and vibration. Plus "seen it" flags.
 */
object Settings {
    private const val SOUND = "tuning.sfxVolume"
    private const val HAPTICS = "tuning.haptics"

    fun soundOn(store: KeyValueStore?) = (store?.getFloat(SOUND) ?: Tuning().sfxVolume) > 0.01f
    fun setSound(store: KeyValueStore?, on: Boolean) = store?.putFloat(SOUND, if (on) Tuning().sfxVolume else 0f)

    fun vibrationOn(store: KeyValueStore?) = (store?.getFloat(HAPTICS) ?: 1f) > 0.5f
    fun setVibration(store: KeyValueStore?, on: Boolean) = store?.putFloat(HAPTICS, if (on) 1f else 0f)

    fun seen(store: KeyValueStore?, key: String) = (store?.getFloat("seen.$key") ?: 0f) > 0.5f
    fun markSeen(store: KeyValueStore?, key: String) = store?.putFloat("seen.$key", 1f)
}
