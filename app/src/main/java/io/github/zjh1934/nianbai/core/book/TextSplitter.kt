package io.github.zjh1934.nianbai.core.book

/**
 * 句读优先切块（上游模型一次最多稳吃约 40~50 字）。
 * 规则：先按句末标点断句，贪心合并到 <= maxLen；单句超长才硬切，
 * 且尽量不在标点后留空段。纯函数，可单测。
 */
object TextSplitter {
    private val ENDS = charArrayOf('。', '！', '？', '；', '!', '?', ';', '\n')
    private val KEEP = charArrayOf('，', '、', ',', '：', ':', '”', '’', '）', ')')

    fun split(text: String, maxLen: Int = 50, minLen: Int = 20): List<String> {
        val clean = text.replace("\r\n", "\n").trim()
        if (clean.isEmpty()) return emptyList()
        val sentences = mutableListOf<String>()
        val sb = StringBuilder()
        for (c in clean) {
            sb.append(c)
            if (ENDS.contains(c)) { sentences.add(sb.toString().trim()); sb.setLength(0) }
        }
        if (sb.isNotBlank()) sentences.add(sb.toString().trim())

        val out = mutableListOf<String>()
        var cur = ""
        for (s in sentences) {
            var rest = s
            while (rest.length > maxLen) {
                if (cur.isNotEmpty()) { out.add(cur); cur = "" }
                var cut = maxLen
                // 尽量退到最近的非标点处，避免块首落在「，林」「上，」这种位置
                for (i in maxLen downTo minLen) {
                    val ch = rest[i - 1]
                    if (!KEEP.contains(ch) && !ENDS.contains(ch)) { cut = i; break }
                }
                val piece = rest.substring(0, cut).trim()
                if (piece.isNotEmpty()) out.add(piece)
                rest = rest.substring(cut).trimStart()
            }
            if (rest.isEmpty()) continue
            if (cur.isEmpty()) cur = rest
            else if (cur.length + rest.length <= maxLen) cur += rest
            else { out.add(cur); cur = rest }
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out.filter { it.isNotBlank() }
    }
}
