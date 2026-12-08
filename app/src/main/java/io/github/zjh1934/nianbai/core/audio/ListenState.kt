package io.github.zjh1934.nianbai.core.audio

import android.content.Context
import org.json.JSONObject
import java.io.File

/** v0.3.0 · 断点续听：按队列 id 记曲目路径与毫秒位置，重启后接着听。 */
object ListenState {
    data class Pos(val trackId: String, val ms: Long)
    private fun f(c: Context) = File(c.filesDir, "listen_state.json")
    private fun all(c: Context): JSONObject = try {
        JSONObject(f(c).readText())
    } catch (_: Throwable) { JSONObject() }
    fun get(c: Context, queueId: String): Pos? = try {
        val o = all(c).optJSONObject(queueId) ?: return null
        val id = o.optString("trackId", ""); val ms = o.optLong("ms", 0L)
        if (id.isEmpty() || ms <= 0L) null else Pos(id, ms)
    } catch (_: Throwable) { null }
    fun save(c: Context, queueId: String, trackId: String, ms: Long) {
        if (queueId.isEmpty() || trackId.isEmpty()) return
        try {
            val o = all(c)
            o.put(queueId, JSONObject().put("trackId", trackId).put("ms", ms.coerceAtLeast(0L)))
            val t = File(c.filesDir, "listen_state.tmp")
            t.writeText(o.toString()); t.renameTo(f(c))
        } catch (_: Throwable) { }
    }
    fun clear(c: Context, queueId: String) {
        try {
            val o = all(c); o.remove(queueId)
            val t = File(c.filesDir, "listen_state.tmp")
            t.writeText(o.toString()); t.renameTo(f(c))
        } catch (_: Throwable) { }
    }
}
