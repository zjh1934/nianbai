package io.github.zjh1934.nianbai.core.tts

/**
 * 0.7.6 · 试听文字的唯一真值口径。
 * 以前试听写死一句水浒演示文，既不演示也不该写死；现在这段文字由用户改、随右上角保存落盘。
 * 纯函数，可 JVM 单测。
 */
object PreviewText {
    const val DEFAULT = "你好，这是声册。"
    const val MAX = 200

    /** 换行归一（连续空白压成一个）、去首尾空白、空白回退默认、超长截断。 */
    fun normalize(s: String): String {
        val t = s.replace(Regex("[\r\n\t]"), " ")
            .replace(Regex(" {2,}"), " ").trim()
        return if (t.isEmpty()) DEFAULT else t.take(MAX)
    }
}
