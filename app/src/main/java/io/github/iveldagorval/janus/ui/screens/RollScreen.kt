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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.iveldagorval.janus.Entry
import io.github.iveldagorval.janus.MainViewModel
import io.github.iveldagorval.janus.Pad
import io.github.iveldagorval.janus.ui.components.BtnStyle
import io.github.iveldagorval.janus.ui.components.FocusBox
import io.github.iveldagorval.janus.ui.components.GameArt
import io.github.iveldagorval.janus.ui.components.JButton
import io.github.iveldagorval.janus.ui.components.JDialog
import io.github.iveldagorval.janus.ui.components.EmptyState
import io.github.iveldagorval.janus.ui.components.Pill
import io.github.iveldagorval.janus.ui.components.ToggleRow
import io.github.iveldagorval.janus.ui.components.TypeCard
import io.github.iveldagorval.janus.ui.theme.J
import io.github.iveldagorval.janus.ui.theme.systemColor
import kotlinx.coroutines.android.awaitFrame
import java.io.File

@Composable
fun RollScreen(vm: MainViewModel, openLibrary: () -> Unit) {
    if (vm.settings.collectAsState().value.roguelike) {
        RunScreen(vm, openLibrary)
        return
    }
    ClassicRoll(vm, openLibrary)
}

@Composable
private fun ClassicRoll(vm: MainViewModel, openLibrary: () -> Unit) {
    val roll by vm.roll.collectAsState()
    val byId by vm.byId.collectAsState()
    val stats by vm.stats.collectAsState()
    val settings by vm.settings.collectAsState()
    val ctx = LocalContext.current
    val entry = roll.currentId?.let { byId[it] }
    val playFocus = remember { FocusRequester() }
    var showFilter by remember { mutableStateOf(false) }
    var showDetail by remember { mutableStateOf(false) }

    LaunchedEffect(stats.loaded, stats.pool) {
        if (stats.loaded && stats.pool > 0 && vm.roll.value.currentId == null && !vm.roll.value.rolling) vm.roll()
    }
    LaunchedEffect(Unit) {
        Pad.events.collect {
            when (it) {
                KeyEvent.KEYCODE_BUTTON_Y -> vm.reroll()
                KeyEvent.KEYCODE_BUTTON_X -> vm.playCurrent(ctx)
            }
        }
    }
    LaunchedEffect(roll.currentId, roll.rolling) {
        if (!roll.rolling && roll.currentId != null) {
            awaitFrame()
            runCatching { playFocus.requestFocus() }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight

        val backdrop = entry?.game?.backdrop ?: entry?.game?.cover
        if (!roll.rolling && backdrop != null) {
            AsyncImage(
                model = File(backdrop),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(24.dp).alpha(0.35f),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.5f to Color.Black.copy(alpha = 0.8f), 1f to Color.Black),
            ),
        )

        if (stats.loaded && stats.pool == 0 && !roll.rolling) {
            EmptyState(
                title = if (stats.total == 0) "No games found yet" else "Your pool is empty",
                body = when {
                    stats.total == 0 -> "Check your ROM folder in Settings, then rescan."
                    settings.rollSystems.isNotEmpty() -> "Nothing left in the systems you filtered to. Widen the filter or bring games back from the Library."
                    else -> "Every game is played, excluded or snoozed. Bring some back from the Library."
                },
            ) {
                if (settings.rollSystems.isNotEmpty()) {
                    JButton("Clear filter", { vm.updateSettings { it.copy(rollSystems = emptySet()) } }, style = BtnStyle.Primary)
                }
                JButton("Open Library", openLibrary)
            }
            return@BoxWithConstraints
        }

        val pad = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 12.dp)
        if (wide) {
            Row(pad, verticalAlignment = Alignment.CenterVertically) {
                ArtPane(vm, entry, roll.rolling, roll.tickerTitle, roll.tickerSystem, Modifier.fillMaxHeight(0.96f).aspectRatio(0.75f))
                Spacer(Modifier.width(32.dp))
                InfoPane(vm, entry, Modifier.weight(1f), playFocus, { showFilter = true }, { showDetail = true })
            }
        } else {
            Column(pad, horizontalAlignment = Alignment.CenterHorizontally) {
                ArtPane(vm, entry, roll.rolling, roll.tickerTitle, roll.tickerSystem, Modifier.fillMaxWidth(0.62f).aspectRatio(0.75f))
                Spacer(Modifier.height(20.dp))
                InfoPane(vm, entry, Modifier.fillMaxWidth(), playFocus, { showFilter = true }, { showDetail = true })
            }
        }
    }

    if (showFilter) SystemFilterDialog(vm) { showFilter = false }
    if (showDetail && entry != null) GameDetailDialog(vm, entry.game.id) { showDetail = false }
}

