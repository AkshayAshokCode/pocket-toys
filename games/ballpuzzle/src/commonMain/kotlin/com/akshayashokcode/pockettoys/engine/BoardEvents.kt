package com.akshayashokcode.pockettoys.engine

/**
 * What happened on the board, for sound and haptics. Called from inside the physics
 * step, up to 240 times a second: implementations must be cheap and must not allocate.
 * Strengths and intensities are 0..1.
 */
interface BoardEvents {
    fun seated(depth: Depth) {}
    fun released(depth: Depth) {}
    fun wallHit(strength: Float) {}
    fun ballHit(strength: Float) {}
    fun lipHit(strength: Float) {}
    /** A ball hit a peg; a [bumper] kicks it back harder. */
    fun postHit(strength: Float, bumper: Boolean) {}
    /** A ball dropped through a trap; it reappears at its start. */
    fun trapped() {}
    /** A ball reached a checkpoint: falling now brings it back here. */
    fun checkpoint() {}
    /** A tornado picked a ball up to throw it back. */
    fun whirled() {}
    /** A ball rolled into a river. */
    fun splashed(strength: Float) {}
    /** A ball went through a portal. */
    fun teleported() {}
    /** A ball pressed a button: its door opens. */
    fun doorOpened() {}
    /** A seated ball is close to rolling out; repeats faster as [intensity] rises. */
    fun warning(intensity: Float) {}
    fun seatedCountChanged(count: Int, total: Int) {}
    fun solved(seconds: Float) {}

    companion object {
        val None: BoardEvents = object : BoardEvents {}
    }
}
