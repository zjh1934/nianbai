package io.github.zjh1934.nianbai.core.book

import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

data class Chapter(val title: String, val text: String)
data class Book(val title: String, val chapters: List<Chapter>)

object BookParser {
    private val CHAPTER = Regex("^\\s*(第[零一二三四五六七八九十百千两0-9]+[章节回部篇卷][^\\n]{0,30})\\s*$", RegexOption.MULTILINE)

    fun parseTxt(name: String, bytes: ByteArray): Book {
        var raw = String(bytes, Charsets.UTF_8)
        if (raw.startsWith("\uFEFF")) raw = raw.removePrefix("\uFEFF")
        val hits = CHAPTER.findAll(raw).toList()
        val chapters = mutableListOf<Chapter>()
        if (hits.isEmpty()) {
            chapters.add(Chapter("正文", raw))
        } else {
            hits.forEachIndexed { i, m ->
                val end = if (i + 1 < hits.size) hits[i + 1].range.first else raw.length
                chapters.add(Chapter(m.groupValues[1].trim(), raw.substring(m.range.last + 1, end).trim()))
            }
            val head = raw.substring(0, hits.first().range.first).trim()
            if (head.length > 80) chapters.add(0, Chapter("开篇", head))
        }
        return Book(name.substringBeforeLast('.'), chapters.filter { it.text.isNotBlank() })
    }

    fun parseEpub(name: String, bytes: ByteArray): Book {
        val parts = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            var e = z.nextEntry
            while (e != null) {
                if (!e.isDirectory && (e.name.endsWith(".xhtml") || e.name.endsWith(".html") || e.name.endsWith(".htm"))) {
                    val html = z.readBytes().toString(Charsets.UTF_8)
                    parts.add(stripHtml(html))
                }
                e = z.nextEntry
            }
        }
        val text = parts.joinToString("\n")
        return parseTxt(name, text.toByteArray(Charsets.UTF_8))
    }

    private fun stripHtml(s: String): String = s
        .replace(Regex("(?is)<(script|style).*?</\\1>"), "")
        .replace(Regex("(?s)<[^>]+>"), " ")
        .replace("&nbsp;", " ").replace("&amp;", "&")
        .replace("&lt;", "<").replace("&gt;", ">")
        .replace(Regex("[ \t]+"), " ")
        .trim()

    fun toJson(b: Book) = JSONObject().apply {
        put("title", b.title)
        put("chapters", org.json.JSONArray().also { arr ->
            b.chapters.forEach { arr.put(JSONObject().put("title", it.title).put("text", it.text)) }
        })
    }
}
