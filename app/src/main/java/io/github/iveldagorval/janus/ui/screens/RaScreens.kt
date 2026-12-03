package io.github.iveldagorval.janus.ui.screens

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.iveldagorval.janus.Entry
import io.github.iveldagorval.janus.MainViewModel
import io.github.iveldagorval.janus.ra.RaApi
import io.github.iveldagorval.janus.ra.RaConsoles
import io.github.iveldagorval.janus.ui.components.BtnStyle
import io.github.iveldagorval.janus.ui.components.FocusBox
import io.github.iveldagorval.janus.ui.components.JButton
import io.github.iveldagorval.janus.ui.components.JDialog
import io.github.iveldagorval.janus.ui.components.Pill
import io.github.iveldagorval.janus.ui.components.RowItem
import io.github.iveldagorval.janus.ui.components.SectionLabel
import io.github.iveldagorval.janus.ui.theme.J
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.launch

/** Small trophy pill for rows and cards: "🏆 12/40", gold when beaten or mastered. */
@Composable
fun RaPill(e: Entry) {
    val ra = e.ra ?: return
    if (ra.total <= 0) return
    Pill("🏆 ${ra.unlocked}/${ra.total}", if (ra.beaten) J.Gold else J.Muted, filled = ra.mastered)
}

/** The RetroAchievements rows in Settings. */
@Composable
fun RaSettingsRows(vm: MainViewModel, modifier: Modifier) {
    val account by vm.raAccount.collectAsState()
    val cache by vm.raCache.collectAsState()
    val ui by vm.raUi.collectAsState()
    var connectOpen by remember { mutableStateOf(false) }
    var confirmDisconnect by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val a = account
        if (a == null) {
            RowItem(
                "Connect RetroAchievements",
                { connectOpen = true },
                modifier,
                subtitle = "Optional and online. Shows your achievement progress and counts beaten and mastered games in Journey.",
            ) { Text("🏆", style = MaterialTheme.typography.titleMedium) }
        } else {
            val synced = if (cache.progressAt > 0) {
                "synced " + DateUtils.getRelativeTimeSpanString(cache.progressAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
            } else "not synced yet"
            RowItem(
                ui.label?.let { "Syncing… $it" } ?: "Sync RetroAchievements",
                { vm.syncRa() },
                modifier,
                subtitle = ui.error ?: "${a.user} · ${"%,d".format(cache.matches.size)} games matched · $synced",
            ) { Text("🏆", style = MaterialTheme.typography.titleMedium) }
            RowItem("Disconnect RetroAchievements", { confirmDisconnect = true }, modifier, subtitle = "Removes your username, key and downloaded progress from this device")
        }
    }

    if (connectOpen) RaConnectDialog(vm) { connectOpen = false }
    if (confirmDisconnect) {
        JDialog({ confirmDisconnect = false }) {
            Text("Disconnect RetroAchievements?", style = MaterialTheme.typography.headlineSmall, color = J.Text)
            Spacer(Modifier.height(8.dp))
            Text(
                "Janus will forget your username and Web API key and delete the progress it downloaded. Your RetroAchievements account isn't affected.",
                style = MaterialTheme.typography.bodyMedium,
                color = J.Muted,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                JButton("Disconnect", { vm.disconnectRa(); confirmDisconnect = false }, style = BtnStyle.Primary)
                JButton("Cancel", { confirmDisconnect = false })
            }
        }
    }
}

