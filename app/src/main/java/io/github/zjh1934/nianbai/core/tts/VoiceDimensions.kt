package io.github.zjh1934.nianbai.core.tts

/**
 * v0.4.0 · 12 维音色编辑（对照老听本 core/Mixer.kt VoiceDimension 语义重写）。
 * 选项拼成一句 instruct 喂给 voice_design；不指定不写进去，绝不拿「不指定」冲淡身份层。
 * 值存在 NbState.voiceDims（一段 JSON），调音台逐维选择，预览实时渲染。
 */
data class VoiceDimension(val key: String, val label: String, val options: List<String>)
object VoiceDimensions {
    val ALL = listOf(
        VoiceDimension("GENDER", "性别", listOf("不指定", "男声", "女声", "中性")),
        VoiceDimension("AGE", "年龄", listOf("不指定", "少年", "青年", "中年", "老年")),
        VoiceDimension("PITCH", "音区", listOf("不指定", "高", "中高", "中", "中低", "低")),
        VoiceDimension("TIMBRE", "音色质地", listOf("不指定", "清亮", "温润", "浑厚", "沙哑", "醇厚", "磁性", "苍老")),
        VoiceDimension("BRIGHTNESS", "明暗", listOf("不指定", "明亮", "中等", "低沉", "暗")),
        VoiceDimension("ROUGHNESS", "颗粒感", listOf("不指定", "光滑", "微粗", "粗糙")),
        VoiceDimension("BREATH", "气息", listOf("不指定", "低", "中", "高（明显气声）")),
        VoiceDimension("WEIGHT", "分量与音量", listOf("不指定", "轻，音量柔和", "中，正常交谈音量", "重，音量充足")),
        VoiceDimension("RATE", "语速", listOf("不指定", "慢", "适中", "偏快")),
        VoiceDimension("CLARITY", "吐字", listOf("不指定", "吐字清晰标准", "自然", "略含混")),
        VoiceDimension("ACCENT", "口音", listOf("不指定", "普通话", "略带江浙口音", "京腔", "川渝口音")),
        VoiceDimension("PERSONA", "气质", listOf("不指定", "儒雅", "沉稳", "活泼", "威严", "内敛", "慵懒"))
    )
    /** Map<维度key, 选项> → instruct；空 Map 返回空串。 */
    fun render(fields: Map<String, String>): String {
        val body = ALL.mapNotNull { d ->
            fields[d.key]?.takeIf { it.isNotBlank() && it != "不指定" }?.let { "${d.label}：${it}" }
        }.joinToString("；")
        return if (body.isBlank()) "" else "$body。"
    }
    /** 存进 NbState 的扁平串：key=值|key=值，不引 JSON 依赖。 */
    fun encode(fields: Map<String, String>): String = ALL.mapNotNull { d ->
        fields[d.key]?.takeIf { it.isNotBlank() && it != "不指定" }?.let { "${d.key}=${it}" }
    }.joinToString("|")
    fun parse(s: String): Map<String, String> = s.split('|').mapNotNull { kv ->
        val i = kv.indexOf('=')
        if (i <= 0) null else kv.substring(0, i) to kv.substring(i + 1)
    }.toMap()
    /** 四个主维度给列表一行摘要看。 */
    fun chips(fields: Map<String, String>): String = ALL.take(4)
        .mapNotNull { fields[it.key]?.takeIf { v -> v != "不指定" } }.joinToString(" · ")
}

/** 用户自建描述预设：声音 / 风格两个 slot 分开，同名覆盖，可删。短名给列表，长文才进模型。 */
data class UserPreset(val id: String, val short: String, val long: String)
object DescPresetStore {
    const val SLOT_VOICE = "voice"
    const val SLOT_STYLE = "style"
    fun encode(items: List<UserPreset>): String {
        val a = org.json.JSONArray()
        items.forEach { a.put(org.json.JSONObject().put("id", it.id).put("short", it.short).put("long", it.long)) }
        return org.json.JSONObject().put("schema", 1).put("items", a).toString()
    }
    fun decode(s: String): List<UserPreset> = try {
        val a = org.json.JSONObject(s).optJSONArray("items") ?: org.json.JSONArray()
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "")
            if (id.isBlank()) null else UserPreset(id, o.optString("short"), o.optString("long"))
        }
    } catch (_: Throwable) { emptyList() }
    /** 详细描述为空不许存（否则选中等于把音色清空，用户会以为设了不管用）。 */
    fun save(cur: String, short: String, long: String): Pair<String, String> {
        val s = short.trim(); val l = long.trim()
        if (s.isEmpty()) return cur to "给预设起个短名"
        if (l.isEmpty()) return cur to "详细描述才是喂给模型的那一份，不能空着"
        val items = decode(cur).filter { it.short != s }.toMutableList()
        items.add(UserPreset((s.hashCode().toLong() and 0x7fffffffL).toString(36), s, l))
        return encode(items) to "已保存「$s」"
    }
    fun delete(cur: String, id: String): String = encode(decode(cur).filter { it.id != id })
}
