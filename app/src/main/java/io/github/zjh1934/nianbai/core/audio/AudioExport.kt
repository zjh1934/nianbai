package io.github.zjh1934.nianbai.core.audio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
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
    /** 每个成品按「书名/文件名」归到自己的子目录；返回成功数。 */
    fun export(c: Context, items: List<Pair<String, File>>, format: String = "wav"): Pair<Int, String> {
        val tree = tree(c) ?: run {
            EventLog.w(c, EventLog.Tag.AUDIO, "EXPORT_FAIL", "reason=no_tree")
            return 0 to "还没选导出目录"
        }
        val t0 = System.currentTimeMillis()
        EventLog.i(c, EventLog.Tag.AUDIO, "EXPORT_START", "items=${items.size} format=$format")
        var ok = 0
        var lastErr = ""
        try {
            val rootId = DocumentsContract.getTreeDocumentId(tree)
            val root = DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
            val dirs = HashMap<String, Uri>()
            for ((dir, file) in items) {
                if (!file.isFile) continue
                val parent = if (dir.isBlank()) root else dirs.getOrPut(dir) {
                    val child = DocumentsContract.createDocument(
                        c.contentResolver, root, DocumentsContract.Document.MIME_TYPE_DIR, dir)
                        ?: throw IllegalStateException("建不了目录 $dir")
                    DocumentsContract.buildDocumentUriUsingTree(tree,
                        DocumentsContract.getDocumentId(child))
                }
                // M4A：先在本 App 缓存里转好，再以 audio/mp4 写出；转码失败就跳过这个成品，
                // 原 WAV 一个字节不动，绝不说「导出成功」。
                val src: File
                val mime: String
                val name: String
                if (format == "m4a") {
                    val tmp = File(c.cacheDir, "export_" + file.nameWithoutExtension + ".m4a")
                    if (!M4aEncoder.encode(c, file, tmp)) { lastErr = "转 M4A 失败：${file.name}"; continue }
                    src = tmp; mime = "audio/mp4"; name = file.nameWithoutExtension + ".m4a"
                } else {
                    src = file; mime = "audio/x-wav"; name = file.name
                }
                val doc = DocumentsContract.createDocument(c.contentResolver, parent, mime, name)
                    ?: throw IllegalStateException("建不了文件 $name")
                c.contentResolver.openOutputStream(doc)?.use { o ->
                    src.inputStream().use { i -> i.copyTo(o) }
                } ?: throw IllegalStateException("打不开输出流 $name")
                if (format == "m4a") try { src.delete() } catch (_: Throwable) { }
                ok++
            }
        } catch (t: Throwable) {
            lastErr = t.message ?: t.javaClass.simpleName
            EventLog.e(c, EventLog.Tag.AUDIO, "EXPORT_FAIL", "ok=$ok err=${EventLog.safe(lastErr)}")
        }
        EventLog.i(c, EventLog.Tag.AUDIO, "EXPORT_DONE",
            "ok=$ok failed=${items.size - ok} ms=${System.currentTimeMillis() - t0}")
        return ok to lastErr
    }
}
