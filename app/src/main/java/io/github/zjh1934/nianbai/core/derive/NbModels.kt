package io.github.zjh1934.nianbai.core.derive

import io.github.zjh1934.nianbai.core.tts.SynthParams
import io.github.zjh1934.nianbai.core.tts.PreviewText

enum class TaskState { QUEUED, SYNTHESIZING, DONE, FAILED, CANCELLED }

/** 一块 = 上游一次 qt_synthesize。长文本按句读切成 40~50 字一块，绝不一口气喂给模型。 */
data class Seg(
    val index: Int,
    val text: String,
    val state: TaskState = TaskState.QUEUED,
    val wav: String? = null,
    val error: String? = null,
    val attempts: Int = 0,
)

data class NbTask(
    val id: String,
    val scope: String,
    val title: String,
    val fullText: String,
    val segs: List<Seg>,
    val createdAt: Long,
    val params: SynthParams,
    val bookTitle: String? = null,
    val chapter: String? = null,
    val origin: String = "paste",
    val mergedWav: String? = null,
)

data class BookEntry(val id: String, val title: String, val chapterCount: Int, val importedAt: Long)
data class Endpoint(val url: String = "", val token: String = "")

/**
 * v0.3.0 · 单一真值：老听本分散在 Prefs / MixerDraft / PlayQueue / ListenState /
 * RequestArchive / 四份 JSON 里的设置，这里收成一份 NbState，落盘仍只有一个 JSON。
 */
data class NbState(
    val tasks: List<NbTask> = emptyList(),
    val params: SynthParams = SynthParams(),
    val scope: String = "输入朗读",
    val stopped: Boolean = false,
    val books: List<BookEntry> = emptyList(),
    val activeBook: String = "",
    val remote: Endpoint = Endpoint(),
    val lan: Endpoint = Endpoint(),
    val voiceMode: String = "voice_design",
    val speaker: String = "",
    val presetId: String = "",
    val voiceRef: String = "",
    val nonVerbal: Boolean = true,
    val siteNoise: Boolean = true,
    val gapMs: Int = 300,
    val gateRetries: Int = 1,
    val extraInstruct: String = "",
    val playMode: Int = 0,          // 0 顺序 / 1 随机 / 2 循环
    val speed: Float = 1f,
    val lowBatteryGuard: Boolean = true,
    val autoResume: Boolean = true,
    val theme: Int = 0,             // 0 跟随系统 / 1 浅 / 2 深
    val fontScale: Float = 1f,
    val gatewayEnabled: Boolean = false,
    val gatewayPort: Int = 8765,
    val relayRepo: String = "",
    val relayToken: String = "",
    val updateAt: Long = 0L,
    val updateVersion: String = "",
    val voiceDims: String = "",                 // 12 维音色编辑，VoiceDimensions.encode
    val userPresetsVoice: String = "",          // 自建描述预设 · 声音 slot
    val userPresetsStyle: String = "",          // 自建描述预设 · 风格 slot
    val onlyChapters: String = "",              // 勾章制作：逗号分隔的章名，空 = 全部
    val lastNotifAsk: Long = 0L,
    val floatingBall: Boolean = false,      // 系统级悬浮球（需 SYSTEM_ALERT_WINDOW）
    val ballAlpha: Float = 0.92f,
    val ballSizeDp: Int = 52,
    val denseView: Boolean = false,         // 任务页紧凑视图
    val exportFormat: String = "wav",       // wav / m4a
    val sleepMinutes: Int = 0,              // 睡眠定时（0 = 关）
    val deletePartsAfterMerge: Boolean = false,  // 拼章后删中间小块（老听本 ProduceOptions）
    val clipReadEnabled: Boolean = false,        // 剪贴板朗读（老听本 ClipBall）
    val playNotifEnabled: Boolean = true,        // 播放通知 / 锁屏线控（老听本 PlayNotif）
    val relayHapticEnabled: Boolean = true,      // 中继三态震动（老听本 RelayHaptics）
    val gatewayToken: String = "",               // 网关 Bearer Token（空 = 不鉴权）
    val lastExportResult: String = "",           // 导出结果可回看（老听本 AudioOps）
    val previewText: String = PreviewText.DEFAULT, // 试听念的那句话，随右上角保存落盘
    val refText: String = "",                    // base 模式参考音频对应文本（ICL 模式 B）
    val profiles: String = "",                   // 0.7.7 三种音色模式各自一份完整档案，JSON
)

