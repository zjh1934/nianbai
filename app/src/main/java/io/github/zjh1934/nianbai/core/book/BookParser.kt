package io.github.zjh1934.nianbai.core.book

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

data class Chapter(val title: String, val text: String)
data class Book(val title: String, val chapters: List<Chapter>)

/**
 * v0.3.0 · 导入（对照老听本 Importer / TocRules / ChapterSplitter 语义重写）。
 * TXT 走多条候选规则自动选优 + 书前目录页簇丢弃 + 按字数兜底；
 * EPUB 按 zip 内 xhtml 顺序拼正文再走同一套切章。正文一个字不改。
 */
object BookParser {
    fun parseTxt(name: String, bytes: ByteArray): Book {
        val raw = String(bytes, Charsets.UTF_8)
        val chapters = TocRules.split(name, raw)
        return Book(name.substringBeforeLast('.'), chapters)
    }
    fun parseEpub(name: String, bytes: ByteArray): Book {
        val parts = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            var e = z.nextEntry
            while (e != null) {
                if (!e.isDirectory && (e.name.endsWith(".xhtml") || e.name.endsWith(".html") || e.name.endsWith(".htm"))) {
                    parts.add(stripHtml(z.readBytes().toString(Charsets.UTF_8)))
                }
                e = z.nextEntry
            }
        }
        val raw = parts.joinToString("\n")
        return Book(name.substringBeforeLast('.'), TocRules.split(name, raw))
    }
    private fun stripHtml(s: String): String = s
        .replace(Regex("(?is)<(script|style).*?</\\1>"), "")
        .replace(Regex("(?s)<[^>]+>"), " ")
        .replace("&nbsp;", " ").replace("&amp;", "&")
        .replace("&lt;", "<").replace("&gt;", ">")
        .replace(Regex("[ \\t]+"), " ").trim()
    fun toJson(b: Book) = JSONObject().apply {
        put("title", b.title)
        put("chapters", JSONArray().also { arr ->
            b.chapters.forEach { arr.put(JSONObject().put("title", it.title).put("text", it.text)) }
        })
    }
}
