package io.github.zxinpro.botqq.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** 简单的本地存储：凭据 + 会话 + 消息，全部用 SharedPreferences + JSON 保存。 */
class Store(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("botqq_store", Context.MODE_PRIVATE)

    var appId: String = ""
    var secret: String = ""
    var token: String = ""
    var tokenExpireAt: Long = 0L
    var botName: String = ""
    var botAvatar: String = ""

    val conversations: MutableList<Conversation> = mutableListOf()
    val messages: MutableMap<String, MutableList<ChatMessage>> = mutableMapOf()

    fun load() {
        appId = prefs.getString("appId", "") ?: ""
        secret = prefs.getString("secret", "") ?: ""
        token = prefs.getString("token", "") ?: ""
        tokenExpireAt = prefs.getLong("tokenExpireAt", 0L)
        botName = prefs.getString("botName", "") ?: ""
        botAvatar = prefs.getString("botAvatar", "") ?: ""

        conversations.clear()
        val convsJson = prefs.getString("conversations", "") ?: ""
        if (convsJson.isNotBlank()) {
            runCatching {
                val arr = JSONArray(convsJson)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val type = ConvType.entries.firstOrNull { it.key == o.optString("type") } ?: ConvType.C2C
                    conversations.add(
                        Conversation(
                            id = o.optString("id"),
                            type = type,
                            targetId = o.optString("targetId"),
                            name = o.optString("name"),
                            lastText = o.optString("lastText"),
                            lastTime = o.optLong("lastTime", 0L),
                            unread = o.optInt("unread", 0),
                            lastMsgId = o.optString("lastMsgId").takeIf { it.isNotBlank() },
                            lastMsgTime = o.optLong("lastMsgTime", 0L),
                            replySeq = o.optInt("replySeq", 0)
                        )
                    )
                }
            }
        }

        messages.clear()
        val msgsJson = prefs.getString("messages", "") ?: ""
        if (msgsJson.isNotBlank()) {
            runCatching {
                val obj = JSONObject(msgsJson)
                for (key in obj.keys()) {
                    val arr = obj.optJSONArray(key) ?: continue
                    val list = mutableListOf<ChatMessage>()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        list.add(
                            ChatMessage(
                                id = o.optString("id"),
                                convId = o.optString("convId").ifBlank { key },
                                senderId = o.optString("senderId"),
                                senderName = o.optString("senderName"),
                                content = o.optString("content"),
                                time = o.optLong("time", 0L),
                                fromMe = o.optBoolean("fromMe", false)
                            )
                        )
                    }
                    messages[key] = list
                }
            }
        }
    }

    fun saveAccount() {
        prefs.edit()
            .putString("appId", appId)
            .putString("secret", secret)
            .putString("token", token)
            .putLong("tokenExpireAt", tokenExpireAt)
            .putString("botName", botName)
            .putString("botAvatar", botAvatar)
            .apply()
    }

    fun saveConversations() {
        val arr = JSONArray()
        for (c in conversations) {
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("type", c.type.key)
                    .put("targetId", c.targetId)
                    .put("name", c.name)
                    .put("lastText", c.lastText)
                    .put("lastTime", c.lastTime)
                    .put("unread", c.unread)
                    .put("lastMsgId", c.lastMsgId ?: "")
                    .put("lastMsgTime", c.lastMsgTime)
                    .put("replySeq", c.replySeq)
            )
        }
        prefs.edit().putString("conversations", arr.toString()).apply()
    }

    fun saveMessages() {
        val root = JSONObject()
        for ((convId, list) in messages) {
            val arr = JSONArray()
            for (m in list) {
                arr.put(
                    JSONObject()
                        .put("id", m.id)
                        .put("convId", m.convId)
                        .put("senderId", m.senderId)
                        .put("senderName", m.senderName)
                        .put("content", m.content)
                        .put("time", m.time)
                        .put("fromMe", m.fromMe)
                )
            }
            root.put(convId, arr)
        }
        prefs.edit().putString("messages", root.toString()).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
        appId = ""; secret = ""; token = ""; tokenExpireAt = 0L
        botName = ""; botAvatar = ""
        conversations.clear()
        messages.clear()
    }
}
