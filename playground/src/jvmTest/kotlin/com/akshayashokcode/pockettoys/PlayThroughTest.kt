package com.akshayashokcode.pockettoys

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.akshayashokcode.pockettoys.board.RenderLayers
import com.akshayashokcode.pockettoys.engine.Depth
import com.akshayashokcode.pockettoys.engine.HoleSpec
import com.akshayashokcode.pockettoys.engine.Level
import com.akshayashokcode.pockettoys.engine.ringtoss.Peg
import com.akshayashokcode.pockettoys.engine.ringtoss.RingLevel
import com.akshayashokcode.pockettoys.platform.KeyValueStore
import com.akshayashokcode.pockettoys.platform.PlatformServices
import com.akshayashokcode.pockettoys.platform.SensorSample
import com.akshayashokcode.pockettoys.platform.TiltSource
import com.akshayashokcode.pockettoys.ringtoss.RingTossGame
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Whole games, touched and tilted like a player would: solving, stars, what opens, and what is saved. */
@OptIn(ExperimentalComposeUiApi::class)
class PlayThroughTest {
    private class MapStore : KeyValueStore {
        val map = HashMap<String, Float>()
        override fun getFloat(key: String) = map[key]
        override fun putFloat(key: String, value: Float) { map[key] = value }
    }

    /** The phone, held as the test says. Degrees right. */
    private class Hand(private val upright: Boolean) : TiltSource {
        var degrees = 0f
        override fun start() = Unit
        override fun stop() = Unit
        override fun read(out: SensorSample): Boolean {
            val a = degrees * 0.0174533f
            val side = 9.8f * kotlin.math.sin(a)
            val rest = 9.8f * kotlin.math.cos(a)
            out.gx = side; out.gy = if (upright) rest else 0f; out.gz = if (upright) 0f else rest
            out.hasAccel = false
            return true
        }
    }

    private class Phone(content: @Composable () -> Unit) {
        val scene = ImageComposeScene(1080 / SMALL, 1920 / SMALL, Density(1f / SMALL), content = content)
        var nanos = 0L
        fun run(seconds: Float, until: () -> Boolean = { false }) {
            repeat((seconds * 60).toInt()) {
                if (until()) return
                nanos += 16_666_667L
                scene.render(nanos).close()
            }
        }
        fun down(x: Float, y: Float) = scene.sendPointerEvent(PointerEventType.Press, Offset(x, y) / SMALL.toFloat(), timeMillis = nanos / 1_000_000)
        fun up(x: Float, y: Float) = scene.sendPointerEvent(PointerEventType.Release, Offset(x, y) / SMALL.toFloat(), timeMillis = nanos / 1_000_000)
        fun tap(at: Offset) { down(at.x, at.y); run(0.08f); up(at.x, at.y); run(0.5f) }
        fun shot(name: String) {
            nanos += 16_666_667L
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").writeBytes(scene.render(nanos).encodeToData()!!.bytes)
        }
    }

    @Test
    fun ballPuzzleFromFirstLevelToTheThird() {
        val store = MapStore()
        val hand = Hand(upright = false)
        // One ball a little left of its dimple: a small tip to the right solves it.
        val levels = List(5) { Level("Level $it", listOf(HoleSpec(480f, 480f, Depth.DEEP)), starts = floatArrayOf(330f, 480f)) }
        val services = PlatformServices(tilt = hand, store = store)
        val phone = Phone { BallPuzzleGame(services, null, RenderLayers(), BackHandlers(), levels = levels, progressPrefix = "t.", showPerf = false) }
        fun solve(i: Int) {
            hand.degrees = 0f
            phone.run(1f)
            assertNull(store.map["t.best.$i"])
            // The clock stands still under the level list, and so does the ball.
            phone.tap(LEVELS)
            hand.degrees = 2f
            phone.run(5f)
            assertNull(store.map["t.best.$i"], "solved behind the level list")
            phone.tap(CLOSE)
            phone.run(20f) { store.map["t.best.$i"] != null }
            val time = assertNotNull(store.map["t.best.$i"], "level $i not solved")
            assertTrue(time < 5f, "the clock ran on behind the level list: $time s")
            phone.run(1.5f)
        }
        solve(0)
        phone.shot("play-solved")
        val p = Progress(store, levels.size, prefix = "t.")
        assertTrue(p.isOpen(2) && !p.isOpen(3))
        assertEquals(1, p.current, "closing the app here continues at level 2")
        hand.degrees = 0f
        phone.tap(NEXT)
        solve(1)
        assertEquals(3, Progress(store, levels.size, prefix = "t.").unlocked)
        hand.degrees = 0f
        phone.tap(NEXT)
        solve(2)
    }

    @Test
    fun ringTossFromFirstTankToTheThird() {
        val store = MapStore()
        val hand = Hand(upright = true)
        // One ring and a fence of pegs: blasts at random soon land it on one.
        val pegs = listOf(140f, 320f, 500f, 680f, 860f).map { Peg(it, 860f) }
        val tanks = List(5) { RingLevel("Tank $it", pegs, intArrayOf(0)) }
        val services = PlatformServices(tilt = hand, store = store)
        val phone = Phone { RingTossGame(services, null, BackHandlers(), levels = tanks) }
        phone.run(0.5f)
        val random = Random(4)
        val buttons = listOf(LEFT, RIGHT)
        for (i in 0..1) {
            fun solved() = store.map["rings.best.$i"] != null
            assertTrue(!solved())
            val from = phone.nanos
            // Ten seconds in the level list must not count.
            phone.tap(LEVELS)
            phone.run(10f)
            phone.tap(CLOSE)
            for (k in 0 until 100) {
                if (solved()) break
                hand.degrees = (random.nextFloat() - 0.5f) * 40f
                val b = buttons[random.nextInt(2)]
                phone.down(b.x, b.y); phone.run(0.1f + 0.3f * random.nextFloat()); phone.up(b.x, b.y)
                phone.run(3f) { solved() }
            }
            assertTrue(solved(), "tank $i not solved")
            val played = (phone.nanos - from) / 1e9f
            val time = store.map.getValue("rings.best.$i")
            assertTrue(time < played - 9.5f, "the clock ran on behind the level list: $time s of $played s")
            phone.run(1.5f)
            val p = Progress(store, tanks.size, prefix = "rings.")
            assertTrue(p.isOpen(i + 2) && !p.isOpen(i + 3))
            assertEquals(i + 1, p.current, "closing the app here continues at the next tank")
            phone.shot("play-rings")
            phone.tap(NEXT)
        }
    }

    private companion object {
        /** Drawn small, as thousands of frames are played. */
        const val SMALL = 6
        // Where things are on a 1080 x 1920 screen.
        val LEVELS = Offset(984f, 72f)
        val CLOSE = Offset(96f, 72f)
        val NEXT = Offset(625f, 1240f)
        val LEFT = Offset(280f, 1700f)
        val RIGHT = Offset(800f, 1700f)
    }
}
