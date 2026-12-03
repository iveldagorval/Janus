package io.github.iveldagorval.janus.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.iveldagorval.janus.Entry
import io.github.iveldagorval.janus.MainViewModel
import io.github.iveldagorval.janus.data.JourneyStatus
import io.github.iveldagorval.janus.data.NATIVE_SYSTEM
import io.github.iveldagorval.janus.ui.components.BtnStyle
import io.github.iveldagorval.janus.ui.components.FocusBox
import io.github.iveldagorval.janus.ui.components.Pill
import io.github.iveldagorval.janus.ui.components.GameArt
import io.github.iveldagorval.janus.ui.components.JButton
import io.github.iveldagorval.janus.ui.components.JDialog
import io.github.iveldagorval.janus.ui.components.SectionLabel
import io.github.iveldagorval.janus.ui.components.ToggleRow
import io.github.iveldagorval.janus.ui.theme.J
import io.github.iveldagorval.janus.ui.theme.systemColor
import kotlinx.coroutines.android.awaitFrame

fun playedSignals(e: Entry): List<String> = buildList {
    if (e.game.hasSave) add("Save file found")
    if (e.game.esdePlayCount > 0) add("Played ${e.game.esdePlayCount}× in ES-DE")
    else if (e.game.esdeLastPlayed != null) add("Played in ES-DE")
    if (e.state.launches > 0) add("Launched ${e.state.launches}× from Janus")
}

@Composable
private fun JourneyControls(vm: MainViewModel, e: Entry, first: FocusRequester) {
    val id = e.game.id
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            JourneyStatus.entries.forEachIndexed { i, s ->
                val selected = e.status == s
                FocusBox(
                    onClick = { vm.setStatus(id, s) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) statusColor(s).copy(alpha = 0.22f) else J.Surface2,
                    borderColor = if (selected) statusColor(s) else J.Outline,
                    focusRequester = if (i == 0) first else null,
                ) {
                    Text(
                        s.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) statusColor(s) else J.Muted,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
        Text(
            if (e.state.status == null) "Automatic from play history. Pick a status to set it yourself."
            else "Set by you · select ${e.status.label} again to go back to automatic",
            style = MaterialTheme.typography.bodySmall,
            color = J.Faint,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Rating", style = MaterialTheme.typography.titleSmall, color = J.Text, modifier = Modifier.width(72.dp))
            for (n in 1..5) {
                FocusBox(
                    onClick = { vm.setRating(id, n) },
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Transparent,
                    borderColor = Color.Transparent,
                ) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = "$n stars",
                        tint = if (n <= e.state.rating) J.Gold else J.Surface3,
                        modifier = Modifier.padding(4.dp).size(26.dp),
                    )
                }
            }
            if (e.state.rating > 0) {
                Spacer(Modifier.width(8.dp))
                Text("Select the same star again to clear", style = MaterialTheme.typography.bodySmall, color = J.Faint)
            }
        }
        var note by remember(id) { mutableStateOf(e.state.note) }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(500); vm.setNote(id, note) },
            placeholder = { Text("Add a note, like where you left off", color = J.Faint) },
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = J.Text),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = J.Gold,
                unfocusedBorderColor = J.Outline,
                cursorColor = J.Gold,
                focusedContainerColor = J.Surface2,
                unfocusedContainerColor = J.Surface2,
            ),
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

fun statusColor(s: JourneyStatus): Color = when (s) {
    JourneyStatus.UNPLAYED -> J.Violet
    JourneyStatus.TRIED -> J.Muted
    JourneyStatus.PLAYING -> J.Gold
    JourneyStatus.BEATEN -> J.Green
    JourneyStatus.DROPPED -> J.Red
}

/** Status pill used across screens: Journey status when the mode is on, Played/Unplayed otherwise. */
@Composable
fun StatusPill(e: Entry, journey: Boolean) {
    when {
        journey -> Pill(e.status.label, statusColor(e.status), filled = e.status == JourneyStatus.UNPLAYED || e.status == JourneyStatus.BEATEN)
        e.played -> Pill("Played", J.Muted)
        else -> Pill("Unplayed", J.Violet, filled = true)
    }
}

fun statusLabel(e: Entry): String = when {
    e.state.never -> "Never offer"
    e.state.manualPlayed == true -> "Played"
    e.state.manualPlayed == false -> "Unplayed"
    e.played -> "Played"
    else -> "Unplayed"
}

@Composable
fun GameDetailDialog(vm: MainViewModel, id: String, onDismiss: () -> Unit) {
    val byId by vm.byId.collectAsState()
    val e = byId[id] ?: return
    val ctx = LocalContext.current
    val systemName = vm.systemName(e.game.system)
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { awaitFrame(); runCatching { first.requestFocus() } }

    JDialog(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.Top) {
                GameArt(e.game, systemName, Modifier.width(96.dp).aspectRatio(0.75f), small = e.game.cover == null)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(systemName.uppercase(), style = MaterialTheme.typography.labelMedium, color = systemColor(e.game.system))
                    Spacer(Modifier.height(4.dp))
                    Text(e.game.title, style = MaterialTheme.typography.headlineSmall, color = J.Text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (e.game.tags.isNotEmpty()) {
                        Text(e.game.tags.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = J.Faint, maxLines = 1)
                    }
                    Spacer(Modifier.height(6.dp))
                    val emu = vm.emulatorLabel(e)
                    Text(
                        if (emu != null) "Opens with $emu" else "No installed emulator for this system",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (emu != null) J.Muted else J.Red,
                    )
                    if (e.game.variants.size > 1) {
                        Text("${e.game.variants.size} versions merged", style = MaterialTheme.typography.bodySmall, color = J.Faint)
                    }
                }
            }

            val journey = vm.settings.collectAsState().value.journey
            SectionLabel(if (journey) "Journey" else "Played")
            val signals = playedSignals(e)
            Text(
                if (signals.isEmpty()) "No saves or play history found." else signals.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = J.Muted,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            if (journey) JourneyControls(vm, e, first) else ToggleRow(
                title = "Played",
                subtitle = when (e.state.manualPlayed) {
                    null -> "Automatic"
                    else -> "Set by you · automatic would say ${if (e.autoPlayed) "played" else "unplayed"}"
                },
                checked = e.played,
                onChange = { v -> vm.setManualPlayed(id, if (v == e.autoPlayed) null else v) },
                focusRequester = first,
            )

            RaDetailSection(vm, e)

            SectionLabel("Rolls")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ToggleRow(
                    title = "Include in rolls",
                    subtitle = when {
                        e.state.never -> "Turned off by “Never offer” below"
                        e.game.system in vm.settings.value.excludedSystems -> "${systemName} is excluded from rolls"
                        e.state.includeOverride == null ->
                            if (e.included) "Automatic · every game is in unless you leave it out"
                            else "Automatic · played games are left out (Settings › Leave out played games)"
                        else -> "Set by you"
                    },
                    checked = e.included,
                    onChange = { v -> vm.setInclude(id, if (v == vm.autoIncluded(e.played)) null else v) },
                )
                ToggleRow(
                    title = "Never offer",
                    subtitle = "Keep this game out of rolls for good",
                    checked = e.state.never,
                    onChange = { vm.setNever(id, it) },
                )
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                JButton("Play now", { vm.play(ctx, id); onDismiss() }, icon = Icons.Filled.PlayArrow, style = BtnStyle.Primary, enabled = e.launchable || e.game.system == NATIVE_SYSTEM)
                JButton("Close", onDismiss)
            }
        }
    }
}
