package io.github.zxinpro.botqq.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.animateContentSize
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import java.io.File
import io.github.zxinpro.botqq.R
import io.github.zxinpro.botqq.util.KeyboardState
import io.github.zxinpro.botqq.data.ChatMessage
import io.github.zxinpro.botqq.data.MessageMedia
import io.github.zxinpro.botqq.data.ConvType
import io.github.zxinpro.botqq.runtime.BotRuntime
import io.github.zxinpro.botqq.util.Format
import io.github.zxinpro.botqq.util.WavRecorder
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(convId: String, onBack: () -> Unit, onOpenInfo: () -> Unit) {
    val conversations by BotRuntime.conversations.collectAsState()
    val allMessages by BotRuntime.messages.collectAsState()
    val botName by BotRuntime.botName.collectAsState()
    val botAvatar by BotRuntime.botAvatar.collectAsState()
    val conv = conversations.firstOrNull { it.id == convId }
    val msgs = allMessages[convId].orEmpty()
    val listState = rememberLazyListState()
    // 是否贴底跟随新消息（用户手动滚上去时为 false）
    var stickBottom by remember(convId) { mutableStateOf(true) }
    // 自己发消息 / 点回到底部箭头时，强制滚到底
    var jumpBottom by remember(convId) { mutableStateOf(false) }
    var newBelow by remember(convId) { mutableStateOf(0) }
    var lastCount by remember(convId) { mutableStateOf(-1) }
    val atBottom by remember(convId) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            info.totalItemsCount == 0 || (last != null && last.index >= info.totalItemsCount - 1)
        }
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var menuMsg by remember { mutableStateOf<ChatMessage?>(null) }
    val ctx = LocalContext.current
    var sendingMedia by remember { mutableStateOf(false) }
    var showPlus by remember { mutableStateOf(false) }
    var gallery by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var forwardMsgs by remember { mutableStateOf<List<ChatMessage>?>(null) }
    var unreadAnchor by remember(convId) { mutableStateOf<Int?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var highlightId by remember { mutableStateOf<String?>(null) }
    var playingVideo by remember { mutableStateOf<String?>(null) }
    var atTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var insertText by remember { mutableStateOf<String?>(null) }
    var atMention by remember { mutableStateOf<Pair<String, String>?>(null) }

    fun openGallery(url: String) {
        val urls = msgs.flatMap { it.media }.filter { it.kind == "image" && it.url.isNotBlank() }.map { it.url }
        val idx = urls.indexOf(url).coerceAtLeast(0)
        gallery = urls to idx
    }
    var recording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableStateOf(0) }
    var recordStart by remember { mutableStateOf(0L) }
    var recordFile by remember { mutableStateOf<File?>(null) }
    val recorder = remember { WavRecorder() }

    val recPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scope.launch { snackbar.showSnackbar("已获得麦克风权限，按住麦克风说话即可") }
        else scope.launch { snackbar.showSnackbar("需要麦克风权限才能发语音") }
    }

    fun tryStartVoice(): Boolean {
        val ok = androidx.core.content.ContextCompat.checkSelfPermission(
            ctx, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!ok) {
            recPermission.launch(Manifest.permission.RECORD_AUDIO)
            return false
        }
        val f = File(ctx.cacheDir, "voice_" + System.currentTimeMillis() + ".wav")
        if (recorder.start(f)) {
            recordFile = f
            recordStart = System.currentTimeMillis()
            recordSeconds = 0
            recording = true
            return true
        }
        scope.launch { snackbar.showSnackbar("无法开始录音") }
        return false
    }

    fun releaseVoice() {
        if (!recording) return
        recorder.stop()
        recording = false
        val f = recordFile ?: return
        val dur = recordSeconds
        val bytes = runCatching { f.readBytes() }.getOrNull()
        if (bytes == null || bytes.size <= 44 || dur < 1) {
            f.delete()
            scope.launch { snackbar.showSnackbar("说话时间太短") }
            return
        }
        sendingMedia = true
        scope.launch {
            val err = BotRuntime.sendMedia(convId, bytes, "voice_" + System.currentTimeMillis() + ".wav", "audio/wav", dur)
            sendingMedia = false
            if (err == null) jumpBottom = true else snackbar.showSnackbar("发送失败：$err")
        }
    }

    fun cancelVoice() {
        if (!recording) return
        recorder.stop()
        recording = false
        runCatching { recordFile?.delete() }
        recordFile = null
    }

    LaunchedEffect(recording) {
        while (recording) {
            delay(200)
            recordSeconds = ((System.currentTimeMillis() - recordStart) / 1000).toInt()
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty() && !sendingMedia) {
            sendingMedia = true
            scope.launch {
                var failed = 0
                for (uri in uris) {
                    val err = runCatching { sendUriAsMedia(ctx, convId, uri, true) }.getOrElse { it.message ?: "读取图片失败" }
                    if (err != null) failed++
                }
                sendingMedia = false
                if (failed == 0) jumpBottom = true else snackbar.showSnackbar("有 $failed 张图片发送失败")
            }
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !sendingMedia) {
            sendingMedia = true
            scope.launch {
                val err = runCatching { sendUriAsMedia(ctx, convId, uri, false) }.getOrElse { it.message ?: "读取文件失败" }
                sendingMedia = false
                if (err == null) jumpBottom = true else snackbar.showSnackbar("发送失败：$err")
            }
        }
    }

    LaunchedEffect(convId) {
        val unread = conversations.firstOrNull { it.id == convId }?.unread ?: 0
        if (msgs.isNotEmpty() && unread in 1 until msgs.size) unreadAnchor = msgs.size - unread
        BotRuntime.openConversation(convId)
        if (msgs.isNotEmpty()) listState.scrollToItem(msgs.size - 1)
    }
    DisposableEffect(convId) {
        onDispose { BotRuntime.closeConversation() }
    }
    // 用户滚动停下时判断是否在底部：在底部就继续自动跟随新消息
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) {
                val info = listState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()
                stickBottom = info.totalItemsCount == 0 || (last != null && last.index >= info.totalItemsCount - 1)
            }
        }
    }
    // 新消息：在底部就自动滚到最新；翻历史时右下角出箭头 + 新消息数
    LaunchedEffect(msgs.size) {
        val prev = lastCount
        lastCount = msgs.size
        if (msgs.isEmpty()) return@LaunchedEffect
        if (prev < 0) return@LaunchedEffect
        if (msgs.size > prev) {
            if (stickBottom || jumpBottom) {
                jumpBottom = false
                newBelow = 0
                listState.animateScrollToItem(msgs.lastIndex)
            } else {
                newBelow += msgs.size - prev
            }
        }
    }
    // 回到底部后清掉新消息角标
    LaunchedEffect(atBottom) {
        if (atBottom) newBelow = 0
    }
    // 键盘弹出时，如果本来在底部，保持停在最新消息
    LaunchedEffect(Unit) {
        snapshotFlow { KeyboardState.heightPx > 0 }.collect { visible ->
            if (visible && msgs.isNotEmpty() && stickBottom) {
                delay(140)
                listState.animateScrollToItem(msgs.lastIndex)
            }
        }
    }
    BackHandler {
        if (selectionMode) {
            selectionMode = false
            selectedIds = emptySet()
        } else onBack()
    }
    LaunchedEffect(highlightId) {
        if (highlightId != null) {
            delay(1600)
            highlightId = null
        }
    }
    val imeInsets = WindowInsets.ime

    Scaffold(
        containerColor = QqChatBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().background(QqSurface).statusBarsPadding().height(52.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showSearch) {
                    IconButton(onClick = { showSearch = false; searchQuery = "" }) {
                        Icon(painterResource(R.drawable.ic_qq_back), contentDescription = "退出搜索", tint = QqText)
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 15.sp, color = QqText),
                        cursorBrush = SolidColor(QqBlue),
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(17.dp)).background(QqBg)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        decorationBox = { inner ->
                            Box {
                                if (searchQuery.isEmpty()) Text("搜索聊天记录", fontSize = 14.sp, color = Color(0xFF9E9E9E))
                                inner()
                            }
                        }
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "取消", fontSize = 15.sp, color = QqBlue,
                        modifier = Modifier.clickable { showSearch = false; searchQuery = "" }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                } else if (selectionMode) {
                    IconButton(onClick = { selectionMode = false; selectedIds = emptySet() }) {
                        Icon(painterResource(R.drawable.ic_qq_back), contentDescription = "取消多选", tint = QqText)
                    }
                    Text(
                        "已选 ${selectedIds.size} 项", fontSize = 17.sp, fontWeight = FontWeight.Medium,
                        color = QqText, modifier = Modifier.weight(1f)
                    )
                } else {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_qq_back), contentDescription = "返回", tint = QqText)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            conv?.name ?: "会话", fontSize = 16.sp, fontWeight = FontWeight.Medium,
                            color = QqText, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (conv?.muted == true) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_qq_mute), contentDescription = null,
                                    tint = QqSubText, modifier = Modifier.size(12.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text("消息免打扰", fontSize = 11.sp, color = QqSubText)
                            }
                        } else {
                            val memberCount = conv?.memberNum ?: 0
                            val sub = when {
                                conv?.type == ConvType.GROUP && memberCount > 0 -> "${memberCount}人"
                                conv?.type == ConvType.GROUP -> "群聊"
                                else -> "在线"
                            }
                            Text(sub, fontSize = 11.sp, color = QqSubText)
                        }
                    }
                    IconButton(onClick = { showSearch = true; searchQuery = "" }) {
                        Icon(painterResource(R.drawable.ic_qq_search), contentDescription = "搜索聊天记录", tint = QqText)
                    }
                    IconButton(onClick = onOpenInfo) {
                        Icon(painterResource(R.drawable.ic_qq_more), contentDescription = "聊天信息", tint = QqText)
                    }
                }
            }

            Column(Modifier.weight(1f).fillMaxWidth().keyboardPadding(imeInsets)) {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                if (showSearch) {
                    val q = searchQuery.trim()
                    val results = if (q.isEmpty()) emptyList() else msgs.filter { it.content.contains(q, ignoreCase = true) }.reversed()
                    when {
                        q.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("输入关键词搜索聊天记录", color = QqSubText, fontSize = 13.sp)
                        }
                        results.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("没有找到相关聊天记录", color = QqSubText, fontSize = 13.sp)
                        }
                        else -> LazyColumn(Modifier.fillMaxSize()) {
                            items(results, key = { "s-" + it.id }) { m ->
                                Column(
                                    Modifier.fillMaxWidth().clickable {
                                        showSearch = false
                                        searchQuery = ""
                                        val idx = msgs.indexOfFirst { it.id == m.id }
                                        if (idx >= 0) scope.launch { listState.scrollToItem(idx) }
                                        highlightId = m.id
                                    }.padding(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            m.senderName.ifBlank { if (m.fromMe) "我" else "对方" },
                                            fontSize = 13.sp, color = QqText, fontWeight = FontWeight.Medium
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(Format.chatTimeLabel(m.time), fontSize = 11.sp, color = QqSubText)
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        m.content, fontSize = 13.sp, color = QqSubText,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                } else LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    itemsIndexed(msgs, key = { _, m -> m.id }, contentType = { _, _ -> "msg" }) { index, msg ->
                        val prev = if (index > 0) msgs[index - 1] else null
                        if (prev == null || msg.time - prev.time > 5 * 60 * 1000L) {
                            TimeSeparator(msg.time)
                        }
                        if (unreadAnchor == index) NewMessageDivider()
                        MessageRow(
                            msg = msg,
                            showName = conv?.type == ConvType.GROUP,
                            botName = botName,
                            botAvatarUrl = botAvatar,
                            onLongPress = { menuMsg = msg },
                            onImageClick = { openGallery(it) },
                            selectable = selectionMode,
                            selected = msg.id in selectedIds,
                            onToggleSelect = {
                                selectedIds = if (msg.id in selectedIds) selectedIds - msg.id else selectedIds + msg.id
                            },
                            onQuoteClick = { qid ->
                                val idx = msgs.indexOfFirst { it.id == qid }
                                if (idx >= 0) scope.launch { listState.scrollToItem(idx) }
                            },
                            onRetry = { mid ->
                                scope.launch {
                                    val err = BotRuntime.resendMessage(convId, mid)
                                    if (err != null) snackbar.showSnackbar("重发失败：$err")
                                }
                            },
                            highlighted = highlightId == msg.id,
                            onVideoClick = { playingVideo = it },
                            onAvatarLongPress = { if (conv?.type == ConvType.GROUP && !it.fromMe) atTarget = it }
                        )
                    }
                }

                if (!atBottom && msgs.isNotEmpty()) {
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 12.dp, bottom = 12.dp)
                            .size(42.dp)
                            .shadow(3.dp, CircleShape)
                            .clip(CircleShape)
                            .background(QqSurface)
                            .clickable {
                                jumpBottom = true
                                stickBottom = true
                                newBelow = 0
                                scope.launch { listState.animateScrollToItem(msgs.lastIndex) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_qq_down),
                            contentDescription = "回到底部",
                            tint = QqSubText,
                            modifier = Modifier.size(22.dp)
                        )
                        if (newBelow > 0) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 5.dp, y = (-5).dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF3B30))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    if (newBelow > 99) "99+" else newBelow.toString(),
                                    color = Color.White, fontSize = 9.sp, lineHeight = 11.sp
                                )
                            }
                        }
                    }
                }
                }

                val rt = replyTo
                if (rt != null && !selectionMode) {
                    Row(
                        Modifier.fillMaxWidth().background(QqBg).padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.width(3.dp).height(28.dp).clip(RoundedCornerShape(2.dp)).background(QqBlue))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "引用 ${rt.senderName}：${rt.content.take(30)}",
                            fontSize = 12.sp, color = QqSubText, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { replyTo = null }, modifier = Modifier.size(28.dp)) {
                            Text("✕", fontSize = 14.sp, color = QqSubText)
                        }
                    }
                }
                if (selectionMode) {
                    Row(
                        Modifier.fillMaxWidth().background(QqSurface).padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SelectionAction("复制") {
                            val text = msgs.filter { it.id in selectedIds }.joinToString("\n") { it.content }
                            clipboard.setText(AnnotatedString(text))
                            selectionMode = false
                            selectedIds = emptySet()
                        }
                        SelectionAction("转发") { forwardMsgs = msgs.filter { it.id in selectedIds } }
                        SelectionAction("删除") {
                            val ids = selectedIds.toSet()
                            BotRuntime.deleteMessages(convId, ids)
                            selectionMode = false
                            selectedIds = emptySet()
                        }
                    }
                } else if (!showSearch) ChatInputBar(
                    recording = recording,
                    recordSeconds = { recordSeconds },
                    sendingMedia = sendingMedia,
                    initialText = remember(convId) { BotRuntime.drafts.value[convId].orEmpty() },
                    onTextChange = { BotRuntime.setDraft(convId, it) },
                    injected = insertText,
                    onInjected = { insertText = null },
                    onMicPressStart = { tryStartVoice() },
                    onMicRelease = { releaseVoice() },
                    onMicCancel = { cancelVoice() },
                    onPlus = { showPlus = true },
                    onSendText = { text ->
                        val rt = replyTo
                        replyTo = null
                        val am = atMention
                        atMention = null
                        val useAt = am != null && am.second.isNotBlank() && text.startsWith("@${am.second}")
                        val r = BotRuntime.sendMessage(
                            convId = convId, text = text,
                            quoteSender = rt?.senderName ?: "",
                            quoteText = rt?.content?.take(60) ?: "",
                            quoteId = rt?.id ?: "",
                            atOpenId = if (useAt) am!!.first else "",
                            atName = if (useAt) am!!.second else ""
                        )
                        if (r == null) jumpBottom = true
                        r
                    },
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

    gallery?.let { g ->
        GalleryDialog(
            urls = g.first,
            initialIndex = g.second,
            onDismiss = { gallery = null },
            onSave = { url ->
                scope.launch {
                    val ok = saveImageToGallery(ctx, url)
                    android.widget.Toast.makeText(ctx, if (ok) "已保存到相册" else "保存失败", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    atTarget?.let { t ->
        val sheetState = rememberModalBottomSheetState()
        ModalBottomSheet(onDismissRequest = { atTarget = null }, sheetState = sheetState, containerColor = QqSurface) {
            Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QqAvatar(t.senderName, t.senderId, 40.dp, avatarUrl = t.senderAvatar)
                    Spacer(Modifier.width(10.dp))
                    Text(t.senderName, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = QqText)
                }
                Text(
                    "＠ ${t.senderName}", fontSize = 16.sp, color = QqText,
                    modifier = Modifier.fillMaxWidth().clickable {
                        insertText = "@${t.senderName} "
                        atMention = t.senderId to t.senderName
                        atTarget = null
                    }.padding(horizontal = 20.dp, vertical = 14.dp)
                )
                Text(
                    "复制昵称", fontSize = 16.sp, color = QqText,
                    modifier = Modifier.fillMaxWidth().clickable {
                        clipboard.setText(AnnotatedString(t.senderName))
                        atTarget = null
                    }.padding(horizontal = 20.dp, vertical = 14.dp)
                )
            }
        }
    }

    playingVideo?.let { vurl ->
        Dialog(
            onDismissRequest = { playingVideo = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(
                    factory = { c ->
                        android.widget.VideoView(c).apply {
                            setVideoPath(vurl)
                            val mc = android.widget.MediaController(c)
                            mc.setAnchorView(this)
                            setMediaController(mc)
                            setOnPreparedListener { it.start() }
                            start()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(300.dp).align(Alignment.Center)
                )
                Text(
                    "关闭", color = Color.White, fontSize = 15.sp,
                    modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp)
                        .clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.4f))
                        .clickable { playingVideo = null }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }

    forwardMsgs?.let { fwd ->
        val targets = conversations.filter { it.id != convId }
        val sheetState = rememberModalBottomSheetState()
        ModalBottomSheet(onDismissRequest = { forwardMsgs = null }, sheetState = sheetState, containerColor = QqSurface) {
            Text(
                "转发到", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = QqText,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
                targets.forEach { c ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            forwardMsgs = null
                            selectionMode = false
                            selectedIds = emptySet()
                            scope.launch {
                                var failed = 0
                                for (m in fwd) {
                                    if (m.content.isBlank()) continue
                                    if (BotRuntime.sendMessage(c.id, m.content) != null) failed++
                                }
                                snackbar.showSnackbar(if (failed == 0) "已转发到「${c.name}」" else "转发失败 $failed 条")
                            }
                        }.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ConversationAvatar(c.name, c.targetId, 38.dp, c.avatarUrl, c.groupAvatars, c.type == ConvType.GROUP)
                        Spacer(Modifier.width(10.dp))
                        Text(c.name, fontSize = 15.sp, color = QqText, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            onQuote = {
                replyTo = mm
                menuMsg = null
            },
            onForward = {
                forwardMsgs = listOf(mm)
                menuMsg = null
            },
            onMulti = {
                selectionMode = true
                selectedIds = setOf(mm.id)
                menuMsg = null
            },
            onDelete = {
                BotRuntime.deleteMessages(convId, setOf(mm.id))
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
    onQuote: () -> Unit,
    onForward: () -> Unit,
    onMulti: () -> Unit,
    onDelete: () -> Unit,
    onRecall: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = QqSurface) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MenuItem("复制", R.drawable.ic_qq_copy, onCopy)
            MenuItem("引用", R.drawable.ic_qq_quote, onQuote)
            MenuItem("转发", R.drawable.ic_qq_forward, onForward)
            MenuItem("多选", R.drawable.ic_qq_multi, onMulti)
            MenuItem("删除", R.drawable.ic_qq_delete, onDelete)
            if (msg.fromMe && !msg.recalled && System.currentTimeMillis() - msg.time <= 2 * 60 * 1000L) {
                MenuItem("撤回", R.drawable.ic_qq_back, onRecall)
            }
        }
    }
}

@Composable
private fun MenuItem(label: String, iconRes: Int, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onClick() }.padding(vertical = 4.dp)
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(QqBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(iconRes), contentDescription = label, tint = QqText, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = 11.sp, color = QqSubText)
    }
}

@Composable
private fun NewMessageDivider() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f).height(0.6.dp).background(QqDivider))
        Text(" 以下是新消息 ", fontSize = 11.sp, color = Color(0xFFA0A0A0))
        Box(Modifier.weight(1f).height(0.6.dp).background(QqDivider))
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
    onImageClick: (String) -> Unit,
    selectable: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onQuoteClick: (String) -> Unit = {},
    onRetry: (String) -> Unit = {},
    highlighted: Boolean = false,
    onVideoClick: (String) -> Unit = {},
    onAvatarLongPress: (ChatMessage) -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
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
        Modifier.fillMaxWidth()
            .then(if (selectable) Modifier.clickable { onToggleSelect() } else Modifier)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (selectable) {
            Box(
                Modifier.padding(top = 8.dp, end = 6.dp).size(20.dp).clip(CircleShape)
                    .background(if (selected) QqBlue else QqSurface)
                    .border(1.5.dp, if (selected) QqBlue else Color(0xFFC2C7CE), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
        }
        if (!isMe) {
            Box(
                Modifier.pointerInput(msg.id) {
                    detectTapGestures(onLongPress = { onAvatarLongPress(msg) })
                }
            ) {
                QqAvatar(msg.senderName, msg.senderId, 36.dp, avatarUrl = msg.senderAvatar)
            }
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
                    .then(if (highlighted) Modifier.border(2.dp, Color(0xFFFFB300), shape) else Modifier)
                    .background(if (isMe) QqBlue else QqSurface)
                    .combinedClickable(onClick = {}, onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPress()
                    })
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                val placeholder = msg.content == "[图片]" || msg.content == "[语音]" || msg.content == "[视频]"
                Column {
                    if (msg.quoteSender.isNotBlank() || msg.quoteText.isNotBlank()) {
                        Column(
                            Modifier.padding(bottom = 5.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isMe) Color.White.copy(alpha = 0.18f) else QqBg)
                                .clickable { onQuoteClick(msg.quoteId) }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                "${msg.quoteSender}：${msg.quoteText}",
                                fontSize = 11.sp, lineHeight = 15.sp,
                                color = if (isMe) Color.White.copy(alpha = 0.85f) else QqSubText,
                                maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (msg.content.isNotBlank() && !(placeholder && msg.media.isNotEmpty())) {
                        Text(
                            msg.content, fontSize = 15.sp, lineHeight = 21.sp,
                            color = if (isMe) Color.White else QqText
                        )
                    }
                    for (md in msg.media) {
                        Spacer(Modifier.height(4.dp))
                        MediaContent(md, isMe, onImageClick, onVideoClick)
                    }
                }
            }
        }
        if (isMe) {
            when (msg.status) {
                "sending" -> {
                    CircularProgressIndicator(
                        Modifier.align(Alignment.CenterVertically).size(14.dp),
                        strokeWidth = 1.6.dp, color = QqSubText
                    )
                    Spacer(Modifier.width(4.dp))
                }
                "failed" -> {
                    Box(
                        Modifier.align(Alignment.CenterVertically).size(18.dp).clip(CircleShape)
                            .background(Color(0xFFE5484D)).clickable { onRetry(msg.id) },
                        contentAlignment = Alignment.Center
                    ) { Text("!", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(4.dp))
                }
            }
            Spacer(Modifier.width(6.dp))
            QqAvatar(botName.ifBlank { "我" }, "me", 36.dp, avatarUrl = botAvatarUrl)
        }
    }
}


@Composable
private fun MediaContent(m: MessageMedia, isMe: Boolean, onImageClick: (String) -> Unit, onVideoClick: (String) -> Unit) {
    val uriHandler = LocalUriHandler.current
    when (m.kind) {
        "image" -> {
            if (m.url.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = m.url,
                    contentDescription = "图片",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.widthIn(max = 220.dp)
                        .animateContentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onImageClick(m.url) }
                ) {
                    when (val st = painter.state) {
                        is AsyncImagePainter.State.Success -> SubcomposeAsyncImageContent()
                        is AsyncImagePainter.State.Error -> Box(
                            Modifier.size(150.dp).background(
                                if (isMe) Color.White.copy(alpha = 0.2f) else Color(0xFFE6E9ED)
                            ),
                            contentAlignment = Alignment.Center
                        ) { Text("图片加载失败", fontSize = 12.sp, color = if (isMe) Color.White else QqSubText) }
                        else -> Box(
                            Modifier.size(150.dp).background(
                                if (isMe) Color.White.copy(alpha = 0.18f) else Color(0xFFE6E9ED)
                            )
                        )
                    }
                }
            } else {
                Text("[图片]", fontSize = 15.sp, color = if (isMe) Color.White else QqText)
            }
        }
        "voice" -> VoiceBubble(m, isMe)
        "video" -> Row(
            Modifier.clip(RoundedCornerShape(8.dp))
                .clickable { if (m.url.isNotBlank()) onVideoClick(m.url) }
                .padding(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(width = 120.dp, height = 68.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF2B2F36)),
                contentAlignment = Alignment.Center
            ) { Text("▶", color = Color.White, fontSize = 22.sp) }
            Spacer(Modifier.width(6.dp))
            Column {
                Text("视频", fontSize = 14.sp, color = if (isMe) Color.White else QqText)
                if (m.size > 0) {
                    Text(formatFileSize(m.size), fontSize = 11.sp, color = if (isMe) Color.White.copy(alpha = 0.85f) else QqSubText)
                }
            }
        }
        else -> FileBubble(m, isMe)
    }
}

