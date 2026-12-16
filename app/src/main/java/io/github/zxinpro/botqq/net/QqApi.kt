package io.github.zxinpro.botqq.net

import io.github.zxinpro.botqq.data.BotProfile
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ApiException(val code: Int, override val message: String) : Exception(message)

/** QQ 官方机器人 OpenAPI 封装（https://api.bot.qq.com）。 */
object QqApi {
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    const val BASE = "https://api.bot.qq.com"

    data class TokenResult(val token: String, val expiresIn: Long)

    /** 用 AppID + AppSecret 换取 access_token（默认 7200 秒有效）。 */
    fun getAccessToken(appId: String, secret: String): TokenResult {
        val body = JSONObject().put("appId", appId).put("clientSecret", secret).toString()
        val json = request("$BASE/app/getAppAccessToken", token = null, body = body)
        val token = json.optString("access_token")
        if (token.isBlank()) {
            throw ApiException(json.optInt("code", -1), json.optString("message", "获取 access_token 失败"))
        }
        val expires = json.optString("expires_in").toLongOrNull() ?: 7200L
        return TokenResult(token, expires)
    }

    /** 机器人自己的资料（昵称、头像）。 */
    fun getProfile(token: String): BotProfile {
        val json = request("$BASE/users/@me", token, null)
        return BotProfile(json.optString("id"), json.optString("username"), json.optString("avatar"))
    }

    /** 获取 WebSocket 网关地址。 */
    fun getGateway(token: String): String {
        val json = request("$BASE/gateway", token, null)
        val url = json.optString("url")
        if (url.isBlank()) throw ApiException(-1, "获取网关失败")
        return url
    }

    /** 发送单聊（好友）消息；msgId 为空时是主动消息。 */
    fun sendUserMessage(token: String, userOpenId: String, content: String, msgId: String?, msgSeq: Int?): String =
        sendMessage("$BASE/v2/users/$userOpenId/messages", token, content, msgId, msgSeq)

    /** 发送群聊消息。 */
    fun sendGroupMessage(token: String, groupOpenId: String, content: String, msgId: String?, msgSeq: Int?): String =
        sendMessage("$BASE/v2/groups/$groupOpenId/messages", token, content, msgId, msgSeq)

    /** 发送频道私信消息。 */
    fun sendDmMessage(token: String, guildId: String, content: String, msgId: String?): String =
        sendMessage("$BASE/dms/$guildId/messages", token, content, msgId, null)

    private fun sendMessage(url: String, token: String, content: String, msgId: String?, msgSeq: Int?): String {
        val body = JSONObject().put("content", content).put("msg_type", 0)
        if (!msgId.isNullOrBlank()) {
            body.put("msg_id", msgId)
            if (msgSeq != null) body.put("msg_seq", msgSeq)
        }
        val json = request(url, token, body.toString())
        return json.optString("id")
    }

    private fun request(url: String, token: String?, body: String?): JSONObject {
        val builder = Request.Builder().url(url)
        if (token != null) builder.header("Authorization", "QQBot $token")
        if (body != null) builder.post(body.toRequestBody(JSON)) else builder.get()
        client.newCall(builder.build()).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull() ?: JSONObject()
            if (!resp.isSuccessful) {
                val code = json.optInt("err_code", json.optInt("code", resp.code))
                throw ApiException(code, json.optString("message", "HTTP ${resp.code}"))
            }
            val errCode = json.optInt("err_code", 0)
            if (errCode != 0) throw ApiException(errCode, json.optString("message", "请求失败"))
            if (json.has("code") && !json.has("access_token") && json.optInt("code", 0) != 0) {
                throw ApiException(json.optInt("code", -1), json.optString("message", "请求失败"))
            }
            return json
        }
    }
}
