package io.github.iveldagorval.janus.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.iveldagorval.janus.AppChoice
import io.github.iveldagorval.janus.MainViewModel
import io.github.iveldagorval.janus.ui.components.AppIcon
import io.github.iveldagorval.janus.ui.components.BtnStyle
import io.github.iveldagorval.janus.ui.components.JButton
import io.github.iveldagorval.janus.ui.components.JDialog
import io.github.iveldagorval.janus.ui.components.RowItem
import io.github.iveldagorval.janus.ui.components.SectionLabel
import io.github.iveldagorval.janus.ui.components.ToggleRow
import io.github.iveldagorval.janus.ui.theme.J
import kotlinx.coroutines.android.awaitFrame
import java.io.File

/** Controller-friendly folder browser (Janus has All files access, so no system picker is needed). */
@Composable
fun FolderPickerDialog(vm: MainViewModel, title: String, start: File? = null, onPick: (File) -> Unit, onDismiss: () -> Unit) {
    var dir by remember { mutableStateOf(start?.takeIf { it.isDirectory }) }
    val volumes = remember { vm.volumes() }
    val children = remember(dir) {
        dir?.listFiles()?.filter { it.isDirectory && !it.name.startsWith('.') }?.sortedBy { it.name.lowercase() }
            ?: volumes
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(dir) { awaitFrame(); runCatching { first.requestFocus() } }

    JDialog(onDismiss) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = J.Text)
        Text(dir?.path ?: "Choose a drive", style = MaterialTheme.typography.bodySmall, color = J.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (dir != null) {
                item {
                    RowItem("Up one level", {
                        val parent = dir?.parentFile
                        dir = if (dir in volumes || parent == null || !parent.canRead()) null else parent
                    }, focusRequester = first) { Icon(Icons.Filled.ArrowBack, null, tint = J.Muted) }
                }
            }
            items(children, key = { it.path }) { f ->
                val label = if (dir == null) volumeLabel(f) else f.name
                RowItem(label, { dir = f }, focusRequester = if (dir == null && f == children.firstOrNull()) first else null) {
                    Icon(Icons.Filled.KeyboardArrowRight, null, tint = J.Faint)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            JButton("Use this folder", { dir?.let(onPick) }, icon = Icons.Filled.Check, style = BtnStyle.Primary, enabled = dir != null)
            JButton("Cancel", onDismiss)
        }
    }
}

private fun volumeLabel(f: File) = if (f.path.startsWith("/storage/emulated")) "Internal storage" else "SD card · ${f.name}"

/** Lets the user choose which installed apps count as games (e.g. native ports packaged as APKs). */
@Composable
fun NativeGamesPicker(vm: MainViewModel, selected: Set<String>?, onDone: (Set<String>) -> Unit, modifier: Modifier = Modifier, doneLabel: String = "Save") {
    val apps by produceState<List<AppChoice>?>(null) { value = vm.loadApps() }
    var picked by remember { mutableStateOf<Set<String>?>(selected) }
    LaunchedEffect(apps) {
        if (picked == null && apps != null) picked = apps!!.filter { it.isGame }.map { it.pkg }.toSet()
    }
    Column(modifier) {
        val list = apps
        if (list == null) {
            CircularProgressIndicator(color = J.Gold)
            return@Column
        }
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) { awaitFrame(); runCatching { first.requestFocus() } }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            JButton(doneLabel, { onDone(picked.orEmpty()) }, icon = Icons.Filled.Check, style = BtnStyle.Primary, focusRequester = first)
            Text(
                "${picked.orEmpty().size} selected",
                style = MaterialTheme.typography.bodySmall,
                color = J.Muted,
                modifier = Modifier.align(androidx.compose.ui.Alignment.CenterVertically),
            )
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val games = list.filter { it.isGame }
            val others = list.filter { !it.isGame }
            if (games.isNotEmpty()) item { SectionLabel("Detected games") }
            items(games, key = { it.pkg }) { a -> AppToggle(a, picked.orEmpty()) { picked = it } }
            if (others.isNotEmpty()) item { SectionLabel("Other apps · tick any that are games") }
            items(others, key = { it.pkg }) { a -> AppToggle(a, picked.orEmpty()) { picked = it } }
        }
    }
}

@Composable
private fun AppToggle(a: AppChoice, picked: Set<String>, onChange: (Set<String>) -> Unit) {
    ToggleRow(
        title = a.label,
        subtitle = a.pkg,
        checked = a.pkg in picked,
        onChange = { on -> onChange(if (on) picked + a.pkg else picked - a.pkg) },
    )
}

@Composable
fun NativeGamesDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    JDialog(onDismiss) {
        Text("Android games", style = MaterialTheme.typography.headlineSmall, color = J.Text)
        Text(
            "Choose installed apps to include, like native ports or Android games.",
            style = MaterialTheme.typography.bodySmall,
            color = J.Muted,
        )
        Spacer(Modifier.height(12.dp))
        NativeGamesPicker(vm, vm.settings.value.nativePackages, onDone = { set ->
            vm.updateSettings(rescanAfter = true) { it.copy(nativePackages = set) }
            onDismiss()
        })
    }
}

@Composable
fun EmulatorPickerDialog(vm: MainViewModel, system: String, onDismiss: () -> Unit) {
    val commands = remember(system) { vm.commandsFor(system) }
    val current = vm.settings.value.emulatorChoice[system]
    val active = vm.plans.value[system]?.label
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { awaitFrame(); runCatching { first.requestFocus() } }
    JDialog(onDismiss) {
        Text(vm.systemName(system), style = MaterialTheme.typography.headlineSmall, color = J.Text)
        Text("Choose how games for this system are opened.", style = MaterialTheme.typography.bodySmall, color = J.Muted)
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                RowItem(
                    "Automatic",
                    { vm.setEmulator(system, null); onDismiss() },
                    subtitle = "Your ES-DE choice if set, otherwise the first installed emulator",
                    focusRequester = first,
                ) { if (current == null) Icon(Icons.Filled.Check, null, tint = J.Gold) }
            }
            items(commands, key = { it.first.label }) { (cmd, available) ->
                RowItem(
                    cmd.label,
                    { if (available) { vm.setEmulator(system, cmd.label); onDismiss() } },
                    subtitle = when {
                        cmd.isPlaceholder -> "Not supported on Android"
                        !available -> "Not installed"
                        cmd.label == active -> "Installed · in use"
                        else -> "Installed"
                    },
                ) { if (current == cmd.label) Icon(Icons.Filled.Check, null, tint = J.Gold) }
            }
        }
    }
}
