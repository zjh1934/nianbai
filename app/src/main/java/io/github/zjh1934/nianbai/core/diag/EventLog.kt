package io.github.zjh1934.nianbai.core.diag

import android.content.Context
import java.io.File

/**
 * v0.3.0 · 运行日志（对照老听本 diag/EventLog.kt 的语义重写）。
 * 24h 保留、脱敏、零出站；只记动作/长度/哈希，不落正文、书名、Token、音色描述。
 * 修掉老听本 R447 那个坑：11 位手机号规则曾把 13 位毫秒时间戳前 11 位误报，
 * 这里用「前后都不是数字」的边界，时间戳整串是数字，不会被切出来。
 */
object EventLog {
    private const val RETENTION = 24L * 60 * 60 * 1000
    private const val MAX_BYTES = 512 * 1024L
    private val PHONE = Regex("""(?<!\d)1[3-9]\d{9}(?!\d)""")
    private val TOKEN = Regex("""(?i)(token|authorization|bearer)\s*[:=]\s*\S+""")

    private fun f(c: Context) = File(c.filesDir, "nianbai.log")
    fun safe(s: String?): String {
        if (s.isNullOrEmpty()) return ""
        return TOKEN.replace(PHONE.replace(s.replace(Regex("[\r\n]"), " "), "<phone>"), "<secret>")
            .take(160)
    }
    private fun ts(line: String): Long = line.substringBefore(' ').toLongOrNull() ?: 0L

    fun prune(c: Context) {
        try {
            val file = f(c); if (!file.isFile) return
            val now = System.currentTimeMillis()
            val kept = file.readLines().filter { now - ts(it) <= RETENTION && ts(it) > 0L }
            file.writeText(kept.joinToString("\n") + if (kept.isEmpty()) "" else "\n")
        } catch (_: Throwable) { }
    }
    fun log(c: Context, action: String, detail: String = "") {
        val line = "${System.currentTimeMillis()} $action ${safe(detail)}"
        try {
            val file = f(c); file.appendText(line + "\n")
            if (file.length() > MAX_BYTES) {
                file.writeText(file.readLines().takeLast(2000).joinToString("\n") + "\n")
            }
        } catch (_: Throwable) { }
    }
    fun text(c: Context): String = try { f(c).takeIf { it.isFile }?.readText().orEmpty() } catch (_: Throwable) { "" }
    /** 三种筛选：0 最近 / 1 只看报错 / 2 运行快照 */
    fun filtered(c: Context, mode: Int): String = try {
        prune(c)
        val lines = f(c).takeIf { it.isFile }?.readLines().orEmpty()
        when (mode) {
            1 -> lines.filter { it.contains("FAIL") || it.contains("ERROR") || it.contains("失败") }
            2 -> lines.takeLast(60)
            else -> lines.takeLast(200)
        }.joinToString("\n")
    } catch (_: Throwable) { "" }
    /** 复制给维护者的诊断摘要：不含任何正文/书名/Token，只有版本、动作数、错误数。 */
    fun summary(c: Context, version: String): String = try {
        prune(c)
        val lines = f(c).takeIf { it.isFile }?.readLines().orEmpty()
        val errs = lines.filter { it.contains("FAIL") || it.contains("ERROR") }
        buildString {
            append("念白 v").append(version).append(" · 运行诊断摘要\n")
            append("日志行数 ").append(lines.size).append(" · 错误 ").append(errs.size).append("\n")
            append("可用空间 ").append(c.filesDir.usableSpace / 1024 / 1024).append(" MB\n")
            append("最近 10 条事件：\n")
            lines.takeLast(10).forEach { append(it).append('\n') }
            append("（只保留 24 小时；不含正文、书名、音色描述、Token）\n")
        }
    } catch (_: Throwable) { "" }
}
