package io.github.zxinpro.botqq.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test
    fun tailKeepsLastSixChars() {
        assertEquals("ABCDEF", Format.tail("0123456789ABCDEF"))
        assertEquals("abc", Format.tail("abc"))
        assertEquals("", Format.tail(""))
    }

    @Test
    fun parsesRfc3339Timestamp() {
        // 2026-07-21T10:00:00+08:00 == 2026-07-21T02:00:00Z
        assertEquals(1784599200000L, Format.parseRfc3339("2026-07-21T10:00:00+08:00"))
    }

    @Test
    fun parseFallsBackOnBadInput() {
        assertEquals(123L, Format.parseRfc3339("not-a-date", 123L))
        assertEquals(123L, Format.parseRfc3339("", 123L))
    }
}
