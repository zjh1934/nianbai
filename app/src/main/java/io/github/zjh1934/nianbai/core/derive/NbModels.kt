package io.github.zjh1934.nianbai.core.derive

import io.github.zjh1934.nianbai.core.tts.SynthParams

enum class TaskState { QUEUED, SYNTHESIZING, DONE, FAILED, CANCELLED }

/** 一块 = 上游一次 qt_synthesize。长文本按句读切成 40~50 字一块，绝不一口气喂给模型。 */
data class Seg(
    val index: Int,
    val text: String,
    val state: TaskState = TaskState.QUEUED,
    val wav: String? = null,
    val error: String? = null,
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
)

data class BookEntry(val id: String, val title: String, val chapterCount: Int, val importedAt: Long)

data class Endpoint(val url: String = "", val token: String = "")

data class NbState(
    val tasks: List<NbTask> = emptyList(),
    val params: SynthParams = SynthParams(),
    val scope: String = "输入朗读",
    val stopped: Boolean = false,
    val books: List<BookEntry> = emptyList(),
    val activeBook: String = "",
    val remote: Endpoint = Endpoint(),
    val lan: Endpoint = Endpoint(),
)

/** 唯一真值：首页卡、分面、任务行、播放器、通知全部读这一份派生结果。 */
data class NbDerive(
    val scope: String,
    val tasks: List<NbTask>,
    val countAll: Int,
    val countDoing: Int,
    val countDone: Int,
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
)

fun derive(state: NbState, engineReady: Boolean): NbDerive {
    val scoped = state.tasks.filter { it.scope == state.scope }
    val doing = scoped.firstOrNull { t -> t.segs.any { it.state == TaskState.SYNTHESIZING } }
    val active = doing ?: scoped.firstOrNull { t -> t.segs.any { it.state == TaskState.QUEUED } }
        ?: scoped.firstOrNull()
    val segs = active?.segs.orEmpty()
    val done = segs.count { it.state == TaskState.DONE }
    val total = segs.size
    val isBook = state.scope == "电子书"
    val title = when {
        active == null -> if (isBook) "还没有导入的书" else "还没有任务"
        isBook -> active.bookTitle ?: active.title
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
    )
}
