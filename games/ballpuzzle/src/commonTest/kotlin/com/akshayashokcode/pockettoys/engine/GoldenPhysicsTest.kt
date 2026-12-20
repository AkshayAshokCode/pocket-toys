package com.akshayashokcode.pockettoys.engine

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Runs the scenarios recorded from the Godot prototype's own physics
 * (recorded once; the recorder was removed with Godot) and checks the port does the same thing.
 */
class GoldenPhysicsTest {

    private class Run(val samples: List<GoldenSample>, val log: EventLog)

    private fun run(sc: GoldenScenario): Run {
        val tilt = FixedTilt()
        val log = EventLog()
        val board = DexterityBoard(Tuning(), tilt, log)
        board.placeBalls(sc.balls)
        log.events.clear() // placing balls resets the seated count; not part of the recording
        val samples = mutableListOf<GoldenSample>()
        for (seg in sc.segments) {
            tilt.set(seg.deg, seg.dirDeg)
            repeat((seg.seconds * DexterityBoard.PHYSICS_HZ).roundToInt()) {
                board.step(DexterityBoard.STEP)
                log.step++
                if (log.step % 24 == 0) {
                    val xy = FloatArray(board.balls.size * 2)
                    val seated = IntArray(board.balls.size)
                    board.balls.forEachIndexed { i, b ->
                        xy[2 * i] = b.x; xy[2 * i + 1] = b.y
                        seated[i] = if (b.isSeated) 1 else 0
                    }
                    samples += GoldenSample(log.step, xy, seated)
                }
            }
        }
        return Run(samples, log)
    }

    private fun scenario(name: String) = GoldenData.scenarios.single { it.name == name }

    /** Seating, releases and the win happen on the same physics step as in Godot. */
    @Test
    fun ruleEventsMatchExactly() {
        for (sc in GoldenData.scenarios) {
            val got = run(sc).log.of("seated", "released", "solved").map { "${it.step} ${it.kind} ${it.value.roundToInt()}" }
            val want = sc.events.filter { it.kind in setOf("seated", "released", "solved") }
                .map { "${it.step} ${it.kind} ${if (it.kind == "solved") it.value.roundToInt() else it.value.toInt()}" }
            assertEquals(want, got, "rule events in ${sc.name}")
        }
    }

    /** Ball paths stay within a pixel of Godot's (float rounding differs slightly). */
    @Test
    fun trajectoriesMatch() {
        for (sc in GoldenData.scenarios) {
            val got = run(sc).samples
            assertEquals(sc.samples.size, got.size, "sample count in ${sc.name}")
            var worst = 0f
            for ((want, have) in sc.samples.zip(got)) {
                assertEquals(want.seated.toList(), have.seated.toList(), "seated at step ${want.step} in ${sc.name}")
                for (k in want.xy.indices) worst = maxOf(worst, abs(want.xy[k] - have.xy[k]))
            }
            println("${sc.name}: worst position error $worst px")
            if (worst > 1f) fail("${sc.name}: positions drift ${worst} px from Godot")
        }
    }

    /** Sound and haptic triggers: same hits at the same steps, same strengths. */
    @Test
    fun impactEventsMatch() {
        for (sc in GoldenData.scenarios) {
            for (kind in listOf("wall", "ball", "lip")) {
                val want = sc.events.filter { it.kind == kind }
                val got = run(sc).log.of(kind)
                // Godot mixes float32 vectors with double maths, so after many collisions a
                // hit can land one 4 ms step apart. Same hits, at most one step off.
                assertEquals(want.size, got.size, "$kind count in ${sc.name}")
                for ((w, g) in want.zip(got)) {
                    assertTrue(abs(w.step - g.step) <= 1, "$kind at step ${w.step} in ${sc.name} came at ${g.step}")
                    assertTrue(abs(w.value - g.value) < 0.01f, "$kind strength at step ${w.step} in ${sc.name}: ${w.value} vs ${g.value}")
                }
            }
        }
    }

    @Test
    fun knockOutScenarioReallyKnocksABallOut() {
        val events = run(scenario("knock_out")).log.of("released")
        assertTrue(events.isNotEmpty(), "the rolling ball should knock the shallow-seated one out")
    }
}
