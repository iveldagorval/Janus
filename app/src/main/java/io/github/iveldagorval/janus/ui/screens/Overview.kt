package io.github.iveldagorval.janus.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.iveldagorval.janus.MainViewModel
import io.github.iveldagorval.janus.SystemSummary
import io.github.iveldagorval.janus.ui.components.FocusBox
import io.github.iveldagorval.janus.ui.components.JDialog
import io.github.iveldagorval.janus.ui.components.Pill
import io.github.iveldagorval.janus.ui.theme.J
import io.github.iveldagorval.janus.ui.theme.systemColor

/** One-line summary of what a scan found, e.g. "412 games · 38 systems · 57 played · 2 systems need an emulator". */
fun overviewLine(items: List<SystemSummary>): String {
    val games = items.sumOf { it.games }
    val played = items.sumOf { it.played }
    val missing = items.count { it.emulator == null }
    return buildString {
        append("%,d games · ${items.size} ${if (items.size == 1) "system" else "systems"} · %,d played".format(games, played))
        if (missing > 0) append(" · $missing ${if (missing == 1) "system needs" else "systems need"} an emulator")
    }
}

/** Per-system list: game counts, played counts and which emulator Janus will launch. */
@Composable
fun OverviewList(items: List<SystemSummary>, modifier: Modifier = Modifier) {
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(items, key = { it.id }) { s ->
            FocusBox(
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = J.Surface2,
                borderColor = J.Surface2,
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(systemColor(s.id), CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.name, style = MaterialTheme.typography.titleSmall, color = J.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "%,d ${if (s.games == 1) "game" else "games"} · %,d played · %,d in pool".format(s.games, s.played, s.inPool),
                            style = MaterialTheme.typography.bodySmall,
                            color = J.Muted,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    if (s.emulator != null) Pill(s.emulator, J.Green) else Pill("No emulator", J.Red)
                }
            }
        }
    }
}

@Composable
fun OverviewDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val items by vm.overview.collectAsState()
    JDialog(onDismiss, maxWidth = 640.dp) {
        Text("Your library", style = MaterialTheme.typography.titleLarge, color = J.Text)
        Spacer(Modifier.height(4.dp))
        Text(
            if (items.isEmpty()) "Nothing found yet. Check your ROM folder in Settings and rescan." else overviewLine(items),
            style = MaterialTheme.typography.bodyMedium,
            color = J.Muted,
        )
        Spacer(Modifier.height(14.dp))
        OverviewList(items, Modifier.fillMaxWidth())
    }
}
