package com.akshayashokcode.pockettoys.engine

import com.akshayashokcode.pockettoys.Progress
import com.akshayashokcode.pockettoys.platform.KeyValueStore

/**
 * The Ball Puzzle's level list: dimple puzzles, hole mazes and the obstacle boards taking
 * turns, so no two neighbours look or play alike. Each new obstacle arrives on a gentle
 * board, returns in a hard one, and the hardest come last.
 */
object BallPuzzleLevels {
    private val byName = (Levels.ALL + HoleMazes.ALL + Adventures.ALL).associateBy { it.name }

    val ALL: List<Level> = listOf(
        "Warm-up", "First Crossing", "Five in an X", "Dust Devil", "Round the Corner", "Windmill",
        "Bumpers", "Open Sesame", "Fairway", "Black Ice", "Trapdoors", "Kick-Off", "Twin Streams", "Crosswind",
        "Ten Pins", "S-Bend", "Wormhole", "Fortress", "Corner Pocket", "Magnet Row", "Sticky Situation", "Labyrinth",
        "Both Banks", "Rush Hour", "Power Play", "Twin Twisters", "Spiral", "Peekaboo", "Frozen Lake",
        "Clockwork", "Gauntlet", "Tilt!", "Upstream", "The Juggler", "Airlock", "Crazy Golf", "Saw Teeth",
        "Cup Final", "The Factory", "Eye of the Storm", "Master Maze", "Grand Tour",
    ).map { byName.getValue(it) }

    /** Solving a level opens this many more, so being stuck on one never ends the game. */
    const val OPENS = 2

    /** The list before the obstacle boards came, for carrying best times over. */
    private val FIRST_ORDER = listOf(
        "Warm-up", "Five in an X", "Straight Line", "Pegs", "Round the Corner", "The Divide", "Zed", "Bumpers",
        "S-Bend", "Fortress", "Spiral", "Trapdoors", "Four Rows", "Switchback", "Narrow S", "Labyrinth",
        "Saw Teeth", "Gauntlet", "Tight Spiral", "Five Rows", "The Long Way", "Master Maze",
    )

    /** The first list with obstacle boards, before table football. */
    private val SECOND_ORDER = listOf(
        "Warm-up", "First Crossing", "Five in an X", "Dust Devil", "Round the Corner", "Windmill",
        "Bumpers", "Open Sesame", "Black Ice", "Trapdoors", "Twin Streams", "Crosswind",
        "S-Bend", "Wormhole", "Fortress", "Magnet Row", "Sticky Situation", "Labyrinth",
        "Both Banks", "Rush Hour", "Twin Twisters", "Spiral", "Peekaboo", "Frozen Lake",
        "Clockwork", "Gauntlet", "Upstream", "The Juggler", "Airlock", "Saw Teeth",
        "The Factory", "Eye of the Storm", "Master Maze", "Grand Tour",
    )

    /** The list before the other ball games: golf, bowling, pool, hockey and pinball. */
    private val THIRD_ORDER = listOf(
        "Warm-up", "First Crossing", "Five in an X", "Dust Devil", "Round the Corner", "Windmill",
        "Bumpers", "Open Sesame", "Black Ice", "Trapdoors", "Kick-Off", "Twin Streams", "Crosswind",
        "S-Bend", "Wormhole", "Fortress", "Magnet Row", "Sticky Situation", "Labyrinth",
        "Both Banks", "Rush Hour", "Twin Twisters", "Spiral", "Peekaboo", "Frozen Lake",
        "Clockwork", "Gauntlet", "Upstream", "The Juggler", "Airlock", "Saw Teeth",
        "Cup Final", "The Factory", "Eye of the Storm", "Master Maze", "Grand Tour",
    )

    /**
     * Moves progress saved under any older list to this one. Call before reading any. When
     * the order changes again, add the list it replaces to the end of [older].
     */
    fun carryOver(store: KeyValueStore?, prefix: String) {
        val older = listOf(FIRST_ORDER, SECOND_ORDER, THIRD_ORDER)
        val orders = older + listOf(ALL.map { it.name })
        for (k in 1 until orders.size) {
            val moved = orders[k - 1].map { name -> orders[k].indexOf(name).takeIf { it >= 0 } }
            Progress.rearrange(store, prefix, order = k + 1, moved, OPENS)
        }
    }
}
