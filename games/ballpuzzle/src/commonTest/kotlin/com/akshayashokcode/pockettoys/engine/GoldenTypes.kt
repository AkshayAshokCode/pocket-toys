package com.akshayashokcode.pockettoys.engine

internal class GoldenSegment(val seconds: Float, val deg: Float, val dirDeg: Float)
internal class GoldenSample(val step: Int, val xy: FloatArray, val seated: IntArray)
internal class GoldenEvent(val step: Int, val kind: String, val value: Float)
internal class GoldenScenario(
    val name: String,
    val balls: FloatArray,
    val segments: List<GoldenSegment>,
    val samples: List<GoldenSample>,
    val events: List<GoldenEvent>,
)

/** Records board events with the number of physics steps done before each one. */
internal class EventLog : BoardEvents {
    var step = 0
    val events = mutableListOf<GoldenEvent>()
    val warnings = mutableListOf<Float>()

    override fun seated(depth: Depth) { events += GoldenEvent(step, "seated", depth.ordinal.toFloat()) }
    override fun released(depth: Depth) { events += GoldenEvent(step, "released", depth.ordinal.toFloat()) }
    override fun wallHit(strength: Float) { events += GoldenEvent(step, "wall", strength) }
    override fun ballHit(strength: Float) { events += GoldenEvent(step, "ball", strength) }
    override fun lipHit(strength: Float) { events += GoldenEvent(step, "lip", strength) }
    override fun postHit(strength: Float, bumper: Boolean) { events += GoldenEvent(step, if (bumper) "bumper" else "post", strength) }
    override fun checkpoint() { events += GoldenEvent(step, "checkpoint", 0f) }
    override fun trapped() { events += GoldenEvent(step, "trapped", 0f) }
    override fun solved(seconds: Float) { events += GoldenEvent(step, "solved", seconds) }
    override fun warning(intensity: Float) { warnings += intensity }

    fun of(vararg kinds: String) = events.filter { it.kind in kinds }
}
