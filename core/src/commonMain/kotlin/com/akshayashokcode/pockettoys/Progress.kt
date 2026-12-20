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
    fun best(index: Int): Float? = get(best_(index))

    /** Records a solve; opens the next level. Returns true for a new best time. */
    fun solved(index: Int, seconds: Float): Boolean {
        if (index + 1 > (get(UNLOCKED)?.toInt() ?: 0) && index + 1 < count) put(UNLOCKED, (index + 1).toFloat())
        val old = best(index)
        val isBest = old == null || seconds < old
        if (isBest) put(best_(index), seconds)
        return isBest
    }

    private fun get(key: String): Float? = store?.getFloat(prefix + key) ?: memory[prefix + key]

    private fun put(key: String, value: Float) {
        memory[prefix + key] = value
        store?.putFloat(prefix + key, value)
        version.intValue++
    }

    private companion object {
        const val UNLOCKED = "progress.unlocked"
        const val CURRENT = "progress.current"
        fun best_(index: Int) = "best.$index"
    }
}
