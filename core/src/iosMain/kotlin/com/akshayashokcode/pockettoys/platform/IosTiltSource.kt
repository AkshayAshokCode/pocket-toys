package com.akshayashokcode.pockettoys.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreMotion.CMMotionManager
import platform.Foundation.NSProcessInfo

/**
 * CoreMotion device motion at 120 Hz, polled at frame time (no callbacks, no threads).
 *
 * CoreMotion reports the true pull of gravity in g, in x right / y up / z out of the
 * screen, so the board frame is (x, -y, -z) · g: see TiltProcessor.
 */
@OptIn(ExperimentalForeignApi::class)
class IosTiltSource : TiltSource {
    private val manager = CMMotionManager()

    override fun start() {
        if (!manager.deviceMotionAvailable) return
        manager.deviceMotionUpdateInterval = 1.0 / 120.0
        manager.startDeviceMotionUpdates()
    }

    override fun stop() {
        manager.stopDeviceMotionUpdates()
    }

    override fun read(out: SensorSample): Boolean {
        val motion = manager.deviceMotion ?: return false
        motion.gravity.useContents {
            out.gx = (x * G).toFloat(); out.gy = (-y * G).toFloat(); out.gz = (-z * G).toFloat()
        }
        // Jolt is the acceleration beyond gravity: CoreMotion separates it already.
        motion.userAcceleration.useContents {
            out.ax = out.gx + (x * G).toFloat(); out.ay = out.gy - (y * G).toFloat(); out.az = out.gz - (z * G).toFloat()
        }
        out.hasAccel = true
        out.ageMs = ((NSProcessInfo.processInfo.systemUptime - motion.timestamp) * 1000.0).toFloat()
        return true
    }

    private companion object {
        const val G = 9.80665
    }
}