@Composable
private fun FileBubble(m: MessageMedia, isMe: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember(m.url) { mutableStateOf(false) }
    var saved by remember(m.url) { mutableStateOf<File?>(null) }
    val textColor = if (isMe) Color.White else QqText
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable {
            if (busy) return@clickable
            val local = saved
            if (local != null && local.exists()) {
                openLocalFile(ctx, local)
                return@clickable
            }
            if (m.url.startsWith("file://")) {
                val f = File(Uri.parse(m.url).path ?: "")
                if (f.exists()) openLocalFile(ctx, f)
                return@clickable
            }
            if (m.url.isBlank()) return@clickable
            scope.launch {
                busy = true
                val f = downloadFile(ctx, m.url, m.name)
                busy = false
                if (f != null) {
                    saved = f
                    openLocalFile(ctx, f)
                } else {
                    android.widget.Toast.makeText(ctx, "下载失败", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }.padding(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("📄", fontSize = 22.sp)
        Spacer(Modifier.width(6.dp))
        Column {
            Text(
                m.name.ifBlank { "文件" }, fontSize = 14.sp, color = textColor,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 190.dp)
            )
            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(10.dp), strokeWidth = 1.4.dp, color = if (isMe) Color.White else QqSubText)
                    Spacer(Modifier.width(4.dp))
                    Text("下载中…", fontSize = 11.sp, color = if (isMe) Color.White.copy(alpha = 0.85f) else QqSubText)
                }
            } else if (m.size > 0) {
                Text(
                    formatFileSize(m.size), fontSize = 11.sp,
                    color = if (isMe) Color.White.copy(alpha = 0.85f) else QqSubText
                )
            }
        }
    }
}

