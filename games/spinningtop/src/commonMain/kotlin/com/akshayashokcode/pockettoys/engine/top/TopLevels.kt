package com.akshayashokcode.pockettoys.engine.top

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Twelve battles, each harder than the last: more rivals, spun harder, heavier and keener
 * to hunt you; posts in the dish; open edges you can be knocked over; smaller dishes.
 */
object TopLevels {
    /** [n] rivals spread round the far side of a dish of radius [dish]. */
    private fun ring(n: Int, spin: Float, mass: Float = 1f, aggression: Float = 0.3f, dish: Float = 440f): List<Rival> =
        (0 until n).map { k ->
            val a = -PI.toFloat() / 2f + (k - (n - 1) / 2f) * (PI.toFloat() / 3.2f)
            val r = dish * 0.62f
            Rival(TopArena.CENTER + r * cos(a), TopArena.CENTER + r * sin(a), spin, mass, aggression)
        }

    private fun posts(r: Float) = listOf(
        Post(TopArena.CENTER - r, TopArena.CENTER), Post(TopArena.CENTER + r, TopArena.CENTER),
        Post(TopArena.CENTER, TopArena.CENTER - r), Post(TopArena.CENTER, TopArena.CENTER + r),
    )

    val ALL: List<TopLevel> = listOf(
        TopLevel(
            "First Spin", ring(1, 0.45f, aggression = 0f),
            hint = "circle your finger round your top 5 times to wind the string, then pull back and let go. tilt to steer",
        ),
        TopLevel("Two Tops", ring(2, 0.62f, aggression = 0.35f), hint = "last top spinning wins"),
        TopLevel("The Bully", ring(1, 0.8f, mass = 1.35f, aggression = 0.65f), hint = "heavy tops hit harder. wind fully"),
        TopLevel("Over the Edge", ring(2, 0.72f, aggression = 0.5f), walls = false, hint = "no rim: knock them over the edge, and stay on"),
        TopLevel("Posts", ring(2, 0.82f, aggression = 0.6f), posts = posts(200f), hint = "use the posts to shake them off"),
        TopLevel("Steep and Open", ring(3, 0.7f, aggression = 0.5f), walls = false, slope = 1.8f),
        TopLevel("Small Dish", ring(2, 0.76f, mass = 1.1f, aggression = 0.6f, dish = 340f), radius = 340f),
        TopLevel("Heavyweights", ring(2, 0.75f, mass = 1.25f, aggression = 0.6f), posts = posts(220f)),
        TopLevel("Crowd", ring(3, 0.78f, aggression = 0.55f)),
        TopLevel("Narrow Escape", ring(3, 0.7f, mass = 1.15f, aggression = 0.6f, dish = 380f), radius = 380f, walls = false),
        TopLevel("Swarm", ring(4, 0.74f, aggression = 0.65f)),
        TopLevel(
            "Street Champion", ring(4, 0.76f, mass = 1.2f, aggression = 0.7f), walls = false, posts = posts(210f),
            hint = "four of the best. good luck",
        ),
    )
}
