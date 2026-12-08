package io.github.zjh1934.nianbai.core.book

import android.content.Context
import org.json.JSONObject
import java.io.File

/** v0.4.0 · 阅读进度：按「书名|章名」记滚到第几段，退出再进来接着看。 */
object ReadingState {
    private fun f(c: Context) = File(c.filesDir, "reading_state.json")
    private fun all(c: Context): JSONObject = try { JSONObject(f(c).readText()) } catch (_: Throwable) { JSONObject() }
    fun get(c: Context, key: String): Int = try { all(c).optInt(key, 0) } catch (_: Throwable) { 0 }
    fun save(c: Context, key: String, para: Int) {
        if (key.isEmpty()) return
        try {
            val o = all(c); o.put(key, para)
            val t = File(c.filesDir, "reading_state.tmp")
            t.writeText(o.toString()); t.renameTo(f(c))
        } catch (_: Throwable) { }
    }
    fun forget(c: Context, book: String) {
        try {
            val o = all(c)
            o.keys().asSequence().filter { it.startsWith("$book|") }.toList().forEach { o.remove(it) }
            val t = File(c.filesDir, "reading_state.tmp")
            t.writeText(o.toString()); t.renameTo(f(c))
        } catch (_: Throwable) { }
    }
}
