package com.akshayashokcode.pockettoys.perf

/**
 * Frame-time recorder for the spike's smoothness comparison. Keeps the last
 * [capacity] frames in ring buffers; recording allocates nothing.
 *
 * - frame: time between frames, from the frame clock (vsync)
 * - sim: physics for the frame
 * - draw: recording the Canvas draw calls on the UI thread. GPU and render-thread
 *   time is not included; the frame interval shows if those fall behind.
 */
class FrameStats(val capacity: Int = 240) {
    val frameMs = FloatArray(capacity)
    private val simMs = FloatArray(capacity)
    private val drawMs = FloatArray(capacity)
    private val sensorAgeMs = FloatArray(capacity)
    private val scratch = FloatArray(capacity)

    /** Index of the newest frame. */
    var head = 0; private set
    /** Frames recorded so far, capped at [capacity]. */
    var count = 0; private set

    fun recordFrame(ms: Float) {
        head = (head + 1) % capacity
        frameMs[head] = ms
        simMs[head] = 0f
        drawMs[head] = 0f
        sensorAgeMs[head] = -1f
        if (count < capacity) count++
    }

    fun recordSim(ms: Float) { simMs[head] = ms }
    fun recordDraw(ms: Float) { drawMs[head] = ms }
    /** Age of the sensor reading this frame used: the input end of the tilt-to-screen lag. */
    fun recordSensorAge(ms: Float) { sensorAgeMs[head] = ms }

    /** Frame time [age] frames ago (0 = newest). */
    fun frameAgo(age: Int): Float = frameMs[(head - age + capacity * 2) % capacity]

    class Summary(
        val fps: Float,
        val medianMs: Float,
        val p95Ms: Float,
        val maxMs: Float,
        /** Frames that took over 1.5× the median: visible hitches. */
        val slowFrames: Int,
        val frames: Int,
        val simAvgMs: Float,
        val drawAvgMs: Float,
        val drawMaxMs: Float,
        /** Average sensor reading age in ms, or -1 without sensors. */
        val sensorAgeMs: Float,
    ) {
        override fun toString(): String =
            "${fmt(fps, 0)} fps  med ${fmt(medianMs)}  p95 ${fmt(p95Ms)}  max ${fmt(maxMs)} ms  " +
                "slow $slowFrames/$frames\nsim ${fmt(simAvgMs, 2)}  draw ${fmt(drawAvgMs, 2)} (max ${fmt(drawMaxMs, 2)}) ms" +
                (if (sensorAgeMs >= 0f) "  sensor age ${fmt(sensorAgeMs)} ms" else "")
    }

    /** Statistics over the recorded frames. Allocates; call a few times a second at most. */
    fun summary(): Summary? {
        val n = count
        if (n < 10) return null
        var sum = 0f; var max = 0f; var sim = 0f; var draw = 0f; var drawMax = 0f
        var age = 0f; var ages = 0
        for (i in 0 until n) {
            val f = frameAgo(i)
            scratch[i] = f
            sum += f
            if (f > max) max = f
            val idx = (head - i + capacity * 2) % capacity
            sim += simMs[idx]
            draw += drawMs[idx]
            if (drawMs[idx] > drawMax) drawMax = drawMs[idx]
            if (sensorAgeMs[idx] >= 0f) { age += sensorAgeMs[idx]; ages++ }
        }
        scratch.sort(0, n)
        val median = scratch[n / 2]
        val p95 = scratch[((n - 1) * 0.95f).toInt()]
        var slow = 0
        for (i in 0 until n) if (scratch[i] > median * 1.5f) slow++
        return Summary(1000f / (sum / n), median, p95, max, slow, n, sim / n, draw / n, drawMax, if (ages > 0) age / ages else -1f)
    }

    fun reset() {
        count = 0
        head = 0
    }

    private companion object {
        fun fmt(v: Float, decimals: Int = 1): String {
            var m = 1f
            repeat(decimals) { m *= 10f }
            val r = kotlin.math.round(v * m) / m
            val s = r.toString()
            if (decimals == 0) return s.substringBefore('.')
            val dot = s.indexOf('.')
            return if (dot < 0) s + "." + "0".repeat(decimals) else s.padEnd(dot + 1 + decimals, '0').take(dot + 1 + decimals)
        }
    }
}
