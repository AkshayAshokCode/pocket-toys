package com.akshayashokcode.pockettoys

import androidx.compose.runtime.mutableIntStateOf
import com.akshayashokcode.pockettoys.platform.KeyValueStore

/**
 * Which levels are open, the one being played, and best times. Solving a level opens
 * the next. Kept in the platform store, so it survives restarts; without a store it
 * lasts for the session.
 */
class Progress(
    private val store: KeyValueStore?,
    private val count: Int,
    private val unlockAll: Boolean = false,
    /** Keeps each game's progress apart; the ball puzzle's keys have none. */
    private val prefix: String = "",
) {
    private val memory = HashMap<String, Float>()

    /** Bumped on every change, so Compose re-reads what it shows. */
    val version = mutableIntStateOf(0)

    init {
        // Unlocking is saved, so the levels stay open on a normal launch afterwards.
        if (unlockAll && store != null) put(UNLOCKED, (count - 1).toFloat())
    }

    /** Highest open level index. */
    val unlocked: Int get() = if (unlockAll) count - 1 else get(UNLOCKED)?.toInt()?.coerceIn(0, count - 1) ?: 0

    /** Index of the level last played. */
    var current: Int
        get() = (get(CURRENT)?.toInt() ?: 0).coerceIn(0, unlocked)
        set(value) { put(CURRENT, value.toFloat()) }

    fun isOpen(index: Int) = index <= unlocked

    /** Best time in seconds, or null if never solved. */
    fun best(index: Int): Float? = get(best_(index))?.takeIf { it > 0f }

    /**
     * Stars held on a level: the most any one run earned. Where none were saved (times from
     * before they were), the best time decides.
     */
    fun stars(index: Int, targets: Targets): Int = get(stars_(index))?.toInt()?.takeIf { it > 0 } ?: targets.stars(best(index))

    /**
     * Records a solve worth [stars] on a level with [targets], as below. The fastest run and
     * the one with the most stars can differ, so each is kept. Never takes a star away.
     */
    fun solved(index: Int, seconds: Float, stars: Int, targets: Targets, opens: Int): Boolean {
        put(stars_(index), maxOf(stars, stars(index, targets)).toFloat())
        return solved(index, seconds, opens)
    }

    /**
     * Records a solve and opens the next level, or the next [opens]: with two open, a
     * player stuck on one has another to try. Returns true for a new best time.
     */
    fun solved(index: Int, seconds: Float, opens: Int = 1): Boolean {
        val next = (index + opens).coerceAtMost(count - 1)
        if (next > (get(UNLOCKED)?.toInt() ?: 0)) put(UNLOCKED, next.toFloat())
        val old = best(index)
        val isBest = old == null || seconds < old
        if (isBest) put(best_(index), seconds)
        // Leaving from the solved card, or closing the app there, continues at the next level.
        if (old == null && current == index) current = (index + 1).coerceAtMost(count - 1)
        return isBest
    }

    private fun get(key: String): Float? = store?.getFloat(prefix + key) ?: memory[prefix + key]

    private fun put(key: String, value: Float) {
        memory[prefix + key] = value
        store?.putFloat(prefix + key, value)
        version.intValue++
    }

    companion object {
        private const val UNLOCKED = "progress.unlocked"
        private const val CURRENT = "progress.current"
        private const val ORDER = "progress.order"
        private fun best_(index: Int) = "best.$index"
        private fun stars_(index: Int) = "stars.$index"

        /**
         * Call before reading progress once a game's list of levels has been reordered.
         * [moved] says where each level of the old list is now, or null if it's gone. Best
         * times and stars move with their levels, everything up to [opens] past the furthest solved
         * one is open, and play picks up at the first unsolved. Does its work once per [order].
         */
        fun rearrange(store: KeyValueStore?, prefix: String, order: Int, moved: List<Int?>, opens: Int = 1) {
            if (store == null || (store.getFloat(prefix + ORDER) ?: 1f) >= order) return
            val old = moved.indices.map { store.getFloat(prefix + best_(it))?.takeIf { t -> t > 0f } }
            if (store.getFloat(prefix + UNLOCKED) != null || old.any { it != null }) {
                val times = HashMap<Int, Float>()
                val stars = HashMap<Int, Float>()
                for ((i, to) in moved.withIndex()) {
                    val t = old[i]
                    if (to != null && t != null) times[to] = t
                    if (to != null) store.getFloat(prefix + stars_(i))?.let { stars[to] = it }
                }
                // The store can't delete: 0 means never solved.
                for (i in 0..maxOf(moved.lastIndex, times.keys.maxOrNull() ?: 0)) {
                    store.putFloat(prefix + best_(i), times[i] ?: 0f)
                    store.putFloat(prefix + stars_(i), stars[i] ?: 0f)
                }
                val open = times.keys.maxOrNull()?.plus(opens) ?: 0
                store.putFloat(prefix + UNLOCKED, open.toFloat())
                store.putFloat(prefix + CURRENT, ((0..open).firstOrNull { it !in times } ?: open).toFloat())
            }
            store.putFloat(prefix + ORDER, order.toFloat())
        }
    }
}
