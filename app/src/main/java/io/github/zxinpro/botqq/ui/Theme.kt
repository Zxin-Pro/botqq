package io.github.zxinpro.botqq.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val QqBlue = Color(0xFF12B7F5)
val QqBg = Color(0xFFF2F3F5)
val QqText = Color(0xFF111111)
val QqSubText = Color(0xFF8A8A8A)
val QqDivider = Color(0xFFEDEDED)

private val LightColors = lightColorScheme(
    primary = QqBlue,
    onPrimary = Color.White,
    secondary = QqBlue,
    background = QqBg,
    onBackground = QqText,
    surface = Color.White,
    onSurface = QqText,
    surfaceVariant = QqBg,
    onSurfaceVariant = QqSubText,
)

@Composable
fun BotQQTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LightColors, content = content)
}
