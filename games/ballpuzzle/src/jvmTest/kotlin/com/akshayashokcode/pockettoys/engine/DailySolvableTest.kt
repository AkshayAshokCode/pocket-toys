package com.akshayashokcode.pockettoys.engine

import com.akshayashokcode.pockettoys.Days
import kotlin.test.Test
import kotlin.test.assertTrue

/** The boards nobody made by hand or played in [SolvableTest], played to the end. */
class DailySolvableTest {
    private fun unsolved(boards: List<Pair<String, Level>>) = boards.parallelStream()
        // A few tries each: the player can have bad luck too.
        .filter { (_, level) -> (1..3).none { AutoPlayer(level, seed = it).play(60f).solved } }
        .map { it.first }.toList()

    @Test
    fun threeMonthsOfDailyPuzzlesCanBeSolved() {
        val stuck = unsolved((Days.FIRST until Days.FIRST + 90).map { d -> DailyBoards.level(d).let { "#${Days.number(d)} ${it.name}" to it } })
        assertTrue(stuck.isEmpty(), "never solved: $stuck")
    }

    @Test
    fun everyOlderBoardCanBeSolved() {
        val stuck = unsolved(BallPuzzleLevels.ALL.filter { it !in Adventures.ALL }.map { it.name to it })
        assertTrue(stuck.isEmpty(), "never solved: $stuck")
    }
}
