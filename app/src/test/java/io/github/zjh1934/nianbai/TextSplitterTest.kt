package io.github.zjh1934.nianbai

import io.github.zjh1934.nianbai.core.book.TextSplitter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 两级切分的纯函数回归：空文本、句读边界、块首不落标点、长文本分段、CRLF。 */
class TextSplitterTest {

    @Test fun emptyTextGivesNoChunks() {
        assertTrue(TextSplitter.split("").isEmpty())
        assertTrue(TextSplitter.split("  \n  ").isEmpty())
        assertTrue(TextSplitter.longChunks("").isEmpty())
        assertTrue(TextSplitter.longChunks("  \r\n ").isEmpty())
    }

    @Test fun shortTextKeepsOneChunk() {
        val t = "就一句话。"
        assertEquals(listOf(t), TextSplitter.longChunks(t, 1500))
    }

    @Test fun splitRespectsMaxLenAndKeepsSentences() {
        val text = "风雪山神庙那一日，雪下得正紧。草厅四下里崩塌了半边，他取了毡笠子戴上。" +
            "那雪正下得紧，行不上半里多路，看见一座古庙，林冲顶礼道神明庇佑。"
        val parts = TextSplitter.split(text)
        assertTrue(parts.size >= 2)
        assertTrue("每块 <= 50 字", parts.all { it.length <= 50 })
        assertTrue("不产生空块", parts.all { it.isNotBlank() })
    }

    @Test fun chunkHeadNeverStartsWithPunctuation() {
        val text = "甲".repeat(120) + "，林冲把枪挑了酒葫芦踏着碎琼乱玉往东走。" + "乙".repeat(120)
        val bad = charArrayOf('，', '、', ',', '：', ':', '。', '！', '？', '；', '!', '?', ';')
        for (p in TextSplitter.split(text)) {
            assertTrue("块首落在标点：$p", p.first() !in bad)
        }
    }

    @Test fun longTextSplitsIntoBoundedPartsWithoutLosingCharacters() {
        val text = "这是一段用于测试的文字，每句都不长，但是整体很长。".repeat(120)
        val parts = TextSplitter.longChunks(text, 1500)
        assertTrue("应分成多条任务", parts.size >= 2)
        assertTrue("每段 <= 1500 字", parts.all { it.length <= 1500 })
        val plain = { s: String -> s.filter { !it.isWhitespace() } }
        assertEquals(plain(text), plain(parts.joinToString("")))
    }

    @Test fun crlfIsNormalized() {
        val parts = TextSplitter.split("第一行\r\n第二行。第三行")
        assertTrue(parts.all { !it.contains('\r') })
        assertTrue(parts.isNotEmpty())
    }
}
