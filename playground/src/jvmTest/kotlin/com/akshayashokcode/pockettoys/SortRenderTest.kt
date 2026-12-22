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
import com.akshayashokcode.pockettoys.engine.pour.SortLevel
import com.akshayashokcode.pockettoys.engine.pour.SortLevels
import com.akshayashokcode.pockettoys.engine.pour.SortTable
import com.akshayashokcode.pockettoys.pour.SortRenderer
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.use
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test

/** Frames from a scripted sorting pour. */
class SortRenderTest {
    private val outDir = File("build/screenshots").apply { mkdirs() }
    private var phi = 0f

    private fun frame(table: SortTable, renderer: SortRenderer, name: String) {
        val w = 540; val h = 1000
        val image = ImageBitmap(w, h)
        renderer.layout(w.toFloat(), h.toFloat(), 0f)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(w.toFloat(), h.toFloat())) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFFFFF1DC), Color(0xFFF6D9B8))))
            renderer.draw(this, table)
        }
        ImageIO.write(image.toAwtImage(), "png", File(outDir, "sort-$name.png"))
    }

    private fun SortTable.run(seconds: Float) {
        repeat((seconds * 60).toInt()) {
            val a = phi * PI.toFloat() / 180f
            update(1f / 60f, sin(a) * 9.80665f, cos(a) * 9.80665f)
        }
    }

    @Test
    fun scriptedSortPour() {
        val t = SortTable(SortLevels.FIRST)
        val r = SortRenderer()
        t.run(1f); frame(t, r, "0-start")
        t.press(t.tubes[0].x, t.tubes[0].y + 200f)
        t.run(0.3f); frame(t, r, "1-picked")
        t.drag(t.tubes[2].homeX)
        t.run(0.4f); frame(t, r, "2-carried")
        t.release()
        t.run(0.4f); frame(t, r, "3-over")
        var k = 0
        var frames = 0
        fun red0() = t.counts[0 * 8 + 0]
        val had = red0()
        while (had - red0() < 54 && frames < 60 * 8) {
            val air = t.airborne
            val step = when { air < 6 -> 10f / 60f; air > 30 -> -4f / 60f; else -> 0f }
            phi = (phi + step).coerceIn(-45f, 45f)
            t.run(1f / 60f); frames++
            if (frames % 15 == 0) { frame(t, r, "m${(frames / 15).toString().padStart(2, '0')}"); println("SORTR m${frames / 15} phi=$phi air=${t.airborne} red=${red0()} spilled=${t.spilled} tubeAngle=${t.tubes[0].angle * 57.3f}") }
        }
        frame(t, r, "q0-stop"); println("SORTR stop phi=$phi red=${red0()} spilled=${t.spilled}")
        while (phi > 0f) {
            phi = maxOf(0f, phi - 1.5f); t.run(1f / 60f); k++
            if (k % 3 == 0) { frame(t, r, "q${k / 3}"); println("SORTR back$k phi=$phi tubeAngle=${t.tubes[0].angle * 57.3f} red=${red0()} spilled=${t.spilled}") }
        }
        t.run(0.3f); frame(t, r, "q9-after"); println("SORTR after red=${red0()} spilled=${t.spilled}")
    }

    @Test
    fun lids() {
        val t = SortTable(SortLevel("t", "", listOf(listOf(0, 0, 0), listOf(1, 1, 1), emptyList())))
        val r = SortRenderer()
        fun tap(i: Int) { t.press(t.tubes[i].x, t.tubes[i].y + 200f); t.run(1f / 60f); t.release() }
        t.run(1f); frame(t, r, "lid-0-ready")
        tap(0)
        t.run(0.08f); frame(t, r, "lid-1-dropping")
        t.run(0.12f); frame(t, r, "lid-2-landing")
        tap(2)
        t.run(0.15f); frame(t, r, "lid-3-pop")
        t.run(0.5f); frame(t, r, "lid-4-capped")
        tap(1)
        t.run(1f); frame(t, r, "lid-5-done")
        println("SORTR lids solved=${t.solved} caps=${t.caps} pops=${t.pops}")
    }

    @Test
    fun sortScreen() {
        ImageComposeScene(1080, 2340, Density(2.625f)) { App(startGame = Game.SORT) }.use { scene ->
            var t = 0L
            repeat(90) { scene.render(t); t += 16_666_667L }
            ImageIO.write(scene.render(t).toComposeImageBitmap().toAwtImage(), "png", File(outDir, "sort-app.png"))
        }
    }
}
