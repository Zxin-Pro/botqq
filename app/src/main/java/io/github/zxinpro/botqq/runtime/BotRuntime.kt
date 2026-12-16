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
import io.github.zxinpro.botqq.data.ChatMessage
import io.github.zxinpro.botqq.data.ConvType
import io.github.zxinpro.botqq.data.Conversation
import io.github.zxinpro.botqq.data.Store
import io.github.zxinpro.botqq.net.QqApi
import io.github.zxinpro.botqq.util.Format
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

/** 应用运行时：登录态、会话/消息状态、QQ 网关连接、收发消息。 */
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

    private val _botName = MutableStateFlow("")
    val botName: StateFlow<String> = _botName.asStateFlow()

    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()

    private val _messages = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    val messages: StateFlow<Map<String, List<ChatMessage>>> = _messages.asStateFlow()

    val openConvRequest = MutableStateFlow<String?>(null)

    val appId: String get() = store?.appId ?: ""
    val secret: String get() = store?.secret ?: ""

    fun init(context: Context) {
        if (store != null) return
        val app = context.applicationContext
        appContext = app
        val s = Store(app)
        s.load()
        store = s
        _loggedIn.value = s.appId.isNotBlank() && s.secret.isNotBlank()
        _botName.value = s.botName
        _conversations.value = s.conversations.sortedByDescending { it.lastTime }
        _messages.value = s.messages.mapValues { it.value.toList() }
        createChannels(app)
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

    /** 用 AppID + AppSecret 登录；成功返回 null，失败返回错误文案。 */
    suspend fun login(appId: String, secret: String): String? {
        val s = store ?: return "内部错误：未初始化"
        _connState.value = ConnState.CONNECTING
        return try {
            val id = appId.trim()
            val key = secret.trim()
            val tokenResult = withContext(Dispatchers.IO) { QqApi.getAccessToken(id, key) }
            val profile = withContext(Dispatchers.IO) { QqApi.getProfile(tokenResult.token) }
            s.appId = id
            s.secret = key
            s.token = tokenResult.token
            s.tokenExpireAt = System.currentTimeMillis() + tokenResult.expiresIn * 1000L
            s.botName = profile.username.ifBlank { "机器人" }
            s.botAvatar = profile.avatar
            s.saveAccount()
            _loggedIn.value = true
            _botName.value = s.botName
            startGateway()
            null
        } catch (e: Exception) {
            _connState.value = ConnState.DISCONNECTED
            e.message ?: "登录失败"
        }
    }

    fun logout() {
        gateway?.stop()
        gateway = null
        _connState.value = ConnState.DISCONNECTED
        store?.clearAll()
        _loggedIn.value = false
        _botName.value = ""
        _conversations.value = emptyList()
        _messages.value = emptyMap()
    }

    fun reconnect() {
        gateway?.stop()
        gateway = null
        startGateway()
    }

    /** 由前台服务调用：确保连接在跑。 */
    fun ensureStarted() {
        val s = store ?: return
        if (s.appId.isBlank() || s.secret.isBlank()) return
        if (gateway == null) startGateway()
    }

    private fun startGateway() {
        val s = store ?: return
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
        if (s.token.isNotBlank() && System.currentTimeMillis() < s.tokenExpireAt - 60_000L) {
            return s.token
        }
        val res = withContext(Dispatchers.IO) { QqApi.getAccessToken(s.appId, s.secret) }
        s.token = res.token
        s.tokenExpireAt = System.currentTimeMillis() + res.expiresIn * 1000L
        s.saveAccount()
        return s.token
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
                val name = username.ifBlank { "用户 " + Format.tail(openid) }
                incoming("c2c:$openid", ConvType.C2C, openid, name, openid, name, d)
            }
            "GROUP_AT_MESSAGE_CREATE", "GROUP_MESSAGE_CREATE" -> {
                val gid = d.optString("group_openid")
                if (gid.isBlank()) return
                val author = d.optJSONObject("author")
                val memberId = author?.optString("member_openid").orEmpty()
                    .ifBlank { author?.optString("id").orEmpty() }
                val nickname = author?.optString("member_nickname").orEmpty()
                    .ifBlank { author?.optString("username").orEmpty() }
                incoming(
                    "group:$gid", ConvType.GROUP, gid, "群聊 " + Format.tail(gid),
                    memberId, nickname.ifBlank { "群友" }, d
                )
            }
            "DIRECT_MESSAGE_CREATE" -> {
                val guildId = d.optString("guild_id")
                if (guildId.isBlank()) return
                val author = d.optJSONObject("author")
                val uid = author?.optString("id").orEmpty()
                val uname = author?.optString("username").orEmpty().ifBlank { "用户 " + Format.tail(uid) }
                incoming("dm:$guildId", ConvType.DM, guildId, uname, uid, uname, d)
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
        d: JSONObject
    ) {
        val s = store ?: return
        val msgId = d.optString("id").ifBlank { UUID.randomUUID().toString() }
        val existing = s.messages[convId]
        if (existing != null && existing.any { it.id == msgId }) return

        val time = Format.parseRfc3339(d.optString("timestamp"))
        val content = d.optString("content").trim().ifBlank { "[非文本消息]" }
        val msg = ChatMessage(msgId, convId, senderId, senderName, content, time, false)

        val list = s.messages.getOrPut(convId) { mutableListOf() }
        list.add(msg)
        while (list.size > MAX_MESSAGES_PER_CONV) list.removeAt(0)

        val isActive = activeConvId == convId
        val i = s.conversations.indexOfFirst { it.id == convId }
        if (i < 0) {
            s.conversations.add(
                Conversation(
                    id = convId, type = type, targetId = targetId, name = convName,
                    lastText = content, lastTime = time, unread = if (isActive) 0 else 1,
                    lastMsgId = msgId, lastMsgTime = time, replySeq = 0
                )
            )
        } else {
            val c = s.conversations[i]
            s.conversations[i] = c.copy(
                name = convName,
                lastText = content,
                lastTime = time,
                unread = if (isActive) 0 else c.unread + 1,
                lastMsgId = msgId,
                lastMsgTime = time,
                replySeq = 0
            )
        }
        publish()
        s.saveConversations()
        s.saveMessages()
        if (!isActive) notifyMessage(convId, convName, content)
    }

    private fun publish() {
        val s = store ?: return
        _conversations.value = s.conversations.sortedByDescending { it.lastTime }
        _messages.value = s.messages.mapValues { it.value.toList() }
    }

    // ---------------- 会话状态 ----------------

    fun openConversation(convId: String) {
        activeConvId = convId
        val s = store ?: return
        val i = s.conversations.indexOfFirst { it.id == convId }
        if (i >= 0 && s.conversations[i].unread != 0) {
            s.conversations[i] = s.conversations[i].copy(unread = 0)
            publish()
            s.saveConversations()
        }
        cancelNotification(convId)
    }

    fun closeConversation() {
        activeConvId = null
    }

    // ---------------- 发消息 ----------------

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
                fromMe = true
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
            s.saveConversations()
            s.saveMessages()
            null
        } catch (e: Exception) {
            e.message ?: "发送失败"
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

    private const val MAX_MESSAGES_PER_CONV = 400
}
