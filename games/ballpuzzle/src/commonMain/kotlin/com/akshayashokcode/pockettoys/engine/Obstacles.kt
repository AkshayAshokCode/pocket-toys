package com.akshayashokcode.pockettoys.engine

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * The things that live on a board besides walls, pegs and holes. Each is a fixed
 * description plus, for the moving ones, where it is at a given moment: a pure function
 * of the board's clock. So the physics and the renderer always agree, a restarted level
 * always plays the same, and its timing can be learned.
 *
 * Board units and seconds. Nothing here allocates once built.
 */

/** Flowing water: carries a ball along with it, so a ball rolling across comes out downstream. */
class River(
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    /** The current, in px/s. */
    val flowX: Float, val flowY: Float,
) {
    fun contains(x: Float, y: Float) = x in left..right && y in top..bottom
    val speed: Float get() = sqrt(flowX * flowX + flowY * flowY)

    companion object {
        /** How quickly the water drags a ball up to its own speed, per second. */
        const val DRAG = 2.6f
    }
}

/** A strip of moving air that blows in gusts: [blowSeconds] on out of every [period]. */
class Fan(
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    /** The push at full blast, px/s². */
    val pushX: Float, val pushY: Float,
    val period: Float = 3f,
    val blowSeconds: Float = 1.6f,
    val phase: Float = 0f,
) {
    fun contains(x: Float, y: Float) = x in left..right && y in top..bottom

    /** 0 (still) to 1 (full blast), easing in and out. */
    fun strength(clock: Float) = pulse(clock + phase, period, blowSeconds, 0.3f)
}

enum class Ground {
    /** Slippery: a ball hardly slows, and hardly steers. */
    ICE,
    /** Sticky: a ball crawls, and stops dead when the tilt lets up. */
    HONEY,
    /** A golf bunker: heavy going, but not as bad as honey. */
    SAND,
}

/** A patch of different floor. */
class Patch(val ground: Ground, val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun contains(x: Float, y: Float) = x in left..right && y in top..bottom
}

/**
 * A tornado wandering along [path] (x, y pairs), taking [period] seconds for the round
 * trip. It drags balls in from [reach] away, and one that touches its foot is whirled up
 * and thrown back to where it started.
 */
class Tornado(
    val path: FloatArray,
    val period: Float,
    val phase: Float = 0f,
    /** True to go round and round a closed path; false to go to the end and back. */
    val loop: Boolean = false,
    val reach: Float = 130f,
) {
    private val points = path.size / 2
    private val legs = if (loop) points else points - 1
    private val lengths = FloatArray(legs) { i ->
        val j = (i + 1) % points
        val dx = path[2 * j] - path[2 * i]
        val dy = path[2 * j + 1] - path[2 * i + 1]
        sqrt(dx * dx + dy * dy)
    }
    private val total = lengths.sum()

    fun x(clock: Float) = along(clock, 0)
    fun y(clock: Float) = along(clock, 1)

    private fun along(clock: Float, axis: Int): Float {
        if (total <= 0f) return path[axis]
        val u = fraction((clock + phase) / period)
        // There and back slows down at the ends; round and round keeps a steady pace.
        var d = total * (if (loop) u else 0.5f - 0.5f * cos(u * TAU))
        for (i in 0 until legs) {
            if (d <= lengths[i] || i == legs - 1) {
                val a = path[2 * i + axis]
                val b = path[2 * ((i + 1) % points) + axis]
                return a + (b - a) * (d / lengths[i]).coerceIn(0f, 1f)
            }
            d -= lengths[i]
        }
        return path[axis]
    }

    companion object {
        /** Touching this close to the middle, a ball is picked up. */
        const val CORE = 40f
    }
}

