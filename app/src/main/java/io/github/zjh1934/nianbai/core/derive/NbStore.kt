package io.github.zjh1934.nianbai.core.derive

import android.content.Context
import io.github.zjh1934.nianbai.core.tts.SiteNoise
import io.github.zjh1934.nianbai.core.book.TextSplitter
import io.github.zjh1934.nianbai.core.tts.SynthParams
import io.github.zjh1934.nianbai.core.tts.PreviewText
import io.github.zjh1934.nianbai.core.diag.EventLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** 单一真值持有者。所有写操作走 update()，原子落盘 JSON；UI 只读 state。 */
class NbRepository(private val ctx: Context) {
    private val file = File(ctx.filesDir, "nianbai_state.json")
    private val _state = MutableStateFlow(load())
    val state: StateFlow<NbState> = _state

    private fun update(f: (NbState) -> NbState) {
        _state.value = f(_state.value)
        persist(_state.value)
    }
    /** 设置变更统一埋点：只记字段名，不记值（音色描述/地址/Token 一个字不落）。 */
    fun noteSetting(name: String) = EventLog.i(ctx, EventLog.Tag.SET, "SETTING_CHANGED", "field=$name")

    /**
     * v0.3.0 · 长文本中断后「再粘贴一次只补缺失块，不整段重做」：
     * 同来源、同正文、同书章的任务已存在时，只把 FAILED 块重置成 QUEUED，
     * 已 DONE 的块一个不动；没有失败块就直接跳过，不堆重复任务。
     * 站点噪声整行过滤只作用于合成输入，不回写原文。
     */
    fun addTask(text: String, scope: String, bookTitle: String? = null,
                chapter: String? = null, origin: String = "paste"): String {
        val raw = text.trim()
        val clean = if (_state.value.siteNoise) SiteNoise.clean(raw) else raw
        if (clean.isEmpty()) return "没有可合成的文字"
        val existing = _state.value.tasks.firstOrNull {
            it.scope == scope && it.fullText == clean && it.bookTitle == bookTitle && it.chapter == chapter
        }
        if (existing != null) {
            val failed = existing.segs.count { it.state == TaskState.FAILED }
            if (failed == 0) {
                EventLog.i(ctx, EventLog.Tag.TASK, "TASK_DEDUP", "chars=${clean.length} id=${EventLog.hash(existing.id)}")
                return "这段已经在任务里了"
            }
            EventLog.i(ctx, EventLog.Tag.TASK, "TASK_PATCH_ONLY", "failed=$failed id=${EventLog.hash(existing.id)}")
            update { s -> s.copy(tasks = s.tasks.map { t -> if (t.id != existing.id) t else
                t.copy(mergedWav = null, segs = t.segs.map { g -> if (g.state == TaskState.FAILED)
                    g.copy(state = TaskState.QUEUED, error = null, wav = null, attempts = 0) else g }) }) }
            return "只补 $failed 个失败块，已做好的不动"
        }
        val segs = TextSplitter.split(clean).mapIndexed { i, s -> Seg(i, s) }
        if (segs.isEmpty()) return "没有可合成的文字"
        val t = NbTask(
            id = UUID.randomUUID().toString(), scope = scope,
            title = bookTitle ?: clean.take(18), fullText = clean, segs = segs,
            createdAt = System.currentTimeMillis(), params = _state.value.params,
            bookTitle = bookTitle, chapter = chapter, origin = origin,
        )
        update { it.copy(tasks = it.tasks + t) }
        EventLog.i(ctx, EventLog.Tag.TASK, "TASK_ADD",
            "scope=$scope segs=${segs.size} chars=${clean.length} id=${EventLog.hash(t.id)}")
        return "已按句读切成 ${segs.size} 块，队列开始合成"
    }

    /** 冷启动把上次被杀在半路的 SYNTHESIZING 块退回 QUEUED，半成品 WAV 不留。 */
    fun recoverInterrupted() {
        val n = _state.value.tasks.sumOf { t -> t.segs.count { it.state == TaskState.SYNTHESIZING } }
        if (n == 0) return
        EventLog.w(ctx, EventLog.Tag.TASK, "TASK_RECOVER", "interrupted=$n resume=coldstart")
        update { s -> s.copy(tasks = s.tasks.map { t -> t.copy(mergedWav = null,
            segs = t.segs.map { g -> if (g.state == TaskState.SYNTHESIZING)
                g.copy(state = TaskState.QUEUED, wav = null, error = null) else g }) }) }
    }

