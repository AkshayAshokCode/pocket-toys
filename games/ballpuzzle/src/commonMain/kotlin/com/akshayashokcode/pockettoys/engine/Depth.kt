package com.akshayashokcode.pockettoys.engine

/**
 * How deep a dimple is, and so how hard it grips a ball.
 *
 * @property releaseDeg a seated ball rolls out past this tilt, in degrees
 * @property captureSpeed a ball slower than this (px/s) near the centre gets seated
 * @property joltLimit a shake above this (m/s²) pops the ball out
 * @property knockSpeed a ball hitting a seated one faster than this (px/s) knocks it out
 * @property pull how hard the bowl pulls a passing ball toward its centre, in px/s² at the rim
 */
enum class Depth(
    val releaseDeg: Float,
    val captureSpeed: Float,
    val joltLimit: Float,
    val knockSpeed: Float,
    val pull: Float,
) {
    SHALLOW(releaseDeg = 5f, captureSpeed = 240f, joltLimit = 5f, knockSpeed = 230f, pull = 1800f),
    MEDIUM(releaseDeg = 9f, captureSpeed = 400f, joltLimit = 9f, knockSpeed = 430f, pull = 2600f),
    DEEP(releaseDeg = 15f, captureSpeed = 620f, joltLimit = 14f, knockSpeed = 760f, pull = 3400f),
}
