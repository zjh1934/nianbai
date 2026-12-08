package io.github.zjh1934.nianbai.core.tts

/** 上游 qwentts.cpp 采样链的默认值（sampling-defaults.h / generation_config.json）。 */
data class SynthParams(
    val lang: String = "Chinese",
    val speaker: String = "",
    val instruct: String = "",
    val seed: Long = -1L,
    val maxNewTokens: Int = 4096,
    val temperature: Float = 0.9f,
    val topK: Int = 50,
    val topP: Float = 1.0f,
    val repetitionPenalty: Float = 1.05f,
    val subTemperature: Float = 0.9f,
    val subTopK: Int = 50,
    val subTopP: Float = 1.0f,
) {
    fun toJson(): org.json.JSONObject = org.json.JSONObject().apply {
        put("lang", lang); put("speaker", speaker); put("instruct", instruct)
        put("seed", seed); put("maxNewTokens", maxNewTokens)
        put("temperature", temperature.toDouble()); put("topK", topK); put("topP", topP.toDouble())
        put("repetitionPenalty", repetitionPenalty.toDouble())
        put("subTemperature", subTemperature.toDouble()); put("subTopK", subTopK)
        put("subTopP", subTopP.toDouble())
    }
    companion object {
        fun fromJson(o: org.json.JSONObject) = SynthParams(
            lang = o.optString("lang", "Chinese"),
            speaker = o.optString("speaker", ""),
            instruct = o.optString("instruct", ""),
            seed = o.optLong("seed", -1L),
            maxNewTokens = o.optInt("maxNewTokens", 4096),
            temperature = o.optDouble("temperature", 0.9).toFloat(),
            topK = o.optInt("topK", 50),
            topP = o.optDouble("topP", 1.0).toFloat(),
            repetitionPenalty = o.optDouble("repetitionPenalty", 1.05).toFloat(),
            subTemperature = o.optDouble("subTemperature", 0.9).toFloat(),
            subTopK = o.optInt("subTopK", 50),
            subTopP = o.optDouble("subTopP", 1.0).toFloat(),
        )
    }
}