    fun markDoing(taskId: String, seg: Int) = update { s ->
        s.copy(tasks = s.tasks.map { t -> if (t.id != taskId) t else
            t.copy(segs = t.segs.map { g -> if (g.index == seg) g.copy(state = TaskState.SYNTHESIZING) else g }) })
    }
    fun finishSeg(taskId: String, seg: Int, wav: String) {
        update { s -> s.copy(tasks = s.tasks.map { t -> if (t.id != taskId) t else
            t.copy(segs = t.segs.map { g -> if (g.index == seg) g.copy(state = TaskState.DONE, wav = wav, error = null) else g }) }) }
        val bytes = try { java.io.File(wav).length() } catch (_: Throwable) { 0L }
        EventLog.d(ctx, EventLog.Tag.TASK, "SEG_DONE", "seg=$seg bytes=$bytes id=${EventLog.hash(taskId)}")
    }
    fun failSeg(taskId: String, seg: Int, err: String) {
        update { s -> s.copy(tasks = s.tasks.map { t -> if (t.id != taskId) t else
            t.copy(segs = t.segs.map { g -> if (g.index == seg)
                g.copy(state = TaskState.FAILED, error = err, attempts = g.attempts + 1) else g }) }) }
        EventLog.e(ctx, EventLog.Tag.TASK, "SEG_FAIL", "seg=$seg reason=${EventLog.safe(err)} id=${EventLog.hash(taskId)}")
    }
    /** 失败自动重做：attempts 还没到 gateRetries 就退回 QUEUED，由 runner 再吃一次。 */
    fun autoRetry(taskId: String, seg: Int, limit: Int): Boolean {
        val g = _state.value.tasks.firstOrNull { it.id == taskId }?.segs?.firstOrNull { it.index == seg }
            ?: return false
        if (g.state != TaskState.FAILED || g.attempts > limit) return false
        update { s -> s.copy(tasks = s.tasks.map { t -> if (t.id != taskId) t else
            t.copy(segs = t.segs.map { x -> if (x.index == seg)
                x.copy(state = TaskState.QUEUED, error = null, wav = null) else x }) }) }
        EventLog.w(ctx, EventLog.Tag.TASK, "SEG_RETRY", "seg=$seg attempt=${g.attempts}/$limit id=${EventLog.hash(taskId)}")
        return true
    }
    fun retryFailed(taskId: String) {
        val n = _state.value.tasks.firstOrNull { it.id == taskId }?.segs?.count { it.state == TaskState.FAILED } ?: 0
        EventLog.i(ctx, EventLog.Tag.TASK, "TASK_RETRY", "failed=$n id=${EventLog.hash(taskId)}")
        update { s ->
        s.copy(tasks = s.tasks.map { t -> if (t.id != taskId) t else
            t.copy(mergedWav = null, segs = t.segs.map { g -> if (g.state == TaskState.FAILED)
                g.copy(state = TaskState.QUEUED, error = null, wav = null, attempts = 0) else g }) })
        }
    }
    fun setMergedWav(taskId: String, path: String) {
        EventLog.i(ctx, EventLog.Tag.AUDIO, "CHAPTER_MERGED",
            "bytes=${try { java.io.File(path).length() } catch (_: Throwable) { 0L }} id=${EventLog.hash(taskId)}")
        update { s ->
        s.copy(tasks = s.tasks.map { t -> if (t.id == taskId) t.copy(mergedWav = path) else t })
        }
    }
    fun removeTask(id: String) {
        EventLog.i(ctx, EventLog.Tag.TASK, "TASK_REMOVE", "id=${EventLog.hash(id)}")
        update { it.copy(tasks = it.tasks.filter { t -> t.id != id }) }
    }
    /** v0.6.0 · 多选批量：一次 update 落盘，不逐条刷。 */
    fun removeTasks(ids: Set<String>) {
        if (ids.isEmpty()) return
        EventLog.i(ctx, EventLog.Tag.TASK, "TASK_BATCH_REMOVE", "count=${ids.size}")
        update { it.copy(tasks = it.tasks.filterNot { t -> t.id in ids }) }
    }
    fun retryTasks(ids: Set<String>) {
        if (ids.isEmpty()) return
        EventLog.i(ctx, EventLog.Tag.TASK, "TASK_BATCH_RETRY", "count=${ids.size}")
        update { st -> st.copy(tasks = st.tasks.map { t -> if (t.id !in ids) t else
            t.copy(mergedWav = null, segs = t.segs.map { g -> if (g.state == TaskState.FAILED)
                g.copy(state = TaskState.QUEUED, error = null, wav = null, attempts = 0) else g }) }) }
    }
    /** 备份恢复：整份替换真值并立刻落盘；不覆盖当前正在合成的 WAV 路径以外的东西。 */
    fun importState(next: NbState) {
        EventLog.w(ctx, EventLog.Tag.APP, "STATE_IMPORT",
            "tasks=${next.tasks.size} books=${next.books.size}")
        _state.value = next
        persist(next)
    }
    fun setParams(p: SynthParams) { noteSetting("params"); update { it.copy(params = p) } }
    fun setStopped(b: Boolean) = update {
        EventLog.i(ctx, EventLog.Tag.TASK, "STOP_TOGGLE", "stopped=$b")
        it.copy(stopped = b)
    }
    fun setScope(s: String) = update {
        EventLog.i(ctx, EventLog.Tag.UI, "SCOPE_SWITCH", "scope=$s")
        it.copy(scope = s)
    }
    fun setRemote(e: Endpoint) { noteSetting("remote"); update { it.copy(remote = e) } }
    fun setLan(e: Endpoint) { noteSetting("lan"); update { it.copy(lan = e) } }
    fun addBook(b: BookEntry) = update {
        EventLog.i(ctx, EventLog.Tag.BOOK, "BOOK_ADD", "chapters=${b.chapterCount} titleLen=${b.title.length}")
        it.copy(books = it.books + b, activeBook = b.title, onlyChapters = "")
    }
    fun setActiveBook(title: String) = update {
        EventLog.i(ctx, EventLog.Tag.BOOK, "BOOK_SWITCH", "title=${EventLog.hash(title)}")
        it.copy(activeBook = title)
    }
    fun removeBook(id: String) {
        val b = _state.value.books.firstOrNull { it.id == id } ?: return
        update { s -> s.copy(books = s.books.filter { it.id != id },
            tasks = s.tasks.filterNot { it.bookTitle == b.title },
            activeBook = if (s.activeBook == b.title) "" else s.activeBook) }
    }
    fun setVoiceMode(v: String) { noteSetting("voiceMode"); update { it.copy(voiceMode = v) } }
    fun setRefText(v: String) { noteSetting("refText"); update { it.copy(refText = v) } }

