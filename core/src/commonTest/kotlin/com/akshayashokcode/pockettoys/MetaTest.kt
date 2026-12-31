package com.akshayashokcode.pockettoys

import com.akshayashokcode.pockettoys.platform.KeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class MapStore : KeyValueStore {
    val map = HashMap<String, Float>()
    override fun getFloat(key: String) = map[key]
    override fun putFloat(key: String, value: Float) { map[key] = value }
}

class MetaTest {
    @Test
    fun starsComeFromTheTimeTargets() {
        val t = Targets.around(12.4f)
        assertEquals(12f, t.three)
        assertEquals(24f, t.two)
        assertEquals(0, t.stars(null))
        assertEquals(3, t.stars(12f))
        assertEquals(2, t.stars(20f))
        assertEquals(1, t.stars(30f))
        assertEquals(24f, t.nextGoal(1))
        assertEquals(12f, t.nextGoal(2))
        assertNull(t.nextGoal(3))
    }

    @Test
    fun starsAgreeWithTheTimeOnScreen() {
        val t = Targets(12f, 24f)
        // The clock shows whole tenths: this reads "12.0 s".
        assertEquals(3, t.stars(12.08f))
        assertEquals(2, t.stars(12.11f))
        assertEquals(1, t.stars(24.2f))
    }

    @Test
    fun aFallCostsTheThirdStarForThatRunOnly() {
        val t = Targets(12f, 24f, falls = true)
        assertEquals(2, t.stars(5f, fell = true))
        assertEquals(2, t.stars(20f, fell = true))
        assertEquals(1, t.stars(30f, fell = true), "time still decides between two and one")
        val store = MapStore()
        val p = Progress(store, 3, prefix = "x.")
        fun run(seconds: Float, fell: Boolean) = p.solved(0, seconds, t.stars(seconds, fell), t, opens = 2)
        run(5f, fell = true)
        assertEquals(2, p.stars(0, t), "quick, but not clean")
        // Slower and clean: the stars go up, the best time stays.
        assertFalse(run(11f, fell = false))
        assertEquals(3, p.stars(0, t))
        assertEquals(5f, p.best(0))
        run(4f, fell = true)
        assertEquals(3, Progress(store, 3, prefix = "x.").stars(0, t), "never taken away")
        assertEquals(3, totalStars(p, List(3) { t }, 0))
    }

    @Test
    fun starsFromBeforeTheyWereSavedAreKept() {
        val t = Targets(12f, 24f, falls = true)
        val store = MapStore().apply { map["x.best.0"] = 9f }
        val p = Progress(store, 3, prefix = "x.")
        assertEquals(3, p.stars(0, t))
        p.solved(0, 8f, t.stars(8f, fell = true), t, opens = 2)
        assertEquals(3, p.stars(0, t))
    }

    @Test
    fun starsMoveWithTheirLevels() {
        val t = Targets(12f, 24f, falls = true)
        val store = MapStore()
        Progress(store, 3, prefix = "x.").solved(0, 5f, 2, t, opens = 1)
        Progress.rearrange(store, "x.", order = 2, moved = listOf(2, 0, 1))
        val p = Progress(store, 3, prefix = "x.")
        assertEquals(2, p.stars(2, t))
        assertEquals(0, p.stars(0, t))
    }

    @Test
    fun solvingMovesOnButReplayingDoesNot() {
        val store = MapStore()
        val p = Progress(store, 3, prefix = "x.")
        assertTrue(p.isOpen(0))
        assertFalse(p.isOpen(1), "the second level is locked until the first is solved")
        p.solved(0, 9f)
        assertTrue(p.isOpen(1))
        assertFalse(p.isOpen(2))
        assertEquals(1, Progress(store, 3, prefix = "x.").current, "a fresh launch continues at the next level")
        // Going back to better a time stays there, and never locks anything or loses a best time.
        p.current = 0
        assertFalse(p.solved(0, 12f))
        assertEquals(0, p.current)
        assertEquals(9f, p.best(0))
        assertEquals(1, p.unlocked)
        p.current = 2
        assertEquals(1, p.current, "a locked level can't be current")
        p.solved(1, 5f)
        p.current = 2
        p.solved(2, 5f)
        assertEquals(2, p.current, "nothing after the last level")
    }

