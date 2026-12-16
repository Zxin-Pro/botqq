package io.github.zxinpro.botqq.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zxinpro.botqq.R
import io.github.zxinpro.botqq.runtime.BotRuntime
import io.github.zxinpro.botqq.service.BotService
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    isAdding: Boolean = false,
    onCancel: (() -> Unit)? = null,
    onSuccess: (() -> Unit)? = null
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var appId by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize().background(Color.White)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Color.White)
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(84.dp))
            Box(
                Modifier.size(84.dp).clip(RoundedCornerShape(24.dp)).background(QqBlue),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_qq_tab_msg), contentDescription = null,
                    tint = Color.White, modifier = Modifier.size(44.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(if (isAdding) "添加账号" else "BotQQ", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = QqText)
            Spacer(Modifier.height(4.dp))
            Text("QQ 官方机器人手机客户端", fontSize = 13.sp, color = QqSubText)
            Spacer(Modifier.height(48.dp))

            OutlinedTextField(
                value = appId,
                onValueChange = { appId = it },
                label = { Text("AppID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = secret,
                onValueChange = { secret = it },
                label = { Text("AppSecret") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            if (error != null) {
                Spacer(Modifier.height(12.dp))
                Text(error ?: "", color = Color(0xFFE5484D), fontSize = 13.sp)
            }

            Spacer(Modifier.height(28.dp))
            Button(
                onClick = {
                    if (loading) return@Button
                    loading = true
                    error = null
                    scope.launch {
                        val err = BotRuntime.login(appId, secret)
                        loading = false
                        if (err == null) {
                            BotService.start(ctx)
                            onSuccess?.invoke()
                        } else {
                            error = err
                        }
                    }
                },
                enabled = !loading && appId.isNotBlank() && secret.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp
                    )
                    Spacer(Modifier.size(8.dp))
                    Text("登录中…", fontSize = 16.sp)
                } else {
                    Text("登录", fontSize = 16.sp)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "凭据在 QQ 开放平台 → 开发设置 里获取（AppID / AppSecret）",
                fontSize = 12.sp, color = QqSubText
            )
            Spacer(Modifier.height(24.dp))
        }

        if (isAdding) {
            IconButton(
                onClick = { onCancel?.invoke() },
                modifier = Modifier.align(Alignment.TopStart).systemBarsPadding()
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
        }
    }
}
