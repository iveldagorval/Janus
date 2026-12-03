package io.github.iveldagorval.janus.ui

import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.iveldagorval.janus.MainViewModel
import io.github.iveldagorval.janus.Pad
import io.github.iveldagorval.janus.ui.components.ButtonGlyph
import io.github.iveldagorval.janus.ui.components.FocusBox
import io.github.iveldagorval.janus.ui.components.JanusMark
import io.github.iveldagorval.janus.ui.screens.HistoryScreen
import io.github.iveldagorval.janus.ui.screens.JourneyScreen
import io.github.iveldagorval.janus.ui.screens.LibraryScreen
import io.github.iveldagorval.janus.ui.screens.OnboardingScreen
import io.github.iveldagorval.janus.ui.screens.RollScreen
import io.github.iveldagorval.janus.ui.screens.SettingsScreen
import io.github.iveldagorval.janus.ui.theme.J

enum class Tab(val label: String) { Roll("Roll"), Library("Library"), History("History"), Settings("Settings") }

@Composable
fun JanusRoot(vm: MainViewModel) {
    val settings by vm.settings.collectAsState()
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        vm.events.collect { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(J.Bg)
            .windowInsetsPadding(WindowInsets.displayCutout),
    ) {
        if (!settings.onboarded) OnboardingScreen(vm) else MainScaffold(vm)
    }
}

@Composable
private fun MainScaffold(vm: MainViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.Roll) }
    LaunchedEffect(Unit) {
        Pad.events.collect { key ->
            val tabs = Tab.entries
            when (key) {
                KeyEvent.KEYCODE_BUTTON_L1 -> tab = tabs[(tab.ordinal - 1 + tabs.size) % tabs.size]
                KeyEvent.KEYCODE_BUTTON_R1 -> tab = tabs[(tab.ordinal + 1) % tabs.size]
            }
        }
    }
    BackHandler(enabled = tab != Tab.Roll) { tab = Tab.Roll }

    Column(Modifier.fillMaxSize()) {
        TopBar(vm, tab) { tab = it }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                Tab.Roll -> RollScreen(vm) { tab = Tab.Library }
                Tab.Library -> LibraryScreen(vm)
                Tab.History -> if (vm.settings.collectAsState().value.journey) JourneyScreen(vm) else HistoryScreen(vm)
                Tab.Settings -> SettingsScreen(vm)
            }
        }
        HintBar(tab, vm.settings.collectAsState().value.roguelike)
    }
}

@Composable
private fun TopBar(vm: MainViewModel, tab: Tab, onTab: (Tab) -> Unit) {
    val stats by vm.stats.collectAsState()
    val scan by vm.scan.collectAsState()
    val journey = vm.settings.collectAsState().value.journey
    val narrow = LocalConfiguration.current.screenWidthDp < 600
    Row(
        Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (narrow) {
            JanusMark(18.dp)
            Spacer(Modifier.width(8.dp))
        } else {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                JanusMark(18.dp)
                Spacer(Modifier.width(10.dp))
                Text("JANUS", fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp, color = J.Text)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (!narrow) {
                ButtonGlyph("L1")
                Spacer(Modifier.width(4.dp))
            }
            Tab.entries.forEach { t ->
                val selected = t == tab
                FocusBox(
                    onClick = { onTab(t) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) J.Surface3 else Color.Transparent,
                    focusedColor = J.Surface3,
                    borderColor = Color.Transparent,
                ) {
                    Text(
                        if (t == Tab.History && journey) "Journey" else t.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (selected) J.Text else J.Muted,
                        modifier = Modifier.padding(horizontal = if (narrow) 9.dp else 14.dp, vertical = 7.dp),
                    )
                }
            }
            if (!narrow) {
                Spacer(Modifier.width(4.dp))
                ButtonGlyph("R1")
            }
        }
        if (!narrow) Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (scan != null) {
                CircularProgressIndicator(Modifier.size(12.dp), color = J.Gold, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Scanning…", style = MaterialTheme.typography.bodySmall, color = J.Muted)
            } else if (stats.loaded) {
                Text(
                    "${"%,d".format(stats.pool)} in pool · ${"%,d".format(stats.played)}/${"%,d".format(stats.total)} played",
                    style = MaterialTheme.typography.bodySmall,
                    color = J.Muted,
                )
            }
        }
    }
}

@Composable
private fun HintBar(tab: Tab, roguelike: Boolean) {
    Row(
        Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Hint("A", if (tab == Tab.Roll && roguelike) "Pick" else "Select")
        Hint("B", if (tab == Tab.Roll) "Exit" else "Back")
        if (tab == Tab.Roll && roguelike) {
            Hint("X", "Details")
            Hint("Y", "Reroll")
        } else if (tab == Tab.Roll) {
            Hint("X", "Play")
            Hint("Y", "Reroll")
        }
        Spacer(Modifier.weight(1f))
        Hint("L1/R1", "Switch tabs")
    }
}

@Composable
private fun Hint(glyph: String, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ButtonGlyph(glyph)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = J.Faint)
    }
}
