package io.github.zxinpro.botqq.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import java.io.File
import io.github.zxinpro.botqq.data.ChatMessage
import io.github.zxinpro.botqq.data.MessageMedia
import io.github.zxinpro.botqq.data.ConvType
import io.github.zxinpro.botqq.runtime.BotRuntime
import io.github.zxinpro.botqq.util.Format
import io.github.zxinpro.botqq.util.WavRecorder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    var menuMsg by remember { mutableStateOf<ChatMessage?>(null) }
    val ctx = LocalContext.current
    var sendingMedia by remember { mutableStateOf(false) }
    var showPlus by remember { mutableStateOf(false) }
    var previewImage by remember { mutableStateOf<String?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableStateOf(0) }
    var recordStart by remember { mutableStateOf(0L) }
    var recordFile by remember { mutableStateOf<File?>(null) }
    val recorder = remember { WavRecorder() }

    fun startVoice() {
        val f = File(ctx.cacheDir, "voice_" + System.currentTimeMillis() + ".wav")
        if (recorder.start(f)) {
            recordFile = f
            recordStart = System.currentTimeMillis()
            recordSeconds = 0
            recording = true
        } else {
            scope.launch { snackbar.showSnackbar("无法开始录音") }
        }
    }

    fun finishVoice() {
        recorder.stop()
        recording = false
        val f = recordFile ?: return
        val bytes = runCatching { f.readBytes() }.getOrNull()
        if (bytes == null || bytes.size <= 44) {
            scope.launch { snackbar.showSnackbar("说话时间太短") }
            return
        }
        sendingMedia = true
        scope.launch {
            val err = BotRuntime.sendMedia(convId, bytes, "voice_" + System.currentTimeMillis() + ".wav", "audio/wav")
            sendingMedia = false
            if (err != null) snackbar.showSnackbar("发送失败：$err")
        }
    }

    val recPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startVoice() else scope.launch { snackbar.showSnackbar("需要麦克风权限才能发语音") }
    }

    LaunchedEffect(recording) {
        while (recording) {
            delay(200)
            recordSeconds = ((System.currentTimeMillis() - recordStart) / 1000).toInt()
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !sendingMedia) {
            sendingMedia = true
            scope.launch {
                val err = runCatching { sendUriAsMedia(ctx, convId, uri, true) }.getOrElse { it.message ?: "读取图片失败" }
                sendingMedia = false
                if (err != null) snackbar.showSnackbar("发送失败：$err")
            }
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !sendingMedia) {
            sendingMedia = true
            scope.launch {
                val err = runCatching { sendUriAsMedia(ctx, convId, uri, false) }.getOrElse { it.message ?: "读取文件失败" }
                sendingMedia = false
                if (err != null) snackbar.showSnackbar("发送失败：$err")
            }
        }
    }

    LaunchedEffect(convId) {
        BotRuntime.openConversation(convId)
        if (msgs.isNotEmpty()) listState.scrollToItem(msgs.size - 1)
    }
    DisposableEffect(convId) {
        onDispose { BotRuntime.closeConversation() }
    }
    LaunchedEffect(msgs.size) {
        if (msgs.isEmpty()) return@LaunchedEffect
        val last = msgs.lastIndex
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        // 本来就在底部附近才自动跟到最新（翻历史记录时不打扰）
        if (lastVisible == -1 || lastVisible >= last - 2) {
            if (last - lastVisible > 4) listState.scrollToItem(last) else listState.animateScrollToItem(last)
        }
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
                    itemsIndexed(msgs, key = { _, m -> m.id }, contentType = { _, _ -> "msg" }) { index, msg ->
                        val prev = if (index > 0) msgs[index - 1] else null
                        if (prev == null || msg.time - prev.time > 5 * 60 * 1000L) {
                            TimeSeparator(msg.time)
                        }
                        MessageRow(
                            msg = msg,
                            showName = conv?.type == ConvType.GROUP,
                            botName = botName,
                            botAvatarUrl = botAvatar,
                            onLongPress = { menuMsg = msg },
                            onImageClick = { previewImage = it }
                        )
                    }
                }

                ChatInputBar(
                    recording = recording,
                    recordSeconds = { recordSeconds },
                    sendingMedia = sendingMedia,
                    onStartVoice = {
                        val ok = androidx.core.content.ContextCompat.checkSelfPermission(
                            ctx, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (ok) startVoice() else recPermission.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onStopVoice = { finishVoice() },
                    onPlus = { showPlus = true },
                    onSendText = { text -> BotRuntime.sendMessage(convId, text) },
                    onError = { msg -> scope.launch { snackbar.showSnackbar(msg) } }
                )
            }
        }
    }

    if (showPlus) {
        PlusSheet(
            onDismiss = { showPlus = false },
            onImage = { showPlus = false; imagePicker.launch("image/*") },
            onFile = { showPlus = false; filePicker.launch("*/*") }
        )
    }

    previewImage?.let { url ->
        Dialog(
            onDismissRequest = { previewImage = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                Modifier.fillMaxSize().background(Color.Black).clickable { previewImage = null },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = url, contentDescription = "图片预览",
                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()
                )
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
    onLongPress: () -> Unit,
    onImageClick: (String) -> Unit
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
                val placeholder = msg.content == "[图片]" || msg.content == "[语音]" || msg.content == "[视频]"
                Column {
                    if (msg.content.isNotBlank() && !(placeholder && msg.media.isNotEmpty())) {
                        Text(
                            msg.content, fontSize = 15.sp, lineHeight = 21.sp,
                            color = if (isMe) Color.White else QqText
                        )
                    }
                    for (md in msg.media) {
                        Spacer(Modifier.height(4.dp))
                        MediaContent(md, isMe, onImageClick)
                    }
                }
            }
        }
        if (isMe) {
            Spacer(Modifier.width(6.dp))
            QqAvatar(botName.ifBlank { "我" }, "me", 36.dp, avatarUrl = botAvatarUrl)
        }
    }
}


