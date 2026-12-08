package io.github.zjh1934.nianbai.core.service

import android.content.Context
import android.content.Intent
import io.github.zjh1934.nianbai.core.audio.PlayNotif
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
 * v0.7.0 · 老听本 ClipBallService / ClipSynth / ClipTaskRunner 的语义重写。
 * 一次点击 = 取剪贴板 → 按 TextSplitter 分块（复用 addTask）→ 追加一条「粘贴朗读」
 * 任务 → 全部块做完自动顺序播放。三态（空闲 / 合成中 / 出错）与错误瞬态都进日志；
 * 300ms / 600ms 防抖、1500 字上限、按文本哈希去重；制作期不抢占，排队即可。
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
        if (text.length > MAX_CHARS) {
            phase(c, Phase.ERROR, "too_long")
            return "这段 ${text.length} 字太长，最多 $MAX_CHARS 字，先少粘一点"
        }
        val hash = (text.hashCode().toLong() and 0xffffffffL).toString(16)
        val repo = AppGraph.repo(c)
        if (hash == lastHash && repo.state.value.tasks.any { it.origin == "clip" &&
                it.fullText == text && it.segs.any { g -> g.state != TaskState.FAILED } }) {
            return "这段已经在队列里了"
        }
        lastHash = hash
        val before = repo.state.value.tasks.size
        val msg = repo.addTask(text, "输入朗读", origin = "clip")
        if (repo.state.value.tasks.size == before) {
            phase(c, Phase.ERROR, "dedup")
            return msg
        }
        val task = repo.state.value.tasks.lastOrNull { it.origin == "clip" && it.fullText == text }
        phase(c, Phase.SYNTHESIZING, "chars=${text.length}")
        // 保证后台有前台服务兜着，球点完退到后台也不会被掐断
        try { c.startForegroundService(Intent(c, ProduceService::class.java)) } catch (_: Throwable) { }
        AppGraph.runner(c).start()
        if (task != null) watchAndPlay(c, task.id)
        return "已加入朗读队列，做完自动播"
    }

    /** 等这一条做完再顺序播放；超时/出错只记日志，绝不阻塞主链。 */
    private fun watchAndPlay(c: Context, id: String) {
        scope.launch {
            val repo = AppGraph.repo(c)
            val t0 = System.currentTimeMillis()
            while (isActive && System.currentTimeMillis() - t0 < WATCH_TIMEOUT_MS) {
                val t = repo.state.value.tasks.firstOrNull { it.id == id } ?: return@launch
                val failed = t.segs.any { it.state == TaskState.FAILED }
                val done = t.segs.isNotEmpty() && t.segs.all { it.state == TaskState.DONE }
                if (failed) { phase(c, Phase.ERROR, "seg_failed"); return@launch }
                if (done) {
                    val ps = mutableListOf<String>(); val ns = mutableListOf<String>()
                    val merged = t.mergedWav?.let(::File)?.takeIf { it.isFile }
                    if (merged != null) { ps += merged.absolutePath; ns += t.title }
                    else t.segs.forEachIndexed { i, g -> g.wav?.let(::File)?.takeIf { it.isFile }?.let {
                        ps += it.absolutePath; ns += "${t.title} · 第 ${i + 1} 块" } }
                    if (ps.isNotEmpty()) {
                        val p = AppGraph.player(c)
                        p.play(ps, ns, id = "clip:$id")
                        PlayNotif.show(c, p.ui.value, repo.state.value.playNotifEnabled)
                        phase(c, Phase.IDLE, "auto_play tracks=${ps.size}")
                    }
                    return@launch
                }
                delay(1000)
            }
            EventLog.w(c, EventLog.Tag.SVC, "CLIP_WATCH_TIMEOUT", "id=${EventLog.hash(id)} ms=$WATCH_TIMEOUT_MS")
        }
    }

    private fun phase(c: Context, p: Phase, detail: String) =
        EventLog.i(c, EventLog.Tag.SVC, "CLIP_STATE", "phase=${p.name} $detail")
}
