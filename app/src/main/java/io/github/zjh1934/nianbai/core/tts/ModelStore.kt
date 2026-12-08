package io.github.zjh1934.nianbai.core.tts

import android.content.Context
import io.github.zjh1934.nianbai.core.diag.EventLog
import android.net.Uri
import java.io.File
import java.security.MessageDigest

/** 四份 GGUF 权重由用户导入 filesDir/models/，不进 APK、不分发。 */
data class ModelStatus(
    val ready: Boolean,
    val missing: List<String>,
    val codec: File?,
    val talker: File?,
    val mode: String,
)

object ModelStore {
    @Volatile private var lastMissing = ""
    const val CODEC = "qwen-tokenizer-12hz-Q8_0.gguf"
    val TALKERS = mapOf(
        "voice_design" to "qwen-talker-1.7b-voicedesign-Q8_0.gguf",
        "custom_voice" to "qwen-talker-1.7b-customvoice-Q8_0.gguf",
        "base" to "qwen-talker-1.7b-base-Q8_0.gguf",
    )
    fun dir(ctx: Context) = File(ctx.filesDir, "models").apply { mkdirs() }

    /** v0.3.0：按调音台选中的音色模式（voice_design / custom_voice / base）挑 talker。 */
    fun status(ctx: Context, mode: String = "voice_design"): ModelStatus {
        val d = dir(ctx)
        val codec = File(d, CODEC)
        val talker = File(d, TALKERS[mode] ?: TALKERS.getValue("voice_design"))
        val missing = mutableListOf<String>()
        if (!codec.isFile || !looksGguf(codec)) missing.add(CODEC)
        if (!talker.isFile || !looksGguf(talker)) missing.add(talker.name)
        val key = missing.joinToString(",")
        if (key != lastMissing) {
            lastMissing = key
            EventLog.i(ctx, EventLog.Tag.ENGINE, "MODEL_STATUS",
                "ready=${missing.isEmpty()} missing=${missing.size} mode=$mode")
        }
        return ModelStatus(missing.isEmpty(), missing, codec, talker, mode)
    }

    /** GGUF 魔数 + 最小体积，挡住误选到 .part / 空文件 / 别的模型。 */
    private fun looksGguf(f: File): Boolean {
        if (f.length() < 1_000_000) return false
        return try {
            f.inputStream().use { i -> val b = ByteArray(4); i.read(b); String(b, Charsets.US_ASCII) == "GGUF" }
        } catch (t: Throwable) { false }
    }

    fun import(ctx: Context, uri: Uri): File? {
        EventLog.i(ctx, EventLog.Tag.ENGINE, "MODEL_IMPORT_START", "uriLen=${uri.toString().length}")
        return try {
            val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBefore('?')
                ?: return null
            val out = File(dir(ctx), name)
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { input.copyTo(it) }
            } ?: return null
            val ok = out.takeIf { looksGguf(it) } ?: run { out.delete(); null }
            if (ok != null) EventLog.i(ctx, EventLog.Tag.ENGINE, "MODEL_IMPORT_OK", "bytes=${ok.length()}")
            else EventLog.e(ctx, EventLog.Tag.ENGINE, "MODEL_IMPORT_FAIL", "reason=not_gguf")
            ok
        } catch (t: Throwable) {
            EventLog.e(ctx, EventLog.Tag.ENGINE, "MODEL_IMPORT_FAIL", "err=${t.javaClass.simpleName}")
            null
        }
    }

    fun sha256(f: File): String = try {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i -> val b = ByteArray(1 shl 20); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (t: Throwable) { "" }
}
