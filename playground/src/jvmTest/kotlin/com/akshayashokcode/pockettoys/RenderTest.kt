package com.akshayashokcode.pockettoys

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.use
import com.akshayashokcode.pockettoys.board.BoardRenderer
import com.akshayashokcode.pockettoys.board.BoardTheme
import com.akshayashokcode.pockettoys.engine.DexterityBoard
import com.akshayashokcode.pockettoys.engine.FixedTilt
import com.akshayashokcode.pockettoys.engine.Levels
import com.akshayashokcode.pockettoys.engine.BallPuzzleLevels
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import com.akshayashokcode.pockettoys.engine.Tuning
import com.akshayashokcode.pockettoys.engine.ringtoss.RingLevels
import com.akshayashokcode.pockettoys.platform.KeyValueStore
import com.akshayashokcode.pockettoys.platform.PlatformServices
import com.akshayashokcode.pockettoys.ringtoss.RingTossApp
import com.akshayashokcode.pockettoys.ringtoss.RingTossHowTo
import com.akshayashokcode.pockettoys.ringtoss.RingTossStyle
import com.akshayashokcode.pockettoys.ui.CompleteCard
import com.akshayashokcode.pockettoys.ui.HowTo
import com.akshayashokcode.pockettoys.ui.LevelGrid
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import java.io.File
import java.lang.management.ManagementFactory
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Desktop rendering checks: screenshots to look at, and allocation counts for the
 * per-frame code. Screenshots go to shared/build/screenshots.
 */
class RenderTest {
    private val outDir = File("build/screenshots").apply { mkdirs() }
    private val threadBean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    private fun allocatedBytes() = threadBean.getThreadAllocatedBytes(Thread.currentThread().threadId())

    /** A mid-game board: three balls seated, two rolling, phone tipped down-right. */
    private fun midGame(): Pair<DexterityBoard, FixedTilt> {
        val tilt = FixedTilt()
        val board = DexterityBoard(Tuning(), tilt)
        val h = board.holes
        board.placeBalls(floatArrayOf(h[0].x, h[0].y, h[1].x + 3f, h[1].y, h[2].x, h[2].y, 300f, 620f, 820f, 560f))
        repeat(6) { board.step(DexterityBoard.STEP) }
        tilt.set(2f, 60f)
        repeat(90) { board.step(DexterityBoard.STEP) }
        return board to tilt
    }

