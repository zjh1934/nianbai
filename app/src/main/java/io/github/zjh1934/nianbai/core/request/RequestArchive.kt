package io.github.zjh1934.nianbai.core.request

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * v0.3.0 · 请求文本留存（对照老听本 core/RequestArchive.kt 语义重写）。
 * 只留文本，不留音频；不进运行日志、不进诊断导出。两渠道分开，最多各 100 条。
 */
object RequestArchive {
    const val GATEWAY = "gateway"
    const val RELAY = "relay"
    const val MAX_KEEP = 100
    data class Entry(val id: String, val source: String, val text: String, val ts: Long) {
        fun toJson() = JSONObject().put("id", id).put("source", source).put("text", text).put("ts", ts)
    }
    private val lock = Any()
    private fun f(c: Context) = File(c.filesDir, "request_archive.json")
    private fun read(c: Context): MutableList<Entry> = synchronized(lock) {
        val out = ArrayList<Entry>()
        try {
            val a = JSONArray(f(c).readText())
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val t = o.optString("text", ""); val s = o.optString("source", "")
                if (t.isNotEmpty() && (s == GATEWAY || s == RELAY))
                    out.add(Entry(o.optString("id", UUID.randomUUID().toString()), s, t, o.optLong("ts", 0L)))
            }
        } catch (_: Throwable) { }
        out
    }
    fun add(c: Context, source: String, text: String) {
        if (text.isBlank()) return
        synchronized(lock) {
            val all = read(c)
            all.add(Entry(UUID.randomUUID().toString(), source, text, System.currentTimeMillis()))
            while (all.count { it.source == source } > MAX_KEEP) {
                val idx = all.indexOfFirst { it.source == source }
                if (idx < 0) break else all.removeAt(idx)
            }
            try {
                val a = JSONArray(); all.forEach { a.put(it.toJson()) }
                val t = File(c.filesDir, "request_archive.tmp")
                t.writeText(a.toString()); t.renameTo(f(c))
            } catch (_: Throwable) { }
        }
    }
    fun list(c: Context, source: String, limit: Int = 10): List<Entry> =
        read(c).filter { it.source == source }.asReversed().take(limit)
    /** v0.7.0 · 多选删除：只按 id 摘掉，别的渠道一条不动。 */
    fun remove(c: Context, source: String, ids: Set<String>) {
        if (ids.isEmpty()) return
        synchronized(lock) {
            try {
                val a = JSONArray()
                read(c).filter { it.source != source || it.id !in ids }.forEach { a.put(it.toJson()) }
                val t = File(c.filesDir, "request_archive.tmp")
                t.writeText(a.toString()); t.renameTo(f(c))
            } catch (_: Throwable) { }
        }
    }
    fun clear(c: Context, source: String) {
        synchronized(lock) {
            try {
                val a = JSONArray(); read(c).filter { it.source != source }.forEach { a.put(it.toJson()) }
                val t = File(c.filesDir, "request_archive.tmp")
                t.writeText(a.toString()); t.renameTo(f(c))
            } catch (_: Throwable) { }
        }
    }
}
