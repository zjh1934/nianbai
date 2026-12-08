package io.github.zjh1934.nianbai.core.tts

import java.io.File

/**
 * 上游 qwentts.cpp 公共 C ABI 的极薄 JNI 封装。
 * 所有推理都在 libqwen.so（core/tts/upstream 原样源码编译），这里一行算法都没有。
 * .so 未随包编译时加载 ABI 桩，available=false、调用一律不抛、App 不崩。
 */
object NativeTts {
    @Volatile private var loaded = false
    @Volatile private var loadError: String? = null
    @Volatile private var handle: Long = 0L

    val available: Boolean get() = ensure()
    val reason: String get() = loadError ?: ""
    val version: String get() = if (ensure()) nativeVersion() else "引擎未加载：$reason"

    @Synchronized
    private fun ensure(): Boolean {
        if (loaded) return true
        if (loadError != null) return false
        return try {
            System.loadLibrary("nianbai_jni")
            loaded = true
            true
        } catch (t: Throwable) {
            loadError = t.message ?: t.javaClass.simpleName
            false
        }
    }

    /** 加载上游两个 GGUF；返回是否成功。失败原因读 lastError()。 */
    fun load(talker: File, codec: File): Boolean {
        if (!ensure()) return false
        unload()
        handle = nativeLoad(talker.absolutePath, codec.absolutePath)
        return handle != 0L
    }

    fun unload() {
        if (handle != 0L && ensure()) { nativeFree(handle); handle = 0L }
    }
    fun isLoaded() = handle != 0L
    fun modelType() = if (handle != 0L) nativeModelType(handle) else ""
    fun speakers(): List<String> = if (handle != 0L) nativeSpeakers(handle).split(',').filter { it.isNotBlank() } else emptyList()
    fun languages(): List<String> = if (handle != 0L) nativeLanguages(handle).split(',').filter { it.isNotBlank() } else emptyList()
    fun lastError() = if (ensure()) nativeLastError() else "引擎 .so 未随包编译"
    fun cancel() { if (ensure()) nativeCancel() }
    fun cancelReset() { if (ensure()) nativeCancelReset() }

    /** 返回 0 成功；负数为上游 qt_status；-100 为桩（引擎 .so 未编译）。 */
    fun synthesize(text: String, p: SynthParams, out: File): Int {
        if (!ensure() || handle == 0L) return -100
        cancelReset()
        return nativeSynthesize(
            handle, text,
            p.lang.ifBlank { null }, p.speaker.ifBlank { null }, p.instruct.ifBlank { null },
            out.absolutePath,
            p.seed, p.maxNewTokens, p.temperature, p.topK, p.topP, p.repetitionPenalty,
            p.subTemperature, p.subTopK, p.subTopP,
        )
    }

    private external fun nativeVersion(): String
    private external fun nativeLoad(talker: String, codec: String): Long
    private external fun nativeFree(handle: Long)
    private external fun nativeModelType(h: Long): String
    private external fun nativeSpeakers(h: Long): String
    private external fun nativeLanguages(h: Long): String
    private external fun nativeCancel()
    private external fun nativeCancelReset()
    private external fun nativeLastError(): String
    private external fun nativeSynthesize(
        h: Long, text: String, lang: String?, speaker: String?, instruct: String?,
        out: String, seed: Long, maxNew: Int, temp: Float, topK: Int, topP: Float,
        repPenalty: Float, subTemp: Float, subTopK: Int, subTopP: Float,
    ): Int
}
