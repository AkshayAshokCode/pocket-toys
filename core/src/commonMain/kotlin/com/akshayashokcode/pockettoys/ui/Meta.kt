package com.akshayashokcode.pockettoys.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import com.akshayashokcode.pockettoys.Collection
import com.akshayashokcode.pockettoys.DailyRecord
import com.akshayashokcode.pockettoys.Targets
import com.akshayashokcode.pockettoys.UnlockSet
import com.akshayashokcode.pockettoys.Units
import com.akshayashokcode.pockettoys.seconds
import com.akshayashokcode.pockettoys.ui.glass.GlassScene

/** A screen's header: close on the left, a title and a line under it in the middle. */
@Composable
private fun Header(u: Units, style: AppStyle, title: String, sub: @Composable () -> Unit, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = u.dp(36f), vertical = u.dp(12f)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconChip(Glyph.CLOSE, u.dp(120f), style, onClick = onClose)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Label(title, u.sp(60f), style.ink, FontWeight.Black)
            sub()
        }
        Spacer(Modifier.width(u.dp(120f)))
    }
}

// ── Daily puzzle ─────────────────────────────────────────────────────────────

/**
 * Today's puzzle before playing it: the streak, the last week, how today went, and how
 * long until the next one.
 */
@Composable
fun DailyScreen(
    u: Units,
    style: AppStyle,
    number: Int,
    record: DailyRecord,
    targets: Targets,
    secondsToNext: () -> Int,
    onPlay: () -> Unit,
    onClose: () -> Unit,
) {
    record.version.intValue
    // Counts down while the screen is open.
    val left = remember { mutableIntStateOf(secondsToNext()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000L)
            left.intValue = secondsToNext()
        }
    }
    val today = record.today
    val best = record.best(today)
    GlassScene({
        style.backdrop()
        Box(Modifier.fillMaxSize().background(style.scrim.copy(alpha = 0.35f)))
    }) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
            Header(u, style, "DAILY PUZZLE", { Label("#$number", u.sp(34f), style.inkSoft, FontWeight.Bold) }, onClose)
            Spacer(Modifier.weight(0.5f))
            Column(
                Modifier.width(u.dp(900f)).background(style.panel, RoundedCornerShape(u.dp(56f))).padding(u.dp(50f)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(u.dp(130f))) { drawGlyph(Glyph.FLAME, if (record.streak > 0) STREAK else style.onPanelSoft.copy(alpha = 0.3f)) }
                    Spacer(Modifier.width(u.dp(16f)))
                    Column {
                        Label("${record.streak}", u.sp(110f), style.onPanel, FontWeight.Black)
                    }
                }
                Label(if (record.streak == 1) "day in a row" else "days in a row", u.sp(38f), style.onPanelSoft, FontWeight.Bold)
                if (record.bestStreak > 1) Label("Longest: ${record.bestStreak} days", u.sp(30f), style.onPanelSoft, FontWeight.SemiBold)
                Spacer(Modifier.height(u.dp(36f)))
                WeekStrip(u, style, record)
                Spacer(Modifier.height(u.dp(40f)))
                Box(Modifier.fillMaxWidth().height(u.dp(3f)).background(style.onPanelSoft.copy(alpha = 0.15f)))
                Spacer(Modifier.height(u.dp(36f)))
                Label("TODAY", u.sp(30f), style.onPanelSoft, FontWeight.Black)
                Spacer(Modifier.height(u.dp(10f)))
                StarRow(record.stars(today), u, 100f, style.star, style.onPanelSoft.copy(alpha = 0.22f))
                Spacer(Modifier.height(u.dp(10f)))
                if (best == null) {
                    Label("Not solved yet", u.sp(40f), style.onPanel, FontWeight.ExtraBold)
                } else {
                    Label("Best ${seconds(best)}", u.sp(40f), style.onPanel, FontWeight.ExtraBold)
                }
                Label(goalText(targets, record.stars(today)), u.sp(32f), style.onPanelSoft, FontWeight.SemiBold)
            }
            Spacer(Modifier.height(u.dp(30f)))
            Label("New puzzle in ${countdown(left.intValue)}", u.sp(36f), style.ink, FontWeight.Bold)
            Spacer(Modifier.weight(0.5f))
            PillButton(if (best == null) "PLAY" else "PLAY AGAIN", u, style, height = 170f, onClick = onPlay)
            Spacer(Modifier.height(u.dp(70f)))
        }
    }
}

/** The last seven days as dots: filled with a tick where the puzzle was solved. */
@Composable
private fun WeekStrip(u: Units, style: AppStyle, record: DailyRecord) {
    Row(horizontalArrangement = Arrangement.spacedBy(u.dp(22f))) {
        for (k in 6 downTo 0) {
            val day = record.today - k
            val done = record.best(day) != null
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(u.dp(80f))
                        .then(if (done) Modifier.background(style.accent, CircleShape) else Modifier.border(u.dp(5f), style.onPanelSoft.copy(alpha = 0.3f), CircleShape)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (done) Canvas(Modifier.size(u.dp(56f))) { drawGlyph(Glyph.CHECK, style.onAccent) }
                }
                Spacer(Modifier.height(u.dp(6f)))
                Label(if (k == 0) "today" else "-$k", u.sp(22f), style.onPanelSoft, FontWeight.Bold)
            }
        }
    }
}

