package com.android.bilipai.tv.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** 遥控器屏幕键盘布局与编辑模型（纯 JVM，无 Android 依赖）。 */
class TvRemoteKeyboardTest {

    @Test
    fun applyKeyAppendsPrintableCharacters() {
        assertEquals("bili", TvKeyboardLayout.applyKey("bil", "i"))
    }

    @Test
    fun applyKeyBackspaceDropsLastCharacter() {
        assertEquals("bili", TvKeyboardLayout.applyKey("bilip", TvKeyboardLayout.BACKSPACE))
        assertEquals("", TvKeyboardLayout.applyKey("", TvKeyboardLayout.BACKSPACE))
    }

    @Test
    fun applyKeyTypesSpace() {
        assertEquals("a b", TvKeyboardLayout.applyKey("a ", "b"))
        assertEquals("a ", TvKeyboardLayout.applyKey("a", " "))
    }

    @Test
    fun applyKeyTruncatesAtMaxLength() {
        val oversize = "x".repeat(TvKeyboardLayout.MAX_QUERY_LENGTH + 16)
        val result = TvKeyboardLayout.applyKey(oversize, "y")
        assertEquals(TvKeyboardLayout.MAX_QUERY_LENGTH, result.length)
    }

    @Test
    fun applyKeyIgnoresEmptyKey() {
        assertEquals("draft", TvKeyboardLayout.applyKey("draft", ""))
    }

    @Test
    fun layoutHasFourRowsWithUniqueKeys() {
        assertEquals(4, TvKeyboardLayout.rows.size)
        assertEquals(10, TvKeyboardLayout.rows[0].size)
        val all = TvKeyboardLayout.rows.flatten()
        assertEquals(all.size, all.distinct().size, "键盘键位不允许重复")
    }

    @Test
    fun firstKeyIsTopLeftOfLayout() {
        assertEquals("1", TvKeyboardLayout.firstKey)
        assertEquals(TvKeyboardLayout.firstKey, TvKeyboardLayout.rows.first().first())
    }

    @Test
    fun backspaceSentinelIsNotAValidCharacter() {
        assertTrue(TvKeyboardLayout.BACKSPACE.all { it.isISOControl() })
        assertTrue(TvKeyboardLayout.rows.flatten().none { it == TvKeyboardLayout.BACKSPACE })
    }
}
