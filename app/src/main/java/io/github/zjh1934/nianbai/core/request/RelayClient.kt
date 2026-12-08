package io.github.zjh1934.nianbai.core.request

import android.content.Context
import io.github.zjh1934.nianbai.core.derive.NbRepository
import io.github.zjh1934.nianbai.core.diag.EventLog
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

/**
 * v0.3.0 · 跨网中继（对照老听本 relay/RelayClient.kt 的「借私有仓当信箱」语义重写）。
 * 只向用户填的那一个仓库出站：列 requests/ → 拉文本 → 建任务 + 留档 → 删请求文件。
 * 零域名、零服务器、零凭据落日志；Token 只放在 Authorization 头里，不进事件日志。
 */
object RelayClient {
    private fun conn(url: String, token: String, method: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = 10_000; readTimeout = 20_000
            setRequestProperty("User-Agent", "nianbai-relay")
            setRequestProperty("Accept", "application/vnd.github+json")
            if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
        }
    private fun text(c: HttpURLConnection): String = try {
        c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
    } finally { c.disconnect() }

    /** 返回 (拉到几条, 出错原因)。失败不删请求文件，下次还能重试。 */
    fun pull(ctx: Context, repoPath: String, token: String, store: NbRepository): Pair<Int, String> {
        val t0 = System.currentTimeMillis()
        EventLog.i(ctx, EventLog.Tag.NET, "RELAY_PULL_START", "configured=${repoPath.isNotBlank()}")
        val haptic = store.state.value.relayHapticEnabled
        if (haptic) Haptics.start(ctx)
        if (repoPath.isBlank()) return 0 to "还没填仓库 owner/repo"
        val base = "https://api.github.com/repos/${repoPath.trim()}/contents/requests"
        val list = try {
            val c = conn(base, token, "GET")
            val code = c.responseCode
            EventLog.d(ctx, EventLog.Tag.NET, "RELAY_LIST", "http=$code ms=${System.currentTimeMillis() - t0}")
            if (code !in 200..299) {
                EventLog.e(ctx, EventLog.Tag.NET, "RELAY_LIST_FAIL", "http=$code")
                if (haptic) Haptics.fail(ctx)
                return 0 to "列目录 HTTP $code"
            }
            JSONArray(text(c))
        } catch (t: Throwable) {
            EventLog.e(ctx, EventLog.Tag.NET, "RELAY_LIST_FAIL", "err=${t.javaClass.simpleName}")
            if (haptic) Haptics.fail(ctx)
            return 0 to (t.message ?: t.javaClass.simpleName)
        }
        var n = 0
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val name = o.optString("name", "")
            if (!name.endsWith(".txt", true) && !name.endsWith(".json", true)) continue
            val dl = o.optString("download_url", "")
            if (dl.isBlank()) continue
            val body = try {
                val c = conn(dl, token, "GET")
                if (c.responseCode !in 200..299) continue
                text(c)
            } catch (_: Throwable) { continue }
            val content = if (name.endsWith(".json", true)) {
                try { org.json.JSONObject(body).optString("text", body) } catch (_: Throwable) { body }
            } else body
            if (content.isBlank()) continue
            RequestArchive.add(ctx, RequestArchive.RELAY, content)
            store.addTask(content, "远端请求", origin = "relay")
            EventLog.i(ctx, EventLog.Tag.NET, "RELAY_CONSUME",
                "chars=${content.length} ms=${System.currentTimeMillis() - t0}")
            n++
            // 删掉请求文件，避免下次重复；删不掉不回滚任务
            try {
                val sha = o.optString("sha", "")
                if (sha.isNotBlank()) {
                    val del = conn("$base/$name", token, "DELETE").apply { doOutput = true }
                    del.outputStream.use { it.write(
                        org.json.JSONObject().put("message", "nianbai: consumed")
                            .put("sha", sha).toString().toByteArray(Charsets.UTF_8)) }
                    val dc = del.responseCode; del.disconnect()
                    EventLog.d(ctx, EventLog.Tag.NET, "RELAY_DELETE", "http=$dc")
                }
            } catch (t: Throwable) {
                EventLog.w(ctx, EventLog.Tag.NET, "RELAY_DELETE_FAIL", "err=${t.javaClass.simpleName}")
            }
        }
        EventLog.i(ctx, EventLog.Tag.NET, "RELAY_PULL_DONE",
            "pulled=$n ms=${System.currentTimeMillis() - t0}")
        if (haptic) Haptics.done(ctx)
        return n to ""
    }
}
