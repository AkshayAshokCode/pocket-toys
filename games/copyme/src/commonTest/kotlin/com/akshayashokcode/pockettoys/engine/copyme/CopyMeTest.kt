package com.akshayashokcode.pockettoys.engine.copyme

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CopyMeTest {
    private class Log : CopyEvents {
        val notes = mutableListOf<Int>()
        var wrong = 0
        var solved = -1f
        var failed = false
        override fun note(pad: Int) { notes += pad }
        override fun wrong() { wrong++ }
        override fun solved(seconds: Float) { solved = seconds }
        override fun failed() { failed = true }
    }

    private val log = Log()

    private fun CopyMe.waitForTurn() {
        var n = 0
        while (phase != CopyMe.Phase.INPUT && n < 100_000) { advance(1f / 120f); n++ }
        check(phase == CopyMe.Phase.INPUT) { "never reached input: $phase" }
    }

    /** Plays a whole level perfectly. */
    private fun CopyMe.playPerfectly() {
        while (phase != CopyMe.Phase.SOLVED) {
            waitForTurn()
            for (k in 0 until roundLength) press(expected(k))
        }
    }

    @Test
    fun playbackSoundsEachStepOfTheRoundInOrder() {
        val g = CopyMe(log, Random(4), CopyLevels.ALL[1])
        g.waitForTurn()
        assertEquals(g.roundLength, log.notes.size)
        assertEquals((0 until g.roundLength).map { g.shown(it) }, log.notes)
    }

    @Test
    fun aPerfectRunSolvesEveryLevel() {
        for (level in CopyLevels.ALL) {
            val l = Log()
            val g = CopyMe(l, Random(7), level)
            g.playPerfectly()
            assertTrue(l.solved > 0f, "${level.name} solved")
            assertEquals(0, l.wrong)
        }
    }

    @Test
    fun theSequenceGrowsByOneEachRound() {
        val g = CopyMe(log, Random(1), CopyLevels.ALL[2])
        val lengths = mutableListOf<Int>()
        while (g.phase != CopyMe.Phase.SOLVED) {
            g.waitForTurn()
            lengths += g.roundLength
            for (k in 0 until g.roundLength) g.press(g.expected(k))
        }
        assertEquals((CopyLevels.ALL[2].startLength..CopyLevels.ALL[2].length).toList(), lengths)
    }

    @Test
    fun aWrongPressCostsALifeAndReplaysTheRound() {
        val g = CopyMe(log, Random(2), CopyLevels.ALL[1])
        g.waitForTurn()
        val len = g.roundLength
        g.press((g.expected(0) + 1) % 4)
        assertEquals(2, g.lives)
        assertEquals(CopyMe.Phase.BAD, g.phase)
        g.waitForTurn()
        assertEquals(len, g.roundLength, "same round again")
    }

    @Test
    fun threeMistakesFailTheLevel() {
        val g = CopyMe(log, Random(2), CopyLevels.ALL[1])
        repeat(3) { g.waitForTurnOrFail(); g.press((g.expected(0) + 1) % 4) }
        assertEquals(CopyMe.Phase.FAILED, g.phase)
        assertTrue(log.failed)
    }

    private fun CopyMe.waitForTurnOrFail() { if (phase != CopyMe.Phase.FAILED) waitForTurn() }

    @Test
    fun backwardsLevelsWantTheLastNoteFirst() {
        val level = CopyLevels.ALL.first { it.backwards }
        val g = CopyMe(log, Random(3), level)
        g.waitForTurn()
        assertEquals(g.shown(g.roundLength - 1), g.expected(0))
        assertEquals(g.shown(0), g.expected(g.roundLength - 1))
    }

    @Test
    fun soundOnlyPlaybackLightsNothing() {
        val g = CopyMe(log, Random(3), CopyLevels.ALL.first { it.soundOnly })
        var anyLit = false
        while (g.phase != CopyMe.Phase.INPUT) { g.advance(1f / 120f); if (g.lit >= 0) anyLit = true }
        assertTrue(!anyLit)
        assertTrue(log.notes.isNotEmpty(), "but the notes still play")
    }

    @Test
    fun shuffleMovesPadsBetweenRounds() {
        val g = CopyMe(log, Random(9), CopyLevels.ALL.first { it.shuffle })
        val layouts = mutableSetOf<List<Int>>()
        while (g.phase != CopyMe.Phase.SOLVED) {
            g.waitForTurn()
            layouts += g.slotOf.take(g.level.pads)
            for (k in 0 until g.roundLength) g.press(g.expected(k))
        }
        assertTrue(layouts.size > 1, "pads moved")
        for (l in layouts) assertEquals(l.toSet(), (0 until g.level.pads).toSet(), "still one pad per slot")
    }

    @Test
    fun noPadThreeTimesInARow() {
        for (seed in 1..50) {
            val g = CopyMe(log, Random(seed), CopyLevels.ALL.last())
            val s = (0 until g.level.length).map { g.shown(it) }
            for (i in 2 until s.size) assertTrue(!(s[i] == s[i - 1] && s[i] == s[i - 2]), "seed $seed: $s")
        }
    }

    @Test
    fun levelsGetHarder() {
        val all = CopyLevels.ALL
        assertEquals(12, all.size)
        // Total notes to remember across the level, scaled by speed, plus twists.
        fun score(l: CopyLevel) = l.length * (0.6f / l.stepSeconds) + l.pads +
            (if (l.backwards) 3 else 0) + (if (l.soundOnly) 3 else 0) + (if (l.shuffle) 3 else 0)
        for (i in 1 until all.size) assertTrue(score(all[i]) >= score(all[i - 1]) - 2.5f, "${all[i].name} is a big step back")
        assertTrue(score(all.last()) > score(all.first()) * 3)
    }
}
