package io.github.zxinpro.botqq.runtime

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import io.github.zxinpro.botqq.MainActivity
import io.github.zxinpro.botqq.R
import io.github.zxinpro.botqq.data.Account
import io.github.zxinpro.botqq.data.ChatMessage
import io.github.zxinpro.botqq.data.ConvDetail
import io.github.zxinpro.botqq.data.ConvType
import io.github.zxinpro.botqq.data.Conversation
import io.github.zxinpro.botqq.data.MessageMedia
import io.github.zxinpro.botqq.data.Store
import io.github.zxinpro.botqq.net.AstrBotApi
import io.github.zxinpro.botqq.net.QqApi
import io.github.zxinpro.botqq.util.Format
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** 应用运行时：多账号、会话/消息状态、QQ 网关连接、收发消息。 */
object BotRuntime {
    private var appContext: Context? = null
    private var store: Store? = null
    private var gateway: Gateway? = null
    private var activeConvId: String? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _connState = MutableStateFlow(ConnState.DISCONNECTED)
    val connState: StateFlow<ConnState> = _connState.asStateFlow()

    private val _loggedIn = MutableStateFlow(false)
    val loggedIn: StateFlow<Boolean> = _loggedIn.asStateFlow()

    private val _accounts = MutableStateFlow<List<Account>>(emptyList())
    val accounts: StateFlow<List<Account>> = _accounts.asStateFlow()

    private val _currentAppId = MutableStateFlow("")
    val currentAppId: StateFlow<String> = _currentAppId.asStateFlow()

    private val _botName = MutableStateFlow("")
    val botName: StateFlow<String> = _botName.asStateFlow()

    private val _botAvatar = MutableStateFlow("")
    val botAvatar: StateFlow<String> = _botAvatar.asStateFlow()

    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()

    private val _messages = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    val messages: StateFlow<Map<String, List<ChatMessage>>> = _messages.asStateFlow()

    val openConvRequest = MutableStateFlow<String?>(null)

    val appId: String get() = _currentAppId.value

    fun init(context: Context) {
        if (store != null) return
        val app = context.applicationContext
        appContext = app
        val s = Store(app)
        s.load()
        store = s
        createChannels(app)
        publishAccounts()
        _loggedIn.value = s.accounts.isNotEmpty()
        publish()
        startAstrBotLoop()
    }

