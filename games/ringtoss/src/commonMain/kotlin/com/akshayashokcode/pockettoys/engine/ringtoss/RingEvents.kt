package com.akshayashokcode.pockettoys.engine.ringtoss

/**
 * What happened in the tank, for sound and haptics. Called from inside the physics step:
 * implementations must be cheap and must not allocate. Strengths are 0..1.
 */
interface RingEvents {
    fun ringHit(strength: Float) {}
    fun wallHit(strength: Float) {}
    fun pegHit(strength: Float) {}
    /** A fish bumped a ring. */
    fun fishHit(strength: Float) {}
    /** A ring dropped over a peg's tip. */
    fun threaded() {}
    fun scoredChanged(count: Int, total: Int) {}
    fun solved(seconds: Float) {}

    companion object {
        val None: RingEvents = object : RingEvents {}
    }
}
