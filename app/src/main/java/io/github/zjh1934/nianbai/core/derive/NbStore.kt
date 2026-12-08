package io.github.zjh1934.nianbai.core.derive

import android.content.Context
import io.github.zjh1934.nianbai.core.book.BookEntry
import io.github.zjh1934.nianbai.core.book.TextSplitter
import io.github.zjh1934.nianbai.core.tts.SynthParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** 单一真值持有者。所有写操作走 update()，落盘 JSON；UI 只读 state。 */
class NbRepository(private val ctx: Context) {
    private val file = File(ctx.filesDir, "nianbai_state.json")
    private val _state = MutableStateFlow(load())
    val state: StateFlow<NbState> = _state

    private fun update(f: (NbState) -> NbState) {
        _state.value = f(_state.value)
        persist(_state.value)
    }

    fun addTask(text: String, scope: String, bookTitle: String? = null, chapter: String? = null, origin: String = "paste") {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val segs = TextSplitter.split(clean).mapIndexed { i, s -> Seg(i, s) }
        if (segs.isEmpty()) return
        val t = NbTask(
            id = UUID.randomUUID().toString(), scope = scope,
            title = bookTitle ?: clean.take(18), fullText = clean, segs = segs,
            createdAt = System.currentTimeMillis(), params = _state.value.params,
            bookTitle = bookTitle, chapter = chapter, origin = origin,
        )
        update { it.copy(tasks = it.tasks + t) }
    }

    fun markDoing(taskId: String, seg: Int) = update { s ->
        s.copy(tasks = s.tasks.map { t -> if (t.id != taskId) t else
            t.copy(segs = t.segs.map { g -> if (g.index == seg) g.copy(state = TaskState.SYNTHESIZING) else g }) })
    }
    fun finishSeg(taskId: String, seg: Int, wav: String) = update { s ->
        s.copy(tasks = s.tasks.map { t -> if (t.id != taskId) t else
            t.copy(segs = t.segs.map { g -> if (g.index == seg) g.copy(state = TaskState.DONE, wav = wav) else g }) })
    }
    fun failSeg(taskId: String, seg: Int, err: String) = update { s ->
        s.copy(tasks = s.tasks.map { t -> if (t.id != taskId) t else
            t.copy(segs = t.segs.map { g -> if (g.index == seg) g.copy(state = TaskState.FAILED, error = err) else g }) })
    }
    fun retrySeg(taskId: String, seg: Int) = update { s ->
        s.copy(tasks = s.tasks.map { t -> if (t.id != taskId) t else
            t.copy(segs = t.segs.map { g -> if (g.index == seg) g.copy(state = TaskState.QUEUED, error = null) else g }) })
    }
    fun removeTask(id: String) = update { it.copy(tasks = it.tasks.filter { t -> t.id != id }) }
    fun setParams(p: SynthParams) = update { it.copy(params = p) }
    fun setStopped(b: Boolean) = update { it.copy(stopped = b) }
    fun setScope(s: String) = update { it.copy(scope = s) }
    fun setRemote(e: Endpoint) = update { it.copy(remote = e) }
    fun setLan(e: Endpoint) = update { it.copy(lan = e) }
    fun addBook(b: BookEntry) = update { it.copy(books = it.books + b, activeBook = b.title) }

    private fun persist(s: NbState) {
        try {
            val tasks = JSONArray()
            s.tasks.forEach { t ->
                val segs = JSONArray()
                t.segs.forEach { g -> segs.put(JSONObject().apply {
                    put("index", g.index); put("text", g.text); put("state", g.state.name)
                    put("wav", g.wav ?: ""); put("error", g.error ?: "")
                }) }
                tasks.put(JSONObject().apply {
                    put("id", t.id); put("scope", t.scope); put("title", t.title)
                    put("fullText", t.fullText); put("segs", segs); put("createdAt", t.createdAt)
                    put("params", t.params.toJson()); put("bookTitle", t.bookTitle ?: "")
                    put("chapter", t.chapter ?: ""); put("origin", t.origin)
                })
            }
            val books = JSONArray()
            s.books.forEach { b -> books.put(JSONObject().apply {
                put("id", b.id); put("title", b.title); put("chapterCount", b.chapterCount); put("importedAt", b.importedAt)
            }) }
            val root = JSONObject().apply {
                put("v", 1); put("tasks", tasks); put("params", s.params.toJson())
                put("scope", s.scope); put("stopped", s.stopped); put("books", books)
                put("activeBook", s.activeBook)
                put("remote", JSONObject().put("url", s.remote.url).put("token", s.remote.token))
                put("lan", JSONObject().put("url", s.lan.url).put("token", s.lan.token))
            }
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(root.toString()); tmp.renameTo(file)
        } catch (t: Throwable) { }
    }

    private fun load(): NbState = try {
        if (!file.isFile) return NbState()
        val r = JSONObject(file.readText())
        val tasks = mutableListOf<NbTask>()
        val ta = r.optJSONArray("tasks") ?: JSONArray()
        for (i in 0 until ta.length()) {
            val o = ta.getJSONObject(i); val segs = mutableListOf<Seg>()
            val sa = o.optJSONArray("segs") ?: JSONArray()
            for (j in 0 until sa.length()) {
                val g = sa.getJSONObject(j)
                segs.add(Seg(g.optInt("index"), g.optString("text"),
                    try { TaskState.valueOf(g.optString("state", "QUEUED")) } catch (e: Throwable) { TaskState.QUEUED },
                    g.optString("wav", "").ifBlank { null }, g.optString("error", "").ifBlank { null }))
            }
            tasks.add(NbTask(o.optString("id"), o.optString("scope"), o.optString("title"),
                o.optString("fullText"), segs, o.optLong("createdAt"),
                SynthParams.fromJson(o.optJSONObject("params") ?: JSONObject()),
                o.optString("bookTitle", "").ifBlank { null }, o.optString("chapter", "").ifBlank { null },
                o.optString("origin", "paste")))
        }
        val books = mutableListOf<BookEntry>()
        val ba = r.optJSONArray("books") ?: JSONArray()
        for (i in 0 until ba.length()) {
            val b = ba.getJSONObject(i)
            books.add(BookEntry(b.optString("id"), b.optString("title"), b.optInt("chapterCount"), b.optLong("importedAt")))
        }
        fun ep(k: String) = Endpoint(r.optJSONObject(k)?.optString("url") ?: "", r.optJSONObject(k)?.optString("token") ?: "")
        NbState(tasks, SynthParams.fromJson(r.optJSONObject("params") ?: JSONObject()),
            r.optString("scope", "输入朗读").ifBlank { "输入朗读" }, r.optBoolean("stopped", false),
            books, r.optString("activeBook", ""), ep("remote"), ep("lan"))
    } catch (t: Throwable) { NbState() }
}
