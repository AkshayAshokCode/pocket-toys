package com.akshayashokcode.pockettoys.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

const val DEG = (PI / 180.0).toFloat()
const val TAU = (2.0 * PI).toFloat()

fun sinDeg(d: Float) = sin(d * DEG)
fun cosDeg(d: Float) = cos(d * DEG)
fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
