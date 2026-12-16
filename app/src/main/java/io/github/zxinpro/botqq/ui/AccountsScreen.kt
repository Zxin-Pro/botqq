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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zxinpro.botqq.data.Account
import io.github.zxinpro.botqq.runtime.BotRuntime

@Composable
fun AccountsScreen(onBack: () -> Unit, onAdd: () -> Unit) {
    val accounts by BotRuntime.accounts.collectAsState()
    val current by BotRuntime.currentAppId.collectAsState()
    var pendingDelete by remember { mutableStateOf<Account?>(null) }

    BackHandler { onBack() }

    Column(Modifier.fillMaxSize().background(QqBg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().background(Color.White).height(52.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Text("账号管理", fontSize = 17.sp, fontWeight = FontWeight.Medium, color = QqText)
        }

        if (accounts.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("还没有账号", color = QqSubText, fontSize = 13.sp)
            }
        } else {
            LazyColumn(Modifier.weight(1f)) {
                items(accounts, key = { it.appId }) { acc ->
                    Column(Modifier.fillMaxWidth().background(Color.White)) {
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    if (acc.appId != current) {
                                        BotRuntime.switchAccount(acc.appId)
                                        onBack()
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            QqAvatar(acc.botName.ifBlank { "机器人" }, acc.appId, 48.dp, avatarUrl = acc.botAvatar)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        acc.botName.ifBlank { "机器人" },
                                        fontSize = 16.sp, fontWeight = FontWeight.Medium, color = QqText,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (acc.appId == current) {
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "当前", fontSize = 10.sp, color = QqBlue,
                                            modifier = Modifier
                                                .background(Color(0xFFE6F7FE), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text("AppID: " + acc.appId, fontSize = 12.sp, color = QqSubText)
                            }
                            if (acc.appId != current) {
                                Text("切换", fontSize = 13.sp, color = QqBlue)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "删除", fontSize = 13.sp, color = Color(0xFFE5484D),
                                modifier = Modifier.clickable { pendingDelete = acc }.padding(4.dp)
                            )
                        }
                        HorizontalDivider(color = QqDivider, thickness = 0.6.dp, modifier = Modifier.padding(start = 74.dp))
                    }
                }
            }
        }

        Box(Modifier.fillMaxWidth().background(Color.White).padding(16.dp)) {
            Button(
                onClick = onAdd,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(23.dp)
            ) {
                Text("＋ 添加账号", fontSize = 15.sp)
            }
        }
    }

    val del = pendingDelete
    if (del != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除账号") },
            text = { Text("确定删除「${del.botName.ifBlank { del.appId }}」吗？该账号在本机的聊天记录也会一起删除。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    BotRuntime.removeAccount(del.appId)
                }) { Text("删除", color = Color(0xFFE5484D)) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } }
        )
    }
}
