package io.github.iveldagorval.janus.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.iveldagorval.janus.data.NATIVE_SYSTEM
import kotlin.math.abs

object J {
    val Bg = Color(0xFF000000)
    val Surface = Color(0xFF0B0B0E)
    val Surface2 = Color(0xFF141419)
    val Surface3 = Color(0xFF1D1D24)
    val Outline = Color(0xFF26262F)
    val Text = Color(0xFFF3F3F5)
    val Muted = Color(0xFFA2A2AD)
    val Faint = Color(0xFF686874)
    val Gold = Color(0xFFF2B544)
    val Violet = Color(0xFF8B7CF6)
    val Green = Color(0xFF5AD19A)
    val Red = Color(0xFFF2667A)
    val Brand = Brush.linearGradient(listOf(Gold, Violet))
}

private val known = mapOf(
    "nes" to 0xFFE0464E, "famicom" to 0xFFE0464E, "fds" to 0xFFE0464E,
    "snes" to 0xFF7B6CF0, "sfc" to 0xFF7B6CF0, "satellaview" to 0xFF7B6CF0,
    "n64" to 0xFF2FA866, "gc" to 0xFF6A5ACD, "wii" to 0xFF4AA8E0, "wiiu" to 0xFF2C9FD6,
    "switch" to 0xFFE60012, "gb" to 0xFF8BAC0F, "gbc" to 0xFFB8338F, "gba" to 0xFF5B4CC4,
    "nds" to 0xFF8E9AA6, "n3ds" to 0xFFCE1B2D, "virtualboy" to 0xFFD8262E,
    "psx" to 0xFF8C9BB4, "ps2" to 0xFF2E5AAC, "ps3" to 0xFF3A3F51, "psp" to 0xFF4F6BBF, "psvita" to 0xFF2B6CC4,
    "genesis" to 0xFF2A62C9, "megadrive" to 0xFF2A62C9, "mastersystem" to 0xFFD23C3C, "gamegear" to 0xFF3C4A8C,
    "segacd" to 0xFF3D70C6, "sega32x" to 0xFFD45252, "saturn" to 0xFF5D6E91, "dreamcast" to 0xFFF08A24,
    "arcade" to 0xFFF2B544, "mame" to 0xFFF2B544, "fbneo" to 0xFFF29A44, "neogeo" to 0xFFD4AF37,
    "pcengine" to 0xFFE96B2C, "tg16" to 0xFFE96B2C, "atari2600" to 0xFFC8743A, "atarilynx" to 0xFFDF8E3A,
    "pico8" to 0xFFFF004D, "flash" to 0xFFE8463C, "windows" to 0xFF3C9BE8, "dos" to 0xFF9AA0A6,
    "scummvm" to 0xFF5DB56B, "ports" to 0xFF5DB56B, NATIVE_SYSTEM to 0xFF3DDC84,
)

/** A stable accent colour for each system (hand-picked for popular ones, hashed for the rest). */
fun systemColor(id: String): Color {
    known[id]?.let { return Color(it) }
    val hue = (abs(id.hashCode()) % 360).toFloat()
    return Color.hsv(hue, 0.5f, 0.75f)
}

private val Sans = FontFamily.SansSerif

private val JanusType = Typography(
    displaySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 11.sp, lineHeight = 15.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.2.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 9.sp, lineHeight = 12.sp, letterSpacing = 1.sp),
)

@Composable
fun JanusTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = J.Gold, onPrimary = Color.Black,
        secondary = J.Violet, onSecondary = Color.Black,
        background = J.Bg, onBackground = J.Text,
        surface = J.Surface, onSurface = J.Text,
        surfaceVariant = J.Surface2, onSurfaceVariant = J.Muted,
        surfaceContainer = J.Surface2, surfaceContainerHigh = J.Surface3,
        outline = J.Outline, outlineVariant = J.Outline, error = J.Red,
    )
    MaterialTheme(colorScheme = scheme, typography = JanusType, content = content)
}
