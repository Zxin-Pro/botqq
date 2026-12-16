package io.github.zxinpro.botqq.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zxinpro.botqq.runtime.BotRuntime
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AstrBotSyncScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val state by BotRuntime.astrbotState.collectAsState()
    var url by remember { mutableStateOf(BotRuntime.astrbotUrl()) }
    var user by remember { mutableStateOf(BotRuntime.astrbotUser()) }
    var pass by remember { mutableStateOf(BotRuntime.astrbotPass()) }
    var enabled by remember { mutableStateOf(BotRuntime.astrbotEnabled()) }
    var message by remember { mutableStateOf<String?>(null) }

    BackHandler { onBack() }

    Column(Modifier.fillMaxSize().background(QqBg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().background(Color.White).height(52.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Text("AstrBot 消息同步", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = QqText)
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)
        ) {
            Text(
                "QQ 官方不会把机器人自己发出的消息推回来。开启后，BotQQ 只读地登录你的 AstrBot 面板，" +
                    "从它的「会话记录」里取机器人（assistant）的发言，补到对应聊天里显示。" +
                    "不会修改 AstrBot 的任何设置，也不会影响它的连接。",
                fontSize = 13.sp, color = QqSubText, lineHeight = 19.sp
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = url, onValueChange = { url = it },
                label = { Text("AstrBot 面板地址") },
                placeholder = { Text("https://astrbot.xn--15t839a.xyz") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = user, onValueChange = { user = it },
                label = { Text("AstrBot 用户名") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = pass, onValueChange = { pass = it },
                label = { Text("AstrBot 密码") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                visualTransformation = PasswordVisualTransformation()
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("开启 AstrBot 消息同步", fontSize = 15.sp, color = QqText)
                Spacer(Modifier.weight(1f))
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    BotRuntime.saveAstrBotSettings(url, user, pass, enabled)
                    if (!enabled) {
                        message = "已保存（同步未开启）"
                        return@Button
                    }
                    scope.launch {
                        message = "正在同步…"
                        val err = BotRuntime.syncAstrBotNow()
                        val added = BotRuntime.astrbotState.value.synced
                        message = if (err == null) "同步完成：新增 $added 条" else "失败：$err"
                    }
                },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(23.dp)
            ) { Text("保存并立即同步") }

            Spacer(Modifier.height(14.dp))
            if (state.syncing) {
                Text("正在同步…", fontSize = 13.sp, color = QqSubText)
            }
            state.lastError?.let {
                Text("上次错误：$it", fontSize = 13.sp, color = Color(0xFFE5484D))
            }
            if (state.lastSync > 0L) {
                val t = SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(state.lastSync))
                Text("上次同步：$t（新增 ${state.synced} 条）", fontSize = 13.sp, color = QqSubText)
            }
            message?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, fontSize = 13.sp, color = QqSubText)
            }
        }
    }
}
