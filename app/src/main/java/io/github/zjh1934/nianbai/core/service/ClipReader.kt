package io.github.zjh1934.nianbai.core.service

import android.content.Context
import android.content.Intent
import io.github.zjh1934.nianbai.core.audio.PlayNotif
import io.github.zjh1934.nianbai.core.book.TextSplitter
import io.github.zjh1934.nianbai.core.derive.AppGraph
import io.github.zjh1934.nianbai.core.derive.TaskState
import io.github.zjh1934.nianbai.core.diag.EventLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * 老听本 ClipBallService / ClipSynth / ClipTaskRunner 的语义重写。
 * 一次点击 = 取剪贴板 → 超过 1500 字按句读分成多条任务 → 每条按 TextSplitter 切块 →
 * 全部块做完自动顺序播放。三态（空闲 / 合成中 / 出错）与错误瞬态都进日志；
 * 300ms / 600ms 防抖、按文本哈希去重；制作期不抢占，排队即可。
 * 后台读剪贴板由透明 ClipReadActivity 拿前台焦点后再调 submit，Android 10+ 才读得到。
 */
object ClipReader {
    const val MAX_CHARS = 1500
    private const val DEBOUNCE_MS = 300L
    private const val WATCH_MS = 600L
    private const val WATCH_TIMEOUT_MS = 10 * 60 * 1000L
    @Volatile private var lastAt = 0L
    @Volatile private var lastHash = ""
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    enum class Phase { IDLE, SYNTHESIZING, ERROR }

    fun submit(c: Context, raw: String): String {
        val now = System.currentTimeMillis()
        if (now - lastAt < DEBOUNCE_MS) return "点太快了，等一下"
        lastAt = now
        val text = raw.trim()
        if (text.isEmpty()) { phase(c, Phase.ERROR, "empty"); return "剪贴板里没有文字" }
        val parts = if (text.length > MAX_CHARS) TextSplitter.longChunks(text, MAX_CHARS) else listOf(text)
        if (parts.isEmpty()) { phase(c, Phase.ERROR, "empty"); return "剪贴板里没有文字" }
        val hash = (text.hashCode().toLong() and 0xffffffffL).toString(16)
        val repo = AppGraph.repo(c)
        val partSet = parts.toSet()
        if (hash == lastHash && repo.state.value.tasks.any { t -> t.origin == "clip" &&
                t.fullText in partSet && t.segs.any { g -> g.state != TaskState.FAILED } }) {
            return "这段已经在队列里了"
        }
        lastHash = hash
        val added = mutableListOf<String>()
        for (part in parts) {
            val before = repo.state.value.tasks.map { it.id }.toSet()
            repo.addTask(part, "输入朗读", origin = "clip")
            val t = repo.state.value.tasks.lastOrNull { it.origin == "clip" && it.id !in before && it.fullText == part }
            if (t != null) added += t.id
            else EventLog.w(c, EventLog.Tag.SVC, "CLIP_PART_DEDUP", "chars=${part.length}")
        }
        if (added.isEmpty()) { phase(c, Phase.ERROR, "dedup"); return "这段已经在队列里了" }
        phase(c, Phase.SYNTHESIZING, "chars=${text.length} parts=${added.size}")
        // 保证后台有前台服务兜着，球点完退到后台也不会被掐断
        try { c.startForegroundService(Intent(c, ProduceService::class.java)) } catch (_: Throwable) { }
        AppGraph.runner(c).start()
        watchAndPlay(c, added)
        return if (parts.size > 1) "已分成 ${parts.size} 段加入队列" else "已加入朗读队列，做完自动播"
    }

    /** 等这一批任务全做完再顺序播放；超时/出错只记日志，绝不阻塞主链。 */
    private fun watchAndPlay(c: Context, ids: List<String>) {
        scope.launch {
            val repo = AppGraph.repo(c)
            val t0 = System.currentTimeMillis()
            while (isActive && System.currentTimeMillis() - t0 < WATCH_TIMEOUT_MS) {
                val ts = ids.mapNotNull { id -> repo.state.value.tasks.firstOrNull { it.id == id } }
                if (ts.size != ids.size) {
                    EventLog.w(c, EventLog.Tag.SVC, "CLIP_TASK_GONE", "want=${ids.size} got=${ts.size}")
                    return@launch
                }
                if (ts.any { t -> t.segs.any { g -> g.state == TaskState.FAILED } }) {
                    phase(c, Phase.ERROR, "seg_failed"); return@launch
                }
                val done = ts.all { t -> t.segs.isNotEmpty() && t.segs.all { g -> g.state == TaskState.DONE } }
                if (done) {
                    val ps = mutableListOf<String>(); val ns = mutableListOf<String>()
                    for (t in ts) {
                        val merged = t.mergedWav?.let(::File)?.takeIf { it.isFile }
                        if (merged != null) { ps += merged.absolutePath; ns += t.title }
                        else t.segs.forEachIndexed { i, g -> g.wav?.let(::File)?.takeIf { it.isFile }?.let {
                            ps += it.absolutePath; ns += "${t.title} · 第 ${i + 1} 块" } }
                    }
                    if (ps.isNotEmpty()) {
                        val p = AppGraph.player(c)
                        p.play(ps, ns, id = "clip:${ids.first()}")
                        PlayNotif.show(c, p.ui.value, repo.state.value.playNotifEnabled)
                        phase(c, Phase.IDLE, "auto_play tracks=${ps.size} parts=${ids.size}")
                    }
                    return@launch
                }
                delay(1000)
            }
            EventLog.w(c, EventLog.Tag.SVC, "CLIP_WATCH_TIMEOUT", "parts=${ids.size} ms=$WATCH_TIMEOUT_MS")
        }
    }

    private fun phase(c: Context, p: Phase, detail: String) =
        EventLog.i(c, EventLog.Tag.SVC, "CLIP_STATE", "phase=${p.name} $detail")
}
