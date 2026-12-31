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
    /** A jellyfish threw a ring back up. */
    fun bounced(strength: Float) {}
    /** A paddle wheel or a pufferfish batted a ring. */
    fun batted(strength: Float) {}
    /** A whirlpool has hold of a ring. */
    fun whirled() {}
    /** ...and spat it out. */
    fun spatOut() {}
    /** A ring went through a pipe. */
    fun teleported() {}
    /** A geyser started to blow. */
    fun erupted() {}
    /** A ring dropped over a peg's tip. */
    fun threaded() {}
    fun scoredChanged(count: Int, total: Int) {}
    fun solved(seconds: Float) {}

    companion object {
        val None: RingEvents = object : RingEvents {}
    }
}
