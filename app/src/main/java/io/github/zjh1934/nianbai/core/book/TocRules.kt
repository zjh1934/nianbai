package io.github.zjh1934.nianbai.core.book

/**
 * v0.3.0 · 章节切分规则集（对照老听本 TocRules.kt 的语义重写）。
 * 多条候选规则 → 按有效命中数自动选优 → 丢弃书前目录页簇 → 都不命中按字数兜底。
 * 正则一律 matches(一行)，不写 ^/$ 锚，避开 Kotlin 字符串模板歧义。
 */
data class TocRule(val id: String, val name: String, val pattern: Regex)
object TocRules {
    private const val CN = "[\\d〇零一二两三四五六七八九十百千万壹贰叁肆伍陆柒捌玖拾佰仟]"
    val ALL = listOf(
        TocRule("cn_chapter", "常规中文 第N章 / 楔子",
            Regex("[ \\t]{0,4}(?:序章|楔子|正文(?!完|结)|终章|后记|尾声|番外|第[ \\t]{0,4}" + CN + "+?[ \\t]{0,4}(?:章|节(?!课)|回|卷|集(?![合和])|部(?![分赛游])|篇(?!张)|话)).{0,30}")),
        TocRule("cn_volume", "卷一 / 卷 1",
            Regex("[ \\t]{0,4}卷[ \\t]{0,4}" + CN + "{1,10}.{0,30}")),
        TocRule("numeric_sep", "1. 标题 / 001 标题",
            Regex("[ \\t]{0,4}\\d{1,5}[ \\t]{0,2}[、.．,，:：）】\\-—][ \\t]{0,2}.{1,30}")),
        TocRule("cn_numeric", "一、标题 / 十二. 标题",
            Regex("[ \\t]{0,4}" + CN + "{1,8}[ \\t]{0,2}[、.．][ \\t]{0,2}.{1,30}")),
        TocRule("en_chapter", "Chapter 1 / Part 2",
            Regex("[ \\t]{0,4}(?:[Cc]hapter|[Pp]art|[Ss]ection|[Bb]ook|[Ee]pisode)[ \\t]{0,4}\\d{1,5}.{0,30}")),
        TocRule("special", "楔子 / 序章 / 尾声 独占一行",
            Regex("[ \\t]{0,4}(?:楔子|序章|序言|引子|尾声|后记|番外|外传|附录|前言|开篇|卷首语|完本感言|终章|结局)(?:[ \\t　:：·—\\-、,，.．].{0,30})?")),
        TocRule("wrapped", "【第1章】 / ★第一章★",
            Regex("[ \\t]{0,4}[【〔〖《「『★☆◆■●（(\\[][ \\t]{0,2}(?:楔子|序章|第[ \\t]{0,4}" + CN + "{1,10}[ \\t]{0,4}[章回节卷篇话]|" + CN + "{1,6}).{0,30}"))
    )
    private val EXCLUDE = Regex("(?:第[ \\t]{0,4}" + CN + "{1,10}[ \\t]{0,4}(?:部分|部门|部队|节课|集合|集和|篇张|章回体|章节目)|.*[。！？；;!?])")
    private const val MAX_TITLE = 35
    private const val BY_SIZE_CHARS = 8000

    private fun scanLines(text: String, rule: TocRule): List<Pair<Int, String>> {
        val out = ArrayList<Pair<Int, String>>()
        var off = 0
        for (raw in text.split('\n')) {
            val line = raw.trimEnd(' ', '\t', '\r').trimStart('\uFEFF')
            if (line.isNotEmpty() && line.length <= MAX_TITLE &&
                !EXCLUDE.matches(line) && rule.pattern.matches(line)) {
                out.add(off to line.trim().take(MAX_TITLE).ifBlank { "未命名章节" })
            }
            off += raw.length + 1
        }
        return out
    }

    /** 书前目录页：前 15% 内连续 >=3 个命中且间隔很小，整簇丢弃。 */
    private fun dropTocCluster(marks: List<Pair<Int, String>>, text: String): List<Pair<Int, String>> {
        if (marks.size < 3) return marks
        val head = (text.length * 0.15f).toInt()
        var cut = 0
        for (i in 1 until marks.size) {
            if (marks[i].first > head) break
            if (marks[i].first - marks[i - 1].first < 60) cut = i + 1 else break
        }
        return if (cut >= 3) marks.drop(cut) else marks
    }

    /** 返回 (章标题, 正文) 列表；一条规则都不命中时按字数兜底分节。 */
    fun split(name: String, raw: String): List<Chapter> {
        var text = raw
        if (text.startsWith("\uFEFF")) text = text.removePrefix("\uFEFF")
        val best = ALL.map { it to scanLines(text, it) }
            .filter { (_, m) -> m.size >= 2 }
            .maxByOrNull { (_, m) -> m.size }
        val marks = best?.let { (_, m) -> dropTocCluster(m, text) } ?: emptyList()
        val chapters = ArrayList<Chapter>()
        if (marks.isEmpty()) {
            var i = 0; var n = 1
            while (i < text.length) {
                val end = (i + BY_SIZE_CHARS).coerceAtMost(text.length)
                val piece = text.substring(i, end).trim()
                if (piece.isNotEmpty()) chapters.add(Chapter("第 ${n++} 节", piece))
                i = end
            }
        } else {
            val head = text.substring(0, marks.first().first).trim()
            if (head.length > 80) chapters.add(Chapter("开篇", head))
            marks.forEachIndexed { idx, (off, title) ->
                val stop = if (idx + 1 < marks.size) marks[idx + 1].first else text.length
                val body = text.substring((off + title.length).coerceAtMost(stop), stop).trim()
                if (body.isNotBlank()) chapters.add(Chapter(title, body))
            }
        }
        return chapters.ifEmpty { listOf(Chapter(name.substringBeforeLast('.'), text.trim())) }
    }
}
