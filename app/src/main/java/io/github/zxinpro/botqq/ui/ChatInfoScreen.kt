package io.github.zxinpro.botqq.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zxinpro.botqq.data.ConvDetail
import io.github.zxinpro.botqq.data.ConvType
import io.github.zxinpro.botqq.runtime.BotRuntime

@Composable
fun ChatInfoScreen(convId: String, onBack: () -> Unit, onDeleted: () -> Unit) {
    val conversations by BotRuntime.conversations.collectAsState()
    val conv = conversations.firstOrNull { it.id == convId }
    var detail by remember { mutableStateOf<ConvDetail?>(null) }
    var loading by remember { mutableStateOf(true) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(convId) {
        loading = true
        detail = BotRuntime.fetchConvDetail(convId)
        loading = false
    }
    BackHandler { onBack() }

    Column(Modifier.fillMaxSize().background(QqBg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().background(Color.White).height(52.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Text("聊天信息", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = QqText)
        }

        if (conv == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("会话已不存在", color = QqSubText, fontSize = 13.sp)
            }
            return@Column
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(
                Modifier.fillMaxWidth().background(Color.White).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ConversationAvatar(
                    name = conv.name, seed = conv.targetId, size = 72.dp,
                    avatarUrl = conv.avatarUrl, groupAvatars = conv.groupAvatars,
                    isGroup = conv.type == ConvType.GROUP
                )
                Spacer(Modifier.height(8.dp))
                Text(conv.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = QqText)
                Spacer(Modifier.height(2.dp))
                Text(conv.type.label, fontSize = 12.sp, color = QqSubText)
            }
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
            ) {
                SwitchRow("置顶聊天", conv.pinned) { BotRuntime.togglePin(convId) }
                HorizontalDivider(color = QqDivider, thickness = 0.6.dp, modifier = Modifier.padding(start = 16.dp))
                SwitchRow("消息免打扰", conv.muted) { BotRuntime.toggleMute(convId) }
            }
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                if (loading) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = QqBlue)
                        Spacer(Modifier.width(8.dp))
                        Text("正在获取资料…", fontSize = 13.sp, color = QqSubText)
                    }
                } else {
                    val d = detail
                    if (d?.error != null) {
                        Text(
                            d.error, fontSize = 12.5.sp, color = Color(0xFFB0B0B0),
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                    d?.lines?.forEach { (k, v) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                            Text(k, fontSize = 13.sp, color = QqSubText, modifier = Modifier.width(86.dp))
                            Text(v, fontSize = 13.sp, color = QqText)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
            ) {
                Text(
                    "清空聊天记录", fontSize = 15.sp, color = Color(0xFFE5484D),
                    modifier = Modifier.fillMaxWidth().clickable { confirmClear = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                )
                HorizontalDivider(color = QqDivider, thickness = 0.6.dp, modifier = Modifier.padding(start = 16.dp))
                Text(
                    "删除会话", fontSize = 15.sp, color = Color(0xFFE5484D),
                    modifier = Modifier.fillMaxWidth().clickable { confirmDelete = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清空聊天记录") },
            text = { Text("只会清空本机上的记录，不会影响 QQ 里的消息。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    BotRuntime.clearMessages(convId)
                }) { Text("清空", color = Color(0xFFE5484D)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } }
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除会话") },
            text = { Text("会删除这个会话以及本机上的聊天记录。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    BotRuntime.deleteConversation(convId)
                    onDeleted()
                }) { Text("删除", color = Color(0xFFE5484D)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 15.sp, color = QqText, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}
