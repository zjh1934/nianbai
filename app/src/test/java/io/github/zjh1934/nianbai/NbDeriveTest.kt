package io.github.zjh1934.nianbai

import io.github.zjh1934.nianbai.core.derive.ChapterMark
import io.github.zjh1934.nianbai.core.derive.NbState
import io.github.zjh1934.nianbai.core.derive.NbTask
import io.github.zjh1934.nianbai.core.derive.Seg
import io.github.zjh1934.nianbai.core.derive.TaskState
import io.github.zjh1934.nianbai.core.derive.derive
import io.github.zjh1934.nianbai.core.derive.deriveChapters
import io.github.zjh1934.nianbai.core.tts.SynthParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 唯一真值层的回归单测：对着老听本那几类「几处各算一份、数字对不上」的病根。
 * 纯 JVM，不依赖 Android Context；derive / deriveChapters 都是纯函数。
 */
class NbDeriveTest {

    private fun task(
        id: String,
        states: List<TaskState>,
        scope: String = "输入朗读",
        book: String? = null,
        chapter: String? = null,
        merged: String? = null,
    ) = NbTask(
        id = id, scope = scope, title = id, fullText = "正文$id",
        segs = states.mapIndexed { i, s -> Seg(i, "第${i}块", s) },
        createdAt = 1000L + id.hashCode(), params = SynthParams(),
        bookTitle = book, chapter = chapter, mergedWav = merged,
    )

    private fun st(vararg t: NbTask) = NbState(tasks = t.toList())

    @Test fun emptyStateHasNoFakeNumbers() {
        val d = derive(NbState(), true)
        assertEquals(0, d.countAll)
        assertEquals(0, d.doneSegs)
        assertEquals(0, d.totalSegs)
        assertEquals(0f, d.progress)
        assertEquals("还没有任务", d.title)
        assertTrue(d.tasks.isEmpty())
    }

    /** 老听本 59/76 与 0/56 打架：预览卡的分子分母、进度、状态格必须同一份 active。 */
    @Test fun previewNumbersAllComeFromTheSameActiveTask() {
        val d = derive(st(task("a", listOf(TaskState.DONE, TaskState.DONE, TaskState.QUEUED))), true)
        assertEquals(3, d.totalSegs)
        assertEquals(2, d.doneSegs)
        assertEquals(3, d.segStates.size)
        assertEquals(d.doneSegs.toFloat() / d.totalSegs, d.progress)
        assertEquals(d.active!!.fullText, d.displayText)
        assertEquals("2 / 3 块", d.subTitle)
        assertEquals(3, d.segStates.count { it == TaskState.DONE || it == TaskState.QUEUED })
    }

    /** 段齐≠章完成：一章没全 DONE 就不算完成；全 DONE 或已有成品才算。 */
    @Test fun partialSegmentsNeverCountAsDoneTask() {
        val partial = derive(st(task("a", listOf(TaskState.DONE, TaskState.QUEUED))), true)
        assertEquals(0, partial.countDone)
        assertEquals(1, partial.countAll)
        val full = derive(st(task("a", listOf(TaskState.DONE, TaskState.DONE))), true)
        assertEquals(1, full.countDone)
        assertEquals(1f, full.progress)
    }

    /** 271/268 对不上：四个计数都从同一个 scoped 列表派生，不许互相越界。 */
    @Test fun facetCountsStayWithinTheSameScopedSet() {
        val d = derive(st(
            task("a", listOf(TaskState.DONE)),
            task("b", listOf(TaskState.SYNTHESIZING, TaskState.QUEUED)),
            task("c", listOf(TaskState.FAILED)),
        ), true)
        assertEquals(3, d.countAll)
        assertEquals(1, d.countDone)
        assertEquals(1, d.countDoing)
        assertEquals(1, d.countFailed)
        assertTrue(d.countDone <= d.countAll && d.countDoing <= d.countAll && d.countFailed <= d.countAll)
        assertEquals(d.countAll, d.tasks.size)
    }

    /** 跳章 / 切书：左上角作用域与选中的书一起过滤，别把别的书混进这一页。 */
    @Test fun scopeAndActiveBookFilterTogether() {
        val state = NbState(
            scope = "电子书", activeBook = "甲",
            tasks = listOf(
                task("a", listOf(TaskState.DONE), "电子书", "甲", "第一章"),
                task("b", listOf(TaskState.QUEUED), "电子书", "乙", "第一章"),
                task("c", listOf(TaskState.QUEUED), "输入朗读"),
            ),
        )
        val d = derive(state, true)
        assertEquals(1, d.countAll)
        assertEquals("a", d.active!!.id)
        assertEquals("甲", d.title)
        assertEquals(1, deriveChapters(state, "甲").size)
        assertEquals(1, deriveChapters(state, "乙").size)
    }

    /** 目录三态互斥：做好的 / 在做的 / 没做的，勾章待做不另起第四态。 */
    @Test fun chapterMarksAreMutuallyExclusive() {
        val state = NbState(
            scope = "电子书",
            tasks = listOf(
                task("done", listOf(TaskState.DONE, TaskState.DONE), "电子书", "甲", "第一章"),
                task("doing", listOf(TaskState.DONE, TaskState.QUEUED), "电子书", "甲", "第二章"),
                task("plain", listOf(TaskState.QUEUED, TaskState.QUEUED), "电子书", "甲", "第三章"),
            ),
        )
        val marks = deriveChapters(state, "甲").associate { it.task.id to it.mark }
        assertEquals(ChapterMark.DONE, marks["done"])
        assertEquals(ChapterMark.MAKING, marks["doing"])
        assertEquals(ChapterMark.PLAIN, marks["plain"])
        assertEquals(3, marks.size)
    }

    /** 已有章成品就当完成，即便小块被删（拼章后删中间小块）。 */
    @Test fun mergedWavMarksChapterDoneEvenWithoutSegs() {
        val state = st(task("m", listOf(TaskState.DONE), "电子书", "甲", "第一章", merged = "/tmp/m.wav"))
        assertEquals(ChapterMark.DONE, deriveChapters(state.copy(scope = "电子书"), "甲").single().mark)
    }
}
