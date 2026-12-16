package io.github.zxinpro.botqq.net

import io.github.zxinpro.botqq.data.BotProfile
import io.github.zxinpro.botqq.data.GroupInfo
import io.github.zxinpro.botqq.data.UserInfo
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ApiException(val code: Int, override val message: String) : Exception(message)

/** QQ 官方机器人 OpenAPI 封装（https://api.bot.qq.com）。 */
object QqApi {
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val OCTET = "application/octet-stream".toMediaType()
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

    /** 获取机器人详情（昵称、头像）。 */
    fun getProfile(token: String): BotProfile {
        val json = request("$BASE/users/@me", token)
        return BotProfile(json.optString("id"), json.optString("username"), json.optString("avatar"))
    }

    /** 获取用户基本信息：昵称、头像、是否接收主动消息。 */
    fun getUserInfo(token: String, userOpenId: String): UserInfo {
        val json = request("$BASE/v2/users/$userOpenId/info", token)
        return UserInfo(
            username = json.optString("username"),
            avatar = json.optString("avatar"),
            allowProactiveMsg = json.optBoolean("allow_proactive_msg", false)
        )
    }

    /** 获取群信息：群名称、简介、分类、标签、成员数、群主（该接口需白名单）。 */
    fun getGroupInfo(token: String, groupOpenId: String): GroupInfo {
        val json = request("$BASE/v2/groups/$groupOpenId/info", token)
        val tags = mutableListOf<String>()
        val arr = json.optJSONArray("group_tags")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) tags.add(s)
            }
        }
        return GroupInfo(
            name = json.optString("group_name"),
            fingerMemo = json.optString("group_finger_memo"),
            classText = json.optString("group_class_text"),
            tags = tags,
            memberNum = json.optInt("group_member_num", 0),
            ownerOpenid = json.optString("owner_openid")
        )
    }

    /** 获取 WebSocket 网关地址。 */
    fun getGateway(token: String): String {
        val json = request("$BASE/gateway", token)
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

    /** 发送群聊 Markdown 消息（用来做真 @：内容里带 <qqbot-at-user id="" />）。 */
    fun sendGroupMarkdown(token: String, groupOpenId: String, markdown: String, msgId: String?, msgSeq: Int?): String {
        val body = JSONObject()
            .put("msg_type", 2)
            .put("markdown", JSONObject().put("content", markdown))
        if (!msgId.isNullOrBlank()) {
            body.put("msg_id", msgId)
            if (msgSeq != null) body.put("msg_seq", msgSeq)
        }
        val json = request("$BASE/v2/groups/$groupOpenId/messages", token, body.toString())
        return json.optString("id")
    }

    /** 发送频道私信消息。 */
    fun sendDmMessage(token: String, guildId: String, content: String, msgId: String?): String =
        sendMessage("$BASE/dms/$guildId/messages", token, content, msgId, null)

    /** 撤回单聊消息（2 分钟内）。 */
    fun recallUserMessage(token: String, userOpenId: String, messageId: String) {
        request("$BASE/v2/users/$userOpenId/messages/$messageId", token, method = "DELETE")
    }

    /** 撤回群聊消息（2 分钟内）。 */
    fun recallGroupMessage(token: String, groupOpenId: String, messageId: String) {
        request("$BASE/v2/groups/$groupOpenId/messages/$messageId", token, method = "DELETE")
    }

    /** 撤回频道私信消息。 */
    fun recallDmMessage(token: String, guildId: String, messageId: String) {
        request("$BASE/dms/$guildId/messages/$messageId", token, method = "DELETE")
    }


    // ---------------- 富媒体（图片 / 视频 / 语音 / 文件） ----------------

    /**
     * 上传富媒体并返回 file_info。
     * 5MB 以内走 file_data（base64）直传，超过走分片上传（upload_prepare → PUT → upload_part_finish → files）。
     */
    fun uploadMedia(token: String, isGroup: Boolean, targetId: String, fileType: Int, data: ByteArray, fileName: String): String {
        val base = if (isGroup) "$BASE/v2/groups/$targetId" else "$BASE/v2/users/$targetId"
        if (data.size <= 5 * 1024 * 1024) {
            val body = JSONObject()
                .put("file_type", fileType)
                .put("file_name", fileName)
                .put("file_data", android.util.Base64.encodeToString(data, android.util.Base64.NO_WRAP))
            val json = request("$base/files", token, body.toString())
            val fi = json.optString("file_info")
            if (fi.isBlank()) throw ApiException(-1, "上传失败：未返回 file_info")
            return fi
        }
        val md5 = md5Hex(data)
        val sha1 = digestHex("SHA-1", data)
        val md5_10m = md5Hex(data.copyOf(minOf(data.size, 10_002_432)))
        val prepBody = JSONObject()
            .put("file_type", fileType)
            .put("file_size", data.size.toString())
            .put("file_name", fileName)
            .put("md5", md5)
            .put("sha1", sha1)
            .put("md5_10m", md5_10m)
        val prep = request("$base/upload_prepare", token, prepBody.toString())
        val uploadId = prep.optString("upload_id")
        if (uploadId.isBlank()) throw ApiException(-1, "分片上传预上传失败")
        val parts = prep.optJSONArray("parts") ?: JSONArray()
        val plist = mutableListOf<JSONObject>()
        for (i in 0 until parts.length()) parts.optJSONObject(i)?.let { plist.add(it) }
        plist.sortBy { it.optInt("index", 0) }
        var offset = 0
        for (part in plist) {
            val idx = part.optInt("index", 0)
            val size = part.optString("block_size").toIntOrNull() ?: part.optInt("block_size", 0)
            if (size <= 0) continue
            val end = minOf(offset + size, data.size)
            if (end <= offset) break
            val chunk = data.copyOfRange(offset, end)
            offset = end
            val url = part.optString("presigned_url")
            val putReq = Request.Builder().url(url).put(chunk.toRequestBody(OCTET)).build()
            client.newCall(putReq).execute().use { resp ->
                if (!resp.isSuccessful) throw ApiException(resp.code, "分片上传失败 HTTP ${resp.code}")
            }
            val pfBody = JSONObject()
                .put("upload_id", uploadId)
                .put("part_index", idx)
                .put("block_size", chunk.size)
                .put("md5", md5Hex(chunk))
            request("$base/upload_part_finish", token, pfBody.toString())
        }
        val mergeBody = JSONObject()
            .put("file_type", fileType)
            .put("srv_send_msg", false)
            .put("file_name", fileName)
            .put("upload_id", uploadId)
        val merged = request("$base/files", token, mergeBody.toString())
        val fi = merged.optString("file_info")
        if (fi.isBlank()) throw ApiException(-1, "上传失败：未返回 file_info")
        return fi
    }

    /** 发送富媒体消息（msg_type=7）。 */
    fun sendMediaMessage(token: String, isGroup: Boolean, targetId: String, fileInfo: String, msgId: String?, msgSeq: Int?): String {
        val url = if (isGroup) "$BASE/v2/groups/$targetId/messages" else "$BASE/v2/users/$targetId/messages"
        val body = JSONObject()
            .put("msg_type", 7)
            .put("media", JSONObject().put("file_info", fileInfo))
        if (!msgId.isNullOrBlank()) {
            body.put("msg_id", msgId)
            if (msgSeq != null) body.put("msg_seq", msgSeq)
        }
        val json = request(url, token, body.toString())
        return json.optString("id")
    }

    private fun md5Hex(data: ByteArray): String = digestHex("MD5", data)

    private fun digestHex(alg: String, data: ByteArray): String =
        java.security.MessageDigest.getInstance(alg).digest(data).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun sendMessage(url: String, token: String, content: String, msgId: String?, msgSeq: Int?): String {
        val body = JSONObject().put("content", content).put("msg_type", 0)
        if (!msgId.isNullOrBlank()) {
            body.put("msg_id", msgId)
            if (msgSeq != null) body.put("msg_seq", msgSeq)
        }
        val json = request(url, token, body.toString())
        return json.optString("id")
    }

    private fun request(
        url: String,
        token: String?,
        body: String? = null,
        method: String? = null
    ): JSONObject {
        val builder = Request.Builder().url(url)
        if (token != null) builder.header("Authorization", "QQBot $token")
        when (method ?: if (body != null) "POST" else "GET") {
            "POST" -> builder.post((body ?: "{}").toRequestBody(JSON))
            "DELETE" -> builder.delete()
            else -> builder.get()
        }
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