    @Test
    fun totalStarsAddLevelsAndDailies() {
        val store = MapStore()
        val p = Progress(store, 3, prefix = "x.")
        val t = List(3) { Targets(10f, 20f) }
        p.solved(0, 5f)
        p.solved(1, 15f)
        assertEquals(5, totalStars(p, t, 0))
        assertEquals(9, totalStars(p, t, 4))
    }

    @Test
    fun aStreakGrowsDayByDayAndBreaksAfterAGap() {
        val store = MapStore()
        val day = Days.FIRST + 10
        assertEquals(0, DailyRecord(store, "x.", day).streak)
        DailyRecord(store, "x.", day).record(30f, 1)
        DailyRecord(store, "x.", day + 1).record(30f, 2)
        val d2 = DailyRecord(store, "x.", day + 2)
        assertEquals(2, d2.streak, "alive until today's is done")
        d2.record(30f, 3)
        assertEquals(3, d2.streak)
        // Solving the same day again doesn't count twice.
        d2.record(20f, 3)
        assertEquals(3, DailyRecord(store, "x.", day + 2).streak)
        assertEquals(3, DailyRecord(store, "x.", day + 2).bestStreak)
        // Two days missed: gone.
        assertEquals(0, DailyRecord(store, "x.", day + 5).streak)
        DailyRecord(store, "x.", day + 5).record(30f, 1)
        assertEquals(1, DailyRecord(store, "x.", day + 5).streak)
        assertEquals(3, DailyRecord(store, "x.", day + 5).bestStreak)
    }

    @Test
    fun oneMissedDayAWeekIsForgiven() {
        val store = MapStore()
        val day = Days.FIRST + 100
        DailyRecord(store, "x.", day).record(30f, 1)
        // Skip day + 1.
        assertEquals(1, DailyRecord(store, "x.", day + 2).streak)
        DailyRecord(store, "x.", day + 2).record(30f, 1)
        assertEquals(2, DailyRecord(store, "x.", day + 2).streak)
        // Another skip within the week breaks it.
        assertEquals(0, DailyRecord(store, "x.", day + 4).streak)
        DailyRecord(store, "x.", day + 4).record(30f, 1)
        assertEquals(1, DailyRecord(store, "x.", day + 4).streak)
        // A week after the last grace day, a skip is forgiven again.
        for (d in day + 5..day + 9) DailyRecord(store, "x.", d).record(30f, 1)
        assertEquals(6, DailyRecord(store, "x.", day + 11).streak)
    }

    @Test
    fun dailyStarsCountTheBestOfEachDay() {
        val store = MapStore()
        val day = Days.FIRST
        val r = DailyRecord(store, "x.", day)
        assertTrue(r.record(40f, 1))
        assertTrue(r.record(20f, 2))
        assertFalse(r.record(25f, 2))
        assertTrue(r.record(10f, 3))
        assertEquals(3, DailyRecord.totalStars(store, "x."))
        DailyRecord(store, "x.", day + 1).record(40f, 1)
        assertEquals(4, DailyRecord.totalStars(store, "x."))
        assertEquals(10f, DailyRecord(store, "x.", day + 1).best(day))
        assertEquals(1, Days.number(Days.FIRST))
    }

    @Test
    fun collectionOpensWithStarsAndRemembersTheChoice() {
        val store = MapStore()
        val set = UnlockSet("balls", "Balls", listOf(Unlock("Steel", 0), Unlock("Gold", 10), Unlock("Glass", 20)))
        val c = Collection(store, "x.", listOf(set))
        assertTrue(c.isOpen(set.items[0], 0))
        assertFalse(c.isOpen(set.items[1], 9))
        c.select(set, 1)
        assertEquals(1, c.selected(set, 12))
        assertEquals(0, c.selected(set, 5), "falls back when not open")
        assertEquals(listOf("Gold", "Glass"), c.openedBetween(9, 25).map { it.name })
        assertTrue(c.hasNew(12))
        c.seenStars = 12
        assertFalse(c.hasNew(12))
        assertTrue(Collection(store, "x.", listOf(set), unlockAll = true).isOpen(set.items[2], 0))
    }
}
