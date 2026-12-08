package io.github.zjh1934.nianbai.core.tts

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import io.github.zjh1934.nianbai.core.audio.WavMerger
import io.github.zjh1934.nianbai.core.audio.AudioLibrary
import io.github.zjh1934.nianbai.core.derive.*
import io.github.zjh1934.nianbai.core.diag.EventLog
import io.github.zjh1934.nianbai.core.request.RemoteClient
import kotlinx.coroutines.*
import java.io.File

/** 后端可换：本地上游 qwentts.cpp / 远端 HTTP / 局域网 HTTP。业务链路完全共用。 */
interface TtsBackend {
    val name: String
    fun ready(): Boolean
    fun unavailableReason(): String
    suspend fun synth(text: String, p: SynthParams, out: File): Pair<Boolean, String?>
    fun cancel()
}

class LocalBackend(private val ctx: Context, private val mode: () -> String) : TtsBackend {
    override val name = "上游 qwentts.cpp · 本地 1.7B"
    override fun ready() = NativeTts.available && NativeTts.isLoaded()
    override fun unavailableReason(): String = when {
        !NativeTts.available -> "引擎 .so 未随包编译：${NativeTts.reason}"
        !NativeTts.isLoaded() -> ModelStore.status(ctx, mode()).missing.joinToString("、").ifBlank { "模型未加载" }
        else -> ""
    }
    override suspend fun synth(text: String, p: SynthParams, out: File) = withContext(Dispatchers.Default) {
        val st = ModelStore.status(ctx, mode())
        if (!st.ready) return@withContext false to "缺权重：" + st.missing.joinToString("、")
        if (!NativeTts.isLoaded()) {
            if (!NativeTts.load(st.talker!!, st.codec!!)) return@withContext false to NativeTts.lastError()
        }
        val t0 = System.currentTimeMillis()
        val rc = NativeTts.synthesize(text, p, out)
        val ms = System.currentTimeMillis() - t0
        EventLog.d(ctx, EventLog.Tag.ENGINE, "ENGINE_SYNTH",
            "rc=$rc ms=$ms chars=${text.length} bytes=${if (rc == 0) out.length() else 0L}")
        if (rc == 0) true to null else false to "qt_status=$rc · ${NativeTts.lastError()}"
    }
    override fun cancel() = NativeTts.cancel()
}

class RemoteBackend(private val ctx: Context, private val ep: () -> Endpoint, override val name: String) : TtsBackend {
    override fun ready() = ep().url.isNotBlank()
    override fun unavailableReason() = "还没在「更多」里填服务地址"
    override suspend fun synth(text: String, p: SynthParams, out: File) = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        val r = RemoteClient.synthesize(ep(), text, p, out)
        EventLog.d(ctx, EventLog.Tag.NET, "REMOTE_SYNTH",
            "ok=${r.ok} ms=${System.currentTimeMillis() - t0} chars=${text.length} bytes=${out.length()}")
        r.ok to r.error
    }
    override fun cancel() {}
}

/**
 * v0.3.0 · 单协程串行消费 QUEUED 段。
 * 对照老听本 Producer / BatteryGate / NonVerbal / WavMerger 的语义，按声册一份真值重写：
 *  · 冷启动恢复被杀在半路的块；只补缺失块、已 DONE 的不重做
 *  · 低电保护只拦本地电子书制作（<20%，不看是否在充电），其它来源不受影响
 *  · 站点噪声整行过滤 + 拟声表达追加 instruct + 音色模式/预设音色/附加语气
 *  · 失败按 gateRetries 自动重做，超出才留 FAILED 等手动重试
 *  · 一章所有块 DONE 立刻流式拼成章成品 WAV（校验 24kHz/单声道/16bit、段间静音）
 */
class SynthRunner(private val ctx: Context, private val repo: NbRepository) {
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val local = LocalBackend(ctx) { repo.state.value.voiceMode }
    private val remote = RemoteBackend(ctx, { repo.state.value.remote }, "远端请求 · HTTP")
    private val lan = RemoteBackend(ctx, { repo.state.value.lan }, "局域网请求 · HTTP")
    private val audioDir = File(ctx.filesDir, "audio").apply { mkdirs() }

