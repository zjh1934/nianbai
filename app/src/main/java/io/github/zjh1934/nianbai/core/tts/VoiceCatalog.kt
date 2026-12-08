package io.github.zjh1934.nianbai.core.tts

/**
 * v0.3.0 · 音色/朗读语义总表。
 * 对照老听本 Mixer.kt / DescPresets.kt / ParamSpec.kt / NonVerbal.kt /
 * SiteNoise.kt / DescPresetUi.kt 的功能语义，按念白「一份真值、不落正文」重写。
 * 不搬老仓实现，不引老仓的 Prefs / EventLog / AtomicJson。
 */
data class VoiceMode(val id: String, val label: String, val hint: String)
object VoiceModes {
    val ALL = listOf(
        VoiceMode("voice_design", "描述造音色", "用一段文字描述想要的嗓音"),
        VoiceMode("custom_voice", "预设音色", "从模型自带音色里挑一个，再给一句念法"),
        VoiceMode("base", "参考音频", "给一小段人声做样本，照着这个声音念")
    )
    fun label(id: String) = ALL.firstOrNull { it.id == id }?.label ?: id
}

/** 九个中文预设音色 → 送给引擎的官方英文名（老听本 speakerCn / speakerOfficial 同构）。 */
data class Speaker(val id: String, val cn: String, val official: String)
object Speakers {
    val ALL = listOf(
        Speaker("vivian", "明亮女声", "明亮、略带锋芒的年轻女声"),
        Speaker("serena", "温暖女声", "温暖、柔和的年轻女声"),
        Speaker("uncle_fu", "醇厚男声", "低沉醇厚的成熟男声"),
        Speaker("dylan", "京味男声", "清亮自然的京味年轻男声"),
        Speaker("eric", "成都男声", "略带沙哑的活泼成都男声"),
        Speaker("ryan", "动感男声", "节奏感强的动感男声"),
        Speaker("aiden", "美式男声", "阳光清澈的美式男中音"),
        Speaker("ono_anna", "日系女声", "轻快俏皮的日系女声"),
        Speaker("sohee", "韩语女声", "温暖富有情感的韩语女声")
    )
    fun cn(id: String) = ALL.firstOrNull { it.id == id }?.cn ?: id
}

/** 描述预设：短名给列表，长文才是真正喂给模型的 instruct。 */
data class DescPreset(val id: String, val short: String, val long: String)
object DescPresets {
    val ALL = listOf(
        DescPreset("P01", "阳光少年", "男声，少年，音区高，清亮明亮，光滑，偏快，吐字清晰，普通话，活泼。阳光少年，语速快，声音清亮上扬。"),
        DescPreset("P02", "温润青年", "男声，青年，中音，温润，明暗中等，光滑，中气，正常音量，语速适中，吐字清晰标准，普通话，温和儒雅。温润青年，书卷气，语调平稳。"),
        DescPreset("P03", "中年威严", "男声，中年，低音，浑厚低沉，微粗，气息低，音量充足，语速慢，字字分明，普通话，沉稳威严。中年威严男，低沉浑厚，语速慢，有压迫感。"),
        DescPreset("P04", "苍老老人", "男声，老年，低音，苍老暗哑，粗糙，气息偏弱，音量偏小，语速慢，略含混，普通话，沉稳。苍老老人声，粗糙带微颤，气息偏弱。"),
        DescPreset("P05", "俏皮少女", "女声，少女，高音，清脆明亮，光滑，中气，音量轻，语速快，吐字清晰，普通话，俏皮。俏皮少女，清脆上扬。"),
        DescPreset("P06", "温柔女青年", "女声，青年，中高音，甜美圆润，明亮，光滑，中气，音量柔和，语速适中，吐字清晰，普通话，温柔。温柔女青年，语调柔和。"),
        DescPreset("P10", "磁性低音", "男声，青年，低音，磁性，暗色，光滑，中气，音量重，语速慢，吐字清晰，普通话，深沉内敛。磁性低音男，暗色调，深沉。"),
        DescPreset("P11", "沙哑烟嗓", "女声，青年，低音，沙哑，暗，粗糙，明显气声，正常音量，语速适中，自然，普通话，慵懒。慵懒沙哑女声，烟嗓感。"),
        DescPreset("P16", "强势暗哑", "女声，中年，低音，暗哑，低沉，粗糙，中气，音量重，语速慢，字字分明，普通话，强势。强势中年女，暗哑低沉，压迫感。"),
        DescPreset("P21", "儒雅轻声", "男声，青年，中音，温和，明暗中等，光滑，气息低，音量偏小，语速慢，吐字清晰，普通话，儒雅。儒雅青年，轻声细语，如沐春风。")
    )
    fun find(id: String) = ALL.firstOrNull { it.id == id }
}

