package io.github.zxinpro.botqq.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zxinpro.botqq.BuildConfig
import io.github.zxinpro.botqq.data.ConvType
import io.github.zxinpro.botqq.data.Conversation
import io.github.zxinpro.botqq.runtime.BotRuntime
import io.github.zxinpro.botqq.service.BotService
import io.github.zxinpro.botqq.util.Format

@Composable
fun HomeScreen(onOpenChat: (String) -> Unit) {
    val conversations by BotRuntime.conversations.collectAsState()
    var tab by rememberSaveable { mutableStateOf(0) }

    Scaffold(
        containerColor = QqBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            BottomTabBar(
                tab = tab,
                unread = conversations.sumOf { it.unread },
                onSelect = { tab = it }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> MessagesTab(conversations, onOpenChat)
                1 -> ContactsTab(conversations, onOpenChat)
                else -> MeTab()
            }
        }
    }
}

@Composable
private fun BottomTabBar(tab: Int, unread: Int, onSelect: (Int) -> Unit) {
    Surface(color = Color.White, shadowElevation = 8.dp) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(54.dp)) {
            TabCell(
                "消息", Icons.Filled.ChatBubble, tab == 0,
                if (unread > 99) "99+" else if (unread > 0) unread.toString() else null
            ) { onSelect(0) }
            TabCell("联系人", Icons.Filled.Contacts, tab == 1, null) { onSelect(1) }
            TabCell("我", Icons.Filled.Person, tab == 2, null) { onSelect(2) }
        }
    }
}

@Composable
private fun RowScope.TabCell(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badge: String?,
    onClick: () -> Unit
) {
    Box(
        Modifier.weight(1f).fillMaxHeight().clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                Icon(
                    icon, contentDescription = label,
                    tint = if (selected) QqBlue else Color(0xFF909090),
                    modifier = Modifier.size(24.dp)
                )
                if (badge != null) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 10.dp, y = (-5).dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF3B30))
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(badge, color = Color.White, fontSize = 9.sp, lineHeight = 11.sp)
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(label, fontSize = 11.sp, color = if (selected) QqBlue else Color(0xFF909090))
        }
    }
}

@Composable
private fun MessagesTab(conversations: List<Conversation>, onOpenChat: (String) -> Unit) {
    val connState by BotRuntime.connState.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(Color.White).statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(46.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("消息", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = QqText)
                Spacer(Modifier.weight(1f))
                ConnChip(connState)
            }
            Row(
                Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 10.dp)
                    .fillMaxWidth()
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(QqBg)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.Search, contentDescription = null,
                    tint = Color(0xFF9E9E9E), modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("搜索", fontSize = 14.sp, color = Color(0xFF9E9E9E))
            }
        }
        if (conversations.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "还没有消息\n对方给机器人发消息后，会话会出现在这里",
                    color = QqSubText, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 20.sp
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(conversations, key = { it.id }) { conv ->
                    ConversationRow(conv) { onOpenChat(conv.id) }
                }
            }
        }
    }
}

@Composable
private fun ContactsTab(conversations: List<Conversation>, onOpenChat: (String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(Color.White).statusBarsPadding().height(50.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("联系人", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = QqText)
        }
        if (conversations.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("暂无联系人", color = QqSubText, fontSize = 13.sp)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                for (type in ConvType.entries) {
                    val list = conversations.filter { it.type == type }
                    if (list.isNotEmpty()) {
                        item(key = "header-" + type.key) {
                            Text(
                                type.label + " · " + list.size,
                                fontSize = 12.sp, color = QqSubText,
                                modifier = Modifier.fillMaxWidth()
                                    .padding(start = 16.dp, top = 12.dp, bottom = 6.dp)
                            )
                        }
                        items(list, key = { "c-" + it.id }) { conv ->
                            ConversationRow(conv) { onOpenChat(conv.id) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(conv: Conversation, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color.White)) {
        Row(
            Modifier.fillMaxWidth().clickable { onClick() }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QqAvatar(conv.name, conv.targetId, 50.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        conv.name, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = QqText,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(Format.conversationTime(conv.lastTime), fontSize = 11.sp, color = Color(0xFFA0A0A0))
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        conv.lastText, fontSize = 13.sp, color = QqSubText,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    if (conv.unread > 0) {
                        Spacer(Modifier.width(6.dp))
                        UnreadBadge(conv.unread)
                    }
                }
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = 76.dp),
            color = QqDivider, thickness = 0.6.dp
        )
    }
}

@Composable
private fun MeTab() {
    val ctx = LocalContext.current
    val connState by BotRuntime.connState.collectAsState()
    val botName by BotRuntime.botName.collectAsState()

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("我", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = QqText)
        }
        Row(
            Modifier.fillMaxWidth().background(Color.White).padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QqAvatar(botName.ifBlank { "机器人" }, "bot", 64.dp)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(
                    botName.ifBlank { "机器人" },
                    fontSize = 20.sp, fontWeight = FontWeight.Bold, color = QqText
                )
                Spacer(Modifier.height(4.dp))
                Text("AppID: " + BotRuntime.appId, fontSize = 12.sp, color = QqSubText)
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("连接状态", fontSize = 15.sp, color = QqText)
                Spacer(Modifier.weight(1f))
                ConnChip(connState)
            }
            HorizontalDivider(
                color = QqDivider, thickness = 0.6.dp,
                modifier = Modifier.padding(start = 16.dp)
            )
            SettingsRow("重新连接") { BotRuntime.reconnect() }
            HorizontalDivider(
                color = QqDivider, thickness = 0.6.dp,
                modifier = Modifier.padding(start = 16.dp)
            )
            SettingsRow("退出登录") {
                BotService.stop(ctx)
                BotRuntime.logout()
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "BotQQ " + BuildConfig.VERSION_NAME + " · 非腾讯官方产品",
            fontSize = 11.sp, color = Color(0xFFB0B0B0), textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        )
    }
}

@Composable
private fun SettingsRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 15.sp, color = QqText)
    }
}
