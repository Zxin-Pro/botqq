package io.github.zxinpro.botqq.util

import android.icu.text.Transliterator

/** 取名字首字母（汉字用 ICU 转拼音），用于联系人字母索引。 */
object Pinyin {
    private val han = runCatching { Transliterator.getInstance("Han-Latin") }.getOrNull()
    private val ascii = runCatching { Transliterator.getInstance("Latin-ASCII") }.getOrNull()

    fun initial(name: String): Char {
        val s = name.trim()
        if (s.isEmpty()) return '#'
        val c = s[0]
        if (c in 'A'..'Z' || c in 'a'..'z') return c.uppercaseChar()
        return try {
            val t = han?.transliterate(s.take(1)) ?: ""
            val a = ascii?.transliterate(t) ?: t
            a.firstOrNull { it in 'A'..'Z' || it in 'a'..'z' }?.uppercaseChar() ?: '#'
        } catch (e: Throwable) {
            '#'
        }
    }
}
