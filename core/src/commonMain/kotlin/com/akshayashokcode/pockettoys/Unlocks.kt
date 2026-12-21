package com.akshayashokcode.pockettoys

import androidx.compose.runtime.mutableIntStateOf
import com.akshayashokcode.pockettoys.platform.KeyValueStore

/** Something to collect: opens once the player has [stars] stars. */
class Unlock(val name: String, val stars: Int)

/** One shelf of the collection, one of which is in use at a time: ball finishes, frame colours. */
class UnlockSet(val key: String, val title: String, val items: List<Unlock>)

/**
 * What the player has chosen from each set, and which unlocks they've already been shown.
 * Kept in the store, so a game reads the choice when it starts.
 */
class Collection(
    private val store: KeyValueStore?,
    private val prefix: String,
    val sets: List<UnlockSet>,
    private val unlockAll: Boolean = false,
) {
    val version = mutableIntStateOf(0)

    fun isOpen(item: Unlock, stars: Int) = unlockAll || stars >= item.stars

    /** The chosen item of [set], falling back to the first if it isn't open (any more). */
    fun selected(set: UnlockSet, stars: Int): Int {
        val i = store?.getFloat(prefix + "skin." + set.key)?.toInt() ?: 0
        return if (i in set.items.indices && isOpen(set.items[i], stars)) i else 0
    }

    fun select(set: UnlockSet, index: Int) {
        store?.putFloat(prefix + "skin." + set.key, index.toFloat())
        version.intValue++
    }

    /** Items that opened between [before] and [after] stars. */
    fun openedBetween(before: Int, after: Int): List<Unlock> =
        sets.flatMap { it.items }.filter { it.stars in (before + 1)..after }

    /** Stars at the last visit to the collection: anything opened since is new. */
    var seenStars: Int
        get() = store?.getFloat(prefix + "skin.seenStars")?.toInt() ?: 0
        set(value) { store?.putFloat(prefix + "skin.seenStars", value.toFloat()); version.intValue++ }

    fun hasNew(stars: Int) = !unlockAll && openedBetween(seenStars, stars).isNotEmpty()
}