/** 唯一真值：首页卡、分面、任务行、播放器、通知全部读这一份派生结果。 */
data class NbDerive(
    val scope: String,
    val tasks: List<NbTask>,
    val countAll: Int,
    val countDoing: Int,
    val countDone: Int,
    val countFailed: Int,
    val active: NbTask?,
    val title: String,
    val subTitle: String,
    val displayText: String,
    val progress: Float,
    val doneSegs: Int,
    val totalSegs: Int,
    val segStates: List<TaskState>,
    val stopped: Boolean,
    val engineReady: Boolean,
    val activeBook: String,
    val books: List<BookEntry>,
)

fun derive(state: NbState, engineReady: Boolean): NbDerive {
    // 切书即切作用域：左上角选中的书决定这一页展示哪些任务。
    val scoped = state.tasks.filter { t ->
        t.scope == state.scope &&
            (state.scope != "电子书" || state.activeBook.isBlank() || t.bookTitle == state.activeBook)
    }
    val doing = scoped.firstOrNull { t -> t.segs.any { it.state == TaskState.SYNTHESIZING } }
    val active = doing ?: scoped.firstOrNull { t -> t.segs.any { it.state == TaskState.QUEUED } }
        ?: scoped.firstOrNull()
    val segs = active?.segs.orEmpty()
    val done = segs.count { it.state == TaskState.DONE }
    val total = segs.size
    val isBook = state.scope == "电子书"
    val title = when {
        active == null -> if (isBook) "还没有导入的书" else "还没有任务"
        isBook -> active.bookTitle ?: state.activeBook.ifBlank { "还没有选书" }
        else -> active.fullText.trim().replace('\n', ' ').take(28)
    }
    val subTitle = if (isBook && active != null)
        "${active.chapter ?: "正文"} ｜ $done / $total 段"
    else if (active != null) "$done / $total 块" else ""
    return NbDerive(
        scope = state.scope,
        tasks = scoped,
        countAll = scoped.size,
        countDoing = scoped.count { t -> t.segs.any { s -> s.state == TaskState.SYNTHESIZING } },
        countDone = scoped.count { t -> t.segs.isNotEmpty() && t.segs.all { s -> s.state == TaskState.DONE } },
        countFailed = scoped.count { t -> t.segs.any { s -> s.state == TaskState.FAILED } },
        active = active,
        title = title,
        subTitle = subTitle,
        displayText = active?.fullText.orEmpty(),
        progress = if (total == 0) 0f else done.toFloat() / total,
        doneSegs = done,
        totalSegs = total,
        segStates = segs.map { it.state },
        stopped = state.stopped,
        engineReady = engineReady,
        activeBook = state.activeBook,
        books = state.books,
    )
}


/**
 * v0.7.0 · 目录页唯一真值：老听本 ChapterHub 的四态（DONE/MAKING/SCOPED/PLAIN）
 * 在这里收成用户要的三态 —— 做好的 / 在做的 / 没做的，互斥，一处派生。
 * 老听本把 47 个 remember 和全部任务操作塞进目录页；声册目录页只读，
 * 所有会改变状态的操作都在首页（首页即任务页）与任务页里。
 */
enum class ChapterMark { DONE, MAKING, PLAIN }
data class ChapterUi(
    val task: NbTask,
    val name: String,
    val mark: ChapterMark,
    val done: Int,
    val total: Int,
    val hasFailure: Boolean,
)

fun deriveChapters(state: NbState, bookTitle: String): List<ChapterUi> {
    val picked = state.onlyChapters.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    return state.tasks.filter { it.scope == "电子书" && it.bookTitle == bookTitle }
        .mapIndexed { i, t ->
            val done = t.segs.count { it.state == TaskState.DONE }
            val doing = t.segs.count { it.state == TaskState.SYNTHESIZING }
            val queued = t.segs.count { it.state == TaskState.QUEUED }
            val bad = t.segs.count { it.state == TaskState.FAILED }
            // 做好的：全 DONE 或已有章成品；在做的：真在做，或做了一半还剩队列；
            // 勾选待做（老听本 SCOPED）归「没做的」，不另起第四态。
            val mark = when {
                t.mergedWav != null || (t.segs.isNotEmpty() && done == t.segs.size) -> ChapterMark.DONE
                doing > 0 || (done > 0 && (queued > 0 || bad > 0)) -> ChapterMark.MAKING
                else -> ChapterMark.PLAIN
            }
            ChapterUi(t, t.chapter ?: "第 ${i + 1} 章", mark, done, t.segs.size, bad > 0)
        }
}
