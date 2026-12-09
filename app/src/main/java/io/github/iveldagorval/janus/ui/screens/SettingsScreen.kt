package io.github.iveldagorval.janus.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.iveldagorval.janus.BuildConfig
import io.github.iveldagorval.janus.MainViewModel
import io.github.iveldagorval.janus.data.NATIVE_SYSTEM
import io.github.iveldagorval.janus.data.REGIONS
import io.github.iveldagorval.janus.ui.components.RowItem
import io.github.iveldagorval.janus.ui.components.SectionLabel
import io.github.iveldagorval.janus.ui.components.ToggleRow
import io.github.iveldagorval.janus.ui.theme.J
import java.io.File

private sealed interface Picker {
    data object RomRoot : Picker
    data object SaveDir : Picker
    data object EsdeDir : Picker
}

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val settings by vm.settings.collectAsState()
    val lib by vm.library.collectAsState()
    val plans by vm.plans.collectAsState()
    val esde by vm.esdeFound.collectAsState()
    val scan by vm.scan.collectAsState()
    var picker by remember { mutableStateOf<Picker?>(null) }
    var emulatorFor by remember { mutableStateOf<String?>(null) }
    var nativeOpen by remember { mutableStateOf(false) }
    var overviewOpen by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item { SectionLabel("Library") }
        items(settings.romRoots, key = { "root-$it" }) { root ->
            RowItem("ROM folder", {
                vm.updateSettings(rescanAfter = true) { it.copy(romRoots = it.romRoots - root) }
            }, Modifier.widthIn(max = 900.dp), subtitle = "$root · select to remove") {
                Icon(Icons.Filled.Delete, null, tint = J.Faint)
            }
        }
        item {
            RowItem("Add ROM folder", { picker = Picker.RomRoot }, Modifier.widthIn(max = 900.dp), subtitle = "A folder containing system folders like snes, psx, gba") {
                Icon(Icons.Filled.Add, null, tint = J.Muted)
            }
        }
        item {
            RowItem(
                if (scan != null) "Scanning… ${scan!!.label}" else "Rescan library",
                { vm.rescan() },
                Modifier.widthIn(max = 900.dp),
                subtitle = if (lib.scannedAt > 0) {
                    "${"%,d".format(lib.games.size)} games · last scanned " +
                        if (System.currentTimeMillis() - lib.scannedAt < 60_000) "just now"
                        else DateUtils.getRelativeTimeSpanString(lib.scannedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
                } else "Not scanned yet",
            ) { Icon(Icons.Filled.Refresh, null, tint = J.Muted) }
        }
        item {
            RowItem(
                "Library overview",
                { overviewOpen = true },
                Modifier.widthIn(max = 900.dp),
                subtitle = "Games, played counts and emulator for each system",
            ) { Icon(Icons.Filled.KeyboardArrowRight, null, tint = J.Faint) }
        }
        item {
            RowItem(
                "Android games",
                { nativeOpen = true },
                Modifier.widthIn(max = 900.dp),
                subtitle = if (settings.nativePackages.isEmpty()) "None selected" else "${settings.nativePackages.size} apps included",
            ) { Icon(Icons.Filled.KeyboardArrowRight, null, tint = J.Faint) }
        }

        item { SectionLabel("Rolls") }
        item {
            ToggleRow(
                "Roguelike mode",
                settings.roguelike,
                { v -> vm.updateSettings { it.copy(roguelike = v) } },
                Modifier.widthIn(max = 900.dp),
                subtitle = "Pick one of three games, with 2 rerolls per draw. Play picks in a row to build a run" +
                    (vm.user.value.run.best.takeIf { it > 0 }?.let { " · best run $it" } ?: ""),
            )
        }
        item {
            RowItem(
                "Preferred region",
                {
                    val next = REGIONS[(REGIONS.indexOf(settings.region) + 1) % REGIONS.size]
                    vm.updateSettings(rescanAfter = true) { it.copy(region = next) }
                },
                Modifier.widthIn(max = 900.dp),
                subtitle = "Used when the same game exists in several regions",
            ) { Text(settings.region, color = J.Gold, style = MaterialTheme.typography.titleSmall) }
        }
        item {
            ToggleRow(
                "Journey mode",
                settings.journey,
                { v -> vm.updateSettings { it.copy(journey = v) } },
                Modifier.widthIn(max = 900.dp),
                subtitle = "Track games as Tried, Playing, Beaten or Dropped, rate them, add notes, and earn milestones. History becomes Journey.",
            )
        }
        item {
            ToggleRow(
                "Leave out played games",
                settings.skipPlayed,
                { v -> vm.updateSettings { it.copy(skipPlayed = v) } },
                Modifier.widthIn(max = 900.dp),
                subtitle = "Start fresh: games with saves or play history sit out of rolls. You can add any back from its details.",
            )
        }
        item {
            ToggleRow(
                "Only offer games I can launch",
                settings.onlyLaunchable,
                { v -> vm.updateSettings { it.copy(onlyLaunchable = v) } },
                Modifier.widthIn(max = 900.dp),
                subtitle = "Skip systems with no installed emulator",
            )
        }

        item { SectionLabel("Played detection") }
        item {
            RowItem(
                "ES-DE folder",
                { picker = Picker.EsdeDir },
                Modifier.widthIn(max = 900.dp),
                subtitle = esde?.let { "$it · used for play counts, artwork and emulator choices" } ?: "Not found · select to choose",
            ) { Icon(Icons.Filled.KeyboardArrowRight, null, tint = J.Faint) }
        }
        items(settings.extraSaveDirs, key = { "save-$it" }) { d ->
            RowItem("Save folder", {
                vm.updateSettings(rescanAfter = true) { it.copy(extraSaveDirs = it.extraSaveDirs - d) }
            }, Modifier.widthIn(max = 900.dp), subtitle = "$d · select to remove") {
                Icon(Icons.Filled.Delete, null, tint = J.Faint)
            }
        }
        item {
            RowItem(
                "Add save folder",
                { picker = Picker.SaveDir },
                Modifier.widthIn(max = 900.dp),
                subtitle = "RetroArch, DraStic and DuckStation folders are checked automatically. Add any others here.",
            ) { Icon(Icons.Filled.Add, null, tint = J.Muted) }
        }

        val systems = lib.systems.filter { it.id != NATIVE_SYSTEM }
        if (systems.isNotEmpty()) item { SectionLabel("Emulators") }
        items(systems, key = { "emu-${it.id}" }) { s ->
            val label = plans[s.id]?.label
            RowItem(
                s.name,
                { emulatorFor = s.id },
                Modifier.widthIn(max = 900.dp),
                subtitle = when {
                    label == null -> "No installed emulator"
                    settings.emulatorChoice[s.id] != null -> "$label · chosen by you"
                    lib.esdeEmulators[s.id] == label -> "$label · from ES-DE"
                    else -> "$label · automatic"
                },
            ) { Icon(Icons.Filled.KeyboardArrowRight, null, tint = if (label == null) J.Red else J.Faint) }
        }

        item { SectionLabel("RetroAchievements") }
        item { RaSettingsRows(vm, Modifier.widthIn(max = 900.dp)) }

        item { SectionLabel("About") }
        item {
            val context = LocalContext.current
            RowItem(
                "Report a bug",
                {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(bugReportUrl())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, "No browser found. Visit ${BuildConfig.REPO_URL.removePrefix("https://")}/issues", Toast.LENGTH_LONG).show()
                    }
                },
                Modifier.widthIn(max = 900.dp),
                subtitle = "Opens a form on GitHub, or visit ${BuildConfig.REPO_URL.removePrefix("https://")}/issues from any device",
            ) { Icon(Icons.Filled.KeyboardArrowRight, null, tint = J.Faint) }
        }
        item {
            RowItem(
                "Janus ${BuildConfig.VERSION_NAME}",
                {},
                Modifier.widthIn(max = 900.dp),
                subtitle = "System and emulator definitions come from ES-DE (MIT License, © Northwestern Software AB, Leon Styhre, Alec Lofquist).",
            )
        }
    }

    when (picker) {
        Picker.RomRoot -> FolderPickerDialog(vm, "Choose your ROM folder", onPick = { f ->
            vm.updateSettings(rescanAfter = true) { it.copy(romRoots = (it.romRoots + f.path).distinct()) }
            picker = null
        }, onDismiss = { picker = null })
        Picker.SaveDir -> FolderPickerDialog(vm, "Choose a save folder", onPick = { f ->
            vm.updateSettings(rescanAfter = true) { it.copy(extraSaveDirs = (it.extraSaveDirs + f.path).distinct()) }
            picker = null
        }, onDismiss = { picker = null })
        Picker.EsdeDir -> FolderPickerDialog(vm, "Choose your ES-DE folder", start = esde?.let(::File), onPick = { f ->
            vm.updateSettings(rescanAfter = true) { it.copy(esdeDir = f.path) }
            picker = null
        }, onDismiss = { picker = null })
        null -> Unit
    }
    emulatorFor?.let { EmulatorPickerDialog(vm, it) { emulatorFor = null } }
    if (overviewOpen) OverviewDialog(vm) { overviewOpen = false }
    if (nativeOpen) NativeGamesDialog(vm) { nativeOpen = false }
}

/** New-issue link that pre-fills the bug form's version, device and Android fields. */
private fun bugReportUrl(): String = Uri.parse("${BuildConfig.REPO_URL}/issues/new").buildUpon()
    .appendQueryParameter("template", "bug_report.yml")
    .appendQueryParameter("version", BuildConfig.VERSION_NAME)
    .appendQueryParameter("device", "${Build.MANUFACTURER} ${Build.MODEL}")
    .appendQueryParameter("android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    .build().toString()
