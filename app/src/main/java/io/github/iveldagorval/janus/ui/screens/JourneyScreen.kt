package io.github.iveldagorval.janus.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.iveldagorval.janus.MainViewModel
import io.github.iveldagorval.janus.data.JourneyEvent
import io.github.iveldagorval.janus.data.JourneyStatus
import io.github.iveldagorval.janus.data.Outcome
import io.github.iveldagorval.janus.journey.JourneyStats
import io.github.iveldagorval.janus.journey.Milestone
import io.github.iveldagorval.janus.ui.components.FocusBox
import io.github.iveldagorval.janus.ui.components.SectionLabel
import io.github.iveldagorval.janus.ui.theme.J
import io.github.iveldagorval.janus.ui.theme.systemColor

/** One line of the merged timeline: rolls and plays from History, plus Journey events. */
private data class TimelineItem(val at: Long, val gameId: String?, val system: String?, val text: String, val color: Color)

@Composable
fun JourneyScreen(vm: MainViewModel) {
    val stats by vm.journeyStats.collectAsState()
    val milestones by vm.milestones.collectAsState()
    val user by vm.user.collectAsState()
    var detailId by remember { mutableStateOf<String?>(null) }

    val timeline = remember(user.history, user.events) {
        val rolls = user.history.filter { it.outcome != Outcome.OFFERED }.map { r ->
            val (verb, color) = when (r.outcome) {
                Outcome.PLAYED -> "Played" to J.Green
                Outcome.REROLLED -> "Passed on" to J.Faint
                Outcome.SNOOZED -> "Not tonight:" to J.Muted
                Outcome.NEVER -> "Never offer:" to J.Red
                Outcome.OFFERED -> "Offered" to J.Gold
            }
            TimelineItem(r.at, r.gameId, r.system, "$verb ${r.title}", color)
        }
        val journey = user.events.map { ev ->
            when (ev.kind) {
                JourneyEvent.Kind.STATUS -> {
                    val s = ev.status ?: JourneyStatus.TRIED
                    TimelineItem(ev.at, ev.gameId, ev.system, "${s.label} · ${ev.title}", statusColor(s))
                }
                JourneyEvent.Kind.RATED -> TimelineItem(ev.at, ev.gameId, ev.system, "${"★".repeat(ev.rating)} · ${ev.title}", J.Gold)
                JourneyEvent.Kind.MILESTONE -> TimelineItem(ev.at, null, null, "Milestone · ${ev.milestone}", J.Violet)
            }
        }
        (rolls + journey).sortedByDescending { it.at }.take(300)
    }
    val earned = milestones.filter { it.earned }.sortedByDescending { user.milestones[it.id] ?: 0L }
    val next = milestones.filter { !it.earned }.sortedByDescending { it.fraction }.take(4)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        val pad = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.weight(1.1f).fillMaxHeight(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    overview(stats)
                    milestoneSection(earned, next, milestones.size, user.milestones)
                    systemSection(stats)
                }
                LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    timelineSection(vm, timeline) { detailId = it }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = pad, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                overview(stats)
                milestoneSection(earned, next, milestones.size, user.milestones)
                systemSection(stats)
                timelineSection(vm, timeline) { detailId = it }
            }
        }
    }

    detailId?.let { GameDetailDialog(vm, it) { detailId = null } }
}

private fun LazyListScope.overview(stats: JourneyStats) {
    item(key = "overview") {
        FocusBox(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = J.Surface, borderColor = J.Surface2) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "${(stats.fraction * 100).toInt()}%",
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                        color = J.Gold,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "explored · %,d of %,d games".format(stats.explored, stats.total),
                        style = MaterialTheme.typography.bodyMedium,
                        color = J.Muted,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { stats.fraction },
                    color = J.Gold,
                    trackColor = J.Surface3,
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    JourneyStatus.entries.forEach { s ->
                        Column(
                            Modifier.weight(1f).background(J.Surface2, RoundedCornerShape(10.dp)).padding(horizontal = 6.dp, vertical = 8.dp),
                        ) {
                            Text("%,d".format(stats.byStatus[s] ?: 0), style = MaterialTheme.typography.titleMedium, color = statusColor(s))
                            Text(s.label, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, letterSpacing = 0.sp), color = J.Faint, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.milestoneSection(earned: List<Milestone>, next: List<Milestone>, total: Int, earnedAt: Map<String, Long>) {
    item(key = "ms-label") { SectionLabel("Milestones · ${earned.size} of $total") }
    items(next, key = { "next-${it.id}" }) { m ->
        FocusBox(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = J.Surface, borderColor = J.Surface2) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.title, style = MaterialTheme.typography.titleSmall, color = J.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${m.current.coerceAtMost(m.target)} / ${m.target}", style = MaterialTheme.typography.bodySmall, color = J.Muted)
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { m.fraction }, color = J.Violet, trackColor = J.Surface3, modifier = Modifier.fillMaxWidth().height(4.dp))
            }
        }
    }
    items(earned, key = { "earned-${it.id}" }) { m ->
        FocusBox(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = J.Surface, borderColor = J.Surface2) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("✦", color = J.Gold, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.width(10.dp))
                Text(m.title, style = MaterialTheme.typography.titleSmall, color = J.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                earnedAt[m.id]?.let { Text(relTime(it), style = MaterialTheme.typography.bodySmall, color = J.Faint) }
            }
        }
    }
}

private fun LazyListScope.systemSection(stats: JourneyStats) {
    item(key = "sys-label") { SectionLabel("Systems") }
    items(stats.systems, key = { "sys-${it.id}" }) { s ->
        FocusBox(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = J.Surface, borderColor = J.Surface2) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(systemColor(s.id), CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Text(s.name, style = MaterialTheme.typography.titleSmall, color = J.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${(s.fraction * 100).toInt()}% · ${s.explored}/${s.total}" + if (s.beaten > 0) " · ${s.beaten} beaten" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = J.Muted,
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { s.fraction }, color = systemColor(s.id), trackColor = J.Surface3, modifier = Modifier.fillMaxWidth().height(4.dp))
            }
        }
    }
}

private fun LazyListScope.timelineSection(vm: MainViewModel, items: List<TimelineItem>, open: (String) -> Unit) {
    item(key = "tl-label") { SectionLabel("Timeline") }
    if (items.isEmpty()) {
        item(key = "tl-empty") {
            Text("Play, rate and finish games and they'll show up here.", style = MaterialTheme.typography.bodySmall, color = J.Muted)
        }
    }
    items(items.size, key = { "tl-$it-${items[it].at}" }) { i ->
        val t = items[i]
        FocusBox(
            onClick = { t.gameId?.let(open) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = J.Surface,
            borderColor = J.Surface2,
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(t.color, CircleShape))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.text, style = MaterialTheme.typography.bodyMedium, color = J.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    t.system?.let { Text(vm.systemName(it), style = MaterialTheme.typography.bodySmall, color = systemColor(it), maxLines = 1) }
                }
                Spacer(Modifier.width(10.dp))
                Text(relTime(t.at), style = MaterialTheme.typography.bodySmall, color = J.Faint)
            }
        }
    }
}

private fun relTime(at: Long): String {
    val now = System.currentTimeMillis()
    return if (now - at < 60_000) "Just now" else DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString()
}
