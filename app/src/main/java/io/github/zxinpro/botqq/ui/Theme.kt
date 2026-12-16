package io.github.zxinpro.botqq.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import io.github.zxinpro.botqq.runtime.BotRuntime

val QqBlue = Color(0xFF12B7F5)

private data class QqColors(
    val bg: Color,
    val chatBg: Color,
    val surface: Color,
    val text: Color,
    val subText: Color,
    val divider: Color
)

private val LightQqColors = QqColors(
    bg = Color(0xFFF2F3F5),
    chatBg = Color(0xFFF4F5F7),
    surface = Color(0xFFFFFFFF),
    text = Color(0xFF111111),
    subText = Color(0xFF8A8A8A),
    divider = Color(0xFFEDEDED)
)

private val LocalQqColors = staticCompositionLocalOf { LightQqColors }

val QqBg: Color
    @Composable @ReadOnlyComposable get() = LocalQqColors.current.bg

val QqChatBg: Color
    @Composable @ReadOnlyComposable get() = LocalQqColors.current.chatBg

val QqSurface: Color
    @Composable @ReadOnlyComposable get() = LocalQqColors.current.surface

val QqText: Color
    @Composable @ReadOnlyComposable get() = LocalQqColors.current.text

val QqSubText: Color
    @Composable @ReadOnlyComposable get() = LocalQqColors.current.subText

val QqDivider: Color
    @Composable @ReadOnlyComposable get() = LocalQqColors.current.divider

@Composable
fun BotQQTheme(content: @Composable () -> Unit) {
    val c = LightQqColors
    val scheme = lightColorScheme(
        primary = QqBlue, onPrimary = Color.White, secondary = QqBlue,
        background = c.bg, onBackground = c.text,
        surface = c.surface, onSurface = c.text,
        surfaceVariant = c.bg, onSurfaceVariant = c.subText,
    )
    val scale by BotRuntime.fontScale.collectAsState()
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalQqColors provides c,
        LocalDensity provides Density(density.density, density.fontScale * scale)
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
