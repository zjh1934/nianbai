package io.github.zjh1934.nianbai.core.diag

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale

/**
 * v0.4.0 · 上传诊断日志（对照老听本 core/LogUpload / LogUploadImages 语义重写）。
 * 复用「跨网中继」里填的仓库与 Token；正文是脱敏摘要 + 24h 日志，不含正文/书名/Token。
 * v0.7.0：老听本 LogUploadImages 的多图语义接回来 —— 最多 3 张、每张长边 1080、
 * JPEG q82 起、目标 320KB、注释各 120 字；单次会话总预算 16MiB。绝不自动上传，
 * 用户点一次才发。旧的「一张图」参数保留兼容。
 */
object LogUpload {
    private const val LONG_EDGE = 1080
    private const val TARGET_BYTES = 320 * 1024
    const val MAX_IMAGES = 3
    private const val SESSION_LIMIT = 16 * 1024 * 1024

    fun compress(ctx: Context, uri: Uri): ByteArray? = try {
        val raw = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val probe = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, probe)
        val scale = maxOf(probe.outWidth, probe.outHeight).toFloat() / LONG_EDGE
        val sample = if (scale > 1f) (scale.toInt()).coerceAtLeast(1) else 1
        val opt = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size, opt) ?: return null
        var q = 82
        var out: ByteArray
        do {
            val bos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, q, bos)
            out = bos.toByteArray()
            q -= 8
        } while (out.size > TARGET_BYTES && q >= 30)
        bmp.recycle()
        out
    } catch (_: Throwable) { null }

    /** 返回 (是否成功, 仓内路径或错误原因)。零凭据落日志。 */
    fun upload(ctx: Context, repoPath: String, token: String, version: String,
               image: ByteArray? = null, caption: String = "",
               images: List<Pair<ByteArray, String>> = emptyList()): Pair<Boolean, String> {
        // 旧参数与新列表合流，去重后按预算裁到 3 张
        val all = mutableListOf<Pair<ByteArray, String>>()
        if (image != null) all += image to caption
        all += images
        val picked = mutableListOf<Pair<ByteArray, String>>()
        var budget = SESSION_LIMIT
        for (x in all.take(MAX_IMAGES)) {
            if (x.first.size > budget) continue
            budget -= x.first.size
            picked += x
        }
        if (repoPath.isBlank()) {
            EventLog.w(ctx, EventLog.Tag.LOG, "LOG_UPLOAD_FAIL", "reason=no_repo")
            return false to "还没填仓库 owner/repo"
        }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val path = "diagnostics/nianbai-$stamp.md"
        val body = buildString {
            append("# 声册 v").append(version).append(" 诊断日志\n\n")
            append("> 只保留最近 24 小时；不含朗读正文、书名、音色描述、Token。\n\n")
            append(EventLog.exportBundle(ctx, version)).append("\n")
            if (picked.isNotEmpty()) {
                append("\n## 截图（").append(picked.size).append(" 张）\n\n")
                picked.forEachIndexed { i, (bytes, cap) ->
                    append("### 图 ").append(i + 1).append("\n\n")
                    if (cap.isNotBlank()) append(cap.replace("\n", " ").take(120)).append("\n\n")
                    append("![截图](data:image/jpeg;base64,")
                        .append(Base64.getEncoder().encodeToString(bytes)).append(")\n\n")
                }
            }
        }
        EventLog.i(ctx, EventLog.Tag.LOG, "LOG_UPLOAD_START",
            "bytes=${body.toByteArray(Charsets.UTF_8).size} images=${picked.size} imageBytes=${picked.sumOf { it.first.size }}")
        val payload = JSONObject()
            .put("message", "nianbai: diagnostic $stamp")
            .put("content", Base64.getEncoder().encodeToString(body.toByteArray(Charsets.UTF_8)))
            .toString()
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("https://api.github.com/repos/${repoPath.trim()}/contents/$path")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"; doOutput = true
                connectTimeout = 15_000; readTimeout = 60_000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", "nianbai-log-upload")
                setRequestProperty("Accept", "application/vnd.github+json")
                if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code in 200..299) {
                EventLog.i(ctx, EventLog.Tag.LOG, "LOG_UPLOAD_OK", "http=$code bytes=${body.length}")
                true to "$repoPath/$path"
            } else {
                EventLog.e(ctx, EventLog.Tag.LOG, "LOG_UPLOAD_FAIL", "http=$code")
                false to "仓库返回 HTTP $code（Token 可能失效）"
            }
        } catch (t: Throwable) {
            EventLog.e(ctx, EventLog.Tag.LOG, "LOG_UPLOAD_FAIL", "err=${t.javaClass.simpleName}")
            false to (t.message ?: t.javaClass.simpleName)
        } finally { conn?.disconnect() }
    }
}
