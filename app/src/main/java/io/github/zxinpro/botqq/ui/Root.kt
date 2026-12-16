package io.github.zxinpro.botqq.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.zxinpro.botqq.runtime.BotRuntime

@Composable
fun BotQQRoot() {
    val loggedIn by BotRuntime.loggedIn.collectAsState()
    val openReq by BotRuntime.openConvRequest.collectAsState()
    var chatId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(openReq) {
        if (openReq != null) {
            chatId = openReq
            BotRuntime.openConvRequest.value = null
        }
    }

    if (!loggedIn) {
        LoginScreen()
    } else {
        val id = chatId
        if (id != null) {
            ChatScreen(id, onBack = { chatId = null })
        } else {
            HomeScreen(onOpenChat = { chatId = it })
        }
    }
}
