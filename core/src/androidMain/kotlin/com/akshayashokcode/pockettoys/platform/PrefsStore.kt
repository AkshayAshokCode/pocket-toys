package com.akshayashokcode.pockettoys.platform

import android.content.Context

class PrefsStore(context: Context) : KeyValueStore {
    private val prefs = context.getSharedPreferences("pockettoys", Context.MODE_PRIVATE)

    override fun getFloat(key: String): Float? = if (prefs.contains(key)) prefs.getFloat(key, 0f) else null

    override fun putFloat(key: String, value: Float) {
        prefs.edit().putFloat(key, value).apply()
    }
}

fun androidServices(
    context: Context,
    touchTilt: Boolean = false,
    logTilt: Boolean = false,
    unlockAll: Boolean = false,
    startLevel: Int = -1,
    dayShift: Int = 0,
) = PlatformServices(
    tilt = AndroidTiltSource(context),
    audio = AndroidAudioOut(context),
    haptics = AndroidHaptics(context),
    store = PrefsStore(context),
    touchTilt = touchTilt,
    logTilt = logTilt,
    unlockAll = unlockAll,
    startLevel = startLevel,
    utcOffsetSeconds = { java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000 },
    dayShift = dayShift,
)