/** What earns the next star after [stars]: "3 ★ within 12 s", and "no falls" where a ball can be lost. */
fun goalText(targets: Targets, stars: Int): String {
    val goal = (if (stars == 0) targets.three else targets.nextGoal(stars)) ?: return "All three stars!"
    val n = if (stars == 0) 3 else stars + 1
    return "$n ★ within ${goal.toInt()} s" + if (n == 3 && targets.falls) ", no falls" else ""
}

private fun countdown(s: Int): String {
    val h = s / 3600
    val m = (s % 3600) / 60
    return if (h > 0) "${h} h ${m} m" else if (m > 0) "${m} m" else "${s} s"
}

// ── Collection ───────────────────────────────────────────────────────────────

/**
 * Everything to collect, set by set: open items can be picked, locked ones show the
 * stars they need. [preview] draws one item.
 */
@Composable
fun CollectionScreen(
    u: Units,
    style: AppStyle,
    collection: Collection,
    stars: Int,
    preview: @Composable (set: UnlockSet, index: Int, modifier: Modifier) -> Unit,
    onClose: () -> Unit,
) {
    collection.version.intValue
    LaunchedEffect(stars) { if (collection.seenStars < stars) collection.seenStars = stars }
    GlassScene({
        style.backdrop()
        Box(Modifier.fillMaxSize().background(style.scrim.copy(alpha = 0.35f)))
    }) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
            Header(u, style, "COLLECTION", {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(u.dp(40f))) { drawGlyph(Glyph.STAR, style.star) }
                    Label(" $stars stars", u.sp(34f), style.inkSoft, FontWeight.Bold)
                }
            }, onClose)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = u.dp(20f)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Label("Earn stars on levels and daily puzzles to open more.", u.sp(32f), style.inkSoft, FontWeight.SemiBold)
                for (set in collection.sets) {
                    Spacer(Modifier.height(u.dp(40f)))
                    Label(set.title.uppercase(), u.sp(40f), style.ink, FontWeight.Black)
                    Spacer(Modifier.height(u.dp(20f)))
                    val chosen = collection.selected(set, stars)
                    for (row in set.items.indices.chunked(3)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(u.dp(24f))) {
                            for (i in row) {
                                val item = set.items[i]
                                val open = collection.isOpen(item, stars)
                                ItemTile(u, style, item.name, item.stars, open, i == chosen, { m -> preview(set, i, m) }) {
                                    collection.select(set, i)
                                }
                            }
                        }
                        Spacer(Modifier.height(u.dp(24f)))
                    }
                }
                Spacer(Modifier.height(u.dp(40f)))
            }
        }
    }
}

@Composable
private fun ItemTile(
    u: Units,
    style: AppStyle,
    name: String,
    cost: Int,
    open: Boolean,
    chosen: Boolean,
    preview: @Composable (Modifier) -> Unit,
    onPick: () -> Unit,
) {
    val shape = RoundedCornerShape(u.dp(44f))
    Column(
        Modifier.size(u.dp(300f), u.dp(340f))
            .pressable(enabled = open, onClick = onPick)
            .then(if (chosen) Modifier.border(u.dp(8f), style.accent, shape) else Modifier)
            .background(if (open) style.panel else style.panel.copy(alpha = 0.5f).compositeOver(style.scrim.copy(alpha = 1f)), shape)
            .padding(u.dp(18f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(u.dp(190f)), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().then(if (open) Modifier else Modifier.background(Color.Transparent))) { preview(Modifier.fillMaxSize()) }
            if (!open) Box(Modifier.fillMaxSize().background(style.scrim.copy(alpha = 0.55f), CircleShape))
            if (!open) Canvas(Modifier.size(u.dp(80f))) { drawGlyph(Glyph.LOCK, Color.White) }
        }
        Spacer(Modifier.height(u.dp(8f)))
        Label(name, u.sp(30f), if (open) style.onPanel else style.onPanelSoft, FontWeight.ExtraBold)
        if (!open) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(u.dp(32f))) { drawGlyph(Glyph.STAR, style.star) }
                Label(" $cost", u.sp(28f), style.onPanelSoft, FontWeight.Black)
            }
        } else if (chosen) {
            Label("IN USE", u.sp(24f), style.accent, FontWeight.Black)
        } else {
            Label("tap to use", u.sp(24f), style.onPanelSoft, FontWeight.SemiBold)
        }
    }
}

/**
 * While playing: the stars still in reach and the time to beat for them, e.g. ★★★ 12 s.
 * Drops a star as each target passes, and the third at once if a ball [fell].
 */
@Composable
fun TargetBadge(targets: Targets, elapsed: Float, u: Units, style: AppStyle, fell: Boolean = false) {
    val n = targets.stars(elapsed, fell)
    val goal = when (n) {
        3 -> targets.three
        2 -> targets.two
        else -> null
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until 3) {
            Canvas(Modifier.size(u.dp(38f))) { drawGlyph(Glyph.STAR, if (i < n) style.star else style.inkSoft.copy(alpha = 0.3f)) }
        }
        if (goal != null) Label(" ${goal.toInt()} s", u.sp(32f), style.inkSoft, FontWeight.Bold)
    }
}
