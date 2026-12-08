package io.github.zjh1934.nianbai.core.request

import android.content.Context
import io.github.zjh1934.nianbai.core.diag.EventLog
import java.net.HttpURLConnection
import java.net.URL

/**
 * v0.7.0 · 老听本 UpdateChecker 五态语义重写（原本只返回「有/没有新版本」）。
 * 五态：检查中 / 已是最新 / 有新版本 / 已跳过 / 失败，且区分「来自缓存」。
 * R440 的 staleByUpgrade：缓存版本落后于已装版本（覆盖升级后还挂着旧订阅缓存）
 * 时强制重查，别让「已是最新」骗人。24h 节流、只读公开订阅、零凭据零设备标识。
 */
object UpdateChecker {
    const val FEED = "https://raw.githubusercontent.com/zjh1934/nianbai-apk/main/updates.atom"
    private const val SP = "nianbai_update"
    private const val THROTTLE = 24L * 60 * 60 * 1000
    private val VER = Regex("""v?\d+(?:\.\d+)+""")
    private val TITLE = Regex("""<entry>.*?<title>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL)
    private val ENC = Regex("""href=[\x22]([^\x22]*\.apk)[\x22]""")

    data class Info(val version: String, val url: String, val fromCache: Boolean)
    sealed class State {
        object Checking : State()
        data class Latest(val version: String, val fromCache: Boolean) : State()
        data class Available(val info: Info, val fromCache: Boolean) : State()
        data class Skipped(val version: String) : State()
        data class Failed(val reason: String) : State()
    }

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
    fun lastCheckedAt(c: Context): Long = sp(c).getLong("at", 0L)
    fun skipped(c: Context): String = sp(c).getString("skipped", "") ?: ""
    fun skip(c: Context, version: String) = sp(c).edit().putString("skipped", version).apply()
    fun clearSkip(c: Context) = sp(c).edit().remove("skipped").apply()
    fun shouldAutoCheck(c: Context): Boolean =
        System.currentTimeMillis() - lastCheckedAt(c) >= THROTTLE

    private fun stateFrom(c: Context, v: String, url: String, current: String,
                          fromCache: Boolean, respectSkip: Boolean): State {
        val cmp = compare(current, v)
        if (respectSkip && cmp < 0 && skipped(c) == v) return State.Skipped(v)
        return if (cmp < 0) State.Available(Info(v, url, fromCache), fromCache)
            else State.Latest(v, fromCache)
    }

    /** 兼容旧调用：有新版本返回 Info，否则 null。 */
    fun check(c: Context, current: String, force: Boolean = false): Info? = when (val s = checkState(c, current, force)) {
        is State.Available -> s.info
        else -> null
    }

    fun checkState(c: Context, current: String, force: Boolean = false): State {
        val t0 = System.currentTimeMillis()
        EventLog.i(c, EventLog.Tag.NET, "UPDATE_CHECK", "force=$force current=$current state=checking")
        val cacheV = cached(c)
        val cacheUrl = sp(c).getString("url", "") ?: ""
        // 覆盖升级后缓存还挂着更旧的版本 → 强制重查，别拿旧缓存当「已是最新」
        val staleByUpgrade = cacheV.isNotEmpty() && compare(cacheV, current) < 0
        if (!force && cacheV.isNotEmpty() && !shouldAutoCheck(c) && !staleByUpgrade)
            return stateFrom(c, cacheV, cacheUrl, current, true, true).also {
                EventLog.d(c, EventLog.Tag.NET, "UPDATE_THROTTLED", "cache=$cacheV policy=24h")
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
                State.Failed("订阅源返回 HTTP $code")
            } else {
                val body = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                val raw = TITLE.find(body)?.groupValues?.get(1) ?: run {
                    EventLog.e(c, EventLog.Tag.NET, "UPDATE_FAIL", "reason=no_title")
                    return State.Failed("订阅源里没认出版本标题")
                }
                val v = VER.find(raw)?.value ?: run {
                    EventLog.e(c, EventLog.Tag.NET, "UPDATE_FAIL", "reason=bad_version")
                    return State.Failed("订阅源版本格式不对")
                }
                val url = ENC.find(body)?.groupValues?.get(1) ?: ""
                sp(c).edit().putString("version", v).putString("url", url)
                    .putLong("at", System.currentTimeMillis()).apply()
                val cmp = compare(current, v)
                EventLog.i(c, EventLog.Tag.NET, "UPDATE_RESULT",
                    "latest=$v cmp=$cmp staleByUpgrade=$staleByUpgrade ms=${System.currentTimeMillis() - t0}")
                stateFrom(c, v, url, current, false, true)
            }
        } catch (t: Throwable) {
            EventLog.e(c, EventLog.Tag.NET, "UPDATE_FAIL", "err=${t.javaClass.simpleName}")
            State.Failed(t.javaClass.simpleName)
        } finally { conn?.disconnect() }
    }
}
