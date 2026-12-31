package com.akshayashokcode.pockettoys.engine

import kotlin.test.Test
import kotlin.test.assertTrue

/** Every obstacle board, played to the end. On the JVM only: the player thinks hard, on every core. */
class SolvableTest {
    @Test
    fun everyAdventureCanBeSolved() {
        val results = Adventures.ALL.parallelStream().map { it to AutoPlayer(it, seed = 1).play(90f) }.toList()
        for ((level, r) in results) println("PLAYED ${level.name}: ${r.solved} in ${r.seconds} s, thrown back ${r.throwBacks} times")
        val stuck = results.filter { !it.second.solved }.map { it.first.name }
        assertTrue(stuck.isEmpty(), "never solved: $stuck")
        // The three-star times leave a person several times what a perfect player needs.
        for ((level, r) in results) {
            val three = BallTargets.of(level).three
            var best = r.seconds
            // Getting past a goalkeeper takes it some luck: a few more tries.
            for (seed in 2..4) if (three <= best * 2f) best = minOf(best, AutoPlayer(level, seed).play(30f).seconds)
            assertTrue(three > best * 2f, "${level.name}: three stars in ${level.par} s, best play $best s")
        }
    }

    /**
     * How hard each board is for someone slow (0.3 s) and unsteady (2.5 degrees): how often
     * they are thrown back. A yardstick for ordering levels, not a rule.
     */
    @Test
    fun unsteadyPlayersAreThrownBackMoreOnLaterBoards() {
        val order = BallPuzzleLevels.ALL.filter { it in Adventures.ALL }
        val back = order.parallelStream().mapToDouble { level ->
            (1..4).sumOf { AutoPlayer(level, seed = it, delay = 3, wobbleDeg = 2.5f).play(20f).throwBacks } / 4.0
        }.toArray()
        for ((i, l) in order.withIndex()) println("PLAYED unsteadily ${l.name}: thrown back ${back[i]} times in 20 s")
        val early = back.take(order.size / 2).average()
        val late = back.drop(order.size / 2).average()
        assertTrue(late > early, "early $early, late $late")
    }
}
