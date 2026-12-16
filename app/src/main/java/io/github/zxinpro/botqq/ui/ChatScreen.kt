package io.github.zxinpro.botqq.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zxinpro.botqq.data.ChatMessage
import io.github.zxinpro.botqq.data.ConvType
import io.github.zxinpro.botqq.runtime.BotRuntime
import io.github.zxinpro.botqq.util.Format
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(convId: String, onBack: () -> Unit, onOpenInfo: () -> Unit) {
    val conversations by BotRuntime.conversations.collectAsState()
    val allMessages by BotRuntime.messages.collectAsState()
    val botName by BotRuntime.botName.collectAsState()
    val botAvatar by BotRuntime.botAvatar.collectAsState()
    val conv = conversations.firstOrNull { it.id == convId }
    val msgs = allMessages[convId].orEmpty()
    val listState = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var menuMsg by remember { mutableStateOf<ChatMessage?>(null) }

    LaunchedEffect(convId) {
        BotRuntime.openConversation(convId)
        if (msgs.isNotEmpty()) listState.scrollToItem(msgs.size - 1)
    }
    DisposableEffect(convId) {
        onDispose { BotRuntime.closeConversation() }
    }
    LaunchedEffect(msgs.size) {
        if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.size - 1)
    }
    BackHandler { onBack() }

    Scaffold(
        containerColor = Color(0xFFF4F5F7),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().background(Color.White).statusBarsPadding().height(52.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        conv?.name ?: "会话", fontSize = 16.sp, fontWeight = FontWeight.Medium,
                        color = QqText, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (conv?.muted == true) "🔕 已开启消息免打扰" else "在线",
                        fontSize = 11.sp, color = QqSubText
                    )
                }
                IconButton(onClick = onOpenInfo) {
                    Icon(Icons.Filled.MoreHoriz, contentDescription = "聊天信息")
                }
            }

            Column(Modifier.weight(1f).fillMaxWidth().imePadding()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    itemsIndexed(msgs) { index, msg ->
                        val prev = if (index > 0) msgs[index - 1] else null
                        if (prev == null || msg.time - prev.time > 5 * 60 * 1000L) {
                            TimeSeparator(msg.time)
                        }
                        MessageRow(
                            msg = msg,
                            showName = conv?.type == ConvType.GROUP,
                            botName = botName,
                            botAvatarUrl = botAvatar,
                            onLongPress = { menuMsg = msg }
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth().background(Color.White)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f)
                            .heightIn(min = 38.dp, max = 120.dp)
                            .clip(RoundedCornerShape(19.dp))
                            .background(QqBg)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        textStyle = TextStyle(fontSize = 15.sp, color = QqText),
                        cursorBrush = SolidColor(QqBlue),
                        decorationBox = { innerTextField ->
                            Box {
                                if (input.isEmpty()) {
                                    Text("发消息…", color = Color(0xFF9E9E9E), fontSize = 15.sp)
                                }
                                innerTextField()
                            }
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val text = input.trim()
                            if (text.isNotEmpty() && !sending) {
                                sending = true
                                scope.launch {
                                    val err = BotRuntime.sendMessage(convId, text)
                                    sending = false
                                    if (err == null) input = "" else snackbar.showSnackbar("发送失败：$err")
                                }
                            }
                        },
                        enabled = input.isNotBlank() && !sending,
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Text(if (sending) "…" else "发送", fontSize = 14.sp)
                    }
                }
            }
        }
    }

    val mm = menuMsg
    if (mm != null) {
        MessageMenuSheet(
            msg = mm,
            onDismiss = { menuMsg = null },
            onCopy = {
                clipboard.setText(AnnotatedString(mm.content))
                menuMsg = null
            },
            onRecall = {
                menuMsg = null
                scope.launch {
                    val err = BotRuntime.recallMessage(convId, mm.id)
                    if (err != null) snackbar.showSnackbar("撤回失败：$err")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageMenuSheet(
    msg: ChatMessage,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onRecall: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(
                "复制", fontSize = 16.sp, color = QqText,
                modifier = Modifier.fillMaxWidth().clickable { onCopy() }
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            )
            if (msg.fromMe && !msg.recalled) {
                Text(
                    "撤回", fontSize = 16.sp, color = QqText,
                    modifier = Modifier.fillMaxWidth().clickable { onRecall() }
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                )
            }
        }
    }
}

@Composable
private fun TimeSeparator(time: Long) {
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Text(Format.chatTimeLabel(time), fontSize = 11.sp, color = Color(0xFFA0A0A0))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageRow(
    msg: ChatMessage,
    showName: Boolean,
    botName: String,
    botAvatarUrl: String,
    onLongPress: () -> Unit
) {
    if (msg.recalled) {
        Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
            Text(
                if (msg.fromMe) "你撤回了一条消息" else "“${msg.senderName}” 撤回了一条消息",
                fontSize = 11.sp, color = Color(0xFFA0A0A0)
            )
        }
        return
    }
    val isMe = msg.fromMe
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isMe) {
            QqAvatar(msg.senderName, msg.senderId, 36.dp, avatarUrl = msg.senderAvatar)
            Spacer(Modifier.width(6.dp))
        }
        Column(horizontalAlignment = if (isMe) Alignment.End else Alignment.Start) {
            if (showName && !isMe) {
                Text(
                    msg.senderName, fontSize = 11.sp, color = QqSubText,
                    modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                )
            }
            val shape = if (isMe) {
                RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp)
            } else {
                RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 16.dp)
            }
            Box(
                Modifier.widthIn(max = 264.dp).clip(shape)
                    .background(if (isMe) QqBlue else Color.White)
                    .combinedClickable(onClick = {}, onLongClick = onLongPress)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    msg.content, fontSize = 15.sp, lineHeight = 21.sp,
                    color = if (isMe) Color.White else QqText
                )
            }
        }
        if (isMe) {
            Spacer(Modifier.width(6.dp))
            QqAvatar(botName.ifBlank { "我" }, "me", 36.dp, avatarUrl = botAvatarUrl)
        }
    }
}
