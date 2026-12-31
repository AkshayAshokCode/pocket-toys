package com.akshayashokcode.pockettoys.engine.ringtoss

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Plays every tank with [RingPlayer]. While tuning, `RING_LEVELS=13,20` plays only those and
 * `RING_SEEDS=5` plays each more often.
 */
class SolvableTest {
    private val seeds = System.getenv("RING_SEEDS")?.toInt() ?: 3
    private val only = System.getenv("RING_LEVELS")?.split(",")?.map { it.toInt() - 1 }

    /** Every expedition can be won with only the two buttons and tipping the phone. The first twelve are played too, for their times. */
    @Test
    fun aPlayerCanSolveEveryExpedition() {
        val pool = Executors.newFixedThreadPool((Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(2))
        try {
            val picked = only ?: RingLevels.ALL.indices.toList()
            val runs = picked.associateWith { i ->
                (1..seeds).map { seed ->
                    pool.submit(Callable { RingPlayer(RingLevels.ALL[i], seed).let { p -> p.solve() to p } })
                }
            }
            val failed = ArrayList<String>()
            for ((i, games) in runs) {
                val level = RingLevels.ALL[i]
                val done = games.map { it.get() }
                val t = RingTargets.of(level)
                println(
                    "SOLVE ${i + 1} ${level.name}: ${done.map { it.first?.toInt() ?: "${it.second.tank.scored}/${level.rings.size}" }} s, " +
                        "knocked ${done.sumOf { it.second.knocks } / done.size}×, stars ${t.three}/${t.two}",
                )
                if (i >= 12 && done.all { it.first == null }) failed += level.name
            }
            assertTrue(failed.isEmpty(), "not solved: $failed")
        } finally {
            pool.shutdownNow()
        }
    }
}