@Composable
private fun RaConnectDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    var user by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = J.Gold,
        unfocusedBorderColor = J.Outline,
        cursorColor = J.Gold,
        focusedContainerColor = J.Surface2,
        unfocusedContainerColor = J.Surface2,
        focusedLabelColor = J.Gold,
        unfocusedLabelColor = J.Muted,
    )
    val connect = {
        if (!busy) {
            busy = true
            error = null
            scope.launch {
                error = vm.connectRa(user, key)
                busy = false
                if (error == null) onDismiss()
            }
        }
    }

    JDialog(onDismiss) {
        Text("Connect RetroAchievements", style = MaterialTheme.typography.headlineSmall, color = J.Text)
        Spacer(Modifier.height(6.dp))
        Text(
            "You'll find your Web API key on your settings page at retroachievements.org. Janus only reads your progress, and the key stays on this device.",
            style = MaterialTheme.typography.bodySmall,
            color = J.Muted,
        )
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = user,
            onValueChange = { user = it.trim() },
            label = { Text("Username") },
            singleLine = true,
            colors = fieldColors,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = J.Text),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = key,
            onValueChange = { key = it.trim() },
            label = { Text("Web API key") },
            singleLine = true,
            colors = fieldColors,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = J.Text),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = J.Red)
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            JButton(if (busy) "Checking…" else "Connect", { connect() }, style = BtnStyle.Primary, enabled = !busy)
            JButton("Cancel", onDismiss)
        }
    }
}

/** Achievements section in game details. The full list loads from the API when opened. */
@Composable
fun RaDetailSection(vm: MainViewModel, e: Entry) {
    val account by vm.raAccount.collectAsState()
    if (account == null || RaConsoles.forSystem(e.game.system) == null) return
    val ra = e.ra
    SectionLabel("RetroAchievements")
    if (ra == null || ra.total <= 0) {
        Text("No achievement set matched this game.", style = MaterialTheme.typography.bodySmall, color = J.Muted)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${ra.unlocked} of ${ra.total} unlocked" + if (ra.unlockedHardcore > 0) " · ${ra.unlockedHardcore} hardcore" else "",
            style = MaterialTheme.typography.bodyMedium,
            color = J.Text,
            modifier = Modifier.weight(1f),
        )
        ra.awardLabel?.let { Pill(it, J.Gold, filled = ra.mastered) }
    }
    Spacer(Modifier.height(6.dp))
    LinearProgressIndicator(
        progress = { if (ra.total == 0) 0f else ra.unlocked.toFloat() / ra.total },
        color = J.Gold,
        trackColor = J.Surface3,
        modifier = Modifier.fillMaxWidth().height(4.dp),
    )
    Spacer(Modifier.height(8.dp))

    var list by remember(ra.gameId) { mutableStateOf<List<RaApi.Achievement>?>(null) }
    var loading by remember(ra.gameId) { mutableStateOf(false) }
    var failed by remember(ra.gameId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val current = list
    if (current == null) {
        JButton(
            if (loading) "Loading…" else if (failed) "Couldn't load · try again" else "Show achievements",
            {
                if (!loading) {
                    loading = true
                    failed = false
                    scope.launch {
                        val p = vm.raGameProgress(ra.gameId)
                        loading = false
                        if (p == null) failed = true
                        else list = p.achievements.values.sortedWith(
                            compareBy<RaApi.Achievement> { it.dateEarned == null }.thenBy { it.displayOrder }.thenBy { it.id },
                        )
                    }
                }
            },
            compact = true,
            enabled = !loading,
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            current.forEach { a -> AchievementRow(a) }
        }
    }
}

@Composable
private fun AchievementRow(a: RaApi.Achievement) {
    val unlocked = a.dateEarned != null || a.dateEarnedHardcore != null
    FocusBox(onClick = {}, modifier = Modifier.fillMaxWidth().widthIn(max = 900.dp), shape = RoundedCornerShape(10.dp), color = J.Surface2, borderColor = J.Surface2) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = RaApi.badgeUrl(a.badgeName, unlocked),
                contentDescription = null,
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(a.title, style = MaterialTheme.typography.titleSmall, color = if (unlocked) J.Text else J.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(a.description, style = MaterialTheme.typography.bodySmall, color = J.Faint, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                if (a.dateEarnedHardcore != null) "${a.points} · HC" else "${a.points}",
                style = MaterialTheme.typography.bodySmall,
                color = if (unlocked) J.Gold else J.Faint,
            )
        }
    }
}