    /**
     * 0.7.7 · 切模式＝切整套档案：旧模式的当前设置先存回去，再载入目标模式那一套展开。
     * 三种模式的语言 / 9 项采样 / 预设库 / 试听文字 / 通用开关互不覆盖。
     */
    fun switchProfile(to: String) {
        if (to !in VoiceProfiles.MODES) return
        noteSetting("voiceMode")
        update { s ->
            val map = VoiceProfiles.decode(s.profiles, s).toMutableMap()
            map[s.voiceMode] = VoiceProfiles.snapshot(s)
            val next = VoiceProfiles.applied(s, map.getValue(to))
            next.copy(profiles = VoiceProfiles.encode(map))
        }
        EventLog.i(ctx, EventLog.Tag.SET, "PROFILE_SWITCH", "to=$to")
    }

    /** 保存某一份档案；若就是当前模式，同时展开到全局字段供引擎链路读。 */
    fun saveProfile(p: VoiceProfile) {
        noteSetting("profile")
        update { s ->
            val map = VoiceProfiles.decode(s.profiles, s).toMutableMap()
            map[p.mode] = p
            val next = if (p.mode == s.voiceMode) VoiceProfiles.applied(s, p) else s
            next.copy(profiles = VoiceProfiles.encode(map))
        }
    }
    fun setSpeaker(v: String) { noteSetting("speaker"); update { it.copy(speaker = v) } }
    fun setPreset(v: String) { noteSetting("presetId"); update { it.copy(presetId = v) } }
    fun setVoiceRef(v: String) { noteSetting("voiceRef"); update { it.copy(voiceRef = v) } }
    fun setNonVerbal(v: Boolean) { noteSetting("nonVerbal"); update { it.copy(nonVerbal = v) } }
    fun setSiteNoise(v: Boolean) { noteSetting("siteNoise"); update { it.copy(siteNoise = v) } }
    fun setGapMs(v: Int) { noteSetting("gapMs"); update { it.copy(gapMs = v) } }
    fun setGateRetries(v: Int) { noteSetting("gateRetries"); update { it.copy(gateRetries = v) } }
    fun setExtraInstruct(v: String) { noteSetting("extraInstruct"); update { it.copy(extraInstruct = v) } }
    fun setPreviewText(v: String) { noteSetting("previewText"); update { it.copy(previewText = v) } }
    fun setPlayMode(v: Int) { noteSetting("playMode"); update { it.copy(playMode = v) } }
    fun setSpeed(v: Float) { noteSetting("speed"); update { it.copy(speed = v) } }
    fun setLowBatteryGuard(v: Boolean) { noteSetting("lowBatteryGuard"); update { it.copy(lowBatteryGuard = v) } }
    fun setAutoResume(v: Boolean) { noteSetting("autoResume"); update { it.copy(autoResume = v) } }
    fun setTheme(v: Int) { noteSetting("theme"); update { it.copy(theme = v) } }
    fun setFontScale(v: Float) { noteSetting("fontScale"); update { it.copy(fontScale = v) } }
    fun setGatewayEnabled(v: Boolean) { noteSetting("gatewayEnabled"); update { it.copy(gatewayEnabled = v) } }
    fun setGatewayPort(v: Int) { noteSetting("gatewayPort"); update { it.copy(gatewayPort = v) } }
    fun setRelay(repo: String, token: String) { noteSetting("relayRepo"); update { it.copy(relayRepo = repo, relayToken = token) } }
    fun setUpdate(version: String, at: Long) { noteSetting("updateVersion"); update { it.copy(updateVersion = version, updateAt = at) } }
    fun setVoiceDims(v: String) { noteSetting("voiceDims"); update { it.copy(voiceDims = v) } }
    fun setUserPresetsVoice(v: String) { noteSetting("userPresetsVoice"); update { it.copy(userPresetsVoice = v) } }
    fun setUserPresetsStyle(v: String) { noteSetting("userPresetsStyle"); update { it.copy(userPresetsStyle = v) } }
    fun setOnlyChapters(v: String) = update {
        EventLog.i(ctx, EventLog.Tag.BOOK, "CHAPTER_PICK", "count=${if (v.isBlank()) 0 else v.split(',').size}")
        it.copy(onlyChapters = v)
    }
    fun setLastNotifAsk(v: Long) { noteSetting("lastNotifAsk"); update { it.copy(lastNotifAsk = v) } }
    fun setFloatingBall(v: Boolean) { noteSetting("floatingBall"); update { it.copy(floatingBall = v) } }
    fun setBallAlpha(v: Float) { noteSetting("ballAlpha"); update { it.copy(ballAlpha = v) } }
    fun setBallSize(v: Int) { noteSetting("ballSizeDp"); update { it.copy(ballSizeDp = v) } }
    fun setDenseView(v: Boolean) { noteSetting("denseView"); update { it.copy(denseView = v) } }
    fun setExportFormat(v: String) { noteSetting("exportFormat"); update { it.copy(exportFormat = v) } }
    fun setSleepMinutes(v: Int) { noteSetting("sleepMinutes"); update { it.copy(sleepMinutes = v) } }
    fun setDeletePartsAfterMerge(v: Boolean) { noteSetting("deletePartsAfterMerge"); update { it.copy(deletePartsAfterMerge = v) } }
    fun setClipRead(v: Boolean) { noteSetting("clipReadEnabled"); update { it.copy(clipReadEnabled = v) } }
    fun setPlayNotif(v: Boolean) { noteSetting("playNotifEnabled"); update { it.copy(playNotifEnabled = v) } }
    fun setRelayHaptic(v: Boolean) { noteSetting("relayHapticEnabled"); update { it.copy(relayHapticEnabled = v) } }
    fun setGatewayToken(v: String) { noteSetting("gatewayToken"); update { it.copy(gatewayToken = v) } }
    fun setLastExportResult(v: String) { noteSetting("lastExportResult"); update { it.copy(lastExportResult = v) } }
    /** 首页选章：把「做哪几章」从目录页挪回任务页，只写 onlyChapters，不碰任务本身。 */
    fun setPickedChapters(names: Set<String>) {
        EventLog.i(ctx, EventLog.Tag.BOOK, "CHAPTER_PICK_HOME", "count=${names.size}")
        setOnlyChapters(names.joinToString(","))
    }
    /** 按章名集合过滤队列：空集合 = 全部放行。只影响「接下来做谁」，不删任何数据。 */
    fun chapterAllowed(chapter: String?): Boolean {
        val only = _state.value.onlyChapters
        if (only.isBlank()) return true
        return only.split(',').map { it.trim() }.contains(chapter ?: "")
    }