/** A windmill: [arms] bars turning about ([x], [y]), sweeping balls along. */
class Spinner(
    val x: Float, val y: Float,
    val length: Float,
    val degPerSec: Float,
    val arms: Int = 2,
    val phaseDeg: Float = 0f,
) {
    /** Radians per second; positive is clockwise on screen. */
    val omega = degPerSec * DEG

    fun angle(clock: Float, arm: Int) = phaseDeg * DEG + omega * clock + TAU * arm / arms

    companion object {
        /** Half the thickness of an arm. */
        const val HALF = 9f
        const val HUB = 22f
    }
}

/** A block that slides [dx], [dy] either way from its middle position. */
class Slider(
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    val dx: Float, val dy: Float,
    val period: Float,
    val phase: Float = 0f,
) {
    private fun swing(clock: Float) = sin((clock + phase) / period * TAU)
    private fun rate(clock: Float) = cos((clock + phase) / period * TAU) * TAU / period
    fun offsetX(clock: Float) = dx * swing(clock)
    fun offsetY(clock: Float) = dy * swing(clock)
    fun speedX(clock: Float) = dx * rate(clock)
    fun speedY(clock: Float) = dy * rate(clock)
}

/** An electromagnet: a solid puck that pulls the steel balls in while it is switched on. */
class Magnet(
    val x: Float, val y: Float,
    val reach: Float = 200f,
    val pull: Float = 3600f,
    val period: Float = 3f,
    val onSeconds: Float = 1.5f,
    val phase: Float = 0f,
) {
    fun strength(clock: Float) = pulse(clock + phase, period, onSeconds, 0.12f)

    companion object {
        const val RADIUS = 30f
    }
}

/** Two linked portals: a ball rolling into one comes out of the other, just as fast. */
class Portal(val ax: Float, val ay: Float, val bx: Float, val by: Float) {
    companion object {
        const val RADIUS = 40f
        /** This close to the middle, the ball goes through. */
        const val ENTER = 24f
    }
}

/** A hole with a lid that slides open for [openSeconds] out of every [period]. */
class Blinker(
    val x: Float, val y: Float,
    val period: Float = 3f,
    val openSeconds: Float = 1.4f,
    val phase: Float = 0f,
) {
    /** 0 (shut) to 1 (wide open). Balls fall in past a half. */
    fun aperture(clock: Float) = pulse(clock + phase, period, openSeconds, 0.25f)

    /** 0..1 in the last moments before the lid opens, as a warning. */
    fun warning(clock: Float): Float {
        val t = fraction((clock + phase) / period) * period
        return ((t - (period - WARN)) / WARN).coerceIn(0f, 1f)
    }

    companion object {
        const val WARN = 0.6f
    }
}

/** A door and the button that opens it. Once a ball has rolled over the button it stays open. */
class Door(val wall: Wall, val buttonX: Float, val buttonY: Float) {
    companion object {
        const val BUTTON_RADIUS = 36f
    }
}

/**
 * A table-football rod across the board at [x]: [men] players [spacing] apart, sliding
 * [slide] either way along it. Every [kickEvery] seconds they draw back and kick toward
 * their [facing]: -1 sends the ball back to the left, +1 helps it on to the right.
 */
class FoosballRod(
    val x: Float,
    val men: Int,
    val spacing: Float,
    val slide: Float,
    val period: Float,
    val phase: Float = 0f,
    val facing: Float = -1f,
    val kickEvery: Float = 2.6f,
    val kickPhase: Float = 0f,
) {
    /** How far the rod has slid, and how fast it is sliding. */
    fun offset(clock: Float) = slide * sin((clock + phase) / period * TAU)
    fun slideSpeed(clock: Float) = slide * cos((clock + phase) / period * TAU) * TAU / period

    /** Where player [man] stands along the rod. */
    fun manY(clock: Float, man: Int) = DexterityBoard.CENTER + (man - (men - 1) / 2f) * spacing + offset(clock)

    /** How far the feet have swung from under the rod: a slow draw back, a sharp kick, and down again. */
    fun foot(clock: Float): Float {
        val t = kickTime(clock)
        return facing * when {
            t < DRAW -> -BACK * t / DRAW
            t < DRAW + STRIKE -> -BACK + (BACK + KICK) * (t - DRAW) / STRIKE
            t < DRAW + STRIKE + SETTLE -> KICK * (1f - (t - DRAW - STRIKE) / SETTLE)
            else -> 0f
        }
    }

    fun footSpeed(clock: Float): Float {
        val t = kickTime(clock)
        return facing * when {
            t < DRAW -> -BACK / DRAW
            t < DRAW + STRIKE -> (BACK + KICK) / STRIKE
            t < DRAW + STRIKE + SETTLE -> -KICK / SETTLE
            else -> 0f
        }
    }

    private fun kickTime(clock: Float) = fraction((clock + kickPhase) / kickEvery) * kickEvery

    companion object {
        /** Half a foot's size, across the rod and along it. */
        const val HALF_X = 12f
        const val HALF_Y = 25f
        const val BACK = 16f
        const val KICK = 38f
        private const val DRAW = 0.4f
        private const val STRIKE = 0.08f
        private const val SETTLE = 0.3f
    }
}

