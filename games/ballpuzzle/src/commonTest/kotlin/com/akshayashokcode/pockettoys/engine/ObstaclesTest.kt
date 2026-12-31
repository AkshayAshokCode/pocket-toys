package com.akshayashokcode.pockettoys.engine

import com.akshayashokcode.pockettoys.Progress
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.BALL_RADIUS
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.LIP
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.SIZE
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.STEP
import com.akshayashokcode.pockettoys.platform.KeyValueStore
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ObstaclesTest {
    private val tilt = FixedTilt()

    private fun board(obstacles: Obstacles, x: Float, y: Float, events: BoardEvents = BoardEvents.None) = DexterityBoard(
        Tuning(), tilt, events, Random(1),
        Level("test", listOf(HoleSpec(900f, 60f, Depth.DEEP)), starts = floatArrayOf(x, y), obstacles = obstacles),
    )

    private fun DexterityBoard.run(seconds: Float) = repeat((seconds / STEP).toInt()) { step(STEP) }

    @Test
    fun aRiverTurnsAStraightRollIntoADiagonal() {
        val b = board(Obstacles(rivers = listOf(River(300f, 0f, 500f, SIZE, 0f, 430f))), 200f, 300f)
        tilt.set(4f, 0f) // right edge down only
        while (b.balls[0].x < 500f) b.step(STEP)
        assertTrue(b.balls[0].y > 340f, "carried downstream: y = ${b.balls[0].y}")
        assertTrue(b.balls[0].y < 600f, "but not swept away: y = ${b.balls[0].y}")
        // Even on a level board the current takes a resting ball.
        val c = board(Obstacles(rivers = listOf(River(300f, 0f, 500f, SIZE, 0f, 430f))), 400f, 300f)
        tilt.set(0f)
        c.run(1f)
        assertTrue(c.balls[0].y > 430f)
    }

    @Test
    fun aTornadoThrowsTheBallBackToItsStart() {
        var whirled = 0
        val b = board(
            Obstacles(tornadoes = listOf(Tornado(floatArrayOf(500f, 300f, 500f, 300f), 5f))), 200f, 300f,
            object : BoardEvents { override fun whirled() { whirled++ } },
        )
        tilt.set(4f, 0f)
        var steps = 0
        while (!b.balls[0].isFlying && steps++ < 1000) b.step(STEP)
        assertTrue(b.balls[0].isFlying)
        tilt.set(0f)
        b.run(0.7f)
        assertTrue(b.balls[0].height > 0.3f, "up in the air")
        b.run(1f)
        assertFalse(b.balls[0].isFlying)
        assertEquals(200f, b.balls[0].x)
        assertEquals(300f, b.balls[0].y)
        assertEquals(1, whirled)
    }

    @Test
    fun aFanBlowsOnlyInGusts() {
        val o = Obstacles(fans = listOf(Fan(0f, 0f, SIZE, SIZE, 0f, 2000f, period = 3f, blowSeconds = 1f)))
        val b = board(o, 200f, 300f)
        tilt.set(0f)
        b.run(1f)
        assertTrue(b.balls[0].y > 400f, "blown")
        val calm = board(o, 200f, 300f)
        calm.clock = 1.5f
        calm.run(1f)
        assertEquals(300f, calm.balls[0].y)
    }

    @Test
    fun iceKeepsABallGoingAndHoneyStopsIt() {
        fun slide(ground: Ground?): Float {
            val b = board(Obstacles(patches = listOfNotNull(ground?.let { Patch(it, 0f, 0f, SIZE, SIZE) })), 100f, 300f)
            tilt.set(0f)
            b.balls[0].vx = 400f
            b.run(1f)
            return b.balls[0].x
        }
        val plain = slide(null)
        assertTrue(slide(Ground.ICE) > plain + 80f)
        assertTrue(slide(Ground.HONEY) < plain - 80f)
    }

    @Test
    fun aMagnetHoldsABallAndLetsGo() {
        val b = board(Obstacles(magnets = listOf(Magnet(500f, 300f, period = 4f, onSeconds = 2f))), 380f, 300f)
        tilt.set(0f)
        b.run(1f)
        assertTrue(abs(b.balls[0].x - (500f - Magnet.RADIUS - BALL_RADIUS)) < 3f, "stuck to it: x = ${b.balls[0].x}")
        b.run(1.5f)
        tilt.set(3f, 180f)
        b.run(0.8f)
        assertTrue(b.balls[0].x < 350f, "free again: x = ${b.balls[0].x}")
    }

    @Test
    fun aPortalSendsABallOnAtTheSameSpeed() {
        val b = board(Obstacles(portals = listOf(Portal(400f, 300f, 200f, 800f))), 300f, 300f)
        tilt.set(0f)
        b.balls[0].vx = 500f
        while (b.balls[0].y < 500f) b.step(STEP)
        assertEquals(800f, b.balls[0].y)
        assertTrue(b.balls[0].vx > 400f)
        b.run(0.5f)
        assertEquals(800f, b.balls[0].y, "doesn't bounce straight back")
        assertTrue(b.balls[0].x > 250f)
    }

    @Test
    fun aLidHoldsWhileShutAndDropsTheBallWhenItOpens() {
        val o = Obstacles(blinkers = listOf(Blinker(500f, 300f, period = 3f, openSeconds = 1f)))
        val b = board(o, 500f, 300f)
        tilt.set(0f)
        b.clock = 1.5f
        b.run(1.4f)
        assertFalse(b.balls[0].isFalling, "shut")
        b.run(0.4f)
        assertTrue(b.balls[0].isFalling, "open")
    }

    @Test
    fun aDoorOpensForGoodOnceItsButtonIsPressed() {
        val b = board(Obstacles(doors = listOf(Door(Wall(472f, 0f, 488f, SIZE), 200f, 700f))), 200f, 300f)
        tilt.set(5f, 0f)
        b.run(2f)
        assertTrue(b.balls[0].x < 472f, "shut")
        b.balls[0].let { it.x = 200f; it.y = 700f; it.vx = 0f }
        b.step(STEP)
        assertTrue(b.doorOpenedAt[0] >= 0f)
        b.run(2f)
        assertTrue(b.balls[0].x > 600f, "open")
        b.restart()
        assertTrue(b.doorOpenedAt[0] < 0f, "shut again on a restart")
    }

    @Test
    fun aWindmillAndASlidingBlockPushABallAlong() {
        val b = board(Obstacles(spinners = listOf(Spinner(480f, 480f, 250f, 90f))), 680f, 540f)
        tilt.set(0f)
        b.run(1f)
        assertTrue(b.balls[0].y > 560f, "swept round: y = ${b.balls[0].y}")
        val c = board(Obstacles(sliders = listOf(Slider(200f, 280f, 300f, 320f, 200f, 0f, 4f))), 360f, 300f)
        c.run(1f)
        assertTrue(c.balls[0].x > 500f, "shoved: x = ${c.balls[0].x}")
    }

    @Test
    fun footballersBlockABallAndKickItTheirWay() {
        fun kicked(facing: Float, from: Float): Float {
            val rod = FoosballRod(480f, men = 1, spacing = 0f, slide = 0f, period = 4f, facing = facing, kickEvery = 3f)
            val b = board(Obstacles(rods = listOf(rod)), from, 480f)
            tilt.set(0f)
            b.run(0.9f)
            return b.balls[0].x
        }
        assertTrue(kicked(-1f, 435f) < 330f, "red sends it back")
        assertTrue(kicked(1f, 525f) > 630f, "blue sends it on")
        // Between kicks a player is simply in the way, and beside him there is room.
        val rod = FoosballRod(480f, men = 1, spacing = 0f, slide = 0f, period = 4f, kickEvery = 100f, kickPhase = 2f)
        for ((y, through) in listOf(480f to false, 600f to true)) {
            val b = board(Obstacles(rods = listOf(rod)), 300f, y)
            tilt.set(3f, 0f)
            b.run(1.5f)
            assertEquals(through, b.balls[0].x > 520f, "at y = $y")
        }
    }

    @Test
    fun aHillRollsABallOffAndAHollowKeepsIt() {
        tilt.set(0f)
        val b = board(Obstacles(hills = listOf(Hill(480f, 480f, 200f, steep = 1200f, flat = 50f))), 560f, 480f)
        b.run(1.5f)
        assertTrue(b.balls[0].x > 660f, "rolled off: x = ${b.balls[0].x}")
        val top = board(Obstacles(hills = listOf(Hill(480f, 480f, 200f, steep = 1200f, flat = 50f))), 500f, 480f)
        top.run(1f)
        assertEquals(500f, top.balls[0].x, "the top is flat")
        val hollow = Obstacles(hills = listOf(Hill(480f, 480f, 200f, steep = -1200f)))
        val c = board(hollow, 580f, 480f)
        c.run(4f)
        assertTrue(abs(c.balls[0].x - 480f) < 60f, "rolled in: x = ${c.balls[0].x}")
        // What is drawn as high is high, and as low, low.
        assertTrue(hollow.heightAt(480f, 480f) < hollow.heightAt(580f, 480f))
        assertEquals(0f, hollow.heightAt(700f, 480f))
    }

    @Test
    fun waterAndGuttersSendABallBackToItsStart() {
        for (water in listOf(true, false)) {
            var fell = 0
            val b = board(Obstacles(pits = listOf(Pit(400f, 200f, 600f, 400f, water))), 200f, 300f, object : BoardEvents { override fun trapped() { fell++ } })
            tilt.set(3f, 0f)
            var steps = 0
            while (fell == 0 && steps++ < 1000) b.step(STEP)
            tilt.set(0f)
            b.run(1f)
            assertEquals(1, fell)
            assertEquals(200f, b.balls[0].x)
        }
    }

    @Test
    fun aPinFellsAnotherOnlyByHittingIt() {
        /** Knocks the pin at (500, 300) to the right at [speed]; returns the board a second later. */
        fun hit(speed: Float, vararg others: Pin): DexterityBoard {
            val b = board(Obstacles(pins = listOf(Pin(500f, 300f)) + others), 450f, 300f)
            tilt.set(0f)
            b.balls[0].vx = speed
            b.run(0.08f)
            b.balls[0].let { it.x = 200f; it.y = 800f; it.vx = 0f; it.vy = 0f }
            b.run(1f)
            return b
        }
        assertEquals(1, hit(60f).pinsStanding, "a nudge doesn't do it")
        assertEquals(0, hit(500f, Pin(600f, 300f)).pinsStanding, "the one right behind it goes too")
        val beside = hit(500f, Pin(500f, 400f), Pin(580f, 370f))
        assertEquals(2, beside.pinsStanding, "those it misses stay up")
        assertFalse(beside.goalOpen)
        assertEquals(1, hit(250f, Pin(680f, 300f)).pinsStanding, "too far to slide")
        beside.restart()
        assertEquals(3, beside.pinsStanding)
        assertEquals(500f, beside.pinX[0])
        assertTrue(hit(500f).goalOpen, "open once all are down")
    }

    @Test
    fun aGoalkeeperFollowsTheBallButCanBeOutrun() {
        val o = Obstacles(keepers = listOf(Keeper(600f, 200f, 700f, speed = 150f)))
        val b = board(o, 300f, 650f)
        tilt.set(0f)
        b.run(2f)
        assertEquals(650f, b.keeperY[0], 1f)
        b.balls[0].let { it.vx = 700f; it.vy = 0f }
        b.run(0.5f)
        assertTrue(b.balls[0].x < 600f, "saved")
        b.balls[0].let { it.x = 450f; it.y = 300f; it.vx = 700f; it.vy = 0f }
        b.run(0.5f)
        assertTrue(b.balls[0].x > 640f, "scored: x = ${b.balls[0].x}")
    }

    @Test
    fun aFlipperFlicksABallAway() {
        val b = board(Obstacles(flippers = listOf(Flipper(400f, 500f, 130f, restDeg = 0f, swingDeg = -55f, period = 3f, phase = 2.5f))), 490f, 455f)
        tilt.set(0f)
        b.run(1f)
        assertTrue(b.balls[0].y < 350f, "flicked up: y = ${b.balls[0].y}")
    }

    /** A minute of wild tilting on every board: nothing leaves the board, breaks, or gets through a wall. */
    @Test
    fun nothingEscapesHoweverWildTheTilting() {
        for (level in Adventures.ALL) {
            val r = Random(level.name.length)
            val b = DexterityBoard(Tuning(), tilt, random = Random(1), level = level)
            repeat(60 * 240) { k ->
                if (k % 60 == 0) tilt.set(r.nextFloat() * 25f, r.nextFloat() * 360f)
                b.step(STEP)
                for (ball in b.balls) {
                    if (ball.isAway) continue
                    val lo = LIP + BALL_RADIUS - 8f // two balls may squeeze each other a little
                    assertTrue(ball.x in lo..SIZE - lo && ball.y in lo..SIZE - lo, "${level.name}: ball at ${ball.x}, ${ball.y}")
                    assertTrue(level.walls.none { ball.x in it.left..it.right && ball.y in it.top..it.bottom }, "${level.name}: ball in a wall")
                }
            }
        }
    }

    @Test
    fun startsFlagsAndDimplesAreOutOfHarmsWay() {
        for (level in Adventures.ALL) {
            val b = DexterityBoard(Tuning(), tilt, level = level)
            val starts = level.starts!!.toList().chunked(2)
            for ((x, y) in starts + level.holes.map { listOf(it.x, it.y) }) {
                assertTrue(b.isClearOfObstacles(x, y), "${level.name}: something reaches ($x, $y)")
            }
        }
    }

    // ── The level list ───────────────────────────────────────────────────────

    @Test
    fun neighbouringLevelsNeverRepeatThemselves() {
        val all = BallPuzzleLevels.ALL
        assertEquals(42, all.size)
        assertEquals(all.size, all.map { it.name }.toSet().size)
        assertTrue(Adventures.ALL.all { it in all }, "every obstacle board is in the list")
        for ((a, b) in all.zipWithNext()) {
            assertFalse(a.guide != null && b.guide != null, "${a.name} and ${b.name}: two painted mazes in a row")
            assertFalse(a.obstacles.tornadoes.isNotEmpty() && b.obstacles.tornadoes.isNotEmpty() && b !== all.last(), "${a.name}, ${b.name}: two storms in a row")
            assertFalse(a.obstacles.rods.isNotEmpty() && b.obstacles.rods.isNotEmpty(), "${a.name}, ${b.name}: two matches in a row")
            assertFalse(a.obstacles.rivers.isNotEmpty() && b.obstacles.rivers.isNotEmpty(), "${a.name}, ${b.name}: two rivers in a row")
        }
        assertTrue(Adventures.ALL.all { it.hint.isNotEmpty() })
    }

    private class MapStore : KeyValueStore {
        val m = HashMap<String, Float>()
        override fun getFloat(key: String): Float? = m[key]
        override fun putFloat(key: String, value: Float) { m[key] = value }
    }

    @Test
    fun bestTimesMoveWithTheirLevels() {
        val store = MapStore()
        // Under the old list: Warm-up, Five in an X and Straight Line solved.
        store.m += mapOf("ball.progress.unlocked" to 3f, "ball.progress.current" to 3f, "ball.best.0" to 5f, "ball.best.1" to 9f, "ball.best.2" to 7f)
        BallPuzzleLevels.carryOver(store, "ball.")
        fun index(name: String) = BallPuzzleLevels.ALL.indexOfFirst { it.name == name }
        val p = Progress(store, BallPuzzleLevels.ALL.size, prefix = "ball.")
        assertEquals(5f, p.best(index("Warm-up")))
        assertEquals(9f, p.best(index("Five in an X")))
        assertNull(p.best(index("First Crossing")), "Five in an X's old place is empty")
        assertTrue(p.isOpen(index("Five in an X")))
        assertEquals(index("First Crossing"), p.current, "picks up at the first unsolved")
        // Only once: a later solve isn't moved again.
        p.solved(1, 11f)
        BallPuzzleLevels.carryOver(store, "ball.")
        assertEquals(11f, p.best(1))
        // A new player starts at the beginning.
        val fresh = MapStore()
        BallPuzzleLevels.carryOver(fresh, "ball.")
        assertEquals(0, Progress(fresh, 34, prefix = "ball.").unlocked)
    }

    @Test
    fun progressFromTheListBeforeTableFootballMovesToo() {
        val store = MapStore()
        // Order 2: Twin Streams was the 11th level.
        store.m += mapOf("ball.progress.order" to 2f, "ball.progress.unlocked" to 12f, "ball.best.9" to 8f, "ball.best.10" to 6f)
        BallPuzzleLevels.carryOver(store, "ball.")
        val p = Progress(store, BallPuzzleLevels.ALL.size, prefix = "ball.")
        fun index(name: String) = BallPuzzleLevels.ALL.indexOfFirst { it.name == name }
        assertEquals(8f, p.best(index("Trapdoors")))
        assertEquals(6f, p.best(index("Twin Streams")))
        assertNull(p.best(index("Kick-Off")))
        assertEquals(index("Twin Streams") + 2, p.unlocked)
    }

    @Test
    fun progressFromTheListBeforeTheOtherGamesMovesToo() {
        val store = MapStore()
        store.m += mapOf("ball.progress.order" to 3f, "ball.progress.unlocked" to 11f, "ball.best.8" to 8f, "ball.best.9" to 6f)
        BallPuzzleLevels.carryOver(store, "ball.")
        val p = Progress(store, BallPuzzleLevels.ALL.size, prefix = "ball.")
        fun index(name: String) = BallPuzzleLevels.ALL.indexOfFirst { it.name == name }
        assertEquals(8f, p.best(index("Black Ice")))
        assertEquals(6f, p.best(index("Trapdoors")))
        assertNull(p.best(index("Fairway")))
    }

    @Test
    fun solvingALevelOpensTheNextTwo() {
        val p = Progress(null, 34)
        p.solved(0, 5f, opens = BallPuzzleLevels.OPENS)
        assertTrue(p.isOpen(2))
        assertFalse(p.isOpen(3))
        p.solved(33, 5f, opens = BallPuzzleLevels.OPENS)
        assertEquals(33, p.unlocked)
    }
}
