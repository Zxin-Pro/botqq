package io.github.zxinpro.botqq.data

import androidx.compose.runtime.Immutable

/** QQ 官方机器人的三种会话类型。 */
enum class ConvType(val key: String, val label: String) {
    C2C("c2c", "好友"),
    GROUP("group", "群聊"),
    DM("dm", "频道私信")
}

/** 一个已登录的机器人账号（AppID + AppSecret）。 */
@Immutable
data class Account(
    val appId: String,
    val secret: String,
    val token: String = "",
    val tokenExpireAt: Long = 0L,
    val botName: String = "",
    val botAvatar: String = ""
)

@Immutable
data class Conversation(
    val id: String,
    val type: ConvType,
    val targetId: String,
    val name: String,
    val lastText: String = "",
    val lastTime: Long = 0L,
    val unread: Int = 0,
    /** 最近一条收到的消息 id，用来做被动回复（60 分钟内有效）。 */
    val lastMsgId: String? = null,
    /** 最近一条收到的消息时间（毫秒）。 */
    val lastMsgTime: Long = 0L,
    /** 对同一个 msg_id 的回复序号（msg_seq），避免重复。 */
    val replySeq: Int = 0,
    /** 消息免打扰 */
    val muted: Boolean = false,
    /** 置顶会话 */
    val pinned: Boolean = false,
    /** 好友 / 频道私信的用户头像 URL */
    val avatarUrl: String = "",
    /** 群聊：用群里发言成员的头像拼群头像（最多 4 个） */
    val groupAvatars: List<String> = emptyList(),
    /** 是否已经尝试拉取过资料（避免重复请求） */
    val infoFetched: Boolean = false,
    /** 群人数（群信息接口能拿到时更新） */
    val memberNum: Int = 0,
    /** 有人在群里 @ 机器人（列表显示「[有人@我]」） */
    val atMe: Boolean = false
)

@Immutable
data class MessageMedia(
    val kind: String = "file",   // image / video / voice / file
    val url: String = "",
    val name: String = "",
    val size: Long = 0L,
    val durationSec: Int = 0
)

@Immutable
data class ChatMessage(
    val id: String,
    val convId: String,
    val senderId: String,
    val senderName: String,
    val content: String,
    val time: Long,
    val fromMe: Boolean = false,
    val senderAvatar: String = "",
    val recalled: Boolean = false,
    val media: List<MessageMedia> = emptyList(),
    /** ok / sending / failed */
    val status: String = "ok",
    val quoteSender: String = "",
    val quoteText: String = "",
    val quoteId: String = ""
)

data class BotProfile(
    val id: String,
    val username: String,
    val avatar: String
)

data class UserInfo(
    val username: String,
    val avatar: String,
    val allowProactiveMsg: Boolean
)

data class GroupInfo(
    val name: String,
    val fingerMemo: String,
    val classText: String,
    val tags: List<String>,
    val memberNum: Int,
    val ownerOpenid: String
)

/** 聊天信息页展示的详细资料。 */
data class ConvDetail(
    val lines: List<Pair<String, String>> = emptyList(),
    val error: String? = null
)