/** 采样预设：四档，值与上游 generation_config.json 默认值同源。 */
data class SamplingPreset(val id: String, val name: String, val why: String, val p: SynthParams)
object SamplingPresets {
    private fun base() = SynthParams()
    val ALL = listOf(
        SamplingPreset("upstream", "上游默认", "qwentts.cpp 原样默认值；先听这个当基准", base()),
        SamplingPreset("stable", "稳定朗读", "主/副温度 0.6、重复惩罚 1.1，减少语速抖动与电音感",
            base().copy(temperature = 0.6f, subTemperature = 0.6f, repetitionPenalty = 1.1f, seed = 42L)),
        SamplingPreset("drama", "戏剧张力", "主温度 1.1、副 0.8，演绎起伏更大，适合对白多的段",
            base().copy(temperature = 1.1f, subTemperature = 0.8f, seed = 42L)),
        SamplingPreset("deterministic", "完全确定", "温度 0 = argmax，固定 seed 可逐字节复现",
            base().copy(temperature = 0f, subTemperature = 0f, seed = 42L))
    )
    fun find(id: String) = ALL.firstOrNull { it.id == id }
}

/** 九项采样参数的唯一目录：调音台逐行编辑、保存、校验都读这一份。 */
data class ParamSpec(val key: String, val label: String, val def: String, val min: Double, val max: Double)
object ParamCatalog {
    val ALL = listOf(
        ParamSpec("seed", "采样种子", "-1", -1.0, 1e12),
        ParamSpec("maxNewTokens", "单次音频长度上限", "4096", 64.0, 8192.0),
        ParamSpec("temperature", "主·随机度", "0.9", 0.0, 2.0),
        ParamSpec("topK", "主·候选范围", "50", 0.0, 100.0),
        ParamSpec("topP", "主·核采样", "1.0", 0.0, 1.0),
        ParamSpec("repetitionPenalty", "重复惩罚", "1.05", 1.0, 2.0),
        ParamSpec("subTemperature", "副·随机度", "0.9", 0.0, 2.0),
        ParamSpec("subTopK", "副·候选范围", "50", 0.0, 100.0),
        ParamSpec("subTopP", "副·核采样", "1.0", 0.0, 1.0)
    )
    fun read(p: SynthParams, k: String): String = when (k) {
        "seed" -> p.seed.toString()
        "maxNewTokens" -> p.maxNewTokens.toString()
        "temperature" -> p.temperature.toString()
        "topK" -> p.topK.toString()
        "topP" -> p.topP.toString()
        "repetitionPenalty" -> p.repetitionPenalty.toString()
        "subTemperature" -> p.subTemperature.toString()
        "subTopK" -> p.subTopK.toString()
        "subTopP" -> p.subTopP.toString()
        else -> ""
    }
    fun withValue(p: SynthParams, k: String, raw: String): SynthParams? {
        val n = raw.trim().toDoubleOrNull() ?: return null
        val s = ALL.firstOrNull { it.key == k } ?: return null
        if (n < s.min || n > s.max) return null
        return when (k) {
            "seed" -> p.copy(seed = n.toLong())
            "maxNewTokens" -> p.copy(maxNewTokens = n.toInt())
            "temperature" -> p.copy(temperature = n.toFloat())
            "topK" -> p.copy(topK = n.toInt())
            "topP" -> p.copy(topP = n.toFloat())
            "repetitionPenalty" -> p.copy(repetitionPenalty = n.toFloat())
            "subTemperature" -> p.copy(subTemperature = n.toFloat())
            "subTopK" -> p.copy(subTopK = n.toInt())
            "subTopP" -> p.copy(subTopP = n.toFloat())
            else -> null
        }
    }
}

