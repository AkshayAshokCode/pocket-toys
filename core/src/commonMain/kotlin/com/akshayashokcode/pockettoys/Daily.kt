package com.akshayashokcode.pockettoys

import androidx.compose.runtime.mutableIntStateOf
import com.akshayashokcode.pockettoys.platform.KeyValueStore
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Days, counted in the player's own time zone so a new puzzle arrives at their midnight. */
object Days {
    /** Day 1 of the daily puzzle: 21 December 2026. */
    const val FIRST = 20808

    @OptIn(ExperimentalTime::class)
    private fun localSeconds(utcOffsetSeconds: Int): Long = Clock.System.now().epochSeconds + utcOffsetSeconds

    /** Days since 1 January 1970, local time. */
    fun today(utcOffsetSeconds: Int): Int = localSeconds(utcOffsetSeconds).floorDiv(86_400L).toInt()

    /** Seconds until the next local midnight. */
    fun secondsToMidnight(utcOffsetSeconds: Int): Int = (86_400L - localSeconds(utcOffsetSeconds).mod(86_400L)).toInt()

    /** The puzzle's number: #1 on the first day. */
    fun number(day: Int) = day - FIRST + 1
}

/**
 * One game's daily puzzles: the best time and stars for each day, the streak of days
 * in a row solved, and all the stars earned from dailies.
 *
 * Missing a single day doesn't break the streak, once a week: the "grace day".
 */
class DailyRecord(private val store: KeyValueStore?, private val prefix: String, val today: Int) {
    private val memory = HashMap<String, Float>()

    /** Bumped on every change, so Compose re-reads what it shows. */
    val version = mutableIntStateOf(0)

    fun best(day: Int): Float? = get("daily.best.$day")
    fun stars(day: Int): Int = get("daily.stars.$day")?.toInt() ?: 0
    val solvedToday: Boolean get() = best(today) != null

    /** All stars from daily puzzles. */
    val totalStars: Int get() = get(TOTAL)?.toInt() ?: 0

    private val last: Int get() = get(LAST)?.toInt() ?: Int.MIN_VALUE / 2
    private val graceDay: Int get() = get(GRACE)?.toInt() ?: Int.MIN_VALUE / 2

    /** A day can be skipped if no day was skipped in the week before. */
    private fun graceFree(skipped: Int) = skipped - graceDay >= 7

    /** Days in a row, still alive if today's isn't done yet. */
    val streak: Int get() {
        val s = get(STREAK)?.toInt() ?: 0
        return when {
            last >= today - 1 -> s
            last == today - 2 && graceFree(today - 1) -> s
            else -> 0
        }
    }

    val bestStreak: Int get() = get(BEST_STREAK)?.toInt() ?: 0

    /** Records today's solve. Returns true for a new best time today. */
    fun record(seconds: Float, stars: Int): Boolean {
        val old = best(today)
        val isBest = old == null || seconds < old
        if (isBest) put("daily.best.$today", seconds)
        val gained = stars - stars(today)
        if (gained > 0) {
            put("daily.stars.$today", stars.toFloat())
            put(TOTAL, (totalStars + gained).toFloat())
        }
        if (last != today) {
            // Read before using the grace day: using it changes what [streak] reports.
            val alive = streak
            val s = when {
                last == today - 1 -> alive + 1
                last == today - 2 && graceFree(today - 1) -> { put(GRACE, (today - 1).toFloat()); alive + 1 }
                else -> 1
            }
            put(STREAK, s.toFloat())
            put(LAST, today.toFloat())
            if (s > bestStreak) put(BEST_STREAK, s.toFloat())
        }
        return isBest
    }

    private fun get(key: String): Float? = store?.getFloat(prefix + key) ?: memory[prefix + key]

    private fun put(key: String, value: Float) {
        memory[prefix + key] = value
        store?.putFloat(prefix + key, value)
        version.intValue++
    }

    companion object {
        private const val TOTAL = "daily.stars"
        private const val LAST = "daily.last"
        private const val STREAK = "daily.streak"
        private const val BEST_STREAK = "daily.bestStreak"
        private const val GRACE = "daily.grace"

        /** Daily stars without making a record for a day. */
        fun totalStars(store: KeyValueStore?, prefix: String) = store?.getFloat(prefix + TOTAL)?.toInt() ?: 0
    }
}
