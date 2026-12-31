package com.akshayashokcode.pockettoys.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.akshayashokcode.pockettoys.engine.DexterityBoard.Companion.SIZE
import com.akshayashokcode.pockettoys.engine.Floor
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The board's own colours on [floor]; the frame and the balls stay the player's choice. */
internal fun BoardTheme.on(floor: Floor): BoardTheme = when (floor) {
    Floor.CARD -> this
    Floor.MEADOW -> copy(
        board = Color(0xFFB9D48B), boardLip = Color(0xFF86A65B), hole = Color(0xFF3C4A22), holeRim = Color(0xFFF1F9DA),
        wallTop = Color(0xFFE6D2A6), wallSide = Color(0xFF8C6B3E),
    )
    Floor.DESERT -> copy(
        board = Color(0xFFEBCB8F), boardLip = Color(0xFFC59C5B), hole = Color(0xFF5A3A1A), holeRim = Color(0xFFFFF1D0),
        wallTop = Color(0xFFD98E5F), wallSide = Color(0xFF8F4F2C),
    )
    Floor.SNOW -> copy(
        board = Color(0xFFE6EEF3), boardLip = Color(0xFFB4C6D2), hole = Color(0xFF3A4C5C), holeRim = Color.White,
        wallTop = Color(0xFFFFFFFF), wallSide = Color(0xFF8FA6B6),
    )
    Floor.WORKSHOP -> copy(
        board = Color(0xFFA9B1B8), boardLip = Color(0xFF7C858D), hole = Color(0xFF2E343A), holeRim = Color(0xFFE9EEF2),
        wallTop = Color(0xFFE8C04A), wallSide = Color(0xFF7A5E16), glareStrength = glareStrength * 0.8f,
    )
    Floor.PITCH -> copy(
        board = Color(0xFF4FA35A), boardLip = Color(0xFF2F6E3A), hole = Color(0xFF163A1E), holeRim = Color(0xFFF2FFF0),
        wallTop = Color(0xFFF4F4EE), wallSide = Color(0xFF9AA39A),
    )
    Floor.GOLF -> copy(
        board = Color(0xFF7DB95A), boardLip = Color(0xFF4C7F38), hole = Color(0xFF1D3315), holeRim = Color(0xFFF6FFE8),
        wallTop = Color(0xFFC98A4B), wallSide = Color(0xFF6E4320), glareStrength = glareStrength * 0.7f,
    )
    Floor.LANE -> copy(
        board = Color(0xFFE2B87A), boardLip = Color(0xFF9C6E3A), hole = Color(0xFF3B2410), holeRim = Color(0xFFFFF0D2),
    )
    Floor.RINK -> copy(
        board = Color(0xFFDDEFF8), boardLip = Color(0xFFA9C7D8), hole = Color(0xFF2C4557), holeRim = Color(0xFFD23A3A),
        wallTop = Color(0xFFE04848), wallSide = Color(0xFF8E2222),
    )
    Floor.BAIZE -> copy(
        board = Color(0xFF1F7F63), boardLip = Color(0xFF125040), hole = Color(0xFF07231B), holeRim = Color(0xFFE8C877),
        glareStrength = glareStrength * 0.7f,
    )
    Floor.ARCADE -> copy(
        board = Color(0xFF3A1F5C), boardLip = Color(0xFF221038), hole = Color(0xFF12071F), holeRim = Color(0xFFFFE14D),
        wallTop = Color(0xFF45E0D0), wallSide = Color(0xFF17665E), trap = Color(0xFF05020A), bumper = Color(0xFFFF4F9A),
        glareStrength = glareStrength * 0.7f,
    )
    Floor.NIGHT -> copy(
        board = Color(0xFF3B3F6B), boardLip = Color(0xFF262949), hole = Color(0xFF12132A), holeRim = Color(0xFFA9B0F0),
        wallTop = Color(0xFF8B8FD6), wallSide = Color(0xFF232647), trap = Color(0xFF05050C),
        guide = Color(0xFFE6E8FF), glareStrength = glareStrength * 0.7f,
    )
}

