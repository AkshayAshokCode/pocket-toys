package com.akshayashokcode.pockettoys.engine.ringtoss

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Things in the water that push, throw, bat, bounce or carry a ring. Everything that moves
 * is a pure function of the tank's clock, so the physics and the picture agree and a
 * restarted tank always plays the same. None of the functions here allocate.
 */

internal const val TAU = (2.0 * PI).toFloat()

/** A smooth 0..1 step. */
internal fun ease(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

/**
 * A band of water flowing sideways between [top] and [bottom] at [flow] px/s (negative is
 * left): a ring sinking through comes out further along. With a [period] it is a tide,
 * swinging from one way to the other and back.
 */
class Current(val top: Float, val bottom: Float, val flow: Float, val period: Float = 0f) {
    fun flowAt(t: Float): Float =
        if (period <= 0f) flow else flow * (cos(TAU * t / period) * 1.8f).coerceIn(-1f, 1f)

    /** How far the water has gone, near enough, for drawing. */
    fun driftAt(t: Float): Float = if (period <= 0f) flow * t else flow * period / TAU * 1.2f * sin(TAU * t / period)
}

/**
 * A whirlpool: within [radius] the water goes round and drags rings to the middle, where
 * they are spun and then spat back down to the floor.
 */
class Whirlpool(val x: Float, val y: Float, val radius: Float, val clockwise: Boolean = true)

/** A paddle wheel of [arms] arms, each [length] long, turning at [speed] rad/s. It bats rings. */
class Wheel(val x: Float, val y: Float, val length: Float, val speed: Float, val arms: Int = 2) {
    fun angleAt(t: Float): Float = speed * t
}

/** A pufferfish: small for most of each [period], then it blows up to [big] and holds its breath. */
class Puffer(val x: Float, val y: Float, val small: Float, val big: Float, val period: Float, val phase: Float = 0f) {
    /** 0 = small, 1 = blown up. */
    fun puffAt(t: Float): Float {
        val s = (t / period + phase).mod(1f) * period
        val calm = period * CALM
        return ease((s - calm) / PUFF_TIME) - ease((s - (period - DEFLATE_TIME)) / DEFLATE_TIME)
    }

    fun radiusAt(t: Float): Float = small + (big - small) * puffAt(t)

    companion object {
        const val CALM = 0.55f
        const val PUFF_TIME = 0.3f
        const val DEFLATE_TIME = 0.6f
    }
}

/** A jellyfish drifting [sway] either side of [x]. Its springy top throws rings back up. */
class Jelly(val x: Float, val y: Float, val sway: Float, val period: Float, val radius: Float = 80f, val phase: Float = 0f) {
    fun xAt(t: Float): Float = x + sway * sin(TAU * (t / period + phase))
    fun yAt(t: Float): Float = y + 16f * sin(TAU * (t / 3.1f + phase))
}

/** A vent in the floor that blows by itself for [blow] seconds of every [period]. */
class Geyser(val x: Float, val period: Float, val blow: Float = 0.9f, val phase: Float = 0f) {
    private fun at(t: Float) = (t / period + phase).mod(1f) * period

    /** 0..1 strength. It blows at the end of each period, so a tank starts calm. */
    fun powerAt(t: Float): Float {
        val s = at(t) - (period - blow)
        return if (s < 0f) 0f else ease(s / 0.15f) * ease((blow - s) / 0.2f)
    }

    /** 0..1, rising over the second before it blows: the warning bubbles. */
    fun rumbleAt(t: Float): Float = ease(at(t) - (period - blow - 1f)).let { if (powerAt(t) > 0f) 1f else it }
}

/** Two ends of one pipe: a ring that reaches either mouth comes out of the other, moving as it was. */
class Portal(val ax: Float, val ay: Float, val bx: Float, val by: Float, val radius: Float = 62f)

/** The look of the water. Only a picture: the physics is the same in all of them. */
enum class Scene { LAGOON, KELP, SUNSET, NIGHT, ICE, VOLCANO }
