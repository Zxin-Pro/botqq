package io.github.zxinpro.botqq.data

/** QQ 官方机器人的三种会话类型。 */
enum class ConvType(val key: String, val label: String) {
    C2C("c2c", "好友"),
    GROUP("group", "群聊"),
    DM("dm", "频道私信")
}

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
    val replySeq: Int = 0
)

data class ChatMessage(
    val id: String,
    val convId: String,
    val senderId: String,
    val senderName: String,
    val content: String,
    val time: Long,
    val fromMe: Boolean = false
)

data class BotProfile(
    val id: String,
    val username: String,
    val avatar: String
)
