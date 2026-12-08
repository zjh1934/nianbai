package io.github.zjh1934.nianbai.core.audio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import io.github.zjh1934.nianbai.core.audio.AudioLibrary
import java.io.File
import io.github.zjh1934.nianbai.core.diag.EventLog

/**
 * v0.3.0 · 成品导出（对照老听本 core/AudioExport.kt 的 SAF 语义重写）。
 * App 私有目录第三方文件管理器进不去，所以让用户挑一个目录并持久化授权，
 * 再把章成品 WAV 写进去；不暴露内部 work/audio 路径配置（会毁掉续跑定位）。
 */
object AudioExport {
    private const val SP = "nianbai_export"
    private const val KEY = "tree"
    private fun prefs(c: Context) = c.getSharedPreferences(SP, Context.MODE_PRIVATE)
    fun tree(c: Context): Uri? = prefs(c).getString(KEY, null)?.takeIf { it.isNotBlank() }?.let {
        try { Uri.parse(it) } catch (_: Throwable) { null }
    }
    fun saveTree(c: Context, uri: Uri?) {
        if (uri == null) { prefs(c).edit().remove(KEY).apply(); return }
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try { c.contentResolver.takePersistableUriPermission(uri, flags) } catch (_: Throwable) { }
        prefs(c).edit().putString(KEY, uri.toString()).apply()
    }
    /** 在 SAF 目录里按名字找已有文档，返回 (uri, size)；找不到返回 null。 */
    private fun findChild(c: Context, parent: android.net.Uri, name: String): Pair<android.net.Uri, Long>? = try {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(parent,
            DocumentsContract.getDocumentId(parent))
        c.contentResolver.query(children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use { cur ->
            while (cur.moveToNext()) {
                if (cur.getString(1) != name) continue
                val uri = DocumentsContract.buildDocumentUriUsingTree(parent, cur.getString(0))
                return@use Pair(uri, cur.getLong(2))
            }
            null
        }
    } catch (_: Throwable) { null }

    /**
     * 每个成品按「书名/章号_章名」归档；老听本 AudioOps 的去重口径：
     * 同名同大小跳过，变大才重写，失败不假装成功。返回 (成功数, 跳过数, 错误, 摘要)。
     */
    fun export(c: Context, items: List<Pair<String, File>>, format: String = "wav",
               names: Map<String, String> = emptyMap()): ExportResult {
        val tree = tree(c) ?: run {
            EventLog.w(c, EventLog.Tag.AUDIO, "EXPORT_FAIL", "reason=no_tree")
            return ExportResult(0, 0, "还没选导出目录", "还没选导出目录")
        }
        val t0 = System.currentTimeMillis()
        EventLog.i(c, EventLog.Tag.AUDIO, "EXPORT_START", "items=${items.size} format=$format")
        var ok = 0; var skip = 0
        var lastErr = ""
        try {
            val rootId = DocumentsContract.getTreeDocumentId(tree)
            val root = DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
            val dirs = HashMap<String, Uri>()
            for ((dir, file) in items) {
                if (!file.isFile) continue
                val src: File
                val mime: String
                val rawName: String
                if (format == "m4a") {
                    val tmp = File(c.cacheDir, "export_" + file.nameWithoutExtension + ".m4a")
                    if (!M4aEncoder.encode(c, file, tmp)) { lastErr = "转 M4A 失败：${file.name}"; continue }
                    src = tmp; mime = "audio/mp4"; rawName = file.nameWithoutExtension + ".m4a"
                } else {
                    src = file; mime = "audio/x-wav"; rawName = file.name
                }
                val name = names[file.absolutePath] ?: rawName
                val parent = if (dir.isBlank()) root else dirs.getOrPut(dir) {
                    val child = DocumentsContract.createDocument(
                        c.contentResolver, root, DocumentsContract.Document.MIME_TYPE_DIR, dir)
                        ?: throw IllegalStateException("建不了目录 $dir")
                    DocumentsContract.buildDocumentUriUsingTree(tree,
                        DocumentsContract.getDocumentId(child))
                }
                // 同名同大小跳过；变大（或变小重写）才覆盖式写回，避免 SAF 自动加 (1)。
                val existed = findChild(c, parent, name)
                if (existed != null && existed.second == src.length()) {
                    if (format == "m4a") try { src.delete() } catch (_: Throwable) { }
                    skip++
                    EventLog.i(c, EventLog.Tag.AUDIO, "EXPORT_SKIP", "name=$name bytes=${src.length()}")
                    continue
                }
                val doc = existed?.first ?: DocumentsContract.createDocument(c.contentResolver, parent, mime, name)
                    ?: throw IllegalStateException("建不了文件 $name")
                c.contentResolver.openOutputStream(doc, "wt")?.use { o ->
                    src.inputStream().use { i -> i.copyTo(o) }
                } ?: throw IllegalStateException("打不开输出流 $name")
                if (format == "m4a") try { src.delete() } catch (_: Throwable) { }
                ok++
            }
        } catch (t: Throwable) {
            lastErr = t.message ?: t.javaClass.simpleName
            EventLog.e(c, EventLog.Tag.AUDIO, "EXPORT_FAIL", "ok=$ok err=${EventLog.safe(lastErr)}")
        }
        val summary = "导出 $ok · 跳过同名同大小 $skip · 失败 ${(items.size - ok - skip).coerceAtLeast(0)} · $format · ${System.currentTimeMillis() - t0}ms"
        EventLog.i(c, EventLog.Tag.AUDIO, "EXPORT_DONE", "ok=$ok skip=$skip ms=${System.currentTimeMillis() - t0}")
        return ExportResult(ok, skip, lastErr, summary)
    }

    data class ExportResult(val ok: Int, val skipped: Int, val error: String, val summary: String)
}