    private fun backendFor(s: String): TtsBackend = when (s) {
        "远端请求" -> remote
        "局域网请求" -> lan
        else -> local
    }
    /** 严格按字面：电量 < 20% 才拦，读不到电池一律放行。 */
    private fun lowBatteryBlocked(): Boolean {
        if (!repo.state.value.lowBatteryGuard) return false
        return try {
            val i = ctx.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?: return false
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level < 0 || scale <= 0) false else (level * 100 / scale) < 20
        } catch (_: Throwable) { false }
    }
    private fun paramsFor(s: NbState, text: String): SynthParams {
        val builtin = DescPresets.find(s.presetId)?.long.orEmpty()
        val userVoice = DescPresetStore.decode(s.userPresetsVoice)
            .firstOrNull { it.id == s.presetId }?.long.orEmpty()
        val userStyle = DescPresetStore.decode(s.userPresetsStyle)
            .firstOrNull { it.id == s.presetId }?.long.orEmpty()
        val dims = VoiceDimensions.render(VoiceDimensions.parse(s.voiceDims))
        val base = listOf(builtin, userVoice, userStyle, dims, s.extraInstruct)
            .filter { it.isNotBlank() }.joinToString("。")
        val instruct = if (s.nonVerbal) NonVerbal.instruct(base, text) else base
        return s.params.copy(
            lang = s.params.lang.ifBlank { "Chinese" },
            speaker = if (s.voiceMode == "custom_voice") s.speaker else "",
            instruct = if (s.voiceMode == "base") "" else instruct,
        )
    }
    /** 章成品：所有块齐了才拼，失败留着小块，不假装完成。 */
    private fun mergeIfComplete(t: NbTask) {
        if (t.mergedWav != null || t.segs.isEmpty() || !t.segs.all { it.state == TaskState.DONE }) return
        val parts = t.segs.mapNotNull { it.wav }.map(::File).filter { it.isFile }
        if (parts.size != t.segs.size) return
        val out = File(audioDir, "${t.id}_chapter.wav")
        val t0 = System.currentTimeMillis()
        EventLog.i(ctx, EventLog.Tag.AUDIO, "MERGE_START",
            "segs=${parts.size} gapMs=${repo.state.value.gapMs} id=${EventLog.hash(t.id)}")
        if (WavMerger.merge(parts, out, repo.state.value.gapMs)) {
            repo.setMergedWav(t.id, out.absolutePath)
            // v0.7.0 · 老听本 ProduceOptions「拼好后删除中间小块」：默认保留，开了才删。
            // 删之前先确认章成品已在、体积正常，绝不先删后拼。
            var killed = 0
            if (repo.state.value.deletePartsAfterMerge && out.length() > 44) {
                parts.forEach { f -> try { if (f.delete()) killed++ } catch (_: Throwable) { } }
            }
            val idx = repo.state.value.tasks.indexOfFirst { it.id == t.id }.coerceAtLeast(0)
            AudioLibrary.register(ctx, t, out.absolutePath, idx)
            EventLog.i(ctx, EventLog.Tag.AUDIO, "MERGE_DONE",
                "segs=${parts.size} bytes=${out.length()} killedParts=$killed ms=${System.currentTimeMillis() - t0}")
        } else EventLog.e(ctx, EventLog.Tag.AUDIO, "MERGE_FAIL",
            "segs=${parts.size} ms=${System.currentTimeMillis() - t0} 小块全留着")
    }

    fun start() {
        if (job?.isActive == true) return
        EventLog.i(ctx, EventLog.Tag.ENGINE, "RUNNER_START", "backend=auto autoResume=${repo.state.value.autoResume}")
        EventLog.state("runner", "starting")
        if (repo.state.value.autoResume) repo.recoverInterrupted()
        job = scope.launch {
            while (isActive) {
                val s = repo.state.value
                val task = s.tasks.firstOrNull { t ->
                    t.segs.any { it.state == TaskState.QUEUED } && repo.chapterAllowed(t.chapter)
                }
                if (task == null || s.stopped) { delay(400); continue }
                val backend = backendFor(task.scope)
                EventLog.state("runner", "running")
                EventLog.state("scope", task.scope)
                EventLog.state("task", EventLog.hash(task.id))
                EventLog.state("backend", backend.name)
                val seg = task.segs.first { it.state == TaskState.QUEUED }
                // 只拦本地电子书制作；远端/网关/单段合成不受影响
                if (task.scope == "电子书" && task.origin != "gateway" && lowBatteryBlocked()) {
                    repo.failSeg(task.id, seg.index, "电量低于 20%，电子书制作先等等")
                    EventLog.w(ctx, EventLog.Tag.ENGINE, "BATTERY_GATE", "scope=${task.scope} pct<20")
                    delay(3000); continue
                }
                if (!backend.ready()) {
                    EventLog.e(ctx, EventLog.Tag.ENGINE, "BACKEND_UNAVAILABLE",
                        "backend=${backend.name} reason=${backend.unavailableReason()}")
                    repo.failSeg(task.id, seg.index, backend.unavailableReason())
                    delay(1200); continue
                }
                EventLog.state("seg", "${task.id.hashCode().toString(16).take(6)}:${seg.index}")
                repo.markDoing(task.id, seg.index)
                val segT0 = System.currentTimeMillis()
                EventLog.i(ctx, EventLog.Tag.ENGINE, "SEG_START",
                    "seg=${seg.index} chars=${seg.text.length} backend=${backend.name} mode=${s.voiceMode}")
                val text = if (s.siteNoise) SiteNoise.clean(seg.text) else seg.text
                val out = File(audioDir, "${task.id}_${seg.index}.wav")
                val (ok, err) = backend.synth(text, paramsFor(s, text), out)
                val segMs = System.currentTimeMillis() - segT0
                if (ok) {
                    EventLog.i(ctx, EventLog.Tag.ENGINE, "SEG_OK",
                        "seg=${seg.index} ms=$segMs bytes=${out.length()} backend=${backend.name}")
                    repo.finishSeg(task.id, seg.index, out.absolutePath)
                    mergeIfComplete(repo.state.value.tasks.firstOrNull { it.id == task.id } ?: task)
                } else {
                    EventLog.e(ctx, EventLog.Tag.ENGINE, "SEG_ERROR",
                        "seg=${seg.index} ms=$segMs reason=${EventLog.safe(err)} backend=${backend.name}")
                    repo.failSeg(task.id, seg.index, err ?: "未知错误")
                    if (repo.autoRetry(task.id, seg.index, s.gateRetries)) {
                        EventLog.log(ctx, "SEG_RETRY", "seg=${seg.index}")
                    }
                }
            }
        }
    }
    /**
     * v0.6.0 · 调音台「试听一句」：用当前全部参数立刻合成一句并回调 WAV 路径，
     * 不建任务、不进队列、不写 NbState；失败给出短码，队列该干嘛还干嘛。
     */
    fun preview(text: String, useScope: String = "输入朗读", done: (Boolean, String?) -> Unit) {
        scope.launch {
            val s = repo.state.value
            val backend = backendFor(useScope)
            val out = File(audioDir, "preview.wav")
            try { if (out.exists()) out.delete() } catch (_: Throwable) { }
            val t0 = System.currentTimeMillis()
            EventLog.i(ctx, EventLog.Tag.ENGINE, "PREVIEW_START",
                "chars=${text.length} backend=${backend.name} mode=${s.voiceMode}")
            if (!backend.ready()) {
                EventLog.e(ctx, EventLog.Tag.ENGINE, "PREVIEW_FAIL", "reason=backend_unavailable")
                withContext(Dispatchers.Main) { done(false, backend.unavailableReason()) }
                return@launch
            }
            val clean = if (s.siteNoise) SiteNoise.clean(text) else text
            val (ok, err) = backend.synth(clean, paramsFor(s, clean), out)
            EventLog.i(ctx, EventLog.Tag.ENGINE, if (ok) "PREVIEW_OK" else "PREVIEW_FAIL",
                "ms=${System.currentTimeMillis() - t0} bytes=${out.length()} reason=${EventLog.safe(err)}")
            withContext(Dispatchers.Main) { done(ok, if (ok) out.absolutePath else err) }
        }
    }

    fun cancelCurrent() {
        EventLog.i(ctx, EventLog.Tag.ENGINE, "CANCEL_CURRENT", "")
        EventLog.state("runner", "cancelling")
        local.cancel(); remote.cancel(); lan.cancel()
    }
    fun stop() {
        EventLog.i(ctx, EventLog.Tag.ENGINE, "RUNNER_STOP", "")
        EventLog.state("runner", "stopped")
        job?.cancel(); job = null
    }
}
