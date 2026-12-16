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

    private val WEEKDAYS = arrayOf("星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六")

    private fun dayDiff(from: Calendar, to: Calendar): Long {
        val zone = java.time.ZoneId.systemDefault()
        val d1 = java.time.Instant.ofEpochMilli(from.timeInMillis).atZone(zone).toLocalDate()
        val d2 = java.time.Instant.ofEpochMilli(to.timeInMillis).atZone(zone).toLocalDate()
        return java.time.temporal.ChronoUnit.DAYS.between(d2, d1)
    }

    /** 聊天窗口里的时间分隔条，仿 QQ：今天 HH:mm / 昨天 HH:mm / 星期三 HH:mm / 12月16日 21:03 / 2025年12月16日 21:03 */
    fun chatTimeLabel(ms: Long, now: Long = System.currentTimeMillis()): String {
        val t = Calendar.getInstance().apply { timeInMillis = ms }
        val n = Calendar.getInstance().apply { timeInMillis = now }
        val hm = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
        val diff = dayDiff(t, n)
        return when {
            diff == 0L -> hm
            diff == 1L -> "昨天 $hm"
            diff in 2L..6L -> WEEKDAYS[t.get(Calendar.DAY_OF_WEEK) - 1] + " " + hm
            t.get(Calendar.YEAR) == n.get(Calendar.YEAR) ->
                "${t.get(Calendar.MONTH) + 1}月${t.get(Calendar.DAY_OF_MONTH)}日 $hm"
            else ->
                "${t.get(Calendar.YEAR)}年${t.get(Calendar.MONTH) + 1}月${t.get(Calendar.DAY_OF_MONTH)}日 $hm"
        }
    }
}