@Composable
private fun ArtPane(vm: MainViewModel, entry: Entry?, rolling: Boolean, tickerTitle: String, tickerSystem: String, modifier: Modifier) {
    Box(modifier) {
        if (rolling) {
            TypeCard(tickerTitle, tickerSystem, vm.systemName(tickerSystem), Modifier.fillMaxSize())
        } else {
            AnimatedContent(
                targetState = entry,
                transitionSpec = { (fadeIn(tween(260)) + scaleIn(tween(260), initialScale = 0.92f)) togetherWith fadeOut(tween(120)) },
                contentKey = { it?.game?.id },
                label = "art",
            ) { e ->
                if (e != null) GameArt(e.game, vm.systemName(e.game.system), Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun InfoPane(
    vm: MainViewModel,
    entry: Entry?,
    modifier: Modifier,
    playFocus: FocusRequester,
    openFilter: () -> Unit,
    openDetail: () -> Unit,
) {
    val roll by vm.roll.collectAsState()
    val settings by vm.settings.collectAsState()
    val ctx = LocalContext.current
    val rolling = roll.rolling

    Column(modifier, verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val sys = if (rolling) roll.tickerSystem else entry?.game?.system.orEmpty()
            Text(
                vm.systemName(sys).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = if (rolling) J.Faint else systemColor(sys),
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            FocusBox(onClick = openFilter, shape = MaterialTheme.shapes.small, color = Color.Transparent, borderColor = J.Outline) {
                Text(
                    systemsLabel(settings.rollSystems.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = J.Muted,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (rolling) roll.tickerTitle else entry?.game?.title.orEmpty(),
            style = MaterialTheme.typography.displaySmall,
            color = if (rolling) J.Muted else J.Text,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (!rolling && entry != null) {
            if (entry.game.tags.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(entry.game.tags.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = J.Faint, maxLines = 1)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (entry.played) Pill("Played", J.Muted) else Pill("Unplayed", J.Violet, filled = true)
                if (entry.game.hasSave) Pill("Save found", J.Muted)
                if (!entry.launchable) Pill("No emulator", J.Red)
            }
            Spacer(Modifier.height(10.dp))
            Text(roll.reason, style = MaterialTheme.typography.bodySmall, color = J.Muted, maxLines = 2)
            vm.emulatorLabel(entry)?.let {
                Text("Opens with $it", style = MaterialTheme.typography.bodySmall, color = J.Faint, maxLines = 1)
            }
        } else {
            Spacer(Modifier.height(12.dp))
            Text("Shuffling your library…", style = MaterialTheme.typography.bodySmall, color = J.Faint)
            Spacer(Modifier.height(24.dp))
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            JButton("Play", { vm.playCurrent(ctx) }, icon = Icons.Filled.PlayArrow, hint = "X", style = BtnStyle.Primary, focusRequester = playFocus, enabled = !rolling && entry != null)
            JButton("Reroll", { vm.reroll() }, icon = Icons.Filled.Refresh, hint = "Y", enabled = !rolling)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            JButton("Not tonight", { vm.snoozeCurrent() }, style = BtnStyle.Ghost, compact = true, enabled = !rolling && entry != null)
            JButton("Never", { vm.neverCurrent() }, icon = Icons.Filled.Close, style = BtnStyle.Ghost, compact = true, enabled = !rolling && entry != null)
            JButton("Details", openDetail, icon = Icons.Filled.Info, style = BtnStyle.Ghost, compact = true, enabled = !rolling && entry != null)
        }
    }
}

internal fun systemsLabel(n: Int) = when (n) {
    0 -> "All systems ▾"
    1 -> "1 system ▾"
    else -> "$n systems ▾"
}

@Composable
internal fun SystemFilterDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val lib by vm.library.collectAsState()
    val settings by vm.settings.collectAsState()
    val stats by vm.stats.collectAsState()
    JDialog(onDismiss) {
        Text("Roll from", style = MaterialTheme.typography.headlineSmall, color = J.Text)
        Text("Pick the systems you're in the mood for. Rolls stay balanced across them.", style = MaterialTheme.typography.bodySmall, color = J.Muted)
        Spacer(Modifier.height(12.dp))
        val all = remember { FocusRequester() }
        LaunchedEffect(Unit) { awaitFrame(); runCatching { all.requestFocus() } }
        LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                ToggleRow("All systems", settings.rollSystems.isEmpty(), { vm.updateSettings { it.copy(rollSystems = emptySet()) } }, focusRequester = all)
            }
            items(lib.systems.filter { it.id !in settings.excludedSystems }, key = { it.id }) { s ->
                val selected = s.id in settings.rollSystems
                ToggleRow(
                    s.name,
                    selected,
                    { on -> vm.updateSettings { st -> st.copy(rollSystems = if (on) st.rollSystems + s.id else st.rollSystems - s.id) } },
                    subtitle = "${stats.poolBySystem[s.id] ?: 0} in pool · ${s.count} total",
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        JButton("Done", {
            onDismiss()
            if (settings.roguelike) vm.ensureDraw() else vm.roll()
        }, style = BtnStyle.Primary)
    }
}
