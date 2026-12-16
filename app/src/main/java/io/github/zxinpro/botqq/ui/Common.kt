package io.github.zxinpro.botqq.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zxinpro.botqq.runtime.ConnState

private val avatarPalette = listOf(
    Color(0xFF5B8DEF), Color(0xFF12B7F5), Color(0xFF4CAF50), Color(0xFFE6A23C),
    Color(0xFFF56C6C), Color(0xFF9B7BF7), Color(0xFF20C997), Color(0xFFF78FB3)
)

/** 仿 QQ 的圆头像：没有头像图片时，用名字首字 + 固定配色。 */
@Composable
fun QqAvatar(name: String, seed: String, size: Dp) {
    val idx = (seed.hashCode() and 0x7fffffff) % avatarPalette.size
    val ch = name.trim().take(1).ifEmpty { "?" }
    Box(
        Modifier.size(size).clip(CircleShape).background(avatarPalette[idx]),
        contentAlignment = Alignment.Center
    ) {
        Text(ch, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.38f).sp)
    }
}

@Composable
fun UnreadBadge(count: Int) {
    if (count <= 0) return
    Box(
        Modifier
            .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
            .clip(CircleShape)
            .background(Color(0xFFFF3B30))
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (count > 99) "99+" else count.toString(),
            color = Color.White, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium
        )
    }
}

/** 连接状态小胶囊：小圆点 + 文案。 */
@Composable
fun ConnChip(state: ConnState) {
    val (label, color) = when (state) {
        ConnState.CONNECTED -> "已连接" to Color(0xFF34C759)
        ConnState.CONNECTING -> "连接中…" to Color(0xFFFF9500)
        ConnState.RECONNECTING -> "重连中…" to Color(0xFFFF9500)
        ConnState.DISCONNECTED -> "未连接" to Color(0xFFB0B0B0)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 11.sp, color = QqSubText)
    }
}
