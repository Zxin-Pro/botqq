package io.github.zxinpro.botqq.net

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** 只读调用 AstrBot 面板已有的会话记录接口（用于同步 AstrBot 发出的消息）。 */
object AstrBotApi {
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private fun base(url: String) = url.trim().trimEnd('/')

    /** 登录 AstrBot 面板，返回 token。 */
    fun login(url: String, username: String, password: String): String {
        val body = JSONObject().put("username", username).put("password", password).toString()
        val req = Request.Builder().url(base(url) + "/api/auth/login")
            .post(body.toRequestBody(JSON)).build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull() ?: JSONObject()
            if (!resp.isSuccessful || json.optString("status") != "ok") {
                throw ApiException(resp.code, json.optString("message", "AstrBot 登录失败 (HTTP ${resp.code})"))
            }
            val token = json.optJSONObject("data")?.optString("token").orEmpty()
            if (token.isNotBlank()) return token
            val cookie = resp.headers["Set-Cookie"] ?: ""
            val m = Regex("astrbot_dashboard_jwt=([^;]+)").find(cookie)
            if (m != null) return m.groupValues[1]
            throw ApiException(-1, "AstrBot 登录失败：未返回 token")
        }
    }

    /** 拉取会话列表（带 history）。返回 data 对象：{conversations: [...], pagination: {...}} */
    fun listConversations(url: String, token: String, page: Int, pageSize: Int): JSONObject {
        val u = base(url) + "/api/v1/conversations?page=$page&page_size=$pageSize" +
            "&include_history=true&sort_by=updated_at&sort_order=desc"
        val req = Request.Builder().url(u).header("Authorization", "Bearer $token").get().build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull() ?: JSONObject()
            if (!resp.isSuccessful) {
                throw ApiException(resp.code, json.optString("message", "AstrBot HTTP ${resp.code}"))
            }
            if (json.optString("status") != "ok") {
                throw ApiException(401, json.optString("message", "AstrBot 请求失败"))
            }
            return json.optJSONObject("data") ?: JSONObject()
        }
    }
}
