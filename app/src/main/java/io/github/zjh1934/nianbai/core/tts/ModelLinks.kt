package io.github.zjh1934.nianbai.core.tts

/** v0.3.0 · 四份 GGUF 地址一次复制（对照老听本 ModelLinks 的「复制 4 个」语义）。 */
object ModelLinks {
    private const val CN = "https://hf-mirror.com/Serveurperso/Qwen3-TTS-GGUF/resolve/main/"
    private const val RAW = "https://huggingface.co/Serveurperso/Qwen3-TTS-GGUF/resolve/main/"
    val NAMES = listOf(
        "qwen-tokenizer-12hz-Q8_0.gguf",
        "qwen-talker-1.7b-voicedesign-Q8_0.gguf",
        "qwen-talker-1.7b-customvoice-Q8_0.gguf",
        "qwen-talker-1.7b-base-Q8_0.gguf"
    )
    fun all(mirror: Boolean = true): String =
        NAMES.joinToString("\n") { (if (mirror) CN else RAW) + it }
    fun one(name: String, mirror: Boolean = true): String = (if (mirror) CN else RAW) + name
}
