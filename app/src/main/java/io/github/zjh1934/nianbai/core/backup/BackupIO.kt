package io.github.zjh1934.nianbai.core.backup

import android.content.Context
import android.net.Uri
import io.github.zjh1934.nianbai.core.diag.EventLog
import io.github.zjh1934.nianbai.core.request.RequestArchive
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * v0.6.0 · G-7 老数据迁移 + 本 App 备份 / 恢复，一条 zip 通道。
 *
 * 导出：`nianbai_state.json`（真值原文）+ `request_archive.json` + `reading_state.json`
 *      + `audio/`（章成品与小块 WAV，可选）+ `meta.json`（版本与来源）。
 * 恢复：优先读 `nianbai_state.json`；没有就当老听本导出包，按常见键名做宽容映射
 *      （books / tasks / prefs / settings 四份 JSON 都认，章名与正文按别名取），
 *      只导入「书架 + 正文 + 设置」，WAV 与失败状态一律不继承。
 * 不覆盖安装、不读老私有目录；用户手选一个 zip，点一次才导入。
 */
object BackupIO {
    private const val STATE = "nianbai_state.json"
    private const val ARCHIVE = "request_archive.json"
    private const val READING = "reading_state.json"

    data class Result(val ok: Boolean, val msg: String, val counts: String = "")