/** Painted scenery, so each floor is a place. Quiet: it must never be taken for an obstacle. */
internal fun DrawScope.drawScenery(floor: Floor) {
    val r = Random(floor.ordinal + 21)
    fun spot() = Offset(20f + r.nextFloat() * (SIZE - 40f), 20f + r.nextFloat() * (SIZE - 40f))
    when (floor) {
        Floor.CARD -> {}
        Floor.MEADOW -> {
            // Mown stripes, tufts and a few daisies.
            for (i in 0 until 6 step 2) drawRect(Color(0x12FFFFFF), Offset(i * SIZE / 6f, 0f), Size(SIZE / 6f, SIZE))
            repeat(110) {
                val c = spot()
                for (k in -1..1) drawLine(Color(0x55688F3C), c, c + Offset(k * 4f, -10f + 2f * k * k), 2.2f, StrokeCap.Round)
            }
            repeat(16) {
                val c = spot()
                for (k in 0 until 5) drawCircle(Color(0xB3FFFFFF), 2.6f, c + Offset(cos(k * 1.257f) * 4f, sin(k * 1.257f) * 4f))
                drawCircle(Color(0xCCF2C230), 2.4f, c)
            }
        }
        Floor.PITCH -> {
            // Mown stripes and the markings of a football pitch.
            for (i in 0 until 8 step 2) drawRect(Color(0x14FFFFFF), Offset(i * SIZE / 8f, 0f), Size(SIZE / 8f, SIZE))
            val line = Color(0x73FFFFFF)
            val s = Stroke(4f)
            val m = SIZE / 2f
            drawRect(line, Offset(26f, 26f), Size(SIZE - 52f, SIZE - 52f), style = s)
            drawLine(line, Offset(m, 26f), Offset(m, SIZE - 26f), 4f)
            drawCircle(line, 120f, Offset(m, m), style = s)
            drawCircle(line, 7f, Offset(m, m))
            for (w in listOf(70f to 130f, 150f to 230f)) {
                drawRect(line, Offset(26f, m - w.second), Size(w.first, 2f * w.second), style = s)
                drawRect(line, Offset(SIZE - 26f - w.first, m - w.second), Size(w.first, 2f * w.second), style = s)
            }
        }
        Floor.GOLF -> repeat(60) {
            val c = spot()
            for (k in -1..1) drawLine(Color(0x2A2F5E1E), c, c + Offset(k * 3f, -7f), 2f, StrokeCap.Round)
        }
        Floor.LANE -> {
            // Boards of the lane, the foul line, and the arrows bowlers aim by.
            for (i in 0 until 24) {
                drawRect(Color(if (i % 2 == 0) 0x14704010 else 0x12FFFFFF), Offset(i * 40f, 0f), Size(40f, SIZE))
                drawLine(Color(0x33704010), Offset(i * 40f, 0f), Offset(i * 40f, SIZE), 1.5f)
                val y = r.nextFloat() * SIZE
                drawLine(Color(0x33704010), Offset(i * 40f, y), Offset(i * 40f + 40f, y), 1.5f)
            }
            drawLine(Color(0x99A02020), Offset(165f, 770f), Offset(795f, 770f), 6f)
            for (i in -2..2) {
                val c = Offset(SIZE / 2f + i * 95f, 625f + kotlin.math.abs(i) * 26f)
                val p = Path().apply { moveTo(c.x, c.y - 26f); lineTo(c.x + 13f, c.y + 18f); lineTo(c.x, c.y + 9f); lineTo(c.x - 13f, c.y + 18f); close() }
                drawPath(p, Color(0x99A05A20))
            }
        }
        Floor.RINK -> {
            // Skate marks, then the lines, circles and crease of a rink.
            repeat(46) {
                val c = spot()
                val a = r.nextFloat() * 6.28f
                val l = 30f + r.nextFloat() * 100f
                drawLine(Color(0x8CFFFFFF.toInt()), c, c + Offset(cos(a) * l, sin(a) * l), 2f, StrokeCap.Round)
            }
            val red = Color(0x8CD23A3A.toInt())
            val blue = Color(0x8C2F6FD0.toInt())
            val m = SIZE / 2f
            drawLine(red, Offset(m, 0f), Offset(m, SIZE), 9f)
            drawLine(blue, Offset(250f, 0f), Offset(250f, SIZE), 12f)
            drawLine(blue, Offset(SIZE - 250f, 0f), Offset(SIZE - 250f, SIZE), 12f)
            drawCircle(blue, 130f, Offset(m, m), style = Stroke(5f))
            for (y in listOf(200f, 760f)) for (x in listOf(135f, SIZE - 135f)) drawCircle(red, 90f, Offset(x, y), style = Stroke(4f))
            drawArc(Color(0x553A8FE0), 90f, 180f, true, Offset(745f, 340f), Size(280f, 280f))
            drawArc(red, 90f, 180f, false, Offset(745f, 340f), Size(280f, 280f), style = Stroke(4f))
        }
        Floor.BAIZE -> {
            // The cloth's nap, the baulk line and D, the spots, and a cushion all round.
            repeat(500) { val c = spot(); drawLine(Color(if (it % 2 == 0) 0x16FFFFFF else 0x16000000), c, c + Offset(9f, 2f), 1.5f) }
            val chalk = Color(0x59FFFFFF)
            drawLine(chalk, Offset(0f, 730f), Offset(SIZE, 730f), 3f)
            drawArc(chalk, 0f, 180f, false, Offset(370f, 620f), Size(220f, 220f), style = Stroke(3f))
            for (y in listOf(200f, 480f, 730f)) drawCircle(chalk, 5f, Offset(SIZE / 2f, y))
            drawRect(Color(0x40000000), Offset(9f, 9f), Size(SIZE - 18f, SIZE - 18f), style = Stroke(18f))
            for (i in 1..7) if (i != 4) for (e in 0..1) {
                val a = i * SIZE / 8f
                val b = if (e == 0) 13f else SIZE - 13f
                drawCircle(Color(0xCCF3E3B0.toInt()), 4f, Offset(a, b))
                drawCircle(Color(0xCCF3E3B0.toInt()), 4f, Offset(b, a))
            }
        }
        Floor.ARCADE -> {
            // Sunburst from the bumpers, neon arcs and lamps.
            val c = Offset(421f, 365f)
            for (i in 0 until 24 step 2) {
                val a = i * 0.2618f
                val p = Path().apply {
                    moveTo(c.x, c.y)
                    lineTo(c.x + cos(a) * 1200f, c.y + sin(a) * 1200f)
                    lineTo(c.x + cos(a + 0.2618f) * 1200f, c.y + sin(a + 0.2618f) * 1200f)
                    close()
                }
                drawPath(p, Color(0x1AFF5FC0))
            }
            for ((rad, tint) in listOf(255f to 0x6645E0D0, 290f to 0x66FF4F9A)) drawCircle(Color(tint), rad, c, style = Stroke(5f))
            for (i in 0 until 9) drawCircle(Color(0x99FFE14D.toInt()), 6f, Offset(421f + cos(i * 0.6981f) * 272f, 365f + sin(i * 0.6981f) * 272f))
            for (i in 0 until 5) {
                val y = 800f - i * 110f
                val p = Path().apply { moveTo(892f, y + 14f); lineTo(912f, y - 8f); lineTo(932f, y + 14f) }
                drawPath(p, Color(0x99FFE14D.toInt()), style = Stroke(6f, cap = StrokeCap.Round))
            }
        }
        Floor.DESERT -> {
            // Wind ripples in the sand.
            for (i in 0 until 26) {
                val y = i * 38f + r.nextFloat() * 14f
                val ph = r.nextFloat() * 6f
                val p = Path().apply {
                    moveTo(0f, y)
                    for (x in 1..32) lineTo(x * 30f, y + sin(x * 0.42f + ph) * 7f + sin(x * 0.17f + ph * 2f) * 8f)
                }
                drawPath(p, Color(0x26925F22), style = Stroke(3f))
                drawPath(p, Color(0x30FFF6DD), style = Stroke(1.5f))
            }
        }
        Floor.SNOW -> repeat(130) { drawCircle(Color(if (it % 3 == 0) 0x3390A9BC else 0x99FFFFFF.toInt()), 1.5f + r.nextFloat() * 3f, spot()) }
        Floor.WORKSHOP -> {
            // Steel plates with rivets.
            for (i in 1 until 4) {
                val v = i * SIZE / 4f
                drawLine(Color(0x33000000), Offset(v, 0f), Offset(v, SIZE), 2.5f)
                drawLine(Color(0x33000000), Offset(0f, v), Offset(SIZE, v), 2.5f)
                drawLine(Color(0x40FFFFFF), Offset(v + 2.5f, 0f), Offset(v + 2.5f, SIZE), 1.5f)
                drawLine(Color(0x40FFFFFF), Offset(0f, v + 2.5f), Offset(SIZE, v + 2.5f), 1.5f)
            }
            for (i in 0 until 4) for (j in 0 until 4) for (dx in 0..1) for (dy in 0..1) {
                val c = Offset(i * 240f + 16f + dx * 208f, j * 240f + 16f + dy * 208f)
                drawCircle(Color(0x33000000), 4.5f, c + Offset(1f, 1.5f))
                drawCircle(Color(0x66FFFFFF), 3.5f, c)
            }
        }
        Floor.NIGHT -> {
            repeat(150) { drawCircle(Color.White.copy(alpha = 0.15f + r.nextFloat() * 0.4f), 0.8f + r.nextFloat() * 1.8f, spot()) }
            // One constellation.
            val stars = List(6) { Offset(120f + it * 140f, 420f + sin(it * 1.9f) * 110f) }
            for (i in 0 until 5) drawLine(Color(0x22FFFFFF), stars[i], stars[i + 1], 1.5f)
            for (s in stars) drawCircle(Color(0x88FFFFFF.toInt()), 3f, s)
        }
    }
}
