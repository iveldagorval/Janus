package io.github.iveldagorval.janus.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.iveldagorval.janus.Entry
import io.github.iveldagorval.janus.MainViewModel
import io.github.iveldagorval.janus.Pad
import io.github.iveldagorval.janus.data.RUN_REROLLS
import io.github.iveldagorval.janus.ui.components.BtnStyle
import io.github.iveldagorval.janus.ui.components.EmptyState
import io.github.iveldagorval.janus.ui.components.FocusBox
import io.github.iveldagorval.janus.ui.components.GameArt
import io.github.iveldagorval.janus.ui.components.JButton
import io.github.iveldagorval.janus.ui.components.Pill
import io.github.iveldagorval.janus.ui.components.TypeCard
import io.github.iveldagorval.janus.ui.theme.J
import io.github.iveldagorval.janus.ui.theme.systemColor
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay

/** Roguelike mode: three games, pick one. Limited rerolls; playing picks in a row builds a run. */
@Composable
fun RunScreen(vm: MainViewModel, openLibrary: () -> Unit) {
    val user by vm.user.collectAsState()
    val byId by vm.byId.collectAsState()
    val stats by vm.stats.collectAsState()
    val settings by vm.settings.collectAsState()
    val drawUi by vm.drawUi.collectAsState()
    val ctx = LocalContext.current
    val run = user.run
    val cards = run.draw.mapNotNull { byId[it] }
    val firstCard = remember { FocusRequester() }
    var focusedIndex by remember { mutableIntStateOf(0) }
    var detailId by remember { mutableStateOf<String?>(null) }
    var showFilter by remember { mutableStateOf(false) }

    LaunchedEffect(stats.loaded, stats.pool) {
        if (stats.loaded && stats.pool > 0) vm.ensureDraw()
    }
    // Put focus back on the first card after a new draw or when a dialog closes.
    LaunchedEffect(run.draw, drawUi.shuffling, showFilter, detailId) {
        if (!drawUi.shuffling && run.draw.isNotEmpty() && !showFilter && detailId == null) {
            // Retry briefly: on a cold start the window may not accept focus on the first frame.
            repeat(3) {
                awaitFrame()
                runCatching { firstCard.requestFocus() }
                delay(120)
            }
        }
    }
    LaunchedEffect(Unit) {
        Pad.events.collect {
            when (it) {
                KeyEvent.KEYCODE_BUTTON_Y -> vm.runReroll()
                KeyEvent.KEYCODE_BUTTON_X -> vm.user.value.run.draw.getOrNull(focusedIndex)?.let { id -> detailId = id }
            }
        }
    }

    if (stats.loaded && stats.pool == 0 && !drawUi.shuffling) {
        EmptyState(
            title = if (stats.total == 0) "No games found yet" else "Your pool is empty",
            body = if (stats.total == 0) "Check your ROM folder in Settings, then rescan."
            else "Every game is excluded or snoozed. Bring some back from the Library.",
        ) { JButton("Open Library", openLibrary, style = BtnStyle.Primary) }
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 8.dp)) {
        val wide = maxWidth > maxHeight
        Column(Modifier.fillMaxSize()) {
            RunHeader(
                streak = run.streak,
                best = run.best,
                rerolls = run.rerolls,
                filter = systemsLabel(settings.rollSystems.size),
                openFilter = { showFilter = true },
            )
            Spacer(Modifier.height(10.dp))

            val shown: List<Entry?> = if (drawUi.shuffling) drawUi.ticker else cards
            val slots = List(3) { shown.getOrNull(it) }
            val cardMod = { i: Int ->
                Modifier.onFocusChanged { f -> if (f.isFocused) focusedIndex = i }
            }
            if (wide) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    slots.forEachIndexed { i, e ->
                        DrawCard(
                            vm, e, drawUi.shuffling, tall = true,
                            onPick = { e?.let { vm.runPick(ctx, it.game.id) } },
                            modifier = cardMod(i).weight(1f).fillMaxHeight(),
                            focusRequester = if (i == 0) firstCard else null,
                        )
                    }
                }
            } else {
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    slots.forEachIndexed { i, e ->
                        DrawCard(
                            vm, e, drawUi.shuffling, tall = false,
                            onPick = { e?.let { vm.runPick(ctx, it.game.id) } },
                            modifier = cardMod(i).weight(1f).fillMaxWidth(),
                            focusRequester = if (i == 0) firstCard else null,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                JButton(
                    if (run.rerolls > 0) "Reroll · ${run.rerolls} left" else "No rerolls left",
                    { vm.runReroll() },
                    icon = Icons.Filled.Refresh,
                    hint = "Y",
                    enabled = !drawUi.shuffling && run.rerolls > 0,
                    compact = true,
                )
                JButton(
                    if (run.streak > 0) "End run" else "Skip draw",
                    { vm.endRun() },
                    icon = Icons.Filled.Close,
                    style = BtnStyle.Ghost,
                    enabled = !drawUi.shuffling,
                    compact = true,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    when {
                        run.rerolls == 0 && run.streak > 0 -> "Out of rerolls. Play one to keep the run alive."
                        run.streak == 0 -> "Play a pick to start a run. Rerolls refill when you play, and each day."
                        else -> "Play a pick to extend your run. Skipping a draw ends it."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (run.rerolls == 0 && run.streak > 0) J.Gold else J.Faint,
                    maxLines = 2,
                    modifier = Modifier.weight(2f, fill = false),
                )
            }
        }
    }

    if (showFilter) SystemFilterDialog(vm) { showFilter = false }
    detailId?.let { GameDetailDialog(vm, it) { detailId = null } }
}

