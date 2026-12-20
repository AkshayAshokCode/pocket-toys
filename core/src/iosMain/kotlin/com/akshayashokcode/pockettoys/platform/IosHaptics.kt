package com.akshayashokcode.pockettoys.platform

import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreHaptics.CHHapticEngine
import platform.CoreHaptics.CHHapticEvent
import platform.CoreHaptics.CHHapticEventParameter
import platform.CoreHaptics.CHHapticEventParameterIDHapticIntensity
import platform.CoreHaptics.CHHapticEventParameterIDHapticSharpness
import platform.CoreHaptics.CHHapticEventTypeHapticTransient
import platform.CoreHaptics.CHHapticPattern

/** Core Haptics transients: intensity from the event's strength, sharpness by kind. */
@OptIn(ExperimentalForeignApi::class)
class IosHaptics : HapticsOut {
    private val engine: CHHapticEngine? =
        if (CHHapticEngine.capabilitiesForHardware().supportsHaptics) CHHapticEngine(andReturnError = null) else null

    init {
        engine?.let { e ->
            e.playsHapticsOnly = true
            e.resetHandler = { e.startAndReturnError(null) }
            e.startAndReturnError(null)
        }
    }

    override fun pulse(kind: HapticKind, strength: Float, ms: Int) {
        val e = engine ?: return
        val sharpness = when (kind) {
            HapticKind.SEAT, HapticKind.WIN -> 0.45f
            HapticKind.WALL -> 0.3f
            HapticKind.CLACK, HapticKind.LIP, HapticKind.WARN -> 0.9f
            HapticKind.RELEASE -> 0.6f
        }
        val event = CHHapticEvent(
            eventType = CHHapticEventTypeHapticTransient,
            parameters = listOf(
                CHHapticEventParameter(parameterID = CHHapticEventParameterIDHapticIntensity, value = strength),
                CHHapticEventParameter(parameterID = CHHapticEventParameterIDHapticSharpness, value = sharpness),
            ),
            relativeTime = 0.0,
        )
        val pattern = CHHapticPattern(events = listOf(event), parameters = emptyList<Any>(), error = null) ?: return
        e.createPlayerWithPattern(pattern, error = null)?.startAtTime(0.0, error = null)
    }
}