/** 拟声表达：按段文本检测哭/笑/叹/咳/颤，只追加一句 instruct，不改正文一个字。 */
object NonVerbal {
    private val CUES = listOf(
        listOf("呜咽", "哽咽", "抽泣", "啜泣", "哭腔", "哭了", "泣不成声") to
            "带出压抑的哭腔，声音微微发颤，气声偏重，句尾下沉",
        listOf("哈哈", "笑出", "笑了", "轻笑", "冷笑", "苦笑", "咯咯") to
            "在对应处带出一点轻声的笑，用气声，不夸张，不另加字词",
        listOf("叹了口气", "叹气", "长叹", "叹息", "呼出一口", "倒吸") to
            "在对应处先有一口听得见的呼气或吸气，语速略放缓，再接着说",
        listOf("咳嗽", "咳了", "喘着", "喘息", "气喘") to
            "在对应处带一点短促的气声或咳嗽感，别盖住正文",
        listOf("颤抖", "发抖", "声音发颤", "倒抽") to
            "声音略带发颤，语速放慢，尾音轻一点"
    )
    fun detect(text: String): String? = CUES.firstOrNull { (ws, _) -> ws.any { text.contains(it) } }?.second
    fun instruct(base: String, text: String): String {
        val d = detect(text) ?: return base
        val b = base.trim().removeSuffix("。").removeSuffix("，")
        val extra = "$d；除原文外不要另加任何字词，不要把括号或说明念出来"
        return if (b.isBlank()) extra else "$b。$extra"
    }
}

/** 站点噪声：只在整行上保守过滤，正文里正常出现的网址/邮箱不删。
 * 正则一律用 matches() 全串判定，不写 ^/$ 锚，避开 Kotlin 字符串模板的 $ 歧义。 */
object SiteNoise {
    private const val WS = "[\\s\\u3000\\uFEFF\\u00A0]*"
    private val RULES = listOf(
        Regex(WS + "[-=＝—]{1,}.*章节内容开始.*"),
        Regex(WS + "下载和分享更多电子书.*"),
        Regex(WS + "(请稍后重|请稍候重|稍后重|请刷新|刷新后).*"),
        Regex(WS + "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}" + WS),
        Regex(WS + "(https?://|www\\.)\\S+" + WS),
        Regex(WS + "爱下电子书.*"),
        Regex(WS + "『?" + WS + "(状态|内容简介|作者|来源|封面|标签)\\s*[:：].*』?" + WS),
        Regex(WS + "(更多电子书|电子书下载|最新网址|本站地址|[Tt]xt下载).*"),
        Regex(WS + "(免费章节|VIP章节|试读章节|本章未完|内容加载中)" + WS),
        Regex(WS + "[.。…]{2,}』?" + WS),
        Regex(WS + "[^\\n]{0,24}(内容还在处理中|内容正在处理|正在加载中|请稍后重试)[^\\n]{0,24}")
    )
    fun clean(text: String): String {
        if (text.isEmpty()) return text
        val lines = text.lines()
        val kept = lines.filterNot { l -> RULES.any { it.matches(l) } }
        if (kept.size == lines.size) return text
        return kept.joinToString(if (text.contains("\r\n")) "\r\n" else "\n")
    }
    fun dropped(text: String): Int =
        if (text.isEmpty()) 0 else text.lines().count { l -> RULES.any { it.matches(l) } }
}
