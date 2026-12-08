package io.github.zjh1934.nianbai

import io.github.zjh1934.nianbai.core.tts.PreviewText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 试听文字：空白回退默认 / 换行归一 / 超长截断 / 正常文字不改。 */
class PreviewTextTest {

    @Test fun blankFallsBackToDefault() {
        assertEquals(PreviewText.DEFAULT, PreviewText.normalize(""))
        assertEquals(PreviewText.DEFAULT, PreviewText.normalize("   \n \t "))
    }

    @Test fun normalTextKeptAsIs() {
        assertEquals("今天天气不错。", PreviewText.normalize("今天天气不错。"))
        assertEquals("两侧去空白", PreviewText.normalize("  两侧去空白  "))
    }

    @Test fun lineBreaksBecomeSpaces() {
        assertEquals("第一行 第二行", PreviewText.normalize("第一行\r\n第二行"))
        assertEquals("甲 乙", PreviewText.normalize("甲\t乙"))
    }

    @Test fun tooLongIsTruncated() {
        val s = PreviewText.normalize("字".repeat(500))
        assertEquals(PreviewText.MAX, s.length)
        assertTrue(s.all { it == '字' })
    }

    @Test fun defaultIsShortAndNonEmpty() {
        assertTrue(PreviewText.DEFAULT.isNotBlank())
        assertTrue(PreviewText.DEFAULT.length <= PreviewText.MAX)
    }
}