    private fun renderBoard(board: DexterityBoard, renderer: BoardRenderer, px: Int): ImageBitmap {
        val image = ImageBitmap(px, px)
        val scale = px / (DexterityBoard.SIZE + 2 * BoardRenderer.MARGIN + 40f)
        val origin = (px - DexterityBoard.SIZE * scale) / 2f
        renderer.prepare(scale, board.level)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(px.toFloat(), px.toFloat())) {
            drawRect(BoardTheme().background)
            renderer.draw(this, board, origin, origin, scale)
        }
        return image
    }

    @Test
    fun boardScreenshot() {
        val (board, tilt) = midGame()
        val renderer = BoardRenderer(BoardTheme())
        repeat(60) { renderer.updateLight(tilt.tiltX, tilt.tiltY, 1f / 60f) }
        val image = renderBoard(board, renderer, 1080)
        ImageIO.write(image.toAwtImage(), "png", File(outDir, "board.png"))
        assertEquals(3, board.seatedCount)
    }

    @Test
    fun levelScreenshots() {
        for ((i, level) in Levels.ALL.withIndex()) {
            val tilt = FixedTilt()
            val board = DexterityBoard(Tuning(), tilt, random = Random(3), level = level)
            tilt.set(3f, 70f)
            repeat(120) { board.step(DexterityBoard.STEP) }
            val image = renderBoard(board, BoardRenderer(BoardTheme()), 900)
            ImageIO.write(image.toAwtImage(), "png", File(outDir, "level-${i + 1}.png"))
        }
    }

    @Test
    fun holeMazeScreenshots() {
        for ((i, level) in com.akshayashokcode.pockettoys.engine.HoleMazes.ALL.withIndex()) {
            val board = DexterityBoard(Tuning(), FixedTilt(), random = Random(3), level = level)
            board.step(DexterityBoard.STEP)
            val image = renderBoard(board, BoardRenderer(BoardTheme.WOOD), 700)
            ImageIO.write(image.toAwtImage(), "png", File(outDir, "maze-${i + 1}.png"))
        }
    }

    @Test
    fun obstaclePhysicsAllocatesNothingPerFrame() {
        for (name in listOf("Bumpers", "Gauntlet", "Trapdoors")) {
            val tilt = FixedTilt()
            val board = DexterityBoard(Tuning(), tilt, random = Random(5), level = Levels.ALL.first { it.name == name })
            var dir = 0f
            fun run(frames: Int) = repeat(frames) {
                if (it % 90 == 0) { dir += 77f; tilt.set(12f, dir) } // keep balls moving into everything
                board.advance(1f / 60f)
            }
            run(2000)
            val before = allocatedBytes()
            run(1000)
            val perFrame = (allocatedBytes() - before) / 1000.0
            println("$name physics: $perFrame bytes/frame")
            assertTrue(perFrame < 1.0, "$name physics allocates $perFrame bytes per frame")
        }
    }

    @Test
    fun appScreenshots() {
        // Galaxy M21: 1080 × 2340 px at 420 dpi.
        for ((name, game) in listOf("menu" to null, "app" to Game.BALL_PUZZLE, "ringtoss" to Game.RING_TOSS)) {
            ImageComposeScene(1080, 2340, Density(2.625f)) { App(startGame = game) }.use { scene ->
                var t = 0L
                repeat(90) { scene.render(t); t += 16_666_667L }
                ImageIO.write(scene.render(t).toComposeImageBitmap().toAwtImage(), "png", File(outDir, "$name.png"))
            }
        }
    }

    /** Renders [content] for [frames] frames (animations run) and saves the last one. */
    private fun shot(name: String, frames: Int = 60, content: @Composable () -> Unit) {
        ImageComposeScene(1080, 2340, Density(2.625f)) { content() }.use { scene ->
            var t = 0L
            repeat(frames) { scene.render(t); t += 16_666_667L }
            ImageIO.write(scene.render(t).toComposeImageBitmap().toAwtImage(), "png", File(outDir, "$name.png"))
        }
    }

    /** A store with some progress: the first five levels solved, the sixth open. */
    private fun storeWithProgress(prefix: String) = MapStore().apply {
        putFloat("${prefix}progress.unlocked", 5f)
        putFloat("${prefix}progress.current", 5f)
        for (i in 0 until 5) putFloat("${prefix}best.$i", 8.4f + i * 3.1f)
    }

    @Test
    fun appFlowScreenshots() {
        val u = Units({ (it / 2.625f).sp }, { (it / 2.625f).dp })
        shot("ball-title") { BallPuzzleApp(PlatformServices()) }
        shot("ring-title") { RingTossApp(PlatformServices()) }
        shot("ball-title-continue") { BallPuzzleApp(PlatformServices(store = storeWithProgress("ball."))) }
        for (i in BallPuzzleHowTo.indices) shot("ball-howto-$i", 45) { HowTo(u, BallPuzzleStyle, BallPuzzleHowTo, i, {}, {}) }
        for (i in RingTossHowTo.indices) shot("ring-howto-$i", 45) { HowTo(u, RingTossStyle, RingTossHowTo, i, {}, {}) }
        val ballNames = BallPuzzleLevels.ALL.map { it.name }
        val ringNames = RingLevels.ALL.map { it.name }
        shot("ball-levels") { LevelGrid(u, BallPuzzleStyle, ballNames, Progress(storeWithProgress("ball."), ballNames.size, prefix = "ball."), 5, {}, {}) }
        shot("ring-levels") { LevelGrid(u, RingTossStyle, ringNames, Progress(storeWithProgress("rings."), ringNames.size, prefix = "rings."), 5, {}, {}) }
        shot("ball-complete", 50) {
            Box { BallPuzzleStyle.backdrop(); CompleteCard(u, BallPuzzleStyle, "SOLVED!", 12.3f, 12.3f, true, false, "", {}, {}, {}) }
        }
        shot("ring-complete", 50) {
            Box { RingTossStyle.backdrop(); CompleteCard(u, RingTossStyle, "ALL RINGS ON!", 21.7f, 18.2f, false, true, "You've cleared every tank!", {}, {}, {}) }
        }
    }

    @Test
    fun ringLevelScreenshots() {
        val all = com.akshayashokcode.pockettoys.engine.ringtoss.RingLevels.ALL
        for (i in all.indices) {
            val tank = com.akshayashokcode.pockettoys.engine.ringtoss.RingTank(level = all[i], random = Random(2))
            val bubbles = com.akshayashokcode.pockettoys.ringtoss.Bubbles(random = Random(2))
            repeat(40) { f ->
                tank.setJet(0, f < 20); tank.setJet(1, f in 10..30)
                tank.advance(1f / 60f); bubbles.update(tank, 1f / 60f)
            }
            val renderer = com.akshayashokcode.pockettoys.ringtoss.TankRenderer()
            val w = 540; val h = 1000
            val image = ImageBitmap(w, h)
            renderer.layout(w.toFloat(), h.toFloat(), 10f, 10f, 0.5f)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(w.toFloat(), h.toFloat())) {
                drawRect(androidx.compose.ui.graphics.Color(0xFF1B2230))
                renderer.draw(this, tank, bubbles)
            }
            ImageIO.write(image.toAwtImage(), "png", File(outDir, "ring-${i + 1}.png"))
        }
    }

    @Test
    fun ringTossAllocatesNothingPerFrame() {
        val tank = com.akshayashokcode.pockettoys.engine.ringtoss.RingTank(level = com.akshayashokcode.pockettoys.engine.ringtoss.RingLevels.ALL.last())
        val bubbles = com.akshayashokcode.pockettoys.ringtoss.Bubbles()
        var frame = 0
        fun run(n: Int) = repeat(n) {
            frame++
            tank.setJet(frame / 20 % 2, frame % 40 < 12) // pump the jets in turn
            tank.setGravity(if (frame % 300 < 150) 3f else -3f, 9f)
            tank.advance(1f / 60f)
            bubbles.update(tank, 1f / 60f)
        }
        run(3000)
        val before = allocatedBytes()
        run(1000)
        val perFrame = (allocatedBytes() - before) / 1000.0
        println("ring toss physics + bubbles: $perFrame bytes/frame")
        assertTrue(perFrame < 1.0, "ring toss allocates $perFrame bytes per frame")
    }

    @Test
    fun physicsAllocatesNothingPerFrame() {
        val (board, tilt) = midGame()
        tilt.set(6f, 20f) // shallow and medium release, balls roll and collide
        repeat(2000) { board.advance(1f / 60f) } // warm up the JIT
        val before = allocatedBytes()
        repeat(1000) { board.advance(1f / 60f) }
        val perFrame = (allocatedBytes() - before) / 1000.0
        println("physics: $perFrame bytes/frame")
        assertTrue(perFrame < 1.0, "physics allocates $perFrame bytes per frame")
    }

    @Test
    fun rendererAllocationsPerFrame() {
        val (board, tilt) = midGame()
        val renderer = BoardRenderer(BoardTheme())
        val px = 1080
        val image = ImageBitmap(px, px)
        val canvas = Canvas(image)
        val scope = CanvasDrawScope()
        val size = Size(px.toFloat(), px.toFloat())
        val scale = 1f
        renderer.prepare(scale, board.level)
        val drawBlock: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
            renderer.draw(this, board, 60f, 60f, scale)
        }
        fun frame() {
            board.advance(1f / 60f)
            renderer.updateLight(tilt.tiltX, tilt.tiltY, 1f / 60f)
            scope.draw(Density(1f), LayoutDirection.Ltr, canvas, size, drawBlock)
        }
        repeat(2000) { frame() }
        val before = allocatedBytes()
        repeat(1000) { frame() }
        val perFrame = (allocatedBytes() - before) / 1000.0
        println("renderer + physics on desktop Skia: $perFrame bytes/frame")
        // An empty CanvasDrawScope.draw costs 24 bytes on desktop; the board must add nothing.
        // (Compose's drawImage would add ~112 bytes a call on Skia, which is why the renderer uses brushes.)
        assertTrue(perFrame <= 24.5, "renderer allocates $perFrame bytes per frame")
    }
}

/** An in-memory store, for screens that show saved progress. */
private class MapStore : KeyValueStore {
    private val m = HashMap<String, Float>()
    override fun getFloat(key: String): Float? = m[key]
    override fun putFloat(key: String, value: Float) { m[key] = value }
}
