package com.akshayashokcode.pockettoys.platform

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock

/**
 * Gravity and accelerometer at 100 Hz. Readings arrive on the sensor thread and wait
 * in fields; the game reads the newest one each frame.
 *
 * Android reports the reaction to gravity in x right / y up / z out of the screen,
 * so the board frame is (-x, y, z): see TiltProcessor.
 */
class AndroidTiltSource(context: Context) : TiltSource, SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accel: Sensor? = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    // Without a fused gravity sensor the accelerometer stands in; TiltProcessor smooths it.
    private val gravity: Sensor? = manager.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: accel

    private val lock = Any()
    private var gx = 0f; private var gy = 0f; private var gz = 0f
    private var ax = 0f; private var ay = 0f; private var az = 0f
    private var gravityAt = 0L
    private var hasGravity = false
    private var hasAccel = false

    override fun start() {
        gravity?.let { manager.registerListener(this, it, PERIOD_US) }
        if (accel != gravity) accel?.let { manager.registerListener(this, it, PERIOD_US) }
    }

    override fun stop() {
        manager.unregisterListener(this)
        synchronized(lock) { hasGravity = false; hasAccel = false }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val v = event.values
        synchronized(lock) {
            if (event.sensor == gravity) {
                gx = -v[0]; gy = v[1]; gz = v[2]
                gravityAt = event.timestamp
                hasGravity = true
            }
            if (event.sensor == accel) {
                ax = -v[0]; ay = v[1]; az = v[2]
                hasAccel = true
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

    override fun read(out: SensorSample): Boolean {
        synchronized(lock) {
            if (!hasGravity) return false
            out.gx = gx; out.gy = gy; out.gz = gz
            out.ax = ax; out.ay = ay; out.az = az
            out.hasAccel = hasAccel && accel != gravity
            // Sensor timestamps share elapsedRealtimeNanos' clock on modern devices.
            out.ageMs = (SystemClock.elapsedRealtimeNanos() - gravityAt) / 1e6f
            return true
        }
    }

    private companion object {
        /**
         * 100 Hz. Android 12 counts 5 000 µs (200 Hz) as a high sampling rate: without
         * HIGH_SAMPLING_RATE_SENSORS it silently caps gravity and refuses the accelerometer
         * (seen on a Galaxy M21, whose fused gravity tops out at 100 Hz anyway). The Godot
         * build reads both at 50 Hz (SENSOR_DELAY_GAME).
         */
        const val PERIOD_US = 10_000
    }
}
