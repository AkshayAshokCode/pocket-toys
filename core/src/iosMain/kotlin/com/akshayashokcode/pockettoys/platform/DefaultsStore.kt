package com.akshayashokcode.pockettoys.platform

import platform.Foundation.NSTimeZone
import platform.Foundation.NSUserDefaults
import platform.Foundation.localTimeZone
import platform.Foundation.secondsFromGMT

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
    utcOffsetSeconds = { NSTimeZone.localTimeZone.secondsFromGMT.toInt() },
)
