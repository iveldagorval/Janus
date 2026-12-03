package io.github.iveldagorval.janus.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.iveldagorval.janus.MainViewModel
import io.github.iveldagorval.janus.data.Outcome
import io.github.iveldagorval.janus.ui.components.EmptyState
import io.github.iveldagorval.janus.ui.components.FocusBox
import io.github.iveldagorval.janus.ui.components.Pill
import io.github.iveldagorval.janus.ui.theme.J
import io.github.iveldagorval.janus.ui.theme.systemColor

@Composable
fun HistoryScreen(vm: MainViewModel) {
    val user by vm.user.collectAsState()
    val byId by vm.byId.collectAsState()
    var detailId by remember { mutableStateOf<String?>(null) }

    if (user.history.isEmpty()) {
        EmptyState("No rolls yet", "Everything Janus offers you, and what you did with it, shows up here.")
        return
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
    ) {
        itemsIndexed(user.history, key = { i, r -> "${r.at}-$i" }) { _, r ->
            FocusBox(
                onClick = { if (r.gameId in byId) detailId = r.gameId },
                modifier = Modifier.fillMaxWidth().widthIn(max = 900.dp),
                shape = RoundedCornerShape(10.dp),
                color = J.Surface,
                borderColor = J.Surface2,
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.title, style = MaterialTheme.typography.titleSmall, color = J.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(vm.systemName(r.system), style = MaterialTheme.typography.bodySmall, color = systemColor(r.system), maxLines = 1)
                    }
                    Spacer(Modifier.width(12.dp))
                    when (r.outcome) {
                        Outcome.PLAYED -> Pill("Played", J.Green, filled = true)
                        Outcome.OFFERED -> Pill("Offered", J.Gold)
                        Outcome.REROLLED -> Pill("Rerolled", J.Faint)
                        Outcome.SNOOZED -> Pill("Not tonight", J.Muted)
                        Outcome.NEVER -> Pill("Never", J.Red)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (System.currentTimeMillis() - r.at < 60_000) "Just now"
                        else DateUtils.getRelativeTimeSpanString(r.at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = J.Faint,
                        modifier = Modifier.widthIn(min = 80.dp),
                    )
                }
            }
        }
    }

    detailId?.let { GameDetailDialog(vm, it) { detailId = null } }
}
