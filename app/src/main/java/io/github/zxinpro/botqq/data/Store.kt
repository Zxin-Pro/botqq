package io.github.zxinpro.botqq.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * 本地存储：
 * - 账号列表（AppID / AppSecret / 昵称 / 头像）和当前账号
 * - 每个账号各自一份会话 & 消息（key 带 appId）
 */
class Store(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("botqq_store", Context.MODE_PRIVATE)

    val accounts: MutableList<Account> = mutableListOf()
    var currentAppId: String = ""

    val conversations: MutableList<Conversation> = mutableListOf()
    val messages: MutableMap<String, MutableList<ChatMessage>> = mutableMapOf()

    fun load() {
        accounts.clear()
        runCatching {
            val arr = JSONArray(prefs.getString("accounts", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val appId = o.optString("appId")
                if (appId.isBlank()) continue
                accounts.add(
                    Account(
                        appId = appId,
                        secret = o.optString("secret"),
                        token = o.optString("token"),
                        tokenExpireAt = o.optLong("tokenExpireAt", 0L),
                        botName = o.optString("botName"),
                        botAvatar = o.optString("botAvatar")
                    )
                )
            }
        }

        // ---- v1.0.0 旧存储格式迁移（平铺 key：appId / secret / conversations / messages）----
        runCatching {
            val legacyAppId = prefs.getString("appId", "") ?: ""
            if (legacyAppId.isNotBlank()) {
                if (accounts.none { it.appId == legacyAppId }) {
                    accounts.add(
                        Account(
                            appId = legacyAppId,
                            secret = prefs.getString("secret", "") ?: "",
                            token = prefs.getString("token", "") ?: "",
                            tokenExpireAt = prefs.getLong("tokenExpireAt", 0L),
                            botName = prefs.getString("botName", "") ?: "",
                            botAvatar = prefs.getString("botAvatar", "") ?: ""
                        )
                    )
                }
                mergeLegacyData(legacyAppId)
                if ((prefs.getString("current", "") ?: "").isBlank()) {
                    prefs.edit().putString("current", legacyAppId).apply()
                }
                prefs.edit()
                    .remove("appId").remove("secret").remove("token").remove("tokenExpireAt")
                    .remove("botName").remove("botAvatar").remove("conversations").remove("messages")
                    .apply()
            }
        }
        currentAppId = prefs.getString("current", "") ?: ""
        if (accounts.none { it.appId == currentAppId }) {
            currentAppId = accounts.firstOrNull()?.appId ?: ""
        }
        if (accounts.isNotEmpty()) saveAccounts()
        loadCurrentData()
    }

    private fun loadCurrentData() {
        conversations.clear()
        messages.clear()
        if (currentAppId.isBlank()) return

        runCatching {
            val convsJson = prefs.getString("conv_$currentAppId", "") ?: ""
            if (convsJson.isNotBlank()) {
                val arr = JSONArray(convsJson)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val type = ConvType.entries.firstOrNull { it.key == o.optString("type") } ?: ConvType.C2C
                    val avatars = mutableListOf<String>()
                    val avArr = o.optJSONArray("groupAvatars")
                    if (avArr != null) {
                        for (j in 0 until avArr.length()) {
                            val u = avArr.optString(j)
                            if (u.isNotBlank()) avatars.add(u)
                        }
                    }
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
                            replySeq = o.optInt("replySeq", 0),
                            muted = o.optBoolean("muted", false),
                            pinned = o.optBoolean("pinned", false),
                            avatarUrl = o.optString("avatarUrl"),
                            groupAvatars = avatars,
                            infoFetched = o.optBoolean("infoFetched", false),
                            memberNum = o.optInt("memberNum", 0),
                            atMe = o.optBoolean("atMe", false)
                        )
                    )
                }
            }
        }

        runCatching {
            val msgsJson = prefs.getString("msgs_$currentAppId", "") ?: ""
            if (msgsJson.isNotBlank()) {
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
                                fromMe = o.optBoolean("fromMe", false),
                                senderAvatar = o.optString("senderAvatar"),
                                recalled = o.optBoolean("recalled", false),
                                media = parseMedia(o.optJSONArray("media")),
                                status = o.optString("status", "ok").ifBlank { "ok" },
                                quoteSender = o.optString("quoteSender"),
                                quoteText = o.optString("quoteText"),
                                quoteId = o.optString("quoteId")
                            )
                        )
                    }
                    messages[key] = list
                }
            }
        }
    }


    private fun mergeLegacyData(legacyAppId: String) {
        val oldConvs = prefs.getString("conversations", "") ?: ""
        val oldMsgs = prefs.getString("messages", "") ?: ""
        if (oldConvs.isBlank() && oldMsgs.isBlank()) return
        val curConvs = prefs.getString("conv_$legacyAppId", "") ?: ""
        val curMsgs = prefs.getString("msgs_$legacyAppId", "") ?: ""
        if (curConvs.isBlank()) {
            prefs.edit().putString("conv_$legacyAppId", oldConvs).apply()
        } else if (oldConvs.isNotBlank()) {
            runCatching {
                val a = JSONArray(oldConvs)
                val b = JSONArray(curConvs)
                val ids = (0 until b.length()).map { b.optJSONObject(it)?.optString("id") ?: "" }.toSet()
                for (i in 0 until a.length()) {
                    val o = a.optJSONObject(i) ?: continue
                    if (o.optString("id") !in ids) b.put(o)
                }
                prefs.edit().putString("conv_$legacyAppId", b.toString()).apply()
            }
        }
        if (curMsgs.isBlank()) {
            prefs.edit().putString("msgs_$legacyAppId", oldMsgs).apply()
        } else if (oldMsgs.isNotBlank()) {
            runCatching {
                val a = JSONObject(oldMsgs)
                val b = JSONObject(curMsgs)
                val it = a.keys()
                while (it.hasNext()) {
                    val key = it.next()
                    val oldArr = a.optJSONArray(key) ?: continue
                    val cur = b.optJSONArray(key)
                    if (cur == null) { b.put(key, oldArr); continue }
                    val ids = (0 until cur.length()).map { cur.optJSONObject(it)?.optString("id") ?: "" }.toSet()
                    for (i in 0 until oldArr.length()) {
                        val o = oldArr.optJSONObject(i) ?: continue
                        if (o.optString("id") !in ids) cur.put(o)
                    }
                }
                prefs.edit().putString("msgs_$legacyAppId", b.toString()).apply()
            }
        }
    }

    private fun parseMedia(arr: JSONArray?): List<MessageMedia> {
        if (arr == null) return emptyList()
        val out = mutableListOf<MessageMedia>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                MessageMedia(
                    kind = o.optString("kind", "file"),
                    url = o.optString("url"),
                    name = o.optString("name"),
                    size = o.optLong("size", 0L),
                    durationSec = o.optInt("durationSec", 0)
                )
            )
        }
        return out
    }

    private fun mediaToJson(list: List<MessageMedia>): JSONArray {
        val arr = JSONArray()
        for (m in list) {
            arr.put(
                JSONObject().put("kind", m.kind).put("url", m.url).put("name", m.name)
                    .put("size", m.size).put("durationSec", m.durationSec)
            )
        }
        return arr
    }

    fun saveAccounts() {
        val arr = JSONArray()
        for (a in accounts) {
            arr.put(
                JSONObject()
                    .put("appId", a.appId)
                    .put("secret", a.secret)
                    .put("token", a.token)
                    .put("tokenExpireAt", a.tokenExpireAt)
                    .put("botName", a.botName)
                    .put("botAvatar", a.botAvatar)
            )
        }
        prefs.edit()
            .putString("accounts", arr.toString())
            .putString("current", currentAppId)
            .apply()
    }

    /** 保存当前账号的会话和消息。 */
    fun saveData() {
        if (currentAppId.isBlank()) return
        saveDataSnapshot(currentAppId, conversations.toList(), messages.mapValues { it.value.toList() })
    }

    /** 用快照落盘（后台线程安全：只读取传入的拷贝，不再访问正在变化的列表）。 */
    fun saveDataSnapshot(appId: String, convs: List<Conversation>, msgs: Map<String, List<ChatMessage>>) {
        if (appId.isBlank()) return
        val convArr = JSONArray()
        for (c in convs) {
            convArr.put(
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
                    .put("muted", c.muted)
                    .put("pinned", c.pinned)
                    .put("avatarUrl", c.avatarUrl)
                    .put("groupAvatars", JSONArray(c.groupAvatars))
                    .put("infoFetched", c.infoFetched)
                    .put("memberNum", c.memberNum)
                    .put("atMe", c.atMe)
            )
        }
        val root = JSONObject()
        for ((convId, list) in msgs) {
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
                        .put("senderAvatar", m.senderAvatar)
                        .put("recalled", m.recalled)
                        .put("media", mediaToJson(m.media))
                        .put("status", m.status)
                        .put("quoteSender", m.quoteSender)
                        .put("quoteText", m.quoteText)
                        .put("quoteId", m.quoteId)
                )
            }
            root.put(convId, arr)
        }
        prefs.edit()
            .putString("conv_$appId", convArr.toString())
            .putString("msgs_$appId", root.toString())
            .apply()
    }

    fun loadDrafts(): Map<String, String> {
        val raw = prefs.getString("drafts", "") ?: ""
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            val m = HashMap<String, String>()
            val it = o.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = o.optString(k)
                if (v.isNotBlank()) m[k] = v
            }
            m
        }.getOrDefault(emptyMap())
    }

    fun saveDrafts(drafts: Map<String, String>) {
        val o = JSONObject()
        for ((k, v) in drafts) o.put(k, v)
        prefs.edit().putString("drafts", o.toString()).apply()
    }

    fun upsertAccount(acc: Account) {
        val i = accounts.indexOfFirst { it.appId == acc.appId }
        if (i >= 0) accounts[i] = acc else accounts.add(acc)
    }

    /** 切换到指定账号：先保存旧账号数据，再载入新账号数据。 */
    fun switchAccount(appId: String) {
        if (appId == currentAppId) return
        saveData()
        currentAppId = appId
        saveAccounts()
        loadCurrentData()
    }

    fun removeAccount(appId: String) {
        accounts.removeAll { it.appId == appId }
        prefs.edit().remove("conv_$appId").remove("msgs_$appId").apply()
        if (currentAppId == appId) {
            currentAppId = accounts.firstOrNull()?.appId ?: ""
            if (currentAppId.isBlank()) {
                conversations.clear()
                messages.clear()
            } else {
                loadCurrentData()
            }
        }
        saveAccounts()
    }
}