    private fun persist(s: NbState) {
        try {
            val tasks = JSONArray()
            s.tasks.forEach { t ->
                val segs = JSONArray()
                t.segs.forEach { g -> segs.put(JSONObject().apply {
                    put("index", g.index); put("text", g.text); put("state", g.state.name)
                    put("wav", g.wav ?: ""); put("error", g.error ?: ""); put("attempts", g.attempts)
                }) }
                tasks.put(JSONObject().apply {
                    put("id", t.id); put("scope", t.scope); put("title", t.title)
                    put("fullText", t.fullText); put("segs", segs); put("createdAt", t.createdAt)
                    put("params", t.params.toJson()); put("bookTitle", t.bookTitle ?: "")
                    put("chapter", t.chapter ?: ""); put("origin", t.origin)
                    put("mergedWav", t.mergedWav ?: "")
                })
            }
            val books = JSONArray()
            s.books.forEach { b -> books.put(JSONObject().apply {
                put("id", b.id); put("title", b.title); put("chapterCount", b.chapterCount); put("importedAt", b.importedAt)
            }) }
            val root = JSONObject().apply {
                put("v", 2); put("tasks", tasks); put("params", s.params.toJson())
                put("scope", s.scope); put("stopped", s.stopped); put("books", books)
                put("activeBook", s.activeBook)
                put("remote", JSONObject().put("url", s.remote.url).put("token", s.remote.token))
                put("lan", JSONObject().put("url", s.lan.url).put("token", s.lan.token))
                put("voiceMode", s.voiceMode); put("speaker", s.speaker); put("presetId", s.presetId)
                put("voiceRef", s.voiceRef); put("nonVerbal", s.nonVerbal); put("siteNoise", s.siteNoise)
                put("gapMs", s.gapMs); put("gateRetries", s.gateRetries); put("extraInstruct", s.extraInstruct)
                put("previewText", s.previewText)
                put("refText", s.refText); put("profiles", s.profiles)
                put("playMode", s.playMode); put("speed", s.speed.toDouble())
                put("lowBatteryGuard", s.lowBatteryGuard); put("autoResume", s.autoResume)
                put("theme", s.theme); put("fontScale", s.fontScale.toDouble())
                put("gatewayEnabled", s.gatewayEnabled); put("gatewayPort", s.gatewayPort)
                put("relayRepo", s.relayRepo); put("relayToken", s.relayToken)
                put("updateAt", s.updateAt); put("updateVersion", s.updateVersion)
                put("voiceDims", s.voiceDims); put("userPresetsVoice", s.userPresetsVoice)
                put("userPresetsStyle", s.userPresetsStyle); put("onlyChapters", s.onlyChapters)
                put("lastNotifAsk", s.lastNotifAsk)
                put("floatingBall", s.floatingBall); put("ballAlpha", s.ballAlpha.toDouble())
                put("ballSizeDp", s.ballSizeDp); put("denseView", s.denseView)
                put("exportFormat", s.exportFormat); put("sleepMinutes", s.sleepMinutes)
                put("deletePartsAfterMerge", s.deletePartsAfterMerge)
                put("clipReadEnabled", s.clipReadEnabled); put("playNotifEnabled", s.playNotifEnabled)
                put("relayHapticEnabled", s.relayHapticEnabled); put("gatewayToken", s.gatewayToken)
                put("lastExportResult", s.lastExportResult)
            }
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(root.toString()); tmp.renameTo(file)
        } catch (_: Throwable) { }
    }

