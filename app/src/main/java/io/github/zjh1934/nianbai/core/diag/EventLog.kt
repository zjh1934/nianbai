package io.github.zjh1934.nianbai.core.diag

import android.content.Context
import java.io.File

/** 运行日志：只记动作/长度/哈希，不落正文与书名；保留 24h。 */
object EventLog {
    private val lines = ArrayDeque<String>()
    fun log(ctx: Context, action: String, detail: String = "") {
        val safe = detail.replace(Regex("[\r\n]"), " ")
        lines.addLast("${System.currentTimeMillis()} $action ${safe.take(160)}")
        while (lines.size > 500) lines.removeFirst()
        try {
            val f = File(ctx.filesDir, "nianbai.log")
            f.appendText(lines.last() + "\n")
            if (f.length() > 512 * 1024) {
                val keep = f.readLines().takeLast(2000)
                f.writeText(keep.joinToString("\n") + "\n")
            }
        } catch (t: Throwable) { }
    }
    fun text(ctx: Context): String = try {
        File(ctx.filesDir, "nianbai.log").takeIf { it.isFile }?.readText().orEmpty()
    } catch (t: Throwable) { "" }
}
