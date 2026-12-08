package io.github.zjh1934.nianbai.core.audio

import android.content.Context
import io.github.zjh1934.nianbai.core.derive.NbTask
import io.github.zjh1934.nianbai.core.diag.EventLog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * v0.7.0 · 老听本 AudioLibrary / AudioTree 的语义重写（只做成品层，不碰任务真值）。
 *
 * 老听本把成品散在各处、导出时再扫盘猜；声册章成品本来就在 NbTask.mergedWav，
 * 这里只补一层「可读的归档索引」：按书名分目录、章号 + 章名命名、可试听/移除、
 * 导出时同名同大小跳过、变大才重写。索引丢了能从 NbState 重建，不另立真值。
 */
data class AudioItem(
    val id: String,
    val path: String,
    val book: String,
    val chapter: String,
    val index: Int,
    val bytes: Long,
    val createdAt: Long,
)

object AudioLibrary {
    private fun f(c: Context) = File(c.filesDir, "audio_library.json")

    fun safeName(s: String): String = s.map { ch ->
        if (ch.isLetterOrDigit() || ch in "-_（）() ·" || ch.code in 0x4e00..0x9fff) ch else '_'
    }.joinToString("").trim().take(60).ifBlank { "未命名" }

    /** 归档名：003_风雪山神庙.wav，书名做子目录，导出目录里一眼排好序。 */
    fun archiveName(book: String, chapter: String, index: Int, ext: String = "wav"): String =
        "%03d_%s.%s".format(index + 1, safeName(chapter), ext)
    fun archiveDir(book: String): String = safeName(book)

    private fun read(c: Context): MutableList<AudioItem> = try {
        val a = JSONArray(f(c).readText()); val out = ArrayList<AudioItem>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val p = o.optString("path", "")
            if (p.isBlank() || !File(p).isFile) continue
            out.add(AudioItem(o.optString("id", p), p, o.optString("book", ""),
                o.optString("chapter", ""), o.optInt("index", 0),
                o.optLong("bytes", 0L), o.optLong("createdAt", 0L)))
        }
        out
    } catch (_: Throwable) { ArrayList() }

    private fun write(c: Context, items: List<AudioItem>) {
        try {
            val a = JSONArray()
            items.forEach { x -> a.put(JSONObject()
                .put("id", x.id).put("path", x.path).put("book", x.book)
                .put("chapter", x.chapter).put("index", x.index)
                .put("bytes", x.bytes).put("createdAt", x.createdAt)) }
            val t = File(c.filesDir, "audio_library.tmp")
            t.writeText(a.toString()); t.renameTo(f(c))
        } catch (_: Throwable) { }
    }

    /** 章拼好后由 SynthRunner 调一次；同 id 只更新，不堆重复条目。 */
    fun register(c: Context, t: NbTask, path: String, index: Int) {
        val file = File(path)
        if (!file.isFile) return
        val item = AudioItem(t.id, file.absolutePath, t.bookTitle ?: t.title,
            t.chapter ?: "正文", index, file.length(), System.currentTimeMillis())
        val all = read(c)
        val i = all.indexOfFirst { it.id == t.id }
        if (i >= 0) all[i] = item else all.add(item)
        write(c, all)
        EventLog.i(c, EventLog.Tag.AUDIO, "LIBRARY_REGISTER",
            "bytes=${item.bytes} dir=${archiveDir(item.book)} name=${archiveName(item.book, item.chapter, index)}")
    }

    fun list(c: Context): List<AudioItem> = read(c).filter { File(it.path).isFile }
        .sortedWith(compareBy({ it.book }, { it.index }))

    /** 从当前任务真值重建索引：备份恢复 / 升级后索引丢了也能补回来。 */
    fun rebuild(c: Context, tasks: List<NbTask>) {
        tasks.forEachIndexed { i, t -> t.mergedWav?.let { register(c, t, it, i) } }
    }

    /** 移除索引项；删文件是可选的，默认只从库里摘掉，任务真值不动。 */
    fun remove(c: Context, id: String, deleteFile: Boolean = false) {
        val all = read(c)
        val hit = all.firstOrNull { it.id == id } ?: return
        write(c, all.filter { it.id != id })
        if (deleteFile) try { File(hit.path).delete() } catch (_: Throwable) { }
        EventLog.i(c, EventLog.Tag.AUDIO, "LIBRARY_REMOVE", "deleteFile=$deleteFile")
    }

    fun clear(c: Context) { write(c, emptyList()) }
}
