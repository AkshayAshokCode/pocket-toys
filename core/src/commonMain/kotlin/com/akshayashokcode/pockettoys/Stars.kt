package com.akshayashokcode.pockettoys

import kotlin.math.roundToInt

/**
 * Time targets for one level. Any solve earns one star, a time within [two] seconds two,
 * and within [three] seconds all three.
 */
class Targets(val three: Float, val two: Float) {
    fun stars(seconds: Float?): Int = when {
        seconds == null -> 0
        seconds <= three -> 3
        seconds <= two -> 2
        else -> 1
    }

    /** The time to beat for one more star, or null at three stars. */
    fun nextGoal(seconds: Float?): Float? = when (stars(seconds)) {
        3 -> null
        2 -> three
        else -> two
    }

    companion object {
        /** Whole seconds: three stars within [three], two within twice that. */
        fun around(three: Float): Targets {
            val t = three.roundToInt().coerceAtLeast(3).toFloat()
            return Targets(t, (t * 2f).roundToInt().toFloat())
        }
    }
}

/** Stars earned on the levels so far, plus those from daily puzzles. */
fun totalStars(progress: Progress, targets: List<Targets>, daily: Int): Int {
    var sum = daily
    for (i in targets.indices) sum += targets[i].stars(progress.best(i))
    return sum
}