private suspend fun downloadFile(ctx: Context, url: String, name: String): File? = withContext(Dispatchers.IO) {
    try {
        val dir = File(ctx.filesDir, "dl")
        dir.mkdirs()
        val safe = name.ifBlank { "file" }.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val out = File(dir, System.currentTimeMillis().toString() + "_" + safe)
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 60000
        conn.connect()
        if (conn.responseCode !in 200..299) return@withContext null
        conn.inputStream.use { ins ->
            out.outputStream().use { o ->
                val buf = ByteArray(8192)
                while (true) {
                    val r = ins.read(buf)
                    if (r < 0) break
                    o.write(buf, 0, r)
                }
            }
        }
        out
    } catch (e: Exception) {
        null
    }
}

private fun openLocalFile(ctx: Context, f: File) {
    try {
        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(i)
    } catch (e: Exception) {
        android.widget.Toast.makeText(ctx, "没有可以打开这个文件的应用", android.widget.Toast.LENGTH_SHORT).show()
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
    initialText: String = "",
    onTextChange: (String) -> Unit = {},
    injected: String? = null,
    onInjected: () -> Unit = {},
    onMicPressStart: () -> Boolean,
    onMicRelease: () -> Unit,
    onMicCancel: () -> Unit,
    onPlus: () -> Unit,
    onSendText: suspend (String) -> String?,
    onError: (String) -> Unit
) {
    var input by remember { mutableStateOf(initialText) }
    var sending by remember { mutableStateOf(false) }
    var showEmoji by remember { mutableStateOf(false) }

    LaunchedEffect(injected) {
        if (!injected.isNullOrEmpty()) {
            input = input + injected
            onTextChange(input)
            onInjected()
        }
    }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val micStart by rememberUpdatedState(onMicPressStart)
    val micRelease by rememberUpdatedState(onMicRelease)
    val micCancel by rememberUpdatedState(onMicCancel)

    fun doSend() {
        val text = input.trim()
        if (text.isEmpty()) return
        // QQ 逻辑：点发送立刻清空输入框，不等网络返回（气泡自己显示发送中）
        input = ""
        showEmoji = false
        onTextChange("")
        scope.launch {
            val err = onSendText(text)
            if (err != null) onError("发送失败：$err")
        }
    }

    Column(Modifier.fillMaxWidth().background(QqSurface)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 语音：按住说话，松开发送，上滑取消（和 QQ 一样）
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val started = micStart()
                            if (!started) return@awaitEachGesture
                            var canceled = false
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                if (down.position.y - ch.position.y > 90.dp.toPx()) canceled = true
                                ch.consume()
                            }
                            if (canceled) micCancel() else micRelease()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_qq_mic),
                    contentDescription = "按住说话",
                    tint = if (recording) Color(0xFFE5484D) else QqSubText
                )
            }
            if (recording) {
                Box(
                    Modifier.weight(1f).heightIn(min = 38.dp).clip(RoundedCornerShape(19.dp)).background(QqBg),
                    contentAlignment = Alignment.CenterStart
                ) {
                    RecordingHint(seconds = recordSeconds)
                }
            } else {
                BasicTextField(
                    value = input,
                    onValueChange = { input = it; onTextChange(it) },
                    maxLines = 5,
                    modifier = Modifier.weight(1f)
                        .heightIn(min = 38.dp, max = 120.dp)
                        .clip(RoundedCornerShape(19.dp))
                        .background(QqBg)
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                        .onFocusChanged { if (it.isFocused) showEmoji = false },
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
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Text("发送", fontSize = 14.sp)
                    }
                } else {
                    IconButton(onClick = {
                        showEmoji = !showEmoji
                        if (showEmoji) focusManager.clearFocus()
                    }) {
                        Icon(painterResource(R.drawable.ic_qq_emoji), contentDescription = "表情", tint = QqSubText)
                    }
                    IconButton(onClick = { showEmoji = false; onPlus() }) {
                        Icon(painterResource(R.drawable.ic_qq_plus), contentDescription = "更多", tint = QqSubText)
                    }
                }
            }
        }
        if (showEmoji && !recording) {
            EmojiPanel(onPick = { input = input + it })
        }
    }
}

