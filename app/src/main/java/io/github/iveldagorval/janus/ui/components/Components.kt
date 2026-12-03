package io.github.iveldagorval.janus.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.iveldagorval.janus.data.Game
import io.github.iveldagorval.janus.data.NATIVE_SYSTEM
import io.github.iveldagorval.janus.ui.theme.J
import io.github.iveldagorval.janus.ui.theme.systemColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** The building block for everything selectable: clear focus ring + slight lift for D-pad use. */
@Composable
fun FocusBox(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    color: Color = J.Surface2,
    focusedColor: Color = J.Surface3,
    borderColor: Color = J.Outline,
    focusRequester: FocusRequester? = null,
    enabled: Boolean = true,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.03f else 1f, label = "focusScale")
    val bg by animateColorAsState(if (focused) focusedColor else color, label = "focusBg")
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .clip(shape)
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, if (focused) J.Gold else borderColor, shape)
            .pressable(enabled, source, onClick),
    ) { content(focused) }
}

/**
 * Like clickable, but always focusable. Compose's clickable can't take focus while the screen is
 * in touch mode, so after a tap, focus requests failed and the first D-pad press jumped to the
 * top of the screen. Janus is controller-first, so focus must always work.
 */
private fun Modifier.pressable(enabled: Boolean, source: MutableInteractionSource, onClick: () -> Unit): Modifier = composed {
    val click by rememberUpdatedState(onClick)
    var keyDown by remember { mutableStateOf(false) }
    this
        .semantics(mergeDescendants = true) {
            role = Role.Button
            if (enabled) onClick { click(); true } else disabled()
        }
        .onKeyEvent { e ->
            val select = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.ButtonA
            when {
                !enabled || !select -> false
                e.type == KeyEventType.KeyDown -> { keyDown = true; true }
                e.type == KeyEventType.KeyUp && keyDown -> { keyDown = false; click(); true }
                else -> true
            }
        }
        .focusable(enabled, source)
        .then(if (enabled) Modifier.pointerInput(Unit) { detectTapGestures { click() } } else Modifier)
}

enum class BtnStyle { Primary, Secondary, Ghost }

@Composable
fun JButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    hint: String? = null,
    style: BtnStyle = BtnStyle.Secondary,
    focusRequester: FocusRequester? = null,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    val (bg, fbg, fg, border) = when (style) {
        BtnStyle.Primary -> listOf(J.Gold, Color(0xFFFFC965), Color.Black, J.Gold)
        BtnStyle.Secondary -> listOf(J.Surface2, J.Surface3, J.Text, J.Outline)
        BtnStyle.Ghost -> listOf(Color.Transparent, J.Surface2, J.Muted, Color.Transparent)
    }
    FocusBox(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(if (compact) 10.dp else 12.dp),
        color = bg,
        focusedColor = fbg,
        borderColor = border,
        focusRequester = focusRequester,
        enabled = enabled,
    ) { focused ->
        Row(
            Modifier.padding(horizontal = if (compact) 12.dp else 18.dp, vertical = if (compact) 8.dp else 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val tint = if (style == BtnStyle.Ghost && focused) J.Text else fg
            if (icon != null) Icon(icon, null, tint = tint, modifier = Modifier.size(if (compact) 16.dp else 18.dp))
            Text(
                text,
                color = tint,
                style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                maxLines = 1,
            )
            if (hint != null) ButtonGlyph(hint, dark = style == BtnStyle.Primary)
        }
    }
}

/** A small round controller-button glyph, e.g. "Y". */
@Composable
fun ButtonGlyph(label: String, dark: Boolean = false) {
    Box(
        Modifier
            .size(if (label.length > 1) 26.dp else 18.dp, 18.dp)
            .clip(if (label.length > 1) RoundedCornerShape(6.dp) else CircleShape)
            .background(if (dark) Color.Black.copy(alpha = 0.18f) else J.Outline),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (dark) Color.Black else J.Muted,
            style = TextStyle(
                fontSize = 9.sp,
                lineHeight = 9.sp,
                fontWeight = FontWeight.Bold,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
            ),
        )
    }
}

