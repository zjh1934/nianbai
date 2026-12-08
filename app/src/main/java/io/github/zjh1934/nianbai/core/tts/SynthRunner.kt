package io.github.zjh1934.nianbai.core.tts

import android.content.Context
import io.github.zjh1934.nianbai.core.derive.*
import io.github.zjh1934.nianbai.core.request.RemoteClient
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

/** 后端可换：本地上游 qwentts.cpp / 远端 HTTP / 局域网 HTTP。业务链路完全共用。 */
interface TtsBackend {
    val name: String
    fun ready(): Boolean
    fun unavailableReason(): String
    suspend fun synth(text: String, p: SynthParams, out: File): Pair<Boolean, String?>
    fun cancel()
}

class LocalBackend(private val ctx: Context) : TtsBackend {
    override val name = "上游 qwentts.cpp · 本地 1.7B"
    override fun ready() = NativeTts.available && NativeTts.isLoaded()
    override fun unavailableReason(): String = when {
        !NativeTts.available -> "引擎 .so 未随包编译：${NativeTts.reason}"
        !NativeTts.isLoaded() -> ModelStore.status(ctx).missing.joinToString("、").ifBlank { "模型未加载" }
        else -> ""
    }
    override suspend fun synth(text: String, p: SynthParams, out: File) = withContext(Dispatchers.Default) {
        val st = ModelStore.status(ctx)
        if (!st.ready) return@withContext false to "缺权重：" + st.missing.joinToString("、")
        if (!NativeTts.isLoaded()) {
            if (!NativeTts.load(st.talker!!, st.codec!!)) return@withContext false to NativeTts.lastError()
        }
        val rc = NativeTts.synthesize(text, p, out)
        if (rc == 0) true to null else false to "qt_status=$rc · ${NativeTts.lastError()}"
    }
    override fun cancel() = NativeTts.cancel()
}

class RemoteBackend(private val ep: () -> Endpoint, override val name: String) : TtsBackend {
    override fun ready() = ep().url.isNotBlank()
    override fun unavailableReason() = "还没在「更多」里填服务地址"
    override suspend fun synth(text: String, p: SynthParams, out: File) = withContext(Dispatchers.IO) {
        val r = RemoteClient.synthesize(ep(), text, p, out); r.ok to r.error
    }
    override fun cancel() {}
}

/** 单协程串行消费 QUEUED 段；暂停用 state.stopped，取消只影响当前合成。 */
class SynthRunner(
    private val ctx: Context,
    private val repo: NbRepository,
) {
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val local = LocalBackend(ctx)
    private val remote = RemoteBackend({ repo.state.value.remote }, "远端请求 · HTTP")
    private val lan = RemoteBackend({ repo.state.value.lan }, "局域网请求 · HTTP")

    private fun backendFor(s: String): TtsBackend = when (s) {
        "远端请求" -> remote
        "局域网请求" -> lan
        else -> local
    }

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            while (isActive) {
                val state = repo.state.value
                val task = state.tasks.firstOrNull { t -> t.segs.any { it.state == TaskState.QUEUED } }
                if (task == null || state.stopped) { delay(400); continue }
                val seg = task.segs.first { it.state == TaskState.QUEUED }
                val backend = backendFor(task.scope)
                if (!backend.ready()) {
                    repo.failSeg(task.id, seg.index, backend.unavailableReason())
                    delay(1200); continue
                }
                repo.markDoing(task.id, seg.index)
                val out = File(File(ctx.filesDir, "audio").apply { mkdirs() }, "${task.id}_${seg.index}.wav")
                val (ok, err) = backend.synth(seg.text, task.params, out)
                if (ok) repo.finishSeg(task.id, seg.index, out.absolutePath)
                else repo.failSeg(task.id, seg.index, err ?: "未知错误")
            }
        }
    }
    fun cancelCurrent() { local.cancel(); remote.cancel(); lan.cancel() }
    fun stop() { job?.cancel(); job = null }
}
