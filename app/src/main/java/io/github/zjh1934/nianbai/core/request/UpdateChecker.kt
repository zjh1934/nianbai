package io.github.zjh1934.nianbai.core.request

import android.content.Context
import io.github.zjh1934.nianbai.core.diag.EventLog
import java.net.HttpURLConnection
import java.net.URL

/**
 * v0.3.0 · 应用内检查更新（对照老听本 UpdateChecker.kt 语义重写）。
 * 只读固定公开订阅、24h 节流、手析第一个 entry，不下载不安装、零凭据零设备标识。
 * 标题「念白 v0.3.0」带中文前缀，必须只抽 v?数字(.数字)+ 再比，别把整串当版本号。
 */
object UpdateChecker {
    const val FEED = "https://raw.githubusercontent.com/zjh1934/nianbai-apk/main/updates.atom"
    private const val SP = "nianbai_update"
    private const val THROTTLE = 24L * 60 * 60 * 1000
    private val VER = Regex("""v?\d+(?:\.\d+)+""")
    private val TITLE = Regex("""<entry>.*?<title>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL)
    private val ENC = Regex("""href=[\x22]([^\x22]*\.apk)[\x22]""")
    data class Info(val version: String, val url: String, val fromCache: Boolean)
    private fun sp(c: Context) = c.getSharedPreferences(SP, Context.MODE_PRIVATE)
    fun compare(a: String, b: String): Int {
        fun parts(s: String): List<Int>? {
            val t = s.trim().trimStart('v', 'V').substringBefore('-')
            val ps = t.split('.'); if (ps.isEmpty() || ps.any { it.isBlank() }) return null
            return ps.map { it.toIntOrNull() ?: return null }
        }
        val x = parts(a) ?: return -2; val y = parts(b) ?: return -2
        for (i in 0 until maxOf(x.size, y.size)) {
            val xi = if (i < x.size) x[i] else 0; val yi = if (i < y.size) y[i] else 0
            if (xi != yi) return if (xi < yi) -1 else 1
        }
        return 0
    }
    fun cached(c: Context): String = sp(c).getString("version", "") ?: ""
    fun check(c: Context, current: String, force: Boolean = false): Info? {
        val t0 = System.currentTimeMillis()
        EventLog.i(c, EventLog.Tag.NET, "UPDATE_CHECK", "force=$force current=$current")
        if (!force && System.currentTimeMillis() - sp(c).getLong("at", 0L) < THROTTLE) {
            EventLog.d(c, EventLog.Tag.NET, "UPDATE_THROTTLED", "cache=${cached(c)} policy=24h")
            val v = cached(c)
            if (v.isNotEmpty() && compare(current, v) < 0) return Info(v, sp(c).getString("url", "") ?: "", true)
            return null
        }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(FEED).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"; connectTimeout = 8000; readTimeout = 10000
                setRequestProperty("User-Agent", "nianbai-update-check")
            }
            val code = conn.responseCode
            EventLog.d(c, EventLog.Tag.NET, "UPDATE_HTTP", "http=$code ms=${System.currentTimeMillis() - t0}")
            if (code !in 200..299) {
                EventLog.e(c, EventLog.Tag.NET, "UPDATE_FAIL", "http=$code")
                return null
            }
            val body = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            val raw = TITLE.find(body)?.groupValues?.get(1) ?: run {
                EventLog.e(c, EventLog.Tag.NET, "UPDATE_FAIL", "reason=no_title"); return null }
            val v = VER.find(raw)?.value ?: run {
                EventLog.e(c, EventLog.Tag.NET, "UPDATE_FAIL", "reason=bad_version"); return null }
            val url = ENC.find(body)?.groupValues?.get(1) ?: ""
            sp(c).edit().putString("version", v).putString("url", url)
                .putLong("at", System.currentTimeMillis()).apply()
            val cmp = compare(current, v)
            EventLog.i(c, EventLog.Tag.NET, "UPDATE_RESULT",
                "latest=$v cmp=$cmp ms=${System.currentTimeMillis() - t0}")
            if (cmp < 0) Info(v, url, false) else null
        } catch (t: Throwable) {
            EventLog.e(c, EventLog.Tag.NET, "UPDATE_FAIL", "err=${t.javaClass.simpleName}")
            null
        } finally { conn?.disconnect() }
    }
}
