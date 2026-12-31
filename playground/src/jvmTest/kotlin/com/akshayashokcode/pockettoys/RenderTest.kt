package com.akshayashokcode.pockettoys

import com.akshayashokcode.pockettoys.engine.BallTargets
import com.akshayashokcode.pockettoys.engine.Adventures
import com.akshayashokcode.pockettoys.engine.DailyBoards
import com.akshayashokcode.pockettoys.engine.ringtoss.DailyTanks
import com.akshayashokcode.pockettoys.engine.ringtoss.RingTargets
import com.akshayashokcode.pockettoys.ringtoss.RingSets
import com.akshayashokcode.pockettoys.ringtoss.RingTossGame
import com.akshayashokcode.pockettoys.ringtoss.RingTossUnlockPreview
import com.akshayashokcode.pockettoys.ringtoss.RingTossUnlocks
import com.akshayashokcode.pockettoys.ui.CollectionScreen
import com.akshayashokcode.pockettoys.ui.DailyScreen
import com.akshayashokcode.pockettoys.ui.Session
import com.akshayashokcode.pockettoys.ui.goalText
import com.akshayashokcode.pockettoys.ui.today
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
import com.akshayashokcode.pockettoys.board.RenderLayers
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import com.akshayashokcode.pockettoys.ui.AppStyle
import com.akshayashokcode.pockettoys.ui.glass.GlassScene
import com.akshayashokcode.pockettoys.ui.glass.forceSteppedLens
import com.akshayashokcode.pockettoys.ui.glass.glass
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
    fun adventureScreenshots() {
        for ((i, level) in Adventures.ALL.withIndex()) {
            val board = DexterityBoard(Tuning(), FixedTilt(), random = Random(3), level = level)
            repeat(200) { board.step(DexterityBoard.STEP) }
            val image = renderBoard(board, BoardRenderer(BallPuzzleBoard), 700)
            ImageIO.write(image.toAwtImage(), "png", File(outDir, "adventure-${i + 1}.png"))
        }
    }

    @Test
    fun checkpointFlagsTurnGreen() {
        val level = com.akshayashokcode.pockettoys.engine.HoleMazes.ALL.first { it.name == "Four Rows" }
        val board = DexterityBoard(Tuning(), FixedTilt(), random = Random(3), level = level)
        val cp = level.checkpoints!!
        // The first flag reached; the rest still red, the goal still shut.
        for (k in 0..0) {
            board.placeBalls(floatArrayOf(cp[2 * k], cp[2 * k + 1]))
            board.step(DexterityBoard.STEP)
        }
        val image = renderBoard(board, BoardRenderer(BallPuzzleBoard), 900)
        ImageIO.write(image.toAwtImage(), "png", File(outDir, "maze-flags.png"))
    }

    @Test
    fun obstaclePhysicsAllocatesNothingPerFrame() {
        for (name in listOf("Bumpers", "Gauntlet", "Trapdoors") + Adventures.ALL.map { it.name }) {
            val tilt = FixedTilt()
            val board = DexterityBoard(Tuning(), tilt, random = Random(5), level = BallPuzzleLevels.ALL.first { it.name == name })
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

    /** Renders [content] for [frames] frames, [stepNanos] apart (animations run), and saves the last one. */
    private fun shot(name: String, frames: Int = 60, stepNanos: Long = 16_666_667L, content: @Composable () -> Unit) {
        ImageComposeScene(1080, 2340, Density(2.625f)) { content() }.use { scene ->
            var t = 0L
            repeat(frames) { scene.render(t); t += stepNanos }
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
        val ballTargets = BallPuzzleLevels.ALL.map { BallTargets.of(it) }
        val ringTargets = RingLevels.ALL.map { RingTargets.of(it) }
        shot("ball-levels") { LevelGrid(u, BallPuzzleStyle, ballNames, Progress(storeWithProgress("ball."), ballNames.size, prefix = "ball."), ballTargets, 5, {}, {}) }
        shot("ring-levels") { LevelGrid(u, RingTossStyle, ringNames, Progress(storeWithProgress("rings."), ringNames.size, prefix = "rings."), ringTargets, 5, {}, {}) }
        shot("ball-complete", 80) {
            Box {
                BallPuzzleStyle.backdrop()
                CompleteCard(u, BallPuzzleStyle, "SOLVED!", 12.3f, 12.3f, true, 3, goalText(Targets(13f, 26f), 12.3f), "Unlocked: Brass!", "NEXT", onRetry = {}, onNext = {})
            }
        }
        shot("ring-complete", 80) {
            Box {
                RingTossStyle.backdrop()
                CompleteCard(u, RingTossStyle, "DAILY DONE!", 21.7f, 18.2f, false, 2, goalText(Targets(15f, 30f), 18.2f), "Streak: 4 days", "DONE", onRetry = {}, onNext = {})
            }
        }
        // A player a few days in: levels solved, a streak going, stars to spend.
        val today = today(PlatformServices())
        fun playedStore(prefix: String) = storeWithProgress(prefix).also { st ->
            for (d in today - 4 until today) DailyRecord(st, prefix, d).record(20f + d % 7, 2 + d % 2)
        }
        shot("ball-title-meta") { BallPuzzleApp(PlatformServices(store = playedStore("ball."))) }
        shot("ring-title-meta") { RingTossApp(PlatformServices(store = playedStore("rings."))) }
        shot("ball-daily") {
            DailyScreen(u, BallPuzzleStyle, Days.number(today), DailyRecord(playedStore("ball."), "ball.", today), BallTargets.of(DailyBoards.level(today)), { 5 * 3600 + 12 * 60 }, {}, {})
        }
        shot("ring-daily") {
            DailyScreen(u, RingTossStyle, Days.number(today), DailyRecord(playedStore("rings."), "rings.", today), RingTargets.of(DailyTanks.level(today)), { 47 * 60 }, {}, {})
        }
        shot("ball-collection") {
            val st = playedStore("ball.")
            val c = Collection(st, "ball.", BallPuzzleUnlocks)
            c.select(BallFinishes, 1)
            CollectionScreen(u, BallPuzzleStyle, c, 24, { set, i, m -> BallPuzzleUnlockPreview(set, i, m) }, {})
        }
        shot("ring-collection") {
            val c = Collection(playedStore("rings."), "rings.", RingTossUnlocks)
            CollectionScreen(u, RingTossStyle, c, 16, { set, i, m -> RingTossUnlockPreview(set, i, m) }, {})
        }
        // The games themselves: a daily, and in unlocked colours.
        shot("ball-daily-game", 90) {
            BallPuzzleGame(PlatformServices(), null, RenderLayers(), BackHandlers(), showPerf = false, onExit = {}, session = Session(today))
        }
        shot("ring-daily-game", 90) {
            RingTossGame(PlatformServices(), null, BackHandlers(), onExit = {}, session = Session(today + 1))
        }
        val skinned = MapStore().apply {
            putFloat("ball.skin.balls", 3f); putFloat("ball.skin.frame", 1f)
            putFloat("rings.skin.rings", 2f); putFloat("rings.skin.shell", 1f)
        }
        // An obstacle board as the player sees it, and the longest level names in the list.
        for (name in listOf("First Crossing", "Dust Devil", "Grand Tour")) shot("ball-game-${name.lowercase().replace(' ', '-')}", 90) {
            BallPuzzleGame(
                PlatformServices(unlockAll = true, startLevel = BallPuzzleLevels.ALL.indexOfFirst { it.name == name }), null, RenderLayers(), BackHandlers(),
                levels = BallPuzzleLevels.ALL, progressPrefix = "ball.", showPerf = false, onExit = {},
            )
        }
        shot("ball-skinned", 90) {
            BallPuzzleGame(PlatformServices(store = skinned, unlockAll = true), null, RenderLayers(), BackHandlers(), progressPrefix = "ball.", showPerf = false, onExit = {})
        }
        shot("ring-skinned", 90) {
            RingTossGame(PlatformServices(store = skinned, unlockAll = true), null, BackHandlers(), onExit = {})
        }
        for (k in 0 until 4) shot("ball-daily-kind-$k", 30) {
            BallPuzzleGame(PlatformServices(), null, RenderLayers(), BackHandlers(), showPerf = false, onExit = {}, session = Session(Days.FIRST + k))
        }
    }

    /** A solved game under its card, and the buttons, in both kinds of glass. */
    @Test
    fun glassScreenshots() {
        for (stepped in listOf(false, true)) {
            forceSteppedLens = stepped
            val kind = if (stepped) "stepped" else "shader"
            try {
                shot("glass-$kind-ring-title", 10, 100_000_000L) { RingTossApp(PlatformServices(store = storeWithProgress("rings."))) }
                shot("glass-$kind-ball-title", 10, 100_000_000L) { BallPuzzleApp(PlatformServices(store = storeWithProgress("ball."))) }
                shot("glass-$kind-ring-card", 10, 100_000_000L) {
                    GlassScene({ RingTossGame(PlatformServices(), null, BackHandlers(), onExit = {}) }) { SolvedCard(RingTossStyle) }
                }
                shot("glass-$kind-ball-card", 10, 100_000_000L) {
                    GlassScene({ BallPuzzleGame(PlatformServices(), null, RenderLayers(), BackHandlers(), showPerf = false, onExit = {}) }) { SolvedCard(BallPuzzleStyle) }
                }
            } finally {
                forceSteppedLens = false
            }
        }
    }

    /** The glass must show what is behind it: a stripe behind a clear button comes through. */
    @Test
    fun glassShowsWhatIsBehind() {
        for (stepped in listOf(false, true)) {
            forceSteppedLens = stepped
            try {
                ImageComposeScene(200, 200, Density(1f)) {
                    GlassScene({ Box(Modifier.fillMaxSize().background(Color.Red)) }) {
                        Box(Modifier.align(Alignment.Center).size(100.dp).glass(null, Color.Blue.copy(alpha = 0.25f)))
                    }
                }.use { scene ->
                    scene.render(0L)
                    val c = scene.render(16_666_667L).toComposeImageBitmap().toPixelMap()[100, 110]
                    assertTrue(c.red > 0.65f && c.blue in 0.15f..0.4f, "stepped=$stepped: middle of the glass is $c")
                }
            } finally {
                forceSteppedLens = false
            }
        }
    }

    @Composable
    private fun SolvedCard(style: AppStyle) {
        val u = Units({ (it / 2.625f).sp }, { (it / 2.625f).dp })
        CompleteCard(
            u, style, "SOLVED!", 9.4f, 9.4f, newBest = true, stars = 3, goal = "All three stars!", note = "Unlocked: Neon!",
            nextLabel = "NEXT", onRetry = {}, onNext = {},
        )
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
        // The last basic tank, and enough others to have one of everything in the water.
        for (name in listOf("Deep Reef", "Eruption", "Maelstrom", "Jelly Disco", "Clockwork", "The Pipe")) ringTossAllocations(name)
    }

    private fun ringTossAllocations(name: String) {
        val tank = com.akshayashokcode.pockettoys.engine.ringtoss.RingTank(level = RingLevels.ALL.first { it.name == name })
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
        println("$name physics + bubbles: $perFrame bytes/frame")
        assertTrue(perFrame < 1.0, "$name allocates $perFrame bytes per frame")
    }

    /** Obstacles are drawn afresh every frame, so that must allocate next to nothing (a rounded block costs ~25 bytes on Skia). */
    @Test
    fun obstacleDrawingAllocatesNextToNothing() {
        val image = ImageBitmap(300, 300) // small: only the allocations matter
        val canvas = Canvas(image)
        val scope = CanvasDrawScope()
        for (level in Adventures.ALL) {
            val board = DexterityBoard(Tuning(), FixedTilt(), random = Random(3), level = level)
            val renderer = BoardRenderer(BallPuzzleBoard)
            renderer.prepare(0.28f, level)
            val drawBlock: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = { renderer.draw(this, board, 15f, 15f, 0.28f) }
            fun frame() {
                board.advance(1f / 60f)
                scope.draw(Density(1f), LayoutDirection.Ltr, canvas, Size(300f, 300f), drawBlock)
            }
            repeat(200) { frame() }
            val before = allocatedBytes()
            repeat(100) { frame() }
            val perFrame = (allocatedBytes() - before) / 100.0
            println("${level.name} drawing: $perFrame bytes/frame")
            assertTrue(perFrame < 1_000, "${level.name} allocates $perFrame bytes per frame")
        }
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
