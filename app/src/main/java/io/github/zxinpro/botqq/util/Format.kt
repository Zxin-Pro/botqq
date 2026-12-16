package io.github.zxinpro.botqq.util

import java.text.SimpleDateFormat
import java.time.OffsetDateTime
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Format {
    /** 取字符串末尾 n 位（OpenID 截短显示用）。 */
    fun tail(s: String, n: Int = 6): String {
        if (s.length <= n) return s
        return s.substring(s.length - n)
    }

    /** 解析 QQ 事件里的 RFC3339 时间字符串，失败时回退到 fallback。 */
    fun parseRfc3339(s: String, fallback: Long = System.currentTimeMillis()): Long {
        if (s.isBlank()) return fallback
        return runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrDefault(fallback)
    }

    /** 会话列表右上角的时间：今天显示 HH:mm，昨天显示「昨天」，更早显示日期。 */
    fun conversationTime(ms: Long, now: Long = System.currentTimeMillis()): String {
        if (ms <= 0L) return ""
        val t = Calendar.getInstance().apply { timeInMillis = ms }
        val n = Calendar.getInstance().apply { timeInMillis = now }

        val sameYear = t.get(Calendar.YEAR) == n.get(Calendar.YEAR)
        val sameDay = sameYear && t.get(Calendar.DAY_OF_YEAR) == n.get(Calendar.DAY_OF_YEAR)
        if (sameDay) {
            return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
        }
        val yesterday = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, -1)
        }
        if (sameYear && t.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
            t.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
        ) {
            return "昨天"
        }
        if (sameYear) {
            return SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(ms))
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(ms))
    }

    /** 聊天窗口里的时间分隔条：今天 HH:mm，跨天带上日期。 */
    fun chatTimeLabel(ms: Long, now: Long = System.currentTimeMillis()): String {
        val t = Calendar.getInstance().apply { timeInMillis = ms }
        val n = Calendar.getInstance().apply { timeInMillis = now }
        val sameYear = t.get(Calendar.YEAR) == n.get(Calendar.YEAR)
        val sameDay = sameYear && t.get(Calendar.DAY_OF_YEAR) == n.get(Calendar.DAY_OF_YEAR)
        return if (sameDay) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
        } else if (sameYear) {
            SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ms))
        } else {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ms))
        }
    }
}