    fun export(ctx: Context, uri: Uri, withAudio: Boolean, version: String): Result = try {
        val out = ctx.contentResolver.openOutputStream(uri) ?: return Result(false, "打不开所选位置")
        val files = mutableMapOf<String, File>()
        fun put(name: String, f: File) { if (f.isFile) files[name] = f }
        put(STATE, File(ctx.filesDir, "nianbai_state.json"))
        put(ARCHIVE, File(ctx.filesDir, ARCHIVE))
        put(READING, File(ctx.filesDir, READING))
        if (withAudio) {
            File(ctx.filesDir, "audio").listFiles()?.filter { it.isFile && it.name.endsWith(".wav") }
                ?.forEach { put("audio/${it.name}", it) }
        }
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("meta.json"))
            z.write(JSONObject().put("app", "nianbai").put("version", version)
                .put("at", System.currentTimeMillis()).put("withAudio", withAudio).toString().toByteArray())
            z.closeEntry()
            files.forEach { (name, f) ->
                z.putNextEntry(ZipEntry(name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
        }
        EventLog.i(ctx, EventLog.Tag.APP, "BACKUP_EXPORT",
            "entries=${files.size} audio=$withAudio")
        Result(true, "备份已写出", "共 ${files.size + 1} 个条目" + (if (withAudio) "（含音频）" else "（不含音频）"))
    } catch (t: Throwable) {
        EventLog.e(ctx, EventLog.Tag.APP, "BACKUP_EXPORT_FAIL", "err=${t.javaClass.simpleName}")
        Result(false, t.javaClass.simpleName)
    }

    data class Bundle(val state: JSONObject?, val legacy: Boolean,
                      val archive: String, val reading: String, val audio: Map<String, ByteArray>)

    private fun unzip(ctx: Context, uri: Uri): Bundle {
        var state: JSONObject? = null
        var archive = ""; var reading = ""
        val audio = HashMap<String, ByteArray>()
        val others = HashMap<String, String>()
        val input = ctx.contentResolver.openInputStream(uri) ?: return Bundle(null, false, "", "", audio)
        ZipInputStream(input).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val b = z.readBytes()
                when {
                    e.name == STATE -> state = try { JSONObject(String(b)) } catch (_: Throwable) { null }
                    e.name == ARCHIVE -> archive = String(b)
                    e.name == READING -> reading = String(b)
                    e.name.startsWith("audio/") && e.name.endsWith(".wav") -> audio[e.name] = b
                    e.name.endsWith(".json") -> others[e.name] = String(b)
                }
                z.closeEntry()
            }
        }
        val legacy = state == null && others.isNotEmpty()
        return Bundle(state, legacy, archive, reading, audio)
    }

    /** 老听本导出包 → 念白 state JSON。只认结构，不认实现；缺的键一律走默认。 */
    private fun legacyToState(others: Map<String, String>): JSONObject {
        val root = JSONObject().put("v", 2)
        val tasks = JSONArray(); val books = JSONArray()
        val seenBooks = HashSet<String>()
        others.forEach { (name, raw) ->
            val j = try { JSONObject(raw) } catch (_: Throwable) { return@forEach }
            // 书架：books / bookList / shelf 里的数组或对象
            val arr = when {
                j.has("books") -> j.optJSONArray("books")
                j.has("bookList") -> j.optJSONArray("bookList")
                j.has("shelf") -> j.optJSONArray("shelf")
                name.contains("book", true) && j.has("items") -> j.optJSONArray("items")
                else -> null
            }
            if (arr != null) for (i in 0 until arr.length()) {
                val b = arr.optJSONObject(i) ?: continue
                val title = b.optString("title", "").ifBlank { b.optString("name", "") }
                if (title.isBlank() || title in seenBooks) continue
                seenBooks += title
                books.put(JSONObject().put("id", "legacy-" + title.hashCode().toString(16))
                    .put("title", title).put("chapterCount", b.optInt("chapters", b.optInt("chapterCount", 0)))
                    .put("importedAt", b.optLong("importedAt", System.currentTimeMillis())))
            }
            // 章 / 任务：chapters / tasks / items 里的 {title|chapter, text|content|fullText}
            val ta = when {
                j.has("chapters") -> j.optJSONArray("chapters")
                j.has("tasks") -> j.optJSONArray("tasks")
                j.has("items") -> j.optJSONArray("items")
                else -> null
            }
            if (ta != null) for (i in 0 until ta.length()) {
                val t = ta.optJSONObject(i) ?: continue
                val text = t.optString("text", "").ifBlank { t.optString("content", "") }
                    .ifBlank { t.optString("fullText", "") }
                if (text.isBlank()) continue
                val chapter = t.optString("chapter", "").ifBlank { t.optString("title", "") }
                val book = t.optString("book", "").ifBlank { t.optString("bookTitle", "") }
                val segs = JSONArray()
                // 老包没有块状态：整段当一块 QUEUED，由念白按句读重切
                segs.put(JSONObject().put("index", 0).put("text", text)
                    .put("state", "QUEUED").put("wav", "").put("error", "").put("attempts", 0))
                tasks.put(JSONObject().put("id", "legacy-" + (text + chapter).hashCode().toString(16))
                    .put("scope", if (book.isBlank()) "输入朗读" else "电子书")
                    .put("title", chapter.ifBlank { book.ifBlank { text.take(18) } })
                    .put("fullText", text).put("segs", segs)
                    .put("createdAt", t.optLong("createdAt", System.currentTimeMillis()))
                    .put("params", JSONObject()).put("bookTitle", book)
                    .put("chapter", chapter).put("origin", "legacy").put("mergedWav", ""))
            }
            // 设置：常见别名，只搬不会引起副作用的标量
            val prefs = if (j.has("prefs")) j.optJSONObject("prefs") else j
            if (prefs != null) {
                listOf("theme", "fontScale", "speed", "playMode", "gapMs", "gateRetries",
                    "voiceMode", "speaker", "presetId", "extraInstruct").forEach { k ->
                    if (prefs.has(k)) root.put(k, prefs.get(k))
                }
            }
        }
        root.put("tasks", tasks); root.put("books", books)
        root.put("scope", "输入朗读"); root.put("stopped", false)
        return root
    }

    fun preview(ctx: Context, uri: Uri): String = try {
        val b = unzip(ctx, uri)
        val st = b.state ?: if (b.legacy) legacyToState(collectOthers(ctx, uri)) else null
        when {
            st == null -> "这个 zip 里没认出可导入的数据"
            b.legacy -> "老听本导出包：${st.optJSONArray("books")?.length() ?: 0} 本书 · " +
                "${st.optJSONArray("tasks")?.length() ?: 0} 段正文（WAV 不继承）"
            else -> "念白备份：${st.optJSONArray("tasks")?.length() ?: 0} 个任务 · " +
                "${st.optJSONArray("books")?.length() ?: 0} 本书 · ${b.audio.size} 个音频"
        }
    } catch (t: Throwable) { "读不出来：${t.javaClass.simpleName}" }

    private fun collectOthers(ctx: Context, uri: Uri): Map<String, String> {
        val out = HashMap<String, String>()
        val input = ctx.contentResolver.openInputStream(uri) ?: return out
        ZipInputStream(input).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.name.endsWith(".json") && e.name != STATE && e.name != ARCHIVE &&
                    e.name != READING && e.name != "meta.json") out[e.name] = String(z.readBytes())
                z.closeEntry()
            }
        }
        return out
    }

    fun restore(ctx: Context, uri: Uri, repo: io.github.zjh1934.nianbai.core.derive.NbRepository,
                withAudio: Boolean): Result = try {
        val b = unzip(ctx, uri)
        val st = b.state ?: if (b.legacy) legacyToState(collectOthers(ctx, uri)) else null
            ?: return Result(false, "没认出可导入的数据")
        // 复用仓库自己的 load 口径：写一份临时 state 再让仓库读进来，避免两套解析分叉
        val tmp = File(ctx.filesDir, "nianbai_state.json")
        val backup = File(ctx.filesDir, "nianbai_state.pre-restore.json")
        if (tmp.isFile) tmp.copyTo(backup, overwrite = true)
        tmp.writeText(st.toString())
        val loaded = io.github.zjh1934.nianbai.core.derive.NbRepository(ctx).state.value
        repo.importState(loaded.copy(floatingBall = repo.state.value.floatingBall,
            relayToken = if (st.has("relayToken")) st.optString("relayToken", "") else repo.state.value.relayToken))
        if (b.archive.isNotBlank()) {
            val f = File(ctx.filesDir, ARCHIVE)
            val bak = File(ctx.filesDir, "$ARCHIVE.pre-restore")
            if (f.isFile) f.copyTo(bak, overwrite = true)
            f.writeText(b.archive)
        }
        if (b.reading.isNotBlank()) File(ctx.filesDir, READING).writeText(b.reading)
        if (withAudio && b.audio.isNotEmpty()) {
            val dir = File(ctx.filesDir, "audio").apply { mkdirs() }
            b.audio.forEach { (name, bytes) ->
                val safe = name.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
                if (safe.endsWith(".wav")) File(dir, safe).writeBytes(bytes)
            }
        }
        EventLog.i(ctx, EventLog.Tag.APP, "BACKUP_RESTORE",
            "legacy=${b.legacy} tasks=${loaded.tasks.size} books=${loaded.books.size} audio=${if (withAudio) b.audio.size else 0}")
        Result(true, if (b.legacy) "老听本数据已导入" else "备份已恢复",
            "${loaded.books.size} 本书 · ${loaded.tasks.size} 个任务")
    } catch (t: Throwable) {
        EventLog.e(ctx, EventLog.Tag.APP, "BACKUP_RESTORE_FAIL", "err=${t.javaClass.simpleName}")
        Result(false, t.javaClass.simpleName)
    }
}
