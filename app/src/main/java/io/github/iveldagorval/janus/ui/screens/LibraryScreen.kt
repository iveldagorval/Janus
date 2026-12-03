package io.github.iveldagorval.janus.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.iveldagorval.janus.Entry
import io.github.iveldagorval.janus.MainViewModel
import io.github.iveldagorval.janus.ui.components.EmptyState
import io.github.iveldagorval.janus.ui.components.FocusBox
import io.github.iveldagorval.janus.ui.components.GameArt
import io.github.iveldagorval.janus.ui.components.Pill
import io.github.iveldagorval.janus.ui.components.ToggleRow
import io.github.iveldagorval.janus.ui.theme.J
import io.github.iveldagorval.janus.ui.theme.systemColor

private enum class Filter(val label: String) {
    All("All"), InPool("In pool"), Unplayed("Unplayed"), Played("Played"), Out("Not in pool")
}

@Composable
fun LibraryScreen(vm: MainViewModel) {
    val entries by vm.entries.collectAsState()
    val lib by vm.library.collectAsState()
    val settings by vm.settings.collectAsState()
    var system by rememberSaveable { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf(Filter.All) }
    var detailId by remember { mutableStateOf<String?>(null) }

    if (lib.games.isEmpty()) {
        EmptyState("No games yet", "Point Janus at your ROM folder in Settings and run a scan.")
        return
    }

    val bySystem = remember(entries) { entries.groupBy { it.game.system } }
    val shown = remember(entries, system, filter) {
        entries.filter { e ->
            (system == null || e.game.system == system) && when (filter) {
                Filter.All -> true
                Filter.InPool -> e.included
                Filter.Unplayed -> !e.played
                Filter.Played -> e.played
                Filter.Out -> !e.included
            }
        }.let { list -> if (system == null) list.sortedBy { it.game.title.lowercase() } else list }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 600.dp
        val content: @Composable (Modifier) -> Unit = { mod ->
            Column(mod) {
                system?.let { id ->
                    val name = vm.systemName(id)
                    val emulator = vm.plans.collectAsState().value[id]?.label
                    ToggleRow(
                        title = "Include $name in rolls",
                        subtitle = emulator?.let { "Opens with $it" } ?: "No installed emulator found · see Settings › Emulators",
                        checked = id !in settings.excludedSystems,
                        onChange = { vm.setSystemExcluded(id, !it) },
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 6.dp, horizontal = 2.dp)) {
                    items(Filter.entries) { f ->
                        Chip(f.label, f == filter) { filter = f }
                    }
                }
                Text(
                    "${"%,d".format(shown.size)} games",
                    style = MaterialTheme.typography.bodySmall,
                    color = J.Faint,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                if (shown.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Nothing matches this filter.", color = J.Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    val listState = androidx.compose.runtime.key(system, filter) { androidx.compose.foundation.lazy.rememberLazyListState() }
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(vertical = 4.dp, horizontal = 4.dp),
                    ) {
                        items(shown, key = { it.game.id }) { e ->
                            GameRow(vm, e, showSystem = system == null, compact = narrow) { detailId = e.game.id }
                        }
                    }
                }
            }
        }

        if (narrow) {
            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 6.dp, horizontal = 2.dp)) {
                    item { Chip("All systems", system == null) { system = null } }
                    items(lib.systems, key = { it.id }) { s -> Chip(s.name, system == s.id) { system = s.id } }
                }
                content(Modifier.weight(1f).fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, bottom = 4.dp)) {
                LazyColumn(
                    Modifier.width(210.dp).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(vertical = 6.dp, horizontal = 4.dp),
                ) {
                    item {
                        SystemRow("All systems", null, entries.size, entries.count { !it.played }, system == null) { system = null }
                    }
                    items(lib.systems, key = { it.id }) { s ->
                        val list = bySystem[s.id].orEmpty()
                        SystemRow(s.name, s.id, list.size, list.count { !it.played }, system == s.id, dimmed = s.id in settings.excludedSystems) {
                            system = s.id
                        }
                    }
                }
                Spacer(Modifier.width(16.dp))
                content(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }

    detailId?.let { GameDetailDialog(vm, it) { detailId = null } }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FocusBox(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) J.Surface3 else Color.Transparent,
        borderColor = if (selected) J.Gold.copy(alpha = 0.6f) else J.Outline,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) J.Text else J.Muted,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SystemRow(name: String, id: String?, total: Int, unplayed: Int, selected: Boolean, dimmed: Boolean = false, onClick: () -> Unit) {
    FocusBox(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) J.Surface3 else Color.Transparent,
        borderColor = if (selected) J.Outline else Color.Transparent,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.width(3.dp).height(18.dp).clip(RoundedCornerShape(2.dp)).let {
                    if (id == null) it.background(J.Brand) else it.background(systemColor(id))
                },
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (dimmed) J.Faint else if (selected) J.Text else J.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text("$unplayed unplayed · $total", style = MaterialTheme.typography.bodySmall, color = J.Faint, maxLines = 1)
            }
        }
    }
}

@Composable
private fun GameRow(vm: MainViewModel, e: Entry, showSystem: Boolean, compact: Boolean, onClick: () -> Unit) {
    FocusBox(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), color = J.Surface, borderColor = J.Surface2) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            GameArt(e.game, vm.systemName(e.game.system), Modifier.height(38.dp).aspectRatio(0.75f), small = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.game.title, style = MaterialTheme.typography.titleSmall, color = if (e.included) J.Text else J.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = buildList {
                    if (showSystem) add(vm.systemName(e.game.system))
                    addAll(e.game.tags.take(2))
                }.joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = J.Faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (e.game.hasSave && !compact) Pill("Save", J.Faint)
                when {
                    e.state.never -> Pill("Never", J.Red)
                    else -> StatusPill(e, vm.settings.collectAsState().value.journey)
                }
                if (!compact) RaPill(e)
                if (e.included && !compact) Pill("In pool", J.Gold)
            }
        }
    }
}
