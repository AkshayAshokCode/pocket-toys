package com.akshayashokcode.pockettoys.platform

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Haptic pulses. Uses the crisp composition primitives (click, tick) where the phone
 * supports them (API 30+, newer motors), else amplitude-controlled one-shots, else
 * plain durations: basic motors ignore amplitude and very short pulses.
 */
class AndroidHaptics(context: Context) : HapticsOut {
    private val vibrator: Vibrator =
        if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    private val hasAmplitude = vibrator.hasAmplitudeControl()
    val usesPrimitives: Boolean = Build.VERSION.SDK_INT >= 30 &&
        vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_TICK)

    /** What this phone's motor can do, for the readout. */
    val description: String = when {
        !vibrator.hasVibrator() -> "no vibrator"
        usesPrimitives -> "primitives (click/tick)"
        hasAmplitude -> "one-shots with amplitude"
        else -> "one-shots, on/off only"
    }

    override fun pulse(kind: HapticKind, strength: Float, ms: Int) {
        if (!vibrator.hasVibrator()) return
        val effect = if (usesPrimitives && Build.VERSION.SDK_INT >= 30) {
            val primitive = when (kind) {
                HapticKind.SEAT, HapticKind.WALL, HapticKind.WIN -> VibrationEffect.Composition.PRIMITIVE_CLICK
                else -> VibrationEffect.Composition.PRIMITIVE_TICK
            }
            VibrationEffect.startComposition().addPrimitive(primitive, strength).compose()
        } else {
            val amplitude = if (hasAmplitude) (strength * 255).toInt().coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
            VibrationEffect.createOneShot(ms.toLong().coerceAtLeast(1), amplitude)
        }
        vibrator.vibrate(effect)
    }
}