@Composable
private fun RunHeader(streak: Int, best: Int, rerolls: Int, filter: String, openFilter: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.widthIn(min = 150.dp)) {
            Text("RUN", style = MaterialTheme.typography.labelMedium, color = J.Faint)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "$streak",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (streak > 0) J.Gold else J.Muted,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    if (best > 0) "Best $best" else "No runs yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (best > 0 && streak >= best) J.Gold else J.Faint,
                    modifier = Modifier.padding(bottom = 5.dp),
                )
            }
        }
        Spacer(Modifier.width(28.dp))
        Column {
            Text("REROLLS", style = MaterialTheme.typography.labelMedium, color = J.Faint)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(RUN_REROLLS) { i ->
                    Box(
                        Modifier.size(12.dp).background(if (i < rerolls) J.Violet else J.Surface3, CircleShape),
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        FocusBox(onClick = openFilter, shape = MaterialTheme.shapes.small, color = Color.Transparent, borderColor = J.Outline) {
            Text(filter, style = MaterialTheme.typography.bodySmall, color = J.Muted, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
        }
    }
}

@Composable
private fun DrawCard(
    vm: MainViewModel,
    e: Entry?,
    shuffling: Boolean,
    tall: Boolean,
    onPick: () -> Unit,
    modifier: Modifier,
    focusRequester: FocusRequester?,
) {
    FocusBox(
        onClick = onPick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = J.Surface,
        borderColor = J.Surface2,
        focusRequester = focusRequester,
        enabled = !shuffling && e != null,
    ) {
        if (tall) {
            Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CardArt(vm, e, shuffling, Modifier.weight(1f).aspectRatio(0.75f, matchHeightConstraintsFirst = true))
                Spacer(Modifier.height(10.dp))
                CardText(vm, e, shuffling, Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxSize().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                CardArt(vm, e, shuffling, Modifier.fillMaxHeight().aspectRatio(0.75f))
                Spacer(Modifier.width(14.dp))
                CardText(vm, e, shuffling, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CardArt(vm: MainViewModel, e: Entry?, shuffling: Boolean, modifier: Modifier) {
    Box(modifier) {
        if (e == null) return@Box
        if (shuffling) {
            TypeCard(e.game.title, e.game.system, vm.systemName(e.game.system), Modifier.fillMaxSize(), small = true)
        } else {
            AnimatedContent(
                targetState = e,
                transitionSpec = { (fadeIn(tween(240)) + scaleIn(tween(240), initialScale = 0.92f)) togetherWith fadeOut(tween(100)) },
                contentKey = { it.game.id },
                label = "card",
            ) { entry -> GameArt(entry.game, vm.systemName(entry.game.system), Modifier.fillMaxSize(), small = true) }
        }
    }
}

@Composable
private fun CardText(vm: MainViewModel, e: Entry?, shuffling: Boolean, modifier: Modifier) {
    Column(modifier) {
        val sys = e?.game?.system.orEmpty()
        Text(
            vm.systemName(sys).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = if (shuffling) J.Faint else systemColor(sys),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            e?.game?.title.orEmpty(),
            style = MaterialTheme.typography.titleSmall,
            color = if (shuffling) J.Muted else J.Text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.height(40.dp),
        )
        if (!shuffling && e != null) {
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (e.played) Pill("Played", J.Muted) else Pill("Unplayed", J.Violet, filled = true)
                if (!e.launchable) Pill("No emulator", J.Red)
            }
        } else {
            Spacer(Modifier.height(4.dp))
            Box(Modifier.height(22.dp))
        }
    }
}