@Composable
private fun RecordingHint(seconds: () -> Int) {
    val s = seconds()
    Text(
        "🎙 录音中 ${s}s · 松开发送，上滑取消",
        fontSize = 14.sp, color = Color(0xFFE5484D), modifier = Modifier.padding(horizontal = 12.dp)
    )
}

private val CHAT_EMOJIS = listOf(
    "😊", "😂", "🤣", "😍", "😘", "😜", "😎", "🤔", "😏", "🙄", "😴", "😭",
    "😡", "😱", "😳", "😅", "🤭", "😋", "🤗", "😤", "👍", "👎", "👌", "✌️",
    "🙏", "👏", "💪", "🤝", "❤️", "💔", "🎉", "🎁", "🌹", "☕", "🍺", "🍉",
    "⚡", "💣", "🌙", "☀️", "🐷", "🐶", "🐱", "🤡", "💀", "👻", "🙈", "🙉"
)

@Composable
private fun EmojiPanel(onPick: (String) -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(QqSurface).padding(top = 4.dp, bottom = 8.dp)
            .heightIn(max = 200.dp).verticalScroll(rememberScrollState())
    ) {
        CHAT_EMOJIS.chunked(8).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { e ->
                    Box(
                        Modifier.weight(1f).height(42.dp).clickable { onPick(e) },
                        contentAlignment = Alignment.Center
                    ) { Text(e, fontSize = 24.sp) }
                }
                repeat(8 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SelectionAction(label: String, onClick: () -> Unit) {
    Text(
        label, fontSize = 15.sp, color = QqText,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 6.dp)
    )
}

@Composable
private fun VoiceBubble(m: MessageMedia, isMe: Boolean) {
    var playing by remember(m.url) { mutableStateOf(false) }
    var player by remember(m.url) { mutableStateOf<android.media.MediaPlayer?>(null) }
    DisposableEffect(m.url) {
        onDispose { runCatching { player?.release() } }
    }
    Row(
        Modifier.clip(RoundedCornerShape(6.dp))
            .clickable {
                if (playing) {
                    runCatching { player?.stop(); player?.release() }
                    player = null
                    playing = false
                } else if (m.url.isNotBlank()) {
                    runCatching {
                        val mp = android.media.MediaPlayer()
                        mp.setDataSource(m.url)
                        mp.setOnPreparedListener {
                            it.start()
                            playing = true
                        }
                        mp.setOnCompletionListener {
                            playing = false
                            runCatching { it.release() }
                            player = null
                        }
                        mp.setOnErrorListener { _, _, _ ->
                            playing = false
                            true
                        }
                        mp.prepareAsync()
                        player = mp
                    }.onFailure { playing = false }
                }
            }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (playing) "⏸ 语音播放中…" else ("▶ 语音" + if (m.durationSec > 0) " ${m.durationSec}″" else ""),
            fontSize = 15.sp, color = if (isMe) Color.White else QqText
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryDialog(
    urls: List<String>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val pager = rememberPagerState(initialPage = initialIndex, pageCount = { urls.size })
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                ZoomableImage(urls[page], onTap = onDismiss)
            }
            if (urls.size > 1) {
                Text(
                    "${pager.currentPage + 1} / ${urls.size}",
                    color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 14.dp)
                )
            }
            Text(
                "保存", color = Color.White, fontSize = 15.sp,
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp)
                    .clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.4f))
                    .clickable { onSave(urls[pager.currentPage]) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun ZoomableImage(url: String, onTap: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val ns = (scale * zoomChange).coerceIn(1f, 4f)
        scale = ns
        offset = if (ns <= 1f) Offset.Zero else Offset(offset.x + panChange.x, offset.y + panChange.y)
    }
    Box(
        Modifier.fillMaxSize()
            .transformable(transformState)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else scale = 2.5f
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = url, contentDescription = "图片预览", contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
        )
    }
}

