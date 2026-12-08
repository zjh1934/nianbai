package io.github.zjh1934.nianbai.core.diag

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * v0.5.0 · 运行日志：从「只记几个启动动作」补成全链路可排查。
 *
 * 行格式（单文件、原子追加、并发安全）：
 *   ts|LEVEL|TAG|ACTION|k=v k=v
 * 只记动作、长度、索引、枚举、字节数、HTTP 码、耗时、异常短名；
 * **不落朗读正文、书名、音色描述、Token、请求文本、音频路径**。
 *
 * 24 小时保留 / 512KB 上限 / 冷启动清理 / 崩溃兜底 / 报错自动附运行快照 /
 * 脱敏边界（13 位毫秒时间戳整串是数字，不会被 11 位手机号规则误报）。
 */
object EventLog {
    private const val RETENTION = 24L * 60 * 60 * 1000
    private const val MAX_BYTES = 512 * 1024L
    private const val KEEP_LINES = 2000
    private const val FILE = "nianbai.log"
    private const val CRASH_FILE = "nianbai_crash.log"
    private val lock = Any()
    /** SimpleDateFormat 非线程安全；日志会被服务/网关/主线程同时读，每次新建一份。 */
    private fun time(ts: Long): String =
        SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date(ts))

    enum class Level(val short: String) { DEBUG("D"), INFO("I"), WARN("W"), ERROR("E"), AUDIT("A") }
    enum class Tag(val label: String) {
        APP("应用"), UI("界面"), TASK("任务"), ENGINE("引擎"), AUDIO("音频"),
        PLAY("播放"), BOOK("书"), NET("网络"), SVC("服务"), LOG("日志"), SET("设置")
    }
    data class Entry(val ts: Long, val level: Level, val tag: Tag, val action: String, val detail: String) {
        val isError: Boolean get() = level == Level.ERROR || level == Level.WARN
        fun readable(): String = "${time(ts)} ${level.short}/${tag.label} $action" +
            (if (detail.isBlank()) "" else " · $detail")
    }
    data class Filter(
        val mode: Int = 0,          // 0 最近 / 1 只看报错 / 2 运行快照 / 3 搜索
        val query: String = "",
        val level: Level? = null,
        val tag: Tag? = null,
        val limit: Int = 300,
    )
    data class Counts(val total: Int, val errors: Int, val warns: Int, val byTag: Map<Tag, Int>, val lastTs: Long)
    data class Snap(val version: String = "", val engine: String = "", val models: String = "",
                    val sessionAt: Long = 0L, val extra: Map<String, String> = emptyMap())

    @Volatile private var snap = Snap()
    private val runtime = LinkedHashMap<String, String>()
    @Volatile private var crashInstalled = false
    @Volatile private var lastCrash = ""

    private fun f(c: Context) = File(c.filesDir, FILE)
    private fun crashFile(c: Context) = File(c.filesDir, CRASH_FILE)
    private val PHONE = Regex("""(?<!\d)1[3-9]\d{9}(?!\d)""")
    private val SECRET = Regex("""(?i)(token|authorization|bearer|password|secret)\s*[:=]?\s*\S+""")
    private val MAIL = Regex("""[\w.+-]+@[\w-]+\.[\w.]+""")

    /** 脱敏：换行归一、挡手机号/凭据/邮箱；13 位时间戳不会被切出来。只取前 200 字。 */
    fun safe(s: String?): String {
        if (s.isNullOrEmpty()) return ""
        var out = s.replace(Regex("[\r\n\t]"), " ")
        out = PHONE.replace(out, "<phone>")
        out = MAIL.replace(out, "<mail>")
        out = SECRET.replace(out, "<secret>")
        return out.take(200).trim()
    }
    /** 需要关联又不落明文时用短哈希（任务 id、书名都只留 hash 前 8 位）。 */
    fun hash(s: String?): String {
        if (s.isNullOrEmpty()) return ""
        return (s.hashCode().toLong() and 0xffffffffL).toString(16).padStart(8, '0').take(8)
    }
    private fun tsOf(line: String): Long = line.substringBefore('|').toLongOrNull() ?: 0L
    private fun parse(line: String): Entry? = try {
        val p = line.split('|', limit = 5)
        if (p.size < 5) null else Entry(
            p[0].toLong(),
            Level.values().firstOrNull { it.short == p[1] } ?: Level.INFO,
            Tag.values().firstOrNull { it.name == p[2] } ?: Tag.APP,
            p[3], p[4])
    } catch (_: Throwable) { null }

    fun setSnap(c: Context, version: String, engineReady: Boolean, modelStatus: String) {
        snap = Snap(version, if (engineReady) "ready" else "stub", modelStatus, System.currentTimeMillis())
        log(c, Level.INFO, Tag.APP, "RUNTIME_SNAP", "v=$version engine=${snap.engine} models=$modelStatus")
    }
    /** 报错前软件处于什么状态：由合成/播放/服务实时写，出错时自动附一行。 */
    fun state(k: String, v: String) { synchronized(lock) { runtime[k] = safe(v) } }
    private fun runtimeLine(): String = synchronized(lock) { runtime.entries.joinToString(" ") { "${it.key}=${it.value}" } }

    /**
     * 唯一写入口。WARN/ERROR 自动多写一条 RUNTIME_STATE，避免「看到报错不知道当时在干嘛」。
     */
    fun log(c: Context, level: Level, tag: Tag, action: String, detail: String = "") {
        val d = safe(detail)
        val now = System.currentTimeMillis()
        val lines = mutableListOf<String>()
        lines += "$now|${level.short}|${tag.name}|$action|$d"
        if (level == Level.WARN || level == Level.ERROR) {
            val rt = runtimeLine()
            if (rt.isNotBlank()) lines += "$now|I|APP|RUNTIME_STATE|$rt"
        }
        synchronized(lock) {
            try {
                val file = f(c)
                file.appendText(lines.joinToString("\n", postfix = "\n"))
                if (file.length() > MAX_BYTES) {
                    file.writeText(file.readLines().takeLast(KEEP_LINES).joinToString("\n", postfix = "\n"))
                }
            } catch (_: Throwable) { }
        }
    }
    /** 兼容旧调用：默认 INFO/APP；旧行格式读不出来也不影响新行。 */
    fun log(c: Context, action: String, detail: String = "") {
        val tag = when {
            action.startsWith("GATEWAY") || action.startsWith("RELAY") || action.startsWith("UPDATE") || action.startsWith("LOG_UPLOAD") -> Tag.NET
            action.startsWith("MERGE") || action.startsWith("MODEL") || action.startsWith("SEG") || action.startsWith("ENGINE") || action.startsWith("BATTERY") -> Tag.ENGINE
            action.startsWith("BOOK") -> Tag.BOOK
            action.startsWith("EXPORT") -> Tag.AUDIO
            else -> Tag.APP
        }
        val lvl = if (action.contains("FAIL") || action.contains("ERROR") || action.contains("DENY")) Level.ERROR else Level.INFO
        log(c, lvl, tag, action, detail)
    }
    fun i(c: Context, tag: Tag, a: String, d: String = "") = log(c, Level.INFO, tag, a, d)
    fun w(c: Context, tag: Tag, a: String, d: String = "") = log(c, Level.WARN, tag, a, d)
    fun e(c: Context, tag: Tag, a: String, d: String = "") = log(c, Level.ERROR, tag, a, d)
    fun d(c: Context, tag: Tag, a: String, d: String = "") = log(c, Level.DEBUG, tag, a, d)

    fun prune(c: Context): Int = synchronized(lock) {
        try {
            val file = f(c); if (!file.isFile) return 0
            val now = System.currentTimeMillis()
            val all = file.readLines()
            val kept = all.filter { val t = tsOf(it); t > 0L && now - t <= RETENTION }
            val removed = all.size - kept.size
            if (removed > 0) file.writeText(kept.joinToString("\n", postfix = if (kept.isEmpty()) "" else "\n"))
            if (removed > 0) {
                file.appendText("$now|A|LOG|LOG_RETENTION|removed=$removed policy=24h\n")
            }
            removed
        } catch (_: Throwable) { 0 }
    }

    fun read(c: Context): List<Entry> = synchronized(lock) {
        try { f(c).takeIf { it.isFile }?.readLines()?.mapNotNull(::parse).orEmpty() } catch (_: Throwable) { emptyList() }
    }
    fun query(c: Context, f: Filter): List<Entry> {
        prune(c)
        val all = read(c)
        val q = f.query.trim()
        val picked = when (f.mode) {
            1 -> all.filter { it.level == Level.ERROR || it.level == Level.WARN || it.action == "RUNTIME_STATE" }
            2 -> all.filter { it.action == "RUNTIME_STATE" || it.action == "RUNTIME_SNAP" || it.level == Level.AUDIT }
                .takeLast(80).ifEmpty { all.takeLast(60) }
            3 -> if (q.isBlank()) all.takeLast(f.limit) else all.filter {
                it.action.contains(q, true) || it.detail.contains(q, true) || it.tag.label.contains(q)
            }
            else -> all.takeLast(f.limit)
        }
        return picked
            .filter { if (f.level == null) true else it.level == f.level }
            .filter { if (f.tag == null) true else it.tag == f.tag }
            .takeLast(f.limit)
    }
    fun render(c: Context, f: Filter): String = query(c, f).joinToString("\n") { it.readable() }
    /** 兼容 LogUpload / 旧 UI 的纯文本筛选。 */
    fun filtered(c: Context, mode: Int): String = render(c, Filter(mode = mode))
    fun counts(c: Context): Counts {
        val all = read(c)
        return Counts(all.size,
            all.count { it.level == Level.ERROR }, all.count { it.level == Level.WARN },
            Tag.values().associateWith { t -> all.count { it.tag == t } },
            all.lastOrNull()?.ts ?: 0L)
    }
    fun clear(c: Context) = synchronized(lock) {
        try { f(c).writeText(""); crashFile(c).delete() } catch (_: Throwable) { }
    }
    fun text(c: Context): String = synchronized(lock) {
        try { f(c).takeIf { it.isFile }?.readText().orEmpty() } catch (_: Throwable) { "" }
    }

    /** 崩溃兜底：只记异常短名与顶层栈帧，不记堆栈里可能出现的书名/路径/正文。 */
    fun installCrashHandler(c: Context) {
        if (crashInstalled) return
        crashInstalled = true
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            val top = e.stackTrace.firstOrNull()?.let { "${it.className}.${it.methodName}" } ?: "?"
            val line = "${e.javaClass.simpleName} at=$top state=${runtimeLine()}"
            synchronized(lock) {
                try { crashFile(c).appendText("${System.currentTimeMillis()} ${safe(line)}\n") } catch (_: Throwable) { }
                try { f(c).appendText("${System.currentTimeMillis()}|E|APP|CRASH|${safe(line)}\n") } catch (_: Throwable) { }
            }
            lastCrash = safe(line)
            old?.uncaughtException(t, e)
        }
    }
    fun lastCrash(c: Context): String = lastCrash.ifBlank {
        try { crashFile(c).takeIf { it.isFile }?.readLines()?.lastOrNull().orEmpty() } catch (_: Throwable) { "" }
    }

    private fun envBlock(c: Context): String = buildString {
        append("- Android ").append(Build.VERSION.RELEASE).append(" / API ").append(Build.VERSION.SDK_INT)
            .append(" · ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL).append("\n")
        append("- ABI ").append(Build.SUPPORTED_ABIS.firstOrNull() ?: "?").append("\n")
        append("- 可用空间 ").append(c.filesDir.usableSpace / 1024 / 1024).append(" MB\n")
        append("- 日志保留 24h · 上限 512KB · 冷启动/导出前各清一次\n")
    }
    private fun snapshotBlock(c: Context): String = buildString {
        val n = counts(c)
        append("- 版本 ").append(snap.version.ifBlank { "?" })
            .append(" · 引擎 ").append(snap.engine.ifBlank { "?" })
            .append(" · 权重 ").append(snap.models.ifBlank { "?" }).append("\n")
        append("- 会话启动 ").append(time(snap.sessionAt.takeIf { it > 0 } ?: System.currentTimeMillis())).append("\n")
        append("- 事件 ").append(n.total).append(" · 错误 ").append(n.errors)
            .append(" · 警告 ").append(n.warns).append("\n")
        append("- 当前状态 ").append(runtimeLine().ifBlank { "（无）" }).append("\n")
        val crash = lastCrash(c)
        if (crash.isNotBlank()) append("- 最近崩溃 ").append(crash).append("\n")
    }

    /** 复制给维护者 / 上传用：只有环境与计数，不带任何正文、书名、音色描述、Token。 */
    fun summary(c: Context, version: String): String = buildString {
        prune(c)
        append("声册 v").append(version).append(" · 运行诊断摘要\n\n")
        append("## 环境\n").append(envBlock(c)).append("\n")
        append("## 运行快照\n").append(snapshotBlock(c)).append("\n")
        append("## 最近 12 条事件\n```\n")
        query(c, Filter(mode = 0, limit = 12)).forEach { append(it.readable()).append('\n') }
        append("```\n\n（不含朗读正文、书名、音色描述、Token、请求文本）\n")
    }
    /** 导出完整日志：环境 + 快照 + 分标签计数 + 24h 全量事件 + 崩溃。 */
    fun exportBundle(c: Context, version: String): String = buildString {
        prune(c)
        append("# 声册 v").append(version).append(" 运行日志\n\n")
        append("> 生成于 ").append(time(System.currentTimeMillis())).append(" · 只保留最近 24 小时 · 已脱敏\n\n")
        append("## 环境\n").append(envBlock(c)).append("\n")
        append("## 运行快照\n").append(snapshotBlock(c)).append("\n")
        val n = counts(c)
        append("## 分类计数\n")
        n.byTag.forEach { (t, k) -> if (k > 0) append("- ").append(t.label).append(" ").append(k).append("\n") }
        append("\n## 全量事件（").append(n.total).append(" 条）\n```\n")
        read(c).forEach { append(it.readable()).append('\n') }
        append("```\n")
        val crash = lastCrash(c)
        if (crash.isNotBlank()) append("\n## 最近崩溃\n").append(crash).append("\n")
    }
}
