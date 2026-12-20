package com.akshayashokcode.pockettoys.platform

import platform.Foundation.NSUserDefaults

class DefaultsStore : KeyValueStore {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun getFloat(key: String): Float? = if (defaults.objectForKey(key) != null) defaults.floatForKey(key) else null

    override fun putFloat(key: String, value: Float) {
        defaults.setFloat(value, forKey = key)
    }
}

fun iosServices() = PlatformServices(
    tilt = IosTiltSource(),
    audio = IosAudioOut(),
    haptics = IosHaptics(),
    store = DefaultsStore(),
)
