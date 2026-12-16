package io.github.zxinpro.botqq.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.zxinpro.botqq.runtime.ConnState

private val avatarPalette = listOf(
    Color(0xFF5B8DEF), Color(0xFF12B7F5), Color(0xFF4CAF50), Color(0xFFE6A23C),
    Color(0xFFF56C6C), Color(0xFF9B7BF7), Color(0xFF20C997), Color(0xFFF78FB3)
)

/** 仿 QQ 的圆头像：没有头像 URL 或图片加载失败时，显示名字首字 + 固定配色。 */
@Composable
fun QqAvatar(name: String, seed: String, size: Dp, avatarUrl: String = "") {
    val idx = (seed.hashCode() and 0x7fffffff) % avatarPalette.size
    val ch = name.trim().take(1).ifEmpty { "?" }
    Box(
        Modifier.size(size).clip(CircleShape).background(avatarPalette[idx]),
        contentAlignment = Alignment.Center
    ) {
        Text(ch, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.38f).sp)
        if (avatarUrl.isNotBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** 群头像：QQ 官方没有群头像接口，用群里发言成员的头像拼 2×2 九宫格。 */
@Composable
fun GroupAvatar(name: String, seed: String, size: Dp, avatars: List<String>) {
    val urls = avatars.filter { it.isNotBlank() }.distinct().take(4)
    if (urls.isEmpty()) {
        QqAvatar(name, seed, size)
        return
    }
    Box(Modifier.size(size).clip(CircleShape).background(Color(0xFFE3EAF2))) {
        if (urls.size == 1) {
            AsyncImage(
                model = urls[0], contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
            )
        } else {
            val second = urls.getOrElse(1) { urls[0] }
            val third = urls.getOrElse(2) { urls[0] }
            val fourth = urls.getOrElse(3) { urls[1] }
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    AsyncImage(
                        model = urls[0], contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    AsyncImage(
                        model = second, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    AsyncImage(
                        model = third, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    AsyncImage(
                        model = fourth, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }
    }
}

/** 会话头像：群聊用成员头像拼图，其他用单个头像。 */
@Composable
fun ConversationAvatar(
    name: String, seed: String, size: Dp, avatarUrl: String, groupAvatars: List<String>, isGroup: Boolean
) {
    if (isGroup) QqAvatar(name.removePrefix("群聊 ").ifBlank { name }, seed, size) else QqAvatar(name, seed, size, avatarUrl)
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

/** 免打扰会话的未读小红点（不显示数字）。 */
@Composable
fun MuteDot() {
    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFF3B30)))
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