    private fun load(): NbState {
        if (!file.isFile) return NbState()
        return try {
            val r = JSONObject(file.readText())
            val tasks = mutableListOf<NbTask>()
            val ta = r.optJSONArray("tasks") ?: JSONArray()
            for (i in 0 until ta.length()) {
                val o = ta.getJSONObject(i); val segs = mutableListOf<Seg>()
                val sa = o.optJSONArray("segs") ?: JSONArray()
                for (j in 0 until sa.length()) {
                    val g = sa.getJSONObject(j)
                    segs.add(Seg(g.optInt("index"), g.optString("text"),
                        try { TaskState.valueOf(g.optString("state", "QUEUED")) } catch (_: Throwable) { TaskState.QUEUED },
                        g.optString("wav", "").ifBlank { null }, g.optString("error", "").ifBlank { null },
                        g.optInt("attempts", 0)))
                }
                tasks.add(NbTask(o.optString("id"), o.optString("scope"), o.optString("title"),
                    o.optString("fullText"), segs, o.optLong("createdAt"),
                    SynthParams.fromJson(o.optJSONObject("params") ?: JSONObject()),
                    o.optString("bookTitle", "").ifBlank { null }, o.optString("chapter", "").ifBlank { null },
                    o.optString("origin", "paste"), o.optString("mergedWav", "").ifBlank { null }))
            }
            val books = mutableListOf<BookEntry>()
            val ba = r.optJSONArray("books") ?: JSONArray()
            for (i in 0 until ba.length()) {
                val b = ba.getJSONObject(i)
                books.add(BookEntry(b.optString("id"), b.optString("title"), b.optInt("chapterCount"), b.optLong("importedAt")))
            }
            fun ep(k: String) = Endpoint(r.optJSONObject(k)?.optString("url") ?: "", r.optJSONObject(k)?.optString("token") ?: "")
            NbState(
                tasks = tasks, params = SynthParams.fromJson(r.optJSONObject("params") ?: JSONObject()),
                scope = r.optString("scope", "输入朗读").ifBlank { "输入朗读" },
                stopped = r.optBoolean("stopped", false), books = books,
                activeBook = r.optString("activeBook", ""), remote = ep("remote"), lan = ep("lan"),
                voiceMode = r.optString("voiceMode", "voice_design").ifBlank { "voice_design" },
                speaker = r.optString("speaker", ""), presetId = r.optString("presetId", ""),
                voiceRef = r.optString("voiceRef", ""),
                nonVerbal = r.optBoolean("nonVerbal", true), siteNoise = r.optBoolean("siteNoise", true),
                gapMs = r.optInt("gapMs", 300), gateRetries = r.optInt("gateRetries", 1),
                extraInstruct = r.optString("extraInstruct", ""),
                previewText = r.optString("previewText", PreviewText.DEFAULT),
                refText = r.optString("refText", ""),
                profiles = r.optString("profiles", ""),
                playMode = r.optInt("playMode", 0), speed = r.optDouble("speed", 1.0).toFloat(),
                lowBatteryGuard = r.optBoolean("lowBatteryGuard", true), autoResume = r.optBoolean("autoResume", true),
                theme = r.optInt("theme", 0), fontScale = r.optDouble("fontScale", 1.0).toFloat(),
                gatewayEnabled = r.optBoolean("gatewayEnabled", false), gatewayPort = r.optInt("gatewayPort", 8765),
                relayRepo = r.optString("relayRepo", ""), relayToken = r.optString("relayToken", ""),
                updateAt = r.optLong("updateAt", 0L), updateVersion = r.optString("updateVersion", ""),
                voiceDims = r.optString("voiceDims", ""),
                userPresetsVoice = r.optString("userPresetsVoice", ""),
                userPresetsStyle = r.optString("userPresetsStyle", ""),
                onlyChapters = r.optString("onlyChapters", ""),
                lastNotifAsk = r.optLong("lastNotifAsk", 0L),
                floatingBall = r.optBoolean("floatingBall", false),
                ballAlpha = r.optDouble("ballAlpha", 0.92).toFloat(),
                ballSizeDp = r.optInt("ballSizeDp", 52),
                denseView = r.optBoolean("denseView", false),
                exportFormat = r.optString("exportFormat", "wav").ifBlank { "wav" },
                sleepMinutes = r.optInt("sleepMinutes", 0),
                deletePartsAfterMerge = r.optBoolean("deletePartsAfterMerge", false),
                clipReadEnabled = r.optBoolean("clipReadEnabled", false),
                playNotifEnabled = r.optBoolean("playNotifEnabled", true),
                relayHapticEnabled = r.optBoolean("relayHapticEnabled", true),
                gatewayToken = r.optString("gatewayToken", ""),
                lastExportResult = r.optString("lastExportResult", ""),
            )
        } catch (_: Throwable) { NbState() }
    }
}
