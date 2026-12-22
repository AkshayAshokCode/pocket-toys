package com.akshayashokcode.pockettoys

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.akshayashokcode.pockettoys.engine.pour.PourLevels
import com.akshayashokcode.pockettoys.engine.pour.PourTable
import com.akshayashokcode.pockettoys.pour.PourRenderer
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.use
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test

/** Frames from a scripted pour, to look at the liquid. */
class PourRenderTest {
    private val outDir = File("build/screenshots").apply { mkdirs() }

    private fun frame(table: PourTable, renderer: PourRenderer, name: String) {
        val w = 540; val h = 1000
        val image = ImageBitmap(w, h)
        renderer.layout(w.toFloat(), h.toFloat(), 0f)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(w.toFloat(), h.toFloat())) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFFFFF1DC), Color(0xFFF6D9B8))))
            renderer.draw(this, table)
        }
        ImageIO.write(image.toAwtImage(), "png", File(outDir, "pour-$name.png"))
    }

    @Test
    fun scriptedPour() {
        val table = PourTable(PourLevels.FIRST)
        val renderer = PourRenderer()
        fun run(seconds: Float, deg: Float) {
            val a = deg * PI.toFloat() / 180f
            repeat((seconds * 60).toInt()) { table.update(1f / 60f, sin(a) * 9.80665f, cos(a) * 9.80665f) }
        }
        run(1.5f, 0f); frame(table, renderer, "0-rest")
        for (i in 1..60) run(1f / 60f, i * 20f / 60f)
        run(1.0f, 20f); frame(table, renderer, "1-tilt")
        run(1.2f, 21f); frame(table, renderer, "2-pouring")
        run(1.5f, 23f); frame(table, renderer, "3-more")
        run(2f, 0f); frame(table, renderer, "4-settled")
        println("POUR glass=${table.inGlass} jug=${table.inJug} air=${table.airborne} lost=${table.spilled} state=${table.state}")
    }

    @Test
    fun pourScreen() {
        ImageComposeScene(1080, 2340, Density(2.625f)) { App(startGame = Game.POUR) }.use { scene ->
            var t = 0L
            repeat(90) { scene.render(t); t += 16_666_667L }
            ImageIO.write(scene.render(t).toComposeImageBitmap().toAwtImage(), "png", File(outDir, "pour-app.png"))
        }
    }

    @Test
    fun clingFrames() {
        val renderer = PourRenderer()
        for ((name, deg) in listOf("steep" to 40f, "back" to -45f)) {
            val table = PourTable(PourLevels.FIRST)
            fun run(seconds: Float, d: Float) {
                val a = d * PI.toFloat() / 180f
                repeat((seconds * 60).toInt()) { table.update(1f / 60f, sin(a) * 9.80665f, cos(a) * 9.80665f) }
            }
            run(1f, 0f)
            for (i in 1..45) run(1f / 60f, i * deg / 45f)
            run(0.6f, deg); frame(table, renderer, "cling-$name-a")
            run(0.6f, deg); frame(table, renderer, "cling-$name-b")
            for (i in 44 downTo 0) run(1f / 60f, i * deg / 45f)
            run(0.3f, 0f); frame(table, renderer, "cling-$name-c")
        }
    }
}