private suspend fun saveImageToGallery(ctx: Context, url: String): Boolean = withContext(Dispatchers.IO) {
    try {
        val bytes: ByteArray = if (url.startsWith("file://")) {
            File(Uri.parse(url).path ?: "").readBytes()
        } else {
            java.net.URL(url).openStream().use { it.readBytes() }
        }
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            val cv = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "botqq_" + System.currentTimeMillis() + ".jpg")
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/BotQQ")
                put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
                ?: return@withContext false
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            cv.clear()
            cv.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
            ctx.contentResolver.update(uri, cv, null, null)
            true
        } else {
            val dir = File(ctx.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES), "BotQQ")
            dir.mkdirs()
            File(dir, "botqq_" + System.currentTimeMillis() + ".jpg").writeBytes(bytes)
            true
        }
    } catch (e: Exception) {
        false
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlusSheet(onDismiss: () -> Unit, onImage: () -> Unit, onFile: () -> Unit) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = QqSurface) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp)) {
            PlusItem("图片", R.drawable.ic_qq_image, onImage)
            Spacer(Modifier.width(28.dp))
            PlusItem("文件", R.drawable.ic_qq_file, onFile)
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun PlusItem(label: String, iconRes: Int, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onClick() }) {
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(QqBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(iconRes), contentDescription = label, tint = QqSubText, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 12.sp, color = QqSubText)
    }
}


/** 软键盘底部留白：优先系统 IME insets，个别机型拿不到时用 windowVisibleDisplayFrame 算出的高度兜底。 */
private fun Modifier.keyboardPadding(ime: WindowInsets): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val imeBottom = ime.getBottom(this).coerceAtLeast(0)
        val kb = KeyboardState.heightPx.coerceAtLeast(0)
        val maxH = constraints.maxHeight
        if (maxH == Constraints.Infinity) {
            val p = measurable.measure(constraints)
            layout(p.width, p.height) { p.placeRelative(0, 0) }
        } else {
            val pad = maxOf(imeBottom, kb).coerceAtMost(maxH)
            val childMax = (maxH - pad).coerceAtLeast(0)
            // 注意：Column 的 weight 会给固定高度（minHeight == maxHeight），
            // 直接 copy(maxHeight=...) 会让 minHeight > maxHeight 直接崩，所以 minHeight 必须归零
            val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = childMax))
            layout(p.width, p.height + pad) { p.placeRelative(0, 0) }
        }
    }
)
