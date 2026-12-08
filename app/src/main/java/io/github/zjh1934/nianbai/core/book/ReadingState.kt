package io.github.zjh1934.nianbai.core.book

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * v0.6.0 · 阅读进度 + 书签。按「书名|章名」记滚到第几段；书签按书归集，
 * 一条 = 章名 + 段号 + 打标时间，可在阅读页跳过去 / 删掉。
 */
object ReadingState {
    private fun f(c: Context) = File(c.filesDir, "reading_state.json")
    private fun all(c: Context): JSONObject = try { JSONObject(f(c).readText()) } catch (_: Throwable) { JSONObject() }
    private fun write(c: Context, o: JSONObject) {
        try {
            val t = File(c.filesDir, "reading_state.tmp")
            t.writeText(o.toString()); t.renameTo(f(c))
        } catch (_: Throwable) { }
    }
    fun get(c: Context, key: String): Int = try { all(c).optInt(key, 0) } catch (_: Throwable) { 0 }
    fun save(c: Context, key: String, para: Int) {
        if (key.isEmpty()) return
        val o = all(c); o.put(key, para); write(c, o)
    }
    fun forget(c: Context, book: String) {
        val o = all(c)
        o.keys().asSequence().filter { it.startsWith("$book|") }.toList().forEach { o.remove(it) }
        o.remove("bm:$book"); write(c, o)
    }
    data class Bookmark(val chapter: String, val para: Int, val at: Long)
    fun bookmarks(c: Context, book: String): List<Bookmark> = try {
        val a = all(c).optJSONArray("bm:$book") ?: JSONArray()
        (0 until a.length()).mapNotNull { i ->
            val x = a.optJSONObject(i) ?: return@mapNotNull null
            Bookmark(x.optString("chapter", "正文"), x.optInt("para", 0), x.optLong("at", 0L))
        }
    } catch (_: Throwable) { emptyList() }
    fun addBookmark(c: Context, book: String, chapter: String, para: Int) {
        val o = all(c); val a = o.optJSONArray("bm:$book") ?: JSONArray()
        if ((0 until a.length()).any { i -> a.optJSONObject(i)?.optInt("para", -1) == para &&
                a.optJSONObject(i)?.optString("chapter") == chapter }) return
        a.put(JSONObject().put("chapter", chapter).put("para", para).put("at", System.currentTimeMillis()))
        o.put("bm:$book", a); write(c, o)
    }
    fun removeBookmark(c: Context, book: String, chapter: String, para: Int) {
        val o = all(c); val a = o.optJSONArray("bm:$book") ?: JSONArray()
        val out = JSONArray()
        for (i in 0 until a.length()) {
            val x = a.optJSONObject(i) ?: continue
            if (x.optInt("para", -1) == para && x.optString("chapter") == chapter) continue
            out.put(x)
        }
        o.put("bm:$book", out); write(c, o)
    }
}