/**
 * A round hill, or a hollow if [steep] is negative: flat out to [flat] from the middle, then
 * a slope down to [radius]. The slope pushes a ball downhill, hardest halfway: [steep] px/s².
 */
class Hill(val x: Float, val y: Float, val radius: Float, val steep: Float, val flat: Float = 0f) {
    /** The push away from the middle, [d] from it. */
    fun push(d: Float): Float {
        if (d <= flat || d >= radius) return 0f
        val u = (d - flat) / (radius - flat)
        return steep * 4f * u * (1f - u)
    }

    /** How high the ground is [d] from the middle, for drawing: about 1 on top of a big hill. */
    fun height(d: Float): Float {
        if (d >= radius) return 0f
        val u = ((d - flat) / (radius - flat)).coerceAtLeast(0f)
        return steep * (radius - flat) * (2f / 3f - 2f * u * u + 4f / 3f * u * u * u) / 120000f
    }
}

/** Where a ball is lost and goes back to its start: a pond, or a bowling lane's gutter. */
class Pit(val left: Float, val top: Float, val right: Float, val bottom: Float, val water: Boolean) {
    /** How far inside the edge ([x], [y]) is, about; negative outside. Ponds are oval. */
    fun depth(x: Float, y: Float): Float {
        if (!water) return minOf(minOf(x - left, right - x), minOf(y - top, bottom - y))
        val rx = (right - left) / 2f
        val ry = (bottom - top) / 2f
        val nx = (x - left - rx) / rx
        val ny = (y - top - ry) / ry
        return (1f - sqrt(nx * nx + ny * ny)) * minOf(rx, ry)
    }
}

/**
 * A bowling pin. A brisk knock topples it: it falls over and slides off the way it was hit,
 * and fells another pin only if it runs into it. The goal waits for them all.
 */
class Pin(val x: Float, val y: Float) {
    companion object {
        const val RADIUS = 17f
        /** A slower ball than this just bumps it, px/s. */
        const val TOPPLE = 110f
        /** What it takes for a sliding pin to fell another, px/s. */
        const val TOPPLE_PIN = 70f
        /** From foot to head once it is lying down, and half its thickness. */
        const val LENGTH = 42f
        const val BODY = 9f
        /** Seconds to fall flat, and until it is swept away. */
        const val FALL = 0.22f
        const val LIFE = 1.1f
        /** How fast it slides to a stop, per second. */
        const val DRAG = 4.5f
    }
}

/** An ice-hockey player on a rail at [x], sliding after the ball at [speed]. Fool them: go one way, then shoot the other. */
class Keeper(
    val x: Float, val top: Float, val bottom: Float,
    val speed: Float,
    /** Half the length of the stick and pads. */
    val half: Float = 46f,
    /** The one in goal wears the mask. */
    val goalie: Boolean = false,
) {
    companion object {
        const val HALF_X = 13f
    }
}

/**
 * A pinball flipper on a pivot at ([x], [y]): it lies at [restDeg] and every [period] seconds
 * flicks [swingDeg] and drops back.
 */
