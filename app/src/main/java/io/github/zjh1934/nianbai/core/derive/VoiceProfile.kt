package io.github.zjh1934.nianbai.core.derive

import io.github.zjh1934.nianbai.core.tts.SynthParams
import io.github.zjh1934.nianbai.core.tts.PreviewText
import org.json.JSONObject

/**
 * 0.7.7 · 三种音色模式各自一份**完整独立**的设置档案。
 *
 * 上游 qwen.h：model_type 由 talker GGUF 在 qt_init 时读出，三种模式是三份主文件，
 * 参数契约互斥（voice_design 要 instruct、custom_voice 要 speaker、base 要参考音频且拒绝 instruct）。
 * 之前全 App 只有一份 params / 试听文字 / 预设库 / 采样链，切模式只换了个字符串，
 * 设置互相串味 —— 这里改成切模式＝切整套档案，页面只渲染当前模式该有的东西。
 *
 * 采样参数（temperature / top_k / top_p / repetition_penalty / subtalker_* / seed）
 * 在 qt_tts_params 里是**三种模式通用的**，不是只对描述造音色有用；但每种模式各自存一份，
 * 互不覆盖。
 */
data class VoiceProfile(
    val mode: String,
    val lang: String = "Chinese",
    val params: SynthParams = SynthParams(),
    val speaker: String = "",
    val presetId: String = "",
    val extraInstruct: String = "",
    val voiceDims: String = "",
    val userPresetsVoice: String = "",
    val userPresetsStyle: String = "",
    val voiceRef: String = "",
    val refText: String = "",
    val previewText: String = PreviewText.DEFAULT,
    val nonVerbal: Boolean = true,
    val siteNoise: Boolean = true,
    val gapMs: Int = 300,
    val gateRetries: Int = 1,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("mode", mode); put("lang", lang); put("params", params.toJson())
        put("speaker", speaker); put("presetId", presetId); put("extraInstruct", extraInstruct)
        put("voiceDims", voiceDims)
        put("userPresetsVoice", userPresetsVoice); put("userPresetsStyle", userPresetsStyle)
        put("voiceRef", voiceRef); put("refText", refText); put("previewText", previewText)
        put("nonVerbal", nonVerbal); put("siteNoise", siteNoise)
        put("gapMs", gapMs); put("gateRetries", gateRetries)
    }

    companion object {
        fun fromJson(o: JSONObject, mode: String) = VoiceProfile(
            mode = mode,
            lang = o.optString("lang", "Chinese"),
            params = SynthParams.fromJson(o.optJSONObject("params") ?: JSONObject()),
            speaker = o.optString("speaker", ""),
            presetId = o.optString("presetId", ""),
            extraInstruct = o.optString("extraInstruct", ""),
            voiceDims = o.optString("voiceDims", ""),
            userPresetsVoice = o.optString("userPresetsVoice", ""),
            userPresetsStyle = o.optString("userPresetsStyle", ""),
            voiceRef = o.optString("voiceRef", ""),
            refText = o.optString("refText", ""),
            previewText = o.optString("previewText", PreviewText.DEFAULT),
            nonVerbal = o.optBoolean("nonVerbal", true),
            siteNoise = o.optBoolean("siteNoise", true),
            gapMs = o.optInt("gapMs", 300),
            gateRetries = o.optInt("gateRetries", 1),
        )
    }
}

object VoiceProfiles {
    val MODES = listOf("voice_design", "custom_voice", "base")

    /** 当前全局字段快照成一份档案（切模式前先把旧模式存回去）。纯逻辑，可 JVM 单测。 */
    fun snapshot(s: NbState): VoiceProfile = VoiceProfile(
        mode = s.voiceMode,
        lang = s.params.lang,
        params = s.params,
        speaker = s.speaker,
        presetId = s.presetId,
        extraInstruct = s.extraInstruct,
        voiceDims = s.voiceDims,
        userPresetsVoice = s.userPresetsVoice,
        userPresetsStyle = s.userPresetsStyle,
        voiceRef = s.voiceRef,
        refText = s.refText,
        previewText = s.previewText,
        nonVerbal = s.nonVerbal,
        siteNoise = s.siteNoise,
        gapMs = s.gapMs,
        gateRetries = s.gateRetries,
    )

    /** 档案展开回全局字段：下游 SynthRunner / 试听 / 通知一律不用改，还是读 NbState。 */
    fun applied(s: NbState, p: VoiceProfile): NbState = s.copy(
        voiceMode = p.mode,
        params = p.params.copy(lang = p.lang),
        speaker = p.speaker,
        presetId = p.presetId,
        extraInstruct = p.extraInstruct,
        voiceDims = p.voiceDims,
        userPresetsVoice = p.userPresetsVoice,
        userPresetsStyle = p.userPresetsStyle,
        voiceRef = p.voiceRef,
        refText = p.refText,
        previewText = p.previewText,
        nonVerbal = p.nonVerbal,
        siteNoise = p.siteNoise,
        gapMs = p.gapMs,
        gateRetries = p.gateRetries,
    )

    /** 老包没有 profiles 键：用当前全局设置给三种模式各 seed 一份，切换不丢已有设置。 */
    fun seed(s: NbState): Map<String, VoiceProfile> {
        val cur = snapshot(s)
        return MODES.associateWith { m -> if (m == s.voiceMode) cur else cur.copy(mode = m) }
    }

    fun decode(raw: String, fallback: NbState): Map<String, VoiceProfile> = try {
        val root = JSONObject(raw)
        MODES.associateWith { m ->
            val o = root.optJSONObject(m)
            if (o != null) VoiceProfile.fromJson(o, m) else seed(fallback).getValue(m)
        }
    } catch (_: Throwable) { seed(fallback) }

    fun encode(map: Map<String, VoiceProfile>): String = JSONObject().apply {
        MODES.forEach { m -> put(m, map.getValue(m).toJson()) }
    }.toString()
}