    private fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel("botqq_service", "后台连接", NotificationManager.IMPORTANCE_LOW)
            )
            nm.createNotificationChannel(
                NotificationChannel("botqq_messages", "新消息", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    private fun publishAccounts() {
        val s = store ?: return
        _accounts.value = s.accounts.toList()
        _currentAppId.value = s.currentAppId
        val cur = s.accounts.firstOrNull { it.appId == s.currentAppId }
        _botName.value = cur?.botName ?: ""
        _botAvatar.value = cur?.botAvatar ?: ""
    }

    private fun publish() {
        val s = store ?: return
        _conversations.value = s.conversations.sortedWith(
            compareByDescending<Conversation> { it.pinned }.thenByDescending { it.lastTime }
        )
        _messages.value = s.messages.mapValues { it.value.toList() }
    }

    /** 用 AppID + AppSecret 登录（或添加账号并切换）；成功返回 null，失败返回错误文案。 */
    suspend fun login(appId: String, secret: String): String? {
        val s = store ?: return "内部错误：未初始化"
        _connState.value = ConnState.CONNECTING
        return try {
            val id = appId.trim()
            val key = secret.trim()
            val tokenResult = withContext(Dispatchers.IO) { QqApi.getAccessToken(id, key) }
            val profile = withContext(Dispatchers.IO) { QqApi.getProfile(tokenResult.token) }
            val acc = Account(
                appId = id,
                secret = key,
                token = tokenResult.token,
                tokenExpireAt = System.currentTimeMillis() + tokenResult.expiresIn * 1000L,
                botName = profile.username.ifBlank { "机器人" },
                botAvatar = profile.avatar
            )
            gateway?.stop()
            gateway = null
            activeConvId = null
            s.saveData()
            s.upsertAccount(acc)
            if (s.currentAppId != id) {
                s.switchAccount(id)
            } else {
                s.saveAccounts()
                publish()
            }
            publishAccounts()
            _loggedIn.value = true
            startGateway()
            null
        } catch (e: Exception) {
            _connState.value = ConnState.DISCONNECTED
            e.message ?: "登录失败"
        }
    }

    /** 切换到另一个已登录的账号。 */
    fun switchAccount(appId: String) {
        val s = store ?: return
        if (appId == s.currentAppId) return
        gateway?.stop()
        gateway = null
        _connState.value = ConnState.DISCONNECTED
        activeConvId = null
        s.switchAccount(appId)
        publishAccounts()
        publish()
        startGateway()
    }

    /** 移除账号；如果移除的是当前账号，会自动切到剩下的第一个账号。 */
    fun removeAccount(appId: String) {
        val s = store ?: return
        val wasCurrent = s.currentAppId == appId
        if (wasCurrent) {
            gateway?.stop()
            gateway = null
            activeConvId = null
        }
        s.removeAccount(appId)
        publishAccounts()
        if (s.accounts.isEmpty()) {
            _loggedIn.value = false
            _connState.value = ConnState.DISCONNECTED
        } else if (wasCurrent) {
            _connState.value = ConnState.DISCONNECTED
            startGateway()
        }
        publish()
    }

    fun logout() {
        removeAccount(_currentAppId.value)
    }

    fun reconnect() {
        gateway?.stop()
        gateway = null
        startGateway()
    }

    /** 由前台服务调用：确保连接在跑。 */
    fun ensureStarted() {
        val s = store ?: return
        val cur = s.accounts.firstOrNull { it.appId == s.currentAppId } ?: return
        if (cur.appId.isBlank() || cur.secret.isBlank()) return
        if (gateway == null) startGateway()
    }

    private fun startGateway() {
        if (store == null) return
        val g = Gateway(
            scope = scope,
            tokenProvider = { accessToken() },
            gatewayUrlProvider = { withContext(Dispatchers.IO) { QqApi.getGateway(accessToken()) } },
            onEvent = { t, d -> handleEvent(t, d) },
            onState = { _connState.value = it }
        )
        gateway = g
        g.start()
    }

    private suspend fun accessToken(): String {
        val s = store ?: throw IllegalStateException("未初始化")
        val i = s.accounts.indexOfFirst { it.appId == s.currentAppId }
        if (i < 0) throw IllegalStateException("未登录")
        val acc = s.accounts[i]
        if (acc.token.isNotBlank() && System.currentTimeMillis() < acc.tokenExpireAt - 60_000L) {
            return acc.token
        }
        val res = withContext(Dispatchers.IO) { QqApi.getAccessToken(acc.appId, acc.secret) }
        s.accounts[i] = acc.copy(
            token = res.token,
            tokenExpireAt = System.currentTimeMillis() + res.expiresIn * 1000L
        )
        s.saveAccounts()
        return res.token
    }

    // ---------------- 事件处理 ----------------

    private fun handleEvent(t: String, d: JSONObject) {
        when (t) {
            "C2C_MESSAGE_CREATE" -> {
                val author = d.optJSONObject("author")
                val openid = author?.optString("user_openid").orEmpty()
                    .ifBlank { author?.optString("id").orEmpty() }
                if (openid.isBlank()) return
                val username = author?.optString("username").orEmpty()
                val avatar = author?.optString("avatar").orEmpty()
                val name = username.ifBlank { "用户 " + Format.tail(openid) }
                incoming("c2c:$openid", ConvType.C2C, openid, name, openid, name, avatar, d)
            }
            "GROUP_AT_MESSAGE_CREATE", "GROUP_MESSAGE_CREATE" -> {
                val gid = d.optString("group_openid")
                if (gid.isBlank()) return
                val author = d.optJSONObject("author")
                val memberId = author?.optString("member_openid").orEmpty()
                    .ifBlank { author?.optString("id").orEmpty() }
                val nickname = author?.optString("member_nickname").orEmpty()
                    .ifBlank { author?.optString("username").orEmpty() }
                val avatar = author?.optString("avatar").orEmpty()
                incoming(
                    "group:$gid", ConvType.GROUP, gid, "群聊 " + Format.tail(gid),
                    memberId, nickname.ifBlank { "群友" }, avatar, d
                )
            }
            "DIRECT_MESSAGE_CREATE" -> {
                val guildId = d.optString("guild_id")
                if (guildId.isBlank()) return
                val author = d.optJSONObject("author")
                val uid = author?.optString("id").orEmpty()
                val uname = author?.optString("username").orEmpty().ifBlank { "用户 " + Format.tail(uid) }
                val avatar = author?.optString("avatar").orEmpty()
                incoming("dm:$guildId", ConvType.DM, guildId, uname, uid, uname, avatar, d)
            }
            else -> Unit
        }
    }

    private fun incoming(
        convId: String,
        type: ConvType,
        targetId: String,
        convName: String,
        senderId: String,
        senderName: String,
        senderAvatar: String,
        d: JSONObject
    ) {
        val s = store ?: return
        val msgId = d.optString("id").ifBlank { UUID.randomUUID().toString() }
        val existing = s.messages[convId]
        if (existing != null && existing.any { it.id == msgId }) return

        val time = Format.parseRfc3339(d.optString("timestamp"))
        val media = parseAttachments(d)
        val rawContent = d.optString("content").trim()
        val content = rawContent.ifBlank {
            when {
                media.any { it.kind == "image" } -> "[图片]"
                media.any { it.kind == "video" } -> "[视频]"
                media.any { it.kind == "voice" } -> "[语音]"
                media.isNotEmpty() -> "[文件] " + media.first().name
                else -> "[非文本消息]"
            }
        }
        val msg = ChatMessage(msgId, convId, senderId, senderName, content, time, false, senderAvatar, media = media)

        val list = s.messages.getOrPut(convId) { mutableListOf() }
        list.add(msg)
        while (list.size > MAX_MESSAGES_PER_CONV) list.removeAt(0)

        val isActive = activeConvId == convId
        val i = s.conversations.indexOfFirst { it.id == convId }
        val updated: Conversation
        if (i < 0) {
            updated = Conversation(
                id = convId, type = type, targetId = targetId, name = convName,
                lastText = content, lastTime = time, unread = if (isActive) 0 else 1,
                lastMsgId = msgId, lastMsgTime = time, replySeq = 0,
                avatarUrl = if (type == ConvType.GROUP) "" else senderAvatar,
                groupAvatars = if (type == ConvType.GROUP && senderAvatar.isNotBlank()) listOf(senderAvatar) else emptyList()
            )
            s.conversations.add(updated)
        } else {
            val c = s.conversations[i]
            val finalName = when (type) {
                ConvType.GROUP -> if (c.name.isNotBlank() && !c.name.startsWith("群聊 ")) c.name else convName
                ConvType.C2C -> if (convName.startsWith("用户 ") && c.name.isNotBlank() && !c.name.startsWith("用户 ")) c.name else convName
                ConvType.DM -> convName.ifBlank { c.name }
            }
            updated = c.copy(
                name = finalName,
                lastText = content,
                lastTime = time,
                unread = if (isActive) 0 else c.unread + 1,
                lastMsgId = msgId,
                lastMsgTime = time,
                replySeq = 0,
                avatarUrl = if (type != ConvType.GROUP && senderAvatar.isNotBlank()) senderAvatar else c.avatarUrl,
                groupAvatars = if (type == ConvType.GROUP && senderAvatar.isNotBlank())
                    (c.groupAvatars + senderAvatar).distinct().take(4) else c.groupAvatars
            )
            s.conversations[i] = updated
        }
        publish()
        s.saveData()
        if (!isActive && !updated.muted) notifyMessage(convId, updated.name, content)

        if (!updated.infoFetched) {
            when (type) {
                ConvType.GROUP -> fetchGroupInfo(convId, targetId)
                ConvType.C2C -> fetchUserInfo(convId, targetId)
                ConvType.DM -> Unit
            }
        }
    }

    private fun fetchGroupInfo(convId: String, groupOpenId: String) {
        scope.launch {
            val s = store ?: return@launch
            val idx = s.conversations.indexOfFirst { it.id == convId }
            if (idx < 0 || s.conversations[idx].infoFetched) return@launch
            try {
                val tok = accessToken()
                val info = withContext(Dispatchers.IO) { QqApi.getGroupInfo(tok, groupOpenId) }
                val j = s.conversations.indexOfFirst { it.id == convId }
                if (j >= 0) {
                    val c = s.conversations[j]
                    s.conversations[j] = c.copy(name = info.name.ifBlank { c.name }, infoFetched = true)
                }
            } catch (e: Exception) {
                val j = s.conversations.indexOfFirst { it.id == convId }
                if (j >= 0) s.conversations[j] = s.conversations[j].copy(infoFetched = true)
            }
            publish()
            s.saveData()
        }
    }

    private fun fetchUserInfo(convId: String, openid: String) {
        scope.launch {
            val s = store ?: return@launch
            val idx = s.conversations.indexOfFirst { it.id == convId }
            if (idx < 0 || s.conversations[idx].infoFetched) return@launch
            try {
                val tok = accessToken()
                val info = withContext(Dispatchers.IO) { QqApi.getUserInfo(tok, openid) }
                val j = s.conversations.indexOfFirst { it.id == convId }
                if (j >= 0) {
                    val c = s.conversations[j]
                    s.conversations[j] = c.copy(
                        name = info.username.ifBlank { c.name },
                        avatarUrl = info.avatar.ifBlank { c.avatarUrl },
                        infoFetched = true
                    )
                }
            } catch (e: Exception) {
                val j = s.conversations.indexOfFirst { it.id == convId }
                if (j >= 0) s.conversations[j] = s.conversations[j].copy(infoFetched = true)
            }
            publish()
            s.saveData()
        }
    }

    // ---------------- 会话状态 / 管理 ----------------

    fun openConversation(convId: String) {
        activeConvId = convId
        val s = store ?: return
        val i = s.conversations.indexOfFirst { it.id == convId }
        if (i >= 0 && s.conversations[i].unread != 0) {
            s.conversations[i] = s.conversations[i].copy(unread = 0)
            publish()
            s.saveData()
        }
        cancelNotification(convId)
    }

    fun closeConversation() {
        activeConvId = null
    }

    private fun mutateConversation(convId: String, transform: (Conversation) -> Conversation) {
        val s = store ?: return
        val i = s.conversations.indexOfFirst { it.id == convId }
        if (i < 0) return
        s.conversations[i] = transform(s.conversations[i])
        publish()
        s.saveData()
    }

    fun toggleMute(convId: String) = mutateConversation(convId) { it.copy(muted = !it.muted) }

    fun togglePin(convId: String) = mutateConversation(convId) { it.copy(pinned = !it.pinned) }

    fun deleteConversation(convId: String) {
        val s = store ?: return
        s.conversations.removeAll { it.id == convId }
        s.messages.remove(convId)
        publish()
        s.saveData()
        cancelNotification(convId)
    }

    fun clearMessages(convId: String) {
        val s = store ?: return
        s.messages[convId] = mutableListOf()
        val i = s.conversations.indexOfFirst { it.id == convId }
        if (i >= 0) {
            s.conversations[i] = s.conversations[i].copy(
                lastText = "", unread = 0, lastMsgId = null, lastMsgTime = 0L, replySeq = 0
            )
        }
        publish()
        s.saveData()
    }

    /** 读取会话详情（用户信息 / 群信息），顺便刷新会话名和头像。 */
    suspend fun fetchConvDetail(convId: String): ConvDetail {
        val s = store ?: return ConvDetail(error = "未初始化")
        val conv = s.conversations.firstOrNull { it.id == convId } ?: return ConvDetail(error = "会话不存在")
        return try {
            val token = accessToken()
            when (conv.type) {
                ConvType.C2C -> {
                    val info = withContext(Dispatchers.IO) { QqApi.getUserInfo(token, conv.targetId) }
                    mutateConversation(convId) {
                        it.copy(
                            name = info.username.ifBlank { it.name },
                            avatarUrl = info.avatar.ifBlank { it.avatarUrl },
                            infoFetched = true
                        )
                    }
                    ConvDetail(
                        lines = listOf(
                            "昵称" to info.username.ifBlank { "—" },
                            "主动消息" to if (info.allowProactiveMsg) "已开启" else "未开启",
                            "OpenID" to conv.targetId
                        )
                    )
                }
                ConvType.GROUP -> {
                    val info = withContext(Dispatchers.IO) { QqApi.getGroupInfo(token, conv.targetId) }
                    mutateConversation(convId) {
                        it.copy(name = info.name.ifBlank { it.name }, infoFetched = true)
                    }
                    val lines = mutableListOf<Pair<String, String>>()
                    lines.add("群名称" to info.name.ifBlank { "—" })
                    if (info.fingerMemo.isNotBlank()) lines.add("群简介" to info.fingerMemo)
                    if (info.classText.isNotBlank()) lines.add("群分类" to info.classText)
                    if (info.tags.isNotEmpty()) lines.add("群标签" to info.tags.joinToString(" / "))
                    if (info.memberNum > 0) lines.add("成员数" to info.memberNum.toString())
                    if (info.ownerOpenid.isNotBlank()) lines.add("群主 OpenID" to info.ownerOpenid)
                    lines.add("群 OpenID" to conv.targetId)
                    ConvDetail(lines = lines)
                }
                ConvType.DM -> ConvDetail(lines = listOf("频道私信" to conv.targetId))
            }
        } catch (e: Exception) {
            ConvDetail(error = "获取资料失败：${e.message ?: "未知错误"}")
        }
    }

    // ---------------- 发消息 / 撤回 ----------------

    /** 发送文本消息；成功返回 null，失败返回错误文案。 */
    suspend fun sendMessage(convId: String, text: String): String? {
        val s = store ?: return "未初始化"
        val content = text.trim()
        if (content.isEmpty()) return null
        val conv = s.conversations.firstOrNull { it.id == convId } ?: return "会话不存在"
        return try {
            val token = accessToken()
            val withinWindow = conv.lastMsgId != null &&
                System.currentTimeMillis() - conv.lastMsgTime < 55 * 60 * 1000L
            val replyTo = if (withinWindow) conv.lastMsgId else null
            val seq = if (replyTo != null) conv.replySeq + 1 else 0
            val newId = withContext(Dispatchers.IO) {
                when (conv.type) {
                    ConvType.C2C -> QqApi.sendUserMessage(token, conv.targetId, content, replyTo, if (replyTo != null) seq else null)
                    ConvType.GROUP -> QqApi.sendGroupMessage(token, conv.targetId, content, replyTo, if (replyTo != null) seq else null)
                    ConvType.DM -> QqApi.sendDmMessage(token, conv.targetId, content, replyTo)
                }
            }
            val msg = ChatMessage(
                id = newId.ifBlank { UUID.randomUUID().toString() },
                convId = convId,
                senderId = "me",
                senderName = _botName.value,
                content = content,
                time = System.currentTimeMillis(),
                fromMe = true,
                senderAvatar = _botAvatar.value
            )
            val list = s.messages.getOrPut(convId) { mutableListOf() }
            list.add(msg)
            while (list.size > MAX_MESSAGES_PER_CONV) list.removeAt(0)
            val i = s.conversations.indexOfFirst { it.id == convId }
            if (i >= 0) {
                s.conversations[i] = s.conversations[i].copy(
                    lastText = content,
                    lastTime = msg.time,
                    replySeq = if (replyTo != null) seq else s.conversations[i].replySeq
                )
            }
            publish()
            s.saveData()
            null
        } catch (e: Exception) {
            e.message ?: "发送失败"
        }
    }

    /** 撤回机器人自己发的消息（2 分钟内）。成功返回 null。 */
    suspend fun recallMessage(convId: String, msgId: String): String? {
        val s = store ?: return "未初始化"
        val conv = s.conversations.firstOrNull { it.id == convId } ?: return "会话不存在"
        return try {
            val token = accessToken()
            withContext(Dispatchers.IO) {
                when (conv.type) {
                    ConvType.C2C -> QqApi.recallUserMessage(token, conv.targetId, msgId)
                    ConvType.GROUP -> QqApi.recallGroupMessage(token, conv.targetId, msgId)
                    ConvType.DM -> QqApi.recallDmMessage(token, conv.targetId, msgId)
                }
            }
            val list = s.messages[convId]
            if (list != null) {
                val i = list.indexOfFirst { it.id == msgId }
                if (i >= 0) list[i] = list[i].copy(recalled = true)
            }
            publish()
            s.saveData()
            null
        } catch (e: Exception) {
            e.message ?: "撤回失败"
        }
    }

    // ---------------- 通知 ----------------

    private fun notifyMessage(convId: String, title: String, text: String) {
        val ctx = appContext ?: return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val intent = Intent(ctx, MainActivity::class.java).apply {
            putExtra("convId", convId)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            ctx, convId.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, "botqq_messages")
            .setSmallIcon(R.drawable.ic_stat_bot)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        try {
            nm.notify(convId.hashCode(), n)
        } catch (_: SecurityException) {
        }
    }

    private fun cancelNotification(convId: String) {
        val ctx = appContext ?: return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.cancel(convId.hashCode())
    }


    // ---------------- 富媒体（接收解析 + 发送） ----------------

    private fun parseAttachments(d: JSONObject): List<MessageMedia> {
        val out = mutableListOf<MessageMedia>()
        val arr = d.optJSONArray("attachments") ?: return out
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val url = o.optString("url")
            val name = o.optString("filename")
            val size = o.optString("size").toLongOrNull() ?: o.optLong("size", 0L)
            val ct = o.optString("content_type").lowercase()
            val lower = name.lowercase()
            val kind = when {
                ct.startsWith("image/") || Regex(".*\\.(jpg|jpeg|png|gif|webp|bmp)$").matches(lower) -> "image"
                ct.startsWith("video/") || lower.endsWith(".mp4") -> "video"
                ct.contains("voice") || ct.contains("audio") || lower.endsWith(".silk") ||
                    lower.endsWith(".amr") || lower.endsWith(".wav") -> "voice"
                else -> "file"
            }
            out.add(MessageMedia(kind, url, name, size))
        }
        return out
    }

    /** 发送图片 / 文件等富媒体：成功返回 null。 */
    suspend fun sendMedia(convId: String, data: ByteArray, fileName: String, mime: String): String? {
        val s = store ?: return "未初始化"
        val conv = s.conversations.firstOrNull { it.id == convId } ?: return "会话不存在"
        if (conv.type == ConvType.DM) return "频道私信暂不支持发送图片/文件"
        if (data.isEmpty()) return "文件是空的"
        return try {
            val token = accessToken()
            val fileType = when {
                mime.startsWith("image/") -> 1
                mime.startsWith("video/") -> 2
                mime.contains("voice") || mime.contains("audio") -> 3
                else -> 4
            }
            val kind = when (fileType) {
                1 -> "image"
                2 -> "video"
                3 -> "voice"
                else -> "file"
            }
            val isGroup = conv.type == ConvType.GROUP
            val fileInfo = withContext(Dispatchers.IO) {
                QqApi.uploadMedia(token, isGroup, conv.targetId, fileType, data, fileName)
            }
            val withinWindow = conv.lastMsgId != null && System.currentTimeMillis() - conv.lastMsgTime < 55 * 60 * 1000L
            val replyTo = if (withinWindow) conv.lastMsgId else null
            val seq = if (replyTo != null) conv.replySeq + 1 else 0
            val newId = withContext(Dispatchers.IO) {
                QqApi.sendMediaMessage(token, isGroup, conv.targetId, fileInfo, replyTo, if (replyTo != null) seq else null)
            }
            val preview = when (kind) {
                "image" -> "[图片]"
                "video" -> "[视频]"
                "voice" -> "[语音]"
                else -> "[文件] $fileName"
            }
            val msg = ChatMessage(
                id = newId.ifBlank { UUID.randomUUID().toString() },
                convId = convId, senderId = "me", senderName = _botName.value,
                content = preview, time = System.currentTimeMillis(), fromMe = true,
                senderAvatar = _botAvatar.value,
                media = listOf(MessageMedia(kind, "", fileName, data.size.toLong()))
            )
            val list = s.messages.getOrPut(convId) { mutableListOf() }
            list.add(msg)
            while (list.size > MAX_MESSAGES_PER_CONV) list.removeAt(0)
            val i = s.conversations.indexOfFirst { it.id == convId }
            if (i >= 0) {
                s.conversations[i] = s.conversations[i].copy(
                    lastText = preview,
                    lastTime = msg.time,
                    replySeq = if (replyTo != null) seq else s.conversations[i].replySeq
                )
            }
            publish()
            s.saveData()
            null
        } catch (e: Exception) {
            e.message ?: "发送失败"
        }
    }

    // ---------------- AstrBot 消息同步（只读取 AstrBot 会话记录，不改 AstrBot） ----------------

    data class AstrBotState(
        val lastSync: Long = 0L,
        val lastError: String? = null,
        val syncing: Boolean = false,
        val synced: Int = 0
    )

    private val _astrbotState = MutableStateFlow(AstrBotState())
    val astrbotState: StateFlow<AstrBotState> = _astrbotState.asStateFlow()
    private var astrbotToken = ""
    private var astrbotLoopStarted = false
    private var astrbotBusy = false

    fun astrbotUrl(): String = store?.astrbotUrl ?: ""
    fun astrbotUser(): String = store?.astrbotUser ?: ""
    fun astrbotPass(): String = store?.astrbotPass ?: ""
    fun astrbotEnabled(): Boolean = store?.astrbotEnabled ?: false

    fun saveAstrBotSettings(url: String, user: String, pass: String, enabled: Boolean) {
        val s = store ?: return
        s.astrbotUrl = url.trim()
        s.astrbotUser = user.trim()
        s.astrbotPass = pass
        s.astrbotEnabled = enabled
        s.saveAstrbot()
        astrbotToken = ""
        _astrbotState.value = _astrbotState.value.copy(lastError = null)
    }

    private fun startAstrBotLoop() {
        if (astrbotLoopStarted) return
        astrbotLoopStarted = true
        scope.launch {
            while (true) {
                delay(15_000)
                val s = store ?: continue
                if (!s.astrbotEnabled || s.astrbotUrl.isBlank() || s.astrbotUser.isBlank()) continue
                if (!_loggedIn.value || astrbotBusy) continue
                astrbotBusy = true
                try {
                    syncAstrBotNow()
                } finally {
                    astrbotBusy = false
                }
            }
        }
    }

    /** 立即同步一次 AstrBot 会话里的机器人发言；成功返回 null。 */
    suspend fun syncAstrBotNow(): String? {
        val s = store ?: return "未初始化"
        if (!s.astrbotEnabled) return "请先开启 AstrBot 同步"
        if (s.astrbotUrl.isBlank() || s.astrbotUser.isBlank()) return "请填写 AstrBot 地址和账号"
        _astrbotState.value = _astrbotState.value.copy(syncing = true)
        return try {
            if (astrbotToken.isBlank()) {
                astrbotToken = withContext(Dispatchers.IO) {
                    AstrBotApi.login(s.astrbotUrl, s.astrbotUser, s.astrbotPass)
                }
            }
            val added = try {
                pullAstrBot(astrbotToken)
            } catch (e: Exception) {
                // token 可能过期，重新登录再试一次
                astrbotToken = withContext(Dispatchers.IO) {
                    AstrBotApi.login(s.astrbotUrl, s.astrbotUser, s.astrbotPass)
                }
                pullAstrBot(astrbotToken)
            }
            _astrbotState.value = AstrBotState(lastSync = System.currentTimeMillis(), synced = added)
            null
        } catch (e: Exception) {
            val msg = e.message ?: "同步失败"
            _astrbotState.value = _astrbotState.value.copy(lastError = msg)
            msg
        } finally {
            _astrbotState.value = _astrbotState.value.copy(syncing = false)
        }
    }

    private suspend fun pullAstrBot(token: String): Int {
        val s = store ?: return 0
        if (s.currentAppId.isBlank()) return 0
        var added = 0
        var page = 1
        while (page <= 3) {
            val data = withContext(Dispatchers.IO) { AstrBotApi.listConversations(s.astrbotUrl, token, page, 50) }
            val convs = data.optJSONArray("conversations") ?: break
            for (i in 0 until convs.length()) {
                val c = convs.optJSONObject(i) ?: continue
                val umo = c.optString("user_id")
                val parts = umo.split(":")
                if (parts.size < 3) continue
                val convId = when (parts[1]) {
                    "GroupMessage" -> "group:" + parts[2]
                    "FriendMessage" -> "c2c:" + parts[2]
                    else -> continue
                }
                if (s.conversations.none { it.id == convId }) continue
                val histStr = c.optString("history")
                if (histStr.isBlank()) continue
                val hist = runCatching { JSONArray(histStr) }.getOrNull() ?: continue
                val texts = mutableListOf<String>()
                for (j in 0 until hist.length()) {
                    val item = hist.optJSONObject(j) ?: continue
                    if (item.optString("role") != "assistant") continue
                    val content = item.optJSONArray("content") ?: continue
                    val sb = StringBuilder()
                    for (k in 0 until content.length()) {
                        val part = content.optJSONObject(k) ?: continue
                        if (part.optString("type") == "text") sb.append(part.optString("text"))
                    }
                    val t = sb.toString().trim()
                    if (t.isNotEmpty()) texts.add(t)
                }
                if (texts.isEmpty()) continue
                val local = s.messages.getOrPut(convId) { mutableListOf() }
                val recent = texts.takeLast(20)
                val existing = local.filter { it.fromMe }.map { it.content }.toMutableSet()
                val acc = s.accounts.firstOrNull { it.appId == s.currentAppId }
                var lastText: String? = null
                for (t in recent) {
                    if (existing.contains(t)) continue
                    val id = "astrbot-" + UUID.nameUUIDFromBytes((convId + "|" + t).toByteArray()).toString()
                    if (local.any { it.id == id }) continue
                    local.add(
                        ChatMessage(
                            id = id, convId = convId, senderId = "me",
                            senderName = acc?.botName ?: "机器人", content = t,
                            time = System.currentTimeMillis(), fromMe = true,
                            senderAvatar = acc?.botAvatar ?: ""
                        )
                    )
                    existing.add(t)
                    added++
                    lastText = t
                }
                if (lastText != null) {
                    val idx = s.conversations.indexOfFirst { it.id == convId }
                    if (idx >= 0) {
                        s.conversations[idx] = s.conversations[idx].copy(
                            lastText = lastText, lastTime = System.currentTimeMillis()
                        )
                    }
                }
            }
            val totalPages = data.optJSONObject("pagination")?.optInt("total_pages", 1) ?: 1
            if (page >= totalPages) break
            page++
        }
        if (added > 0) {
            publish()
            s.saveData()
        }
        return added
    }

    private const val MAX_MESSAGES_PER_CONV = 400
}