@Composable
fun Pill(text: String, color: Color, filled: Boolean = false) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (filled) color.copy(alpha = 0.18f) else Color.Transparent)
            .border(1.dp, color.copy(alpha = if (filled) 0f else 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = J.Faint,
        modifier = modifier.padding(top = 14.dp, bottom = 6.dp),
    )
}

/** A full-width settings-style row with a title, optional description, and trailing content. */
@Composable
fun RowItem(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    focusRequester: FocusRequester? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    FocusBox(onClick = onClick, modifier = modifier.fillMaxWidth(), focusRequester = focusRequester) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = J.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = J.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    focusRequester: FocusRequester? = null,
) {
    RowItem(title, { onChange(!checked) }, modifier, subtitle, focusRequester) {
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black, checkedTrackColor = J.Gold,
                uncheckedThumbColor = J.Muted, uncheckedTrackColor = J.Surface, uncheckedBorderColor = J.Outline,
            ),
        )
    }
}

/** Janus mark: two halves of one face, looking back and forward. */
@Composable
fun JanusMark(size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val gap = r * 0.09f
        drawArc(J.Gold, 90f, 180f, true, topLeft = Offset(center.x - r - gap, center.y - r), size = Size(r * 2, r * 2))
        drawArc(J.Violet, -90f, 180f, true, topLeft = Offset(center.x - r + gap, center.y - r), size = Size(r * 2, r * 2))
    }
}

@Composable
fun JDialog(onDismiss: () -> Unit, maxWidth: Dp = 560.dp, content: @Composable ColumnScope.() -> Unit) {
    val screenH = LocalConfiguration.current.screenHeightDp.dp
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth(0.94f)
                .heightIn(max = screenH * 0.92f)
                .clip(RoundedCornerShape(20.dp))
                .background(J.Surface)
                .border(1.dp, J.Outline, RoundedCornerShape(20.dp))
                .padding(20.dp),
            content = content,
        )
    }
}

/** Box art from ES-DE when available, otherwise a clean typographic card in the system's colour. */
@Composable
fun GameArt(game: Game, systemName: String, modifier: Modifier = Modifier, small: Boolean = false) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(if (small) 8.dp else 16.dp)
    if (game.cover != null) {
        AsyncImage(
            model = ImageRequest.Builder(ctx).data(File(game.cover)).crossfade(true).build(),
            contentDescription = game.title,
            contentScale = ContentScale.Fit,
            modifier = modifier.clip(shape),
        )
    } else {
        TypeCard(game.title, game.system, systemName, modifier.clip(shape), small, appPackage = game.path.takeIf { game.system == NATIVE_SYSTEM })
    }
}

@Composable
fun TypeCard(
    title: String,
    system: String,
    systemName: String,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    appPackage: String? = null,
) {
    val c = systemColor(system)
    Box(
        modifier
            .clip(RoundedCornerShape(if (small) 8.dp else 16.dp))
            .background(Brush.linearGradient(listOf(c.copy(alpha = 0.55f), J.Surface2, J.Surface)))
            .border(1.dp, c.copy(alpha = 0.35f), RoundedCornerShape(if (small) 8.dp else 16.dp)),
    ) {
        if (appPackage != null) {
            AppIcon(appPackage, Modifier.align(Alignment.Center).size(if (small) 28.dp else 96.dp))
        }
        if (!small) {
            Text(
                systemName.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = c,
                maxLines = 2,
                modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
            )
            if (appPackage == null) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = J.Text,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
                )
            }
        } else if (appPackage == null) {
            Text(
                title.take(1).uppercase(),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = c,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

@Composable
fun AppIcon(pkg: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(192, 192).asImageBitmap() }.getOrNull()
        }
    }
    bmp?.let { Image(it, null, modifier) }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Column(modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        JanusMark(36.dp)
        Spacer(Modifier.size(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = J.Text)
        Spacer(Modifier.size(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = J.Muted, modifier = Modifier.widthIn(max = 420.dp))
        Spacer(Modifier.size(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), content = actions)
    }
}
