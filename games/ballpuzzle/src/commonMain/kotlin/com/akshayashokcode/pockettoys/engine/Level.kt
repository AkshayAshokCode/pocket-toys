package com.akshayashokcode.pockettoys.engine

/** A dimple: where a ball must end up. */
class HoleSpec(val x: Float, val y: Float, val depth: Depth)

/** A raised maze wall: an axis-aligned rectangle in board units. */
class Wall(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** A round peg standing up from the board. A bumper kicks balls away instead of just stopping them. */
class Post(val x: Float, val y: Float, val radius: Float = 18f, val bumper: Boolean = false)

/** A hole right through the board: a ball that rolls over it drops and goes back to its start. */
class Trap(val x: Float, val y: Float)

/**
 * One puzzle: the dimples to fill and what stands in the way. Board units, (0, 0) to
 * (960, 960). Every ball must end up seated, so there is one ball per dimple.
 *
 * @property starts where each ball starts (x, y pairs), or null to scatter them randomly
 *   away from everything. Trapped balls go back to their start, or to a new random spot.
 */
class Level(
    val name: String,
    val holes: List<HoleSpec>,
    val walls: List<Wall> = emptyList(),
    val posts: List<Post> = emptyList(),
    val traps: List<Trap> = emptyList(),
    val starts: FloatArray? = null,
    /** A painted line to follow (x, y pairs), drawn on the board; no effect on play. */
    val guide: FloatArray? = null,
    /** Spots (x, y pairs) that become a ball's new start once it rolls over them. */
    val checkpoints: FloatArray? = null,
    val hint: String = "",
    /** Everything that moves, pushes or opens. */
    val obstacles: Obstacles = Obstacles.None,
    val floor: Floor = Floor.CARD,
    /** Three-star time in seconds, or 0 to work it out from the layout (see BallTargets). */
    val par: Float = 0f,
) {
    val ballCount: Int get() = holes.size

    /** Whether a ball can be lost here: down a hole, with or without a lid, or into a pond or gutter. */
    val canFall: Boolean get() = traps.isNotEmpty() || obstacles.blinkers.isNotEmpty() || obstacles.pits.isNotEmpty()

    init {
        require(starts == null || starts.size == ballCount * 2) { "$name: one start per ball" }
    }
}
