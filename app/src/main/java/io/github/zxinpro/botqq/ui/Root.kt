package io.github.zxinpro.botqq.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.zxinpro.botqq.runtime.BotRuntime

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun BotQQRoot() {
    val loggedIn by BotRuntime.loggedIn.collectAsState()
    val openReq by BotRuntime.openConvRequest.collectAsState()
    var chatId by rememberSaveable { mutableStateOf<String?>(null) }
    var infoConvId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAccounts by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(openReq) {
        if (openReq != null) {
            chatId = openReq
            BotRuntime.openConvRequest.value = null
        }
    }

    val route = when {
        !loggedIn || adding -> "login"
        showAccounts -> "accounts"
        infoConvId != null -> "info|" + infoConvId
        chatId != null -> "chat|" + chatId
        else -> "home"
    }
    AnimatedContent(
        targetState = route,
        transitionSpec = {
            val forward = targetState.startsWith("chat|") || targetState.startsWith("info|") || targetState == "accounts"
            if (forward) {
                (slideInHorizontally { it } + fadeIn()) togetherWith (slideOutHorizontally { -it / 5 } + fadeOut())
            } else {
                (slideInHorizontally { -it / 5 } + fadeIn()) togetherWith (slideOutHorizontally { it } + fadeOut())
            }
        },
        label = "BotQQNav"
    ) { r ->
        when {
            r == "login" -> LoginScreen(
                isAdding = adding && loggedIn,
                onCancel = { adding = false },
                onSuccess = { adding = false }
            )
            r == "accounts" -> AccountsScreen(
                onBack = { showAccounts = false },
                onAdd = { adding = true }
            )
            r.startsWith("info|") -> ChatInfoScreen(
                convId = r.removePrefix("info|"),
                onBack = { infoConvId = null },
                onDeleted = {
                    infoConvId = null
                    chatId = null
                }
            )
            r.startsWith("chat|") -> ChatScreen(
                convId = r.removePrefix("chat|"),
                onBack = { chatId = null },
                onOpenInfo = { infoConvId = chatId }
            )
            else -> HomeScreen(
                onOpenChat = { chatId = it },
                onOpenAccounts = { showAccounts = true }
            )
        }
    }
}
