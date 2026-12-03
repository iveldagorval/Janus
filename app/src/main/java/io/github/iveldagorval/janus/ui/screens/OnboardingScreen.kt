package io.github.iveldagorval.janus.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.iveldagorval.janus.MainViewModel
import io.github.iveldagorval.janus.ui.components.BtnStyle
import io.github.iveldagorval.janus.ui.components.JButton
import io.github.iveldagorval.janus.ui.components.JanusMark
import io.github.iveldagorval.janus.ui.components.RowItem
import io.github.iveldagorval.janus.ui.theme.J
import kotlinx.coroutines.android.awaitFrame
import java.io.File

private const val STEP_WELCOME = 0
private const val STEP_STORAGE = 1
private const val STEP_FOLDER = 2
private const val STEP_SCAN = 3
private const val STEP_APPS = 4

@Composable
fun OnboardingScreen(vm: MainViewModel) {
    var step by rememberSaveable { mutableIntStateOf(STEP_WELCOME) }
    val ctx = LocalContext.current

    LifecycleResumeEffect(step) {
        if (step == STEP_STORAGE && vm.hasStorageAccess()) step = STEP_FOLDER
        onPauseOrDispose { }
    }

    val narrow = LocalConfiguration.current.screenWidthDp < 600
    Row(Modifier.fillMaxSize().padding(horizontal = if (narrow) 20.dp else 40.dp, vertical = 24.dp)) {
        // Left: brand + step list (hidden on narrow, portrait screens)
        if (!narrow) Column(Modifier.width(220.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            JanusMark(44.dp)
            Spacer(Modifier.height(18.dp))
            Text("JANUS", fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = 7.sp, color = J.Text)
            Spacer(Modifier.height(6.dp))
            Text("A random door into your game library.", style = MaterialTheme.typography.bodyMedium, color = J.Muted)
            Spacer(Modifier.height(28.dp))
            listOf("Welcome", "Storage access", "ROM folder", "Scan", "Android games").forEachIndexed { i, label ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                    Box(
                        Modifier.width(18.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            if (i < step) "✓" else "${i + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (i <= step) J.Gold else J.Faint,
                        )
                    }
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = if (i == step) J.Text else J.Faint)
                }
            }
        }
        if (!narrow) Spacer(Modifier.width(40.dp))
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
            when (step) {
                STEP_WELCOME -> Welcome { step = if (vm.hasStorageAccess()) STEP_FOLDER else STEP_STORAGE }
                STEP_STORAGE -> Storage {
                    val intent = Intent(
                        AndroidSettings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${ctx.packageName}"),
                    )
                    runCatching { ctx.startActivity(intent) }.onFailure {
                        ctx.startActivity(Intent(AndroidSettings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                }
                STEP_FOLDER -> FolderStep(vm) { f ->
                    vm.updateSettings { it.copy(romRoots = listOf(f.path)) }
                    step = STEP_SCAN
                }
                STEP_SCAN -> ScanStep(vm) { step = STEP_APPS }
                STEP_APPS -> Column {
                    Title("Any Android games?", "Pick installed apps that are games, like native ports. You can change this later in Settings.")
                    Spacer(Modifier.height(12.dp))
                    NativeGamesPicker(vm, null, onDone = { set ->
                        vm.updateSettings(rescanAfter = set.isNotEmpty()) { it.copy(nativePackages = set, onboarded = true) }
                    }, doneLabel = "Finish")
                }
            }
        }
    }
}

@Composable
private fun Title(title: String, body: String) {
    Column(Modifier.widthIn(max = 520.dp)) {
        Text(title, style = MaterialTheme.typography.displaySmall, color = J.Text)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = J.Muted)
    }
}

@Composable
private fun AutoFocus(): FocusRequester {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { awaitFrame(); runCatching { fr.requestFocus() } }
    return fr
}

@Composable
private fun Welcome(next: () -> Unit) {
    val fr = AutoFocus()
    Column {
        Title(
            "Too many games, not sure what to play?",
            "Janus looks through your library, notices what you've already played, and offers you one game at a time. Play it, reroll, or set it aside.",
        )
        Spacer(Modifier.height(24.dp))
        JButton("Get started", next, icon = Icons.Filled.ArrowForward, style = BtnStyle.Primary, focusRequester = fr)
    }
}

@Composable
private fun Storage(grant: () -> Unit) {
    val fr = AutoFocus()
    Column {
        Title(
            "Let Janus read your games",
            "Janus needs “All files access” to scan your ROM and save folders quickly, the same permission ES-DE uses. It only reads files: it never changes, uploads or deletes anything.",
        )
        Spacer(Modifier.height(24.dp))
        JButton("Grant access", grant, icon = Icons.Filled.Lock, style = BtnStyle.Primary, focusRequester = fr)
    }
}

@Composable
private fun FolderStep(vm: MainViewModel, pick: (File) -> Unit) {
    val suggestions = remember { vm.suggestRomRoots().map { it to vm.systemFolderCount(it) } }
    var browsing by remember { mutableStateOf(false) }
    val fr = AutoFocus()
    Column {
        Title("Where are your games?", "Choose the folder that holds your system folders (snes, psx, gba…). ES-DE's setup is detected automatically.")
        Spacer(Modifier.height(18.dp))
        LazyColumn(Modifier.widthIn(max = 560.dp).weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(suggestions, key = { it.first.path }) { (f, n) ->
                RowItem(
                    f.path,
                    { pick(f) },
                    subtitle = if (n > 0) "$n system folders with games" else "No system folders with games found",
                    focusRequester = if (f == suggestions.first().first) fr else null,
                ) { Icon(Icons.Filled.KeyboardArrowRight, null, tint = J.Faint) }
            }
            item {
                RowItem(
                    "Browse for a folder…",
                    { browsing = true },
                    focusRequester = if (suggestions.isEmpty()) fr else null,
                ) { Icon(Icons.Filled.Search, null, tint = J.Muted) }
            }
        }
    }
    if (browsing) FolderPickerDialog(vm, "Choose your ROM folder", onPick = { browsing = false; pick(it) }, onDismiss = { browsing = false })
}

@Composable
private fun ScanStep(vm: MainViewModel, done: () -> Unit) {
    val scan by vm.scan.collectAsState()
    val lib by vm.library.collectAsState()
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        vm.rescan()
        started = true
    }
    val overview by vm.overview.collectAsState()
    val finished = started && scan == null && lib.scannedAt > 0
    Column(Modifier.widthIn(max = 560.dp)) {
        Title(
            when {
                !finished -> "Scanning your library"
                lib.games.isEmpty() -> "No games found"
                else -> "Found ${"%,d".format(lib.games.size)} games"
            },
            when {
                !finished -> scan?.label ?: "Starting…"
                lib.games.isEmpty() -> "Janus didn't find any games in that folder. Go back and pick the folder that contains your system folders (snes, psx, gc…)."
                else -> overviewLine(overview) + ". Saves and ES-DE play history mark games as played; every game stays in your pool."
            },
        )
        Spacer(Modifier.height(16.dp))
        if (!finished) {
            LinearProgressIndicator(
                progress = { scan?.fraction ?: 0f },
                color = J.Gold,
                trackColor = J.Surface3,
                modifier = Modifier.fillMaxWidth().height(4.dp),
            )
        } else {
            val fr = AutoFocus()
            JButton("Continue", done, icon = Icons.Filled.ArrowForward, style = BtnStyle.Primary, focusRequester = fr)
            Spacer(Modifier.height(14.dp))
            OverviewList(overview, Modifier.fillMaxWidth().heightIn(max = 260.dp))
        }
    }
}