class Flipper(
    val x: Float, val y: Float,
    val length: Float,
    val restDeg: Float,
    val swingDeg: Float,
    val period: Float = 1.6f,
    val phase: Float = 0f,
) {
    fun angle(clock: Float): Float {
        val t = time(clock)
        val up = when {
            t < FLICK -> t / FLICK
            t < FLICK + HOLD -> 1f
            t < FLICK + HOLD + DROP -> 1f - (t - FLICK - HOLD) / DROP
            else -> 0f
        }
        return (restDeg + swingDeg * up) * DEG
    }

    /** Radians per second. */
    fun omega(clock: Float): Float {
        val t = time(clock)
        return swingDeg * DEG * when {
            t < FLICK -> 1f / FLICK
            t < FLICK + HOLD -> 0f
            t < FLICK + HOLD + DROP -> -1f / DROP
            else -> 0f
        }
    }

    private fun time(clock: Float) = fraction((clock + phase) / period) * period

    companion object {
        const val HALF = 13f
        private const val FLICK = 0.09f
        private const val HOLD = 0.12f
        private const val DROP = 0.2f
    }
}

/** The look of the board's floor. */
enum class Floor { CARD, MEADOW, DESERT, SNOW, WORKSHOP, NIGHT, PITCH, GOLF, LANE, RINK, BAIZE, ARCADE }

/** Everything on a board that moves, pushes or opens. */
class Obstacles(
    val rivers: List<River> = emptyList(),
    val fans: List<Fan> = emptyList(),
    val patches: List<Patch> = emptyList(),
    val tornadoes: List<Tornado> = emptyList(),
    val spinners: List<Spinner> = emptyList(),
    val sliders: List<Slider> = emptyList(),
    val magnets: List<Magnet> = emptyList(),
    val portals: List<Portal> = emptyList(),
    val blinkers: List<Blinker> = emptyList(),
    val doors: List<Door> = emptyList(),
    val rods: List<FoosballRod> = emptyList(),
    val hills: List<Hill> = emptyList(),
    val pits: List<Pit> = emptyList(),
    val pins: List<Pin> = emptyList(),
    val keepers: List<Keeper> = emptyList(),
    val flippers: List<Flipper> = emptyList(),
) {
    /** Whether anything here changes how a ball rolls, as opposed to what it bumps into. */
    val hasFields = rivers.isNotEmpty() || fans.isNotEmpty() || patches.isNotEmpty() || tornadoes.isNotEmpty() || magnets.isNotEmpty() || hills.isNotEmpty()
    val hasSolids = spinners.isNotEmpty() || sliders.isNotEmpty() || magnets.isNotEmpty() || doors.isNotEmpty() || rods.isNotEmpty() ||
        pins.isNotEmpty() || keepers.isNotEmpty() || flippers.isNotEmpty()

    /** How many different kinds are here. */
    val kinds: Int
        get() = listOf(rivers, fans, patches, tornadoes, spinners, sliders, magnets, portals, blinkers, doors, rods, hills, pits, pins, keepers, flippers).count { it.isNotEmpty() }

    /** How high the ground is at ([x], [y]), in hill heights. */
    fun heightAt(x: Float, y: Float): Float {
        var h = 0f
        for (i in 0 until hills.size) {
            val k = hills[i]
            val dx = x - k.x
            val dy = y - k.y
            h += k.height(sqrt(dx * dx + dy * dy))
        }
        return h
    }

    companion object {
        val None = Obstacles()
    }
}


internal fun fraction(v: Float) = v - floor(v)

/** On for the first [on] of every [period] seconds, ramping up and down over [ease]: 0..1. */
private fun pulse(t: Float, period: Float, on: Float, ease: Float): Float {
    val p = fraction(t / period) * period
    return when {
        p < ease -> p / ease
        p < on -> 1f
        p < on + ease -> 1f - (p - on) / ease
        else -> 0f
    }
}