@Composable
private fun MediaContent(m: MessageMedia, isMe: Boolean, onImageClick: (String) -> Unit) {
    val uriHandler = LocalUriHandler.current
    when (m.kind) {
        "image" -> {
            if (m.url.isNotBlank()) {
                AsyncImage(
                    model = m.url,
                    contentDescription = "图片",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.widthIn(max = 220.dp).clip(RoundedCornerShape(8.dp))
                        .clickable { onImageClick(m.url) }
                )
            } else {
                Text("[图片]", fontSize = 15.sp, color = if (isMe) Color.White else QqText)
            }
        }
        "voice" -> Text("🎤 [语音]", fontSize = 15.sp, color = if (isMe) Color.White else QqText)
        "video" -> Text("🎬 [视频]", fontSize = 15.sp, color = if (isMe) Color.White else QqText)
        else -> {
            Row(
                Modifier.clip(RoundedCornerShape(8.dp))
                    .clickable { if (m.url.isNotBlank()) runCatching { uriHandler.openUri(m.url) } }
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("📄", fontSize = 22.sp)
                Spacer(Modifier.width(6.dp))
                Column {
                    Text(
                        m.name.ifBlank { "文件" }, fontSize = 14.sp,
                        color = if (isMe) Color.White else QqText,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 190.dp)
                    )
                    if (m.size > 0) {
                        Text(
                            formatFileSize(m.size), fontSize = 11.sp,
                            color = if (isMe) Color.White.copy(alpha = 0.85f) else QqSubText
                        )
                    }
                }
            }
        }
    }
}

private fun formatFileSize(size: Long): String = when {
    size >= 1024 * 1024 -> String.format("%.1f MB", size / 1024.0 / 1024.0)
    size >= 1024 -> String.format("%.1f KB", size / 1024.0)
    else -> "$size B"
}

private suspend fun sendUriAsMedia(ctx: Context, convId: String, uri: Uri, isImage: Boolean): String? {
    val cr = ctx.contentResolver
    val mime = cr.getType(uri) ?: if (isImage) "image/*" else "application/octet-stream"
    val (name, bytes) = withContext(kotlinx.coroutines.Dispatchers.IO) {
        var n = ""
        runCatching {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) n = c.getString(0) ?: ""
            }
        }
        if (n.isBlank()) n = "file_" + System.currentTimeMillis()
        val b = cr.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext (n to null)
        n to b
    }
    val data = bytes ?: return "无法读取文件"
    return BotRuntime.sendMedia(convId, data, name, mime)
}


@Composable
private fun ChatInputBar(
    recording: Boolean,
    recordSeconds: () -> Int,
    sendingMedia: Boolean,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onPlus: () -> Unit,
    onSendText: suspend (String) -> String?,
    onError: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun doSend() {
        val text = input.trim()
        if (text.isEmpty() || sending) return
        sending = true
        scope.launch {
            val err = onSendText(text)
            sending = false
            if (err == null) input = "" else onError("发送失败：$err")
        }
    }

    Row(
        Modifier.fillMaxWidth().background(Color.White)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (recording) {
            RecordingRow(seconds = recordSeconds, onStop = onStopVoice)
        } else {
            IconButton(onClick = onStartVoice) {
                Icon(Icons.Filled.Mic, contentDescription = "语音", tint = QqSubText)
            }
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { doSend() }),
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
            if (input.isNotBlank()) {
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = { doSend() },
                    enabled = !sending && !sendingMedia,
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Text(if (sending) "…" else "发送", fontSize = 14.sp)
                }
            } else {
                IconButton(onClick = onPlus) {
                    Icon(Icons.Filled.Add, contentDescription = "更多", tint = QqSubText)
                }
            }
        }
    }
}

@Composable
private fun RowScope.RecordingRow(seconds: () -> Int, onStop: () -> Unit) {
    val s = seconds()
    IconButton(onClick = onStop) {
        Icon(Icons.Filled.Stop, contentDescription = "停止并发送", tint = Color(0xFFE5484D))
    }
    Text(
        "录音中 ${s}s · 点左边按钮停止并发送",
        fontSize = 14.sp, color = Color(0xFFE5484D), modifier = Modifier.weight(1f)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlusSheet(onDismiss: () -> Unit, onImage: () -> Unit, onFile: () -> Unit) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = Color.White) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp)) {
            PlusItem("图片", "🖼️", onImage)
            Spacer(Modifier.width(28.dp))
            PlusItem("文件", "📄", onFile)
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun PlusItem(label: String, emoji: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onClick() }) {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(QqBg),
            contentAlignment = Alignment.Center
        ) {
            Text(emoji, fontSize = 26.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 12.sp, color = QqSubText)
    }
}
