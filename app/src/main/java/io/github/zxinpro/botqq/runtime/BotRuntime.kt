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
import io.github.zxinpro.botqq.net.QqApi
import io.github.zxinpro.botqq.util.Format
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val saveSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val sendMutex = Mutex()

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

    private val _fontScale = MutableStateFlow(1f)
    val fontScale: StateFlow<Float> = _fontScale.asStateFlow()

    private val _drafts = MutableStateFlow<Map<String, String>>(emptyMap())
    val drafts: StateFlow<Map<String, String>> = _drafts.asStateFlow()

    private val _soundOn = MutableStateFlow(true)
    val soundOn: StateFlow<Boolean> = _soundOn.asStateFlow()
    private val _vibrateOn = MutableStateFlow(true)
    val vibrateOn: StateFlow<Boolean> = _vibrateOn.asStateFlow()

    fun setDraft(convId: String, text: String) {
        val cur = _drafts.value
        val next = if (text.isBlank()) cur - convId else cur + (convId to text)
        if (next != cur) {
            _drafts.value = next
            persist()
        }
    }

    fun setSoundOn(v: Boolean) {
        _soundOn.value = v
        appContext?.getSharedPreferences("botqq_store", Context.MODE_PRIVATE)?.edit()?.putBoolean("sound_on", v)?.apply()
    }

    fun setVibrateOn(v: Boolean) {
        _vibrateOn.value = v
        appContext?.getSharedPreferences("botqq_store", Context.MODE_PRIVATE)?.edit()?.putBoolean("vibrate_on", v)?.apply()
    }

    /** 所有会话一键已读。 */
    fun markAllRead() {
        val s = store ?: return
        var changed = false
        for (i in s.conversations.indices) {
            val c = s.conversations[i]
            if (c.unread != 0 || c.atMe) {
                s.conversations[i] = c.copy(unread = 0, atMe = false)
                changed = true
            }
            cancelNotification(c.id)
        }
        if (changed) {
            publishConvs()
            persist()
        }
    }

    fun setFontScale(v: Float) {
        _fontScale.value = v
        appContext?.getSharedPreferences("botqq_store", Context.MODE_PRIVATE)?.edit()?.putFloat("font_scale", v)?.apply()
    }

    fun sendMessageFromNotification(convId: String, text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        scope.launch { sendMessage(convId, t) }
    }

    val appId: String get() = _currentAppId.value

    fun init(context: Context) {
        if (store != null) return
        val app = context.applicationContext
        appContext = app
        val s = Store(app)
        s.load()
        store = s
        createChannels(app)
        _fontScale.value = app.getSharedPreferences("botqq_store", Context.MODE_PRIVATE).getFloat("font_scale", 1f)
        _drafts.value = s.loadDrafts()
        _soundOn.value = app.getSharedPreferences("botqq_store", Context.MODE_PRIVATE).getBoolean("sound_on", true)
        _vibrateOn.value = app.getSharedPreferences("botqq_store", Context.MODE_PRIVATE).getBoolean("vibrate_on", true)
        startSaveLoop()
        publishAccounts()
        _loggedIn.value = s.accounts.isNotEmpty()
        publish()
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

    /** 后台落盘循环：合并短时间内的多次改动，JSON 序列化放后台线程，避免打字/收消息时卡顿。 */
    private fun startSaveLoop() {
        scope.launch {
            saveSignal.collect {
                delay(250)
                val s = store ?: return@collect
                val appId = s.currentAppId
                if (appId.isBlank()) return@collect
                val convs = s.conversations.toList()
                val msgs = s.messages.mapValues { it.value.toList() }
                val draftsSnap = _drafts.value
                withContext(Dispatchers.IO) {
                    s.saveDataSnapshot(appId, convs, msgs)
                    s.saveDrafts(draftsSnap)
                }
            }
        }
    }

    private fun persist() {
        saveSignal.tryEmit(Unit)
    }

    /** 只刷新会话列表（名字/未读数/置顶变化时用）。 */
    private fun publishConvs() {
        val s = store ?: return
        _conversations.value = s.conversations.sortedWith(
            compareByDescending<Conversation> { it.pinned }.thenByDescending { it.lastTime }
        )
    }

    /** 只刷新单个会话的消息列表，避免每次都全量拷贝所有会话的消息。 */
    private fun publishMessages(convId: String) {
        val s = store ?: return
        val list = s.messages[convId]?.toList() ?: emptyList()
        _messages.update { cur -> cur + (convId to list) }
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
                    memberId, nickname.ifBlank { "群友" }, avatar, d,
                    atMe = t == "GROUP_AT_MESSAGE_CREATE"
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
        d: JSONObject,
        atMe: Boolean = false
    ) {
        val s = store ?: return
        val msgId = d.optString("id").ifBlank { UUID.randomUUID().toString() }
        val existing = s.messages[convId]
        if (existing != null && existing.any { it.id == msgId }) return

        val time = Format.parseRfc3339(d.optString("timestamp"))
        val media = parseAttachments(d)
        val rawContent = cleanContent(d.optString("content"), d.optJSONArray("mentions"))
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
                groupAvatars = if (type == ConvType.GROUP && senderAvatar.isNotBlank()) listOf(senderAvatar) else emptyList(),
                atMe = atMe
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
                    (c.groupAvatars + senderAvatar).distinct().take(4) else c.groupAvatars,
                atMe = atMe || c.atMe
            )
            s.conversations[i] = updated
        }
        publishConvs()
        publishMessages(convId)
        persist()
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
                    s.conversations[j] = c.copy(
                        name = info.name.ifBlank { c.name },
                        infoFetched = true,
                        memberNum = if (info.memberNum > 0) info.memberNum else c.memberNum
                    )
                }
            } catch (e: Exception) {
                val j = s.conversations.indexOfFirst { it.id == convId }
                if (j >= 0) s.conversations[j] = s.conversations[j].copy(infoFetched = true)
            }
            publishConvs()
            persist()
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
            publishConvs()
            persist()
        }
    }

    // ---------------- 会话状态 / 管理 ----------------

    fun openConversation(convId: String) {
        activeConvId = convId
        val s = store ?: return
        val i = s.conversations.indexOfFirst { it.id == convId }
        if (i >= 0 && (s.conversations[i].unread != 0 || s.conversations[i].atMe)) {
            s.conversations[i] = s.conversations[i].copy(unread = 0, atMe = false)
            publishConvs()
            persist()
        }
        cancelNotification(convId)
    }

    fun closeConversation() {
        activeConvId = null
    }


    /** 多选删除本地消息记录。 */
    fun deleteMessages(convId: String, ids: Set<String>) {
        val s = store ?: return
        val list = s.messages[convId] ?: return
        list.removeAll { it.id in ids }
        val i = s.conversations.indexOfFirst { it.id == convId }
        if (i >= 0) {
            val c = s.conversations[i]
            val last = list.lastOrNull()
            val lastIncoming = list.lastOrNull { !it.fromMe }
            s.conversations[i] = c.copy(
                lastText = last?.content ?: "",
                lastTime = last?.time ?: 0L,
                lastMsgId = if (c.lastMsgId in ids) lastIncoming?.id else c.lastMsgId,
                lastMsgTime = if (c.lastMsgId in ids) (lastIncoming?.time ?: 0L) else c.lastMsgTime
            )
        }
        publishConvs()
        publishMessages(convId)
        persist()
    }

    /** 通知栏「标为已读」。 */
    fun markRead(convId: String) {
        val s = store ?: return
        val i = s.conversations.indexOfFirst { it.id == convId }
        if (i >= 0 && (s.conversations[i].unread != 0 || s.conversations[i].atMe)) {
            s.conversations[i] = s.conversations[i].copy(unread = 0, atMe = false)
            publishConvs()
            persist()
        }
        cancelNotification(convId)
    }

    private fun mutateConversation(convId: String, transform: (Conversation) -> Conversation) {
        val s = store ?: return
        val i = s.conversations.indexOfFirst { it.id == convId }
        if (i < 0) return
        s.conversations[i] = transform(s.conversations[i])
        publishConvs()
        persist()
    }

    fun toggleMute(convId: String) = mutateConversation(convId) { it.copy(muted = !it.muted) }

    fun togglePin(convId: String) = mutateConversation(convId) { it.copy(pinned = !it.pinned) }

    fun deleteConversation(convId: String) {
        if (_drafts.value.containsKey(convId)) _drafts.value = _drafts.value - convId
        val s = store ?: return
        s.conversations.removeAll { it.id == convId }
        s.messages.remove(convId)
        publishConvs()
        _messages.update { it - convId }
        persist()
        cancelNotification(convId)
    }

    fun clearMessages(convId: String) {
        if (_drafts.value.containsKey(convId)) _drafts.value = _drafts.value - convId
        val s = store ?: return
        s.messages[convId] = mutableListOf()
        val i = s.conversations.indexOfFirst { it.id == convId }
        if (i >= 0) {
            s.conversations[i] = s.conversations[i].copy(
                lastText = "", unread = 0, lastMsgId = null, lastMsgTime = 0L, replySeq = 0
            )
        }
        publishConvs()
        publishMessages(convId)
        persist()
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

    /** 发送文本消息（先乐观上屏，失败标红可重发）；成功返回 null，失败返回错误文案。 */
    suspend fun sendMessage(
        convId: String,
        text: String,
        quoteSender: String = "",
        quoteText: String = "",
        quoteId: String = "",
        atOpenId: String = "",
        atName: String = ""
    ): String? {
        val s = store ?: return "未初始化"
        val content = text.trim()
        if (content.isEmpty()) return null
        if (s.conversations.none { it.id == convId }) return "会话不存在"

        val localId = "local-" + UUID.randomUUID()
        val optimistic = ChatMessage(
            id = localId, convId = convId, senderId = "me", senderName = _botName.value,
            content = content, time = System.currentTimeMillis(), fromMe = true,
            senderAvatar = _botAvatar.value, status = "sending",
            quoteSender = quoteSender, quoteText = quoteText, quoteId = quoteId
        )
        val list = s.messages.getOrPut(convId) { mutableListOf() }
        list.add(optimistic)
        while (list.size > MAX_MESSAGES_PER_CONV) list.removeAt(0)
        var ci = s.conversations.indexOfFirst { it.id == convId }
        if (ci >= 0) {
            s.conversations[ci] = s.conversations[ci].copy(lastText = content, lastTime = optimistic.time)
        }
        publishConvs()
        publishMessages(convId)
        persist()

        return try {
            var failed: String? = null
            // 串行发：保证 msg_seq 不会撞车（排队在后台，不影响输入框继续打下一句）
            sendMutex.withLock {
                val cur = s.conversations.firstOrNull { it.id == convId } ?: return@withLock
                val token = accessToken()
                val withinWindow = cur.lastMsgId != null &&
                    System.currentTimeMillis() - cur.lastMsgTime < 55 * 60 * 1000L
                val replyTo = if (withinWindow) cur.lastMsgId else null
                val seq = if (replyTo != null) cur.replySeq + 1 else 0
                try {
                    val newId = withContext(Dispatchers.IO) {
                        when (cur.type) {
                            ConvType.C2C -> QqApi.sendUserMessage(token, cur.targetId, content, replyTo, if (replyTo != null) seq else null)
                            ConvType.GROUP -> sendGroupText(token, cur.targetId, content, replyTo, seq, atOpenId, atName)
                            ConvType.DM -> QqApi.sendDmMessage(token, cur.targetId, content, replyTo)
                        }
                    }
                    val j = list.indexOfFirst { it.id == localId }
                    if (j >= 0) list[j] = list[j].copy(id = newId.ifBlank { UUID.randomUUID().toString() }, status = "ok")
                    val k = s.conversations.indexOfFirst { it.id == convId }
                    if (k >= 0) {
                        s.conversations[k] = s.conversations[k].copy(
                            lastText = content,
                            lastTime = System.currentTimeMillis(),
                            replySeq = if (replyTo != null) seq else s.conversations[k].replySeq
                        )
                    }
                    publishConvs()
                    publishMessages(convId)
                    persist()
                } catch (e: Exception) {
                    failed = e.message ?: "发送失败"
                }
            }
            if (failed != null) {
                val j = list.indexOfFirst { it.id == localId }
                if (j >= 0) list[j] = list[j].copy(status = "failed")
                publishMessages(convId)
                persist()
            }
            failed
        } catch (e: Exception) {
            val j = list.indexOfFirst { it.id == localId }
            if (j >= 0) list[j] = list[j].copy(status = "failed")
            publishMessages(convId)
            persist()
            e.message ?: "发送失败"
        }
    }

    /** 重发失败的消息（沿用本地消息 id）。 */
    suspend fun resendMessage(convId: String, localId: String): String? {
        val s = store ?: return "未初始化"
        val list = s.messages[convId] ?: return "消息不存在"
        val idx = list.indexOfFirst { it.id == localId }
        if (idx < 0) return "消息不存在"
        if (list[idx].status != "failed") return null
        val m = list[idx]
        list[idx] = m.copy(status = "sending")
        publishMessages(convId)
        return try {
            var failed: String? = null
            sendMutex.withLock {
                val cur = s.conversations.firstOrNull { it.id == convId } ?: return@withLock
                val token = accessToken()
                val withinWindow = cur.lastMsgId != null &&
                    System.currentTimeMillis() - cur.lastMsgTime < 55 * 60 * 1000L
                val replyTo = if (withinWindow) cur.lastMsgId else null
                val seq = if (replyTo != null) cur.replySeq + 1 else 0
                try {
                    val newId = withContext(Dispatchers.IO) {
                        when (cur.type) {
                            ConvType.C2C -> QqApi.sendUserMessage(token, cur.targetId, m.content, replyTo, if (replyTo != null) seq else null)
                            ConvType.GROUP -> QqApi.sendGroupMessage(token, cur.targetId, m.content, replyTo, if (replyTo != null) seq else null)
                            ConvType.DM -> QqApi.sendDmMessage(token, cur.targetId, m.content, replyTo)
                        }
                    }
                    val j = list.indexOfFirst { it.id == localId }
                    if (j >= 0) list[j] = list[j].copy(
                        id = newId.ifBlank { UUID.randomUUID().toString() },
                        status = "ok", time = System.currentTimeMillis()
                    )
                    val k = s.conversations.indexOfFirst { it.id == convId }
                    if (k >= 0) {
                        s.conversations[k] = s.conversations[k].copy(
                            lastText = m.content,
                            lastTime = System.currentTimeMillis(),
                            replySeq = if (replyTo != null) seq else s.conversations[k].replySeq
                        )
                    }
                    publishConvs()
                    publishMessages(convId)
                    persist()
                } catch (e: Exception) {
                    failed = e.message ?: "重发失败"
                }
            }
            if (failed != null) {
                val j = list.indexOfFirst { it.id == localId }
                if (j >= 0) list[j] = list[j].copy(status = "failed")
                publishMessages(convId)
                persist()
            }
            failed
        } catch (e: Exception) {
            val j = list.indexOfFirst { it.id == localId }
            if (j >= 0) list[j] = list[j].copy(status = "failed")
            publishMessages(convId)
            persist()
            e.message ?: "重发失败"
        }
    }

    /** 群聊文本发送：带 @ 时优先用 markdown + <qqbot-at-user> 做真 @，失败再退回纯文本。 */
    private fun sendGroupText(token: String, groupId: String, content: String, replyTo: String?, seq: Int, atOpenId: String, atName: String): String {
        val msgSeq = if (replyTo != null) seq else null
        if (atOpenId.isNotBlank()) {
            val body = if (atName.isNotBlank()) content.removePrefix("@$atName").trim() else content
            val mdId = runCatching {
                QqApi.sendGroupMarkdown(token, groupId, "<qqbot-at-user id=\"$atOpenId\" /> $body", replyTo, msgSeq)
            }.getOrNull()
            if (!mdId.isNullOrBlank()) return mdId
        }
        return QqApi.sendGroupMessage(token, groupId, content, replyTo, msgSeq)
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
            publishConvs()
            publishMessages(convId)
            persist()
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
        val markIntent = Intent(ctx, io.github.zxinpro.botqq.service.NotificationActionReceiver::class.java).apply {
            action = io.github.zxinpro.botqq.service.NotificationActionReceiver.ACTION_MARK_READ
            putExtra("convId", convId)
        }
        val markPi = PendingIntent.getBroadcast(
            ctx, convId.hashCode() + 7, markIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val remoteInput = androidx.core.app.RemoteInput.Builder(KEY_REPLY_TEXT).setLabel("回复…").build()
        val replyIntent = Intent(ctx, io.github.zxinpro.botqq.service.NotificationActionReceiver::class.java).apply {
            action = io.github.zxinpro.botqq.service.NotificationActionReceiver.ACTION_REPLY
            putExtra("convId", convId)
        }
        val replyPi = PendingIntent.getBroadcast(
            ctx, convId.hashCode() + 9, replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        val replyAction = NotificationCompat.Action.Builder(android.R.drawable.ic_menu_revert, "回复", replyPi)
            .addRemoteInput(remoteInput)
            .build()
        val sound = _soundOn.value
        val vibrate = _vibrateOn.value
        val channelId = "botqq_msg_" + (if (sound) "s" else "n") + (if (vibrate) "v" else "n")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "新消息", NotificationManager.IMPORTANCE_HIGH)
            if (!sound) ch.setSound(null, null)
            ch.enableVibration(vibrate)
            nm.createNotificationChannel(ch)
        }
        val unreadTotal = store?.conversations?.sumOf { it.unread } ?: 0
        val n = NotificationCompat.Builder(ctx, channelId)
            .setSmallIcon(R.drawable.ic_stat_bot)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setNumber(unreadTotal.coerceAtLeast(1))
            .addAction(android.R.drawable.ic_menu_view, "标为已读", markPi)
            .addAction(replyAction)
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



    private val QQ_FACES: Map<String, String> = mapOf(
        "0" to "🙂", "1" to "😒", "2" to "😍", "3" to "😳", "4" to "😎", "5" to "😢",
        "6" to "😊", "7" to "🤐", "8" to "😴", "9" to "😭", "10" to "😅", "11" to "😡",
        "12" to "😜", "13" to "😁", "14" to "😱", "15" to "😔", "16" to "😎", "17" to "😓",
        "18" to "😫", "19" to "😝", "20" to "🤭", "21" to "☺️", "22" to "🙄", "23" to "😤",
        "24" to "🤤", "25" to "😪", "26" to "😨", "27" to "😅", "28" to "😄", "29" to "😏",
        "30" to "💪", "31" to "😠", "32" to "❓", "33" to "🤫", "34" to "😵", "35" to "😖",
        "36" to "😞", "37" to "💀", "38" to "🔨", "39" to "👋", "40" to "😅", "41" to "😗",
        "42" to "👏", "43" to "😅", "44" to "😏", "45" to "😤", "46" to "😤", "47" to "🥱",
        "48" to "😒", "49" to "🥺", "50" to "😭", "51" to "😏", "52" to "😘", "53" to "😱",
        "54" to "🥺", "55" to "🔪", "56" to "🍉", "57" to "🍺", "58" to "🏀", "59" to "🏓",
        "60" to "☕", "61" to "🍚", "62" to "🐷", "63" to "🌹", "64" to "🥀", "65" to "💗",
        "66" to "❤️", "67" to "💔", "68" to "🎂", "69" to "⚡", "70" to "💣", "71" to "🔪",
        "72" to "⚽", "73" to "🐞", "74" to "💩", "75" to "🌙", "76" to "☀️", "77" to "🎁",
        "78" to "🤗", "79" to "👍", "80" to "👎", "81" to "🤝", "82" to "✌️", "83" to "🙏",
        "84" to "👉", "85" to "👊", "86" to "👎", "87" to "😘", "88" to "🙅", "89" to "👌",
        "91" to "😘", "92" to "🕺", "93" to "🥶", "94" to "😤", "96" to "🙇", "97" to "👀"
    )

    /** 清洗消息正文：把 QQ 表情标记换成 emoji、把 <@openid> 之类的提及换成昵称。 */
    private fun cleanContent(raw: String, mentions: JSONArray?): String {
        if (raw.isBlank()) return ""
        var t = raw
        t = Regex("<faceType=[^>]*>").replace(t) { mr ->
            val id = Regex("faceId=\"(\\d+)\"").find(mr.value)?.groupValues?.get(1)
            QQ_FACES[id] ?: "[表情]"
        }
        t = t.replace(Regex("<faceId=[^>]*>"), "")
        val names = HashMap<String, String>()
        if (mentions != null) {
            for (i in 0 until mentions.length()) {
                val m = mentions.optJSONObject(i) ?: continue
                val id = m.optString("member_openid").ifBlank { m.optString("id") }
                val name = m.optString("member_nickname").ifBlank { m.optString("username") }
                if (id.isNotBlank() && name.isNotBlank()) names[id] = name
            }
        }
        t = t.replace("<@all>", "@全体成员").replace("<qqbot-at-everyone />", "@全体成员")
        t = Regex("<@!?([^>\\s]+)>").replace(t) { mr ->
            val id = mr.groupValues[1]
            val n = names[id]
            if (!n.isNullOrBlank()) "@$n" else "@群友"
        }
        t = Regex("<qqbot-at-user\\s+id=\"([^\"]+)\"[^>]*/?>").replace(t) { mr ->
            val id = mr.groupValues[1]
            val n = names[id]
            if (!n.isNullOrBlank()) "@$n" else "@群友"
        }
        return t.trim()
    }


    private fun saveSentFile(data: ByteArray, fileName: String): String {
        val ctx = appContext ?: return ""
        return try {
            val dir = java.io.File(ctx.filesDir, "sent")
            dir.mkdirs()
            val safe = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val f = java.io.File(dir, System.currentTimeMillis().toString() + "_" + safe)
            f.writeBytes(data)
            "file://" + f.absolutePath
        } catch (e: Exception) {
            ""
        }
    }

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
            out.add(MessageMedia(kind, url, name, size, o.optInt("duration", 0)))
        }
        return out
    }

    /** 发送图片 / 文件等富媒体：成功返回 null。 */
    suspend fun sendMedia(convId: String, data: ByteArray, fileName: String, mime: String, durationSec: Int = 0): String? {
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
            val localUrl = withContext(Dispatchers.IO) { saveSentFile(data, fileName) }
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
                media = listOf(MessageMedia(kind, localUrl, fileName, data.size.toLong(), durationSec))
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
            publishConvs()
            publishMessages(convId)
            persist()
            null
        } catch (e: Exception) {
            e.message ?: "发送失败"
        }
    }

    private const val MAX_MESSAGES_PER_CONV = 400
    const val KEY_REPLY_TEXT = "reply_text"
}
