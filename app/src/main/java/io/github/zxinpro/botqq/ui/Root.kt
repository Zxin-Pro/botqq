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
    var infoConvId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAccounts by rememberSaveable { mutableStateOf(false) }
    var showAstrbot by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(openReq) {
        if (openReq != null) {
            chatId = openReq
            BotRuntime.openConvRequest.value = null
        }
    }

    when {
        !loggedIn || adding -> LoginScreen(
            isAdding = adding && loggedIn,
            onCancel = { adding = false },
            onSuccess = { adding = false }
        )
        showAccounts -> AccountsScreen(
            onBack = { showAccounts = false },
            onAdd = { adding = true }
        )
        showAstrbot -> AstrBotSyncScreen(onBack = { showAstrbot = false })
        infoConvId != null -> ChatInfoScreen(
            convId = infoConvId ?: "",
            onBack = { infoConvId = null },
            onDeleted = {
                infoConvId = null
                chatId = null
            }
        )
        chatId != null -> ChatScreen(
            convId = chatId ?: "",
            onBack = { chatId = null },
            onOpenInfo = { infoConvId = chatId }
        )
        else -> HomeScreen(
            onOpenChat = { chatId = it },
            onOpenAccounts = { showAccounts = true },
            onOpenAstrbot = { showAstrbot = true }
        )
    }
}
