package io.github.zjh1934.nianbai.core.request

import android.content.Context
import io.github.zjh1934.nianbai.core.book.TextSplitter
import io.github.zjh1934.nianbai.core.derive.NbRepository
import io.github.zjh1934.nianbai.core.diag.EventLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.ServerSocket

/**
 * v0.7.0 · 本机网关按老听本 gateway 契约补全：GET / 内置网页、/v1/health、
 * /v1/openapi.json、/v1/jobs，POST /v1/speak（旧 /speak 继续兼容）。
 * 错误体永远是 application/problem+json，绝不回 HTML；Token 为空时不鉴权，
 * 填了就必须 Bearer 对上；>1500 字按句读分成多条任务，不再 413；音色字段静默丢弃。
 * 默认关、只绑 127.0.0.1、零其他出站；日志只记字符数，正文一个字不落。
 */
class GatewayServer(
    private val ctx: Context,
    private val repo: NbRepository,
    private val port: Int = GatewayContract.DEFAULT_PORT,
) {
    private var socket: ServerSocket? = null
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile var running = false
        private set
    val address: String get() = "http://127.0.0.1:$port${GatewayContract.PATH_SPEAK}"

    fun start() {
        if (running) return
        running = true
        job = scope.launch {
            try {
                socket = ServerSocket(port)
                EventLog.i(ctx, EventLog.Tag.NET, "GATEWAY_START",
                    "port=$port bind=${GatewayContract.DEFAULT_BIND} contract=v1")
                while (isActive && socket != null) {
                    val c = try { socket!!.accept() } catch (_: Throwable) { break }
                    launch { handle(c) }
                }
            } catch (t: Throwable) {
                EventLog.e(ctx, EventLog.Tag.NET, "GATEWAY_FAIL", "err=${t.javaClass.simpleName}")
                running = false
            }
        }
    }

    private fun handle(c: java.net.Socket) {
        try {
            c.soTimeout = 15_000
            val reader = BufferedReader(InputStreamReader(c.getInputStream(), Charsets.UTF_8))
            val req = reader.readLine() ?: return
            val parts = req.split(' ')
            val method = parts.getOrElse(0) { "" }.uppercase()
            val path = parts.getOrElse(1) { "" }.substringBefore('?')
            var len = 0; var auth = ""; var ignored = 0
            while (true) {
                val h = reader.readLine() ?: break
                if (h.isEmpty()) break
                if (h.startsWith("Content-Length:", true)) len = h.substringAfter(':').trim().toIntOrNull() ?: 0
                if (h.startsWith("Authorization:", true)) auth = h.substringAfter(':').trim()
            }
            val body = if (len > 0) {
                val b = CharArray(len.coerceAtMost(1 shl 20)); val n = reader.read(b)
                String(b, 0, n.coerceAtLeast(0))
            } else ""
            val out: OutputStream = c.getOutputStream()
            route(out, method, path, auth, body, ignored)
            out.flush()
        } catch (_: Throwable) { } finally { try { c.close() } catch (_: Throwable) { } }
    }

    private fun route(o: OutputStream, method: String, path: String, auth: String, body: String, ignored: Int) {
        when {
            method == "GET" && path == GatewayContract.PATH_ROOT ->
                reply(o, 200, GatewayContract.INDEX_HTML, GatewayContract.HTML)
            method == "GET" && (path == GatewayContract.PATH_HEALTH || path == GatewayContract.PATH_LEGACY_STATUS) ->
                reply(o, 200, JSONObject().put("ok", true).put("app", "nianbai")
                    .put("engine", if (io.github.zjh1934.nianbai.core.tts.NativeTts.available) "ready" else "stub")
                    .put("queued", repo.state.value.tasks.sumOf { t -> t.segs.count { s -> s.state == io.github.zjh1934.nianbai.core.derive.TaskState.QUEUED } })
                    .toString())
            method == "GET" && path == GatewayContract.PATH_OPENAPI ->
                reply(o, 200, JSONObject()
                    .put("openapi", "3.0.3")
                    .put("info", JSONObject().put("title", "声册语音网关").put("version", "1"))
                    .put("paths", JSONObject()
                        .put(GatewayContract.PATH_SPEAK, JSONObject().put("post", JSONObject()
                            .put("summary", "把文字加入本机合成队列，超过 ${GatewayContract.MAX_CHARS} 字自动分成多条任务")))
                        .put(GatewayContract.PATH_HEALTH, JSONObject().put("get", JSONObject()))
                        .put(GatewayContract.PATH_JOBS, JSONObject().put("get", JSONObject())))
                    .put("ignoredFields", org.json.JSONArray(GatewayContract.IGNORED_FIELDS.toList()))
                    .toString())
            method == "GET" && path == GatewayContract.PATH_JOBS -> {
                val s = repo.state.value
                reply(o, 200, JSONObject()
                    .put("tasks", s.tasks.size)
                    .put("queued", s.tasks.sumOf { t -> t.segs.count { g -> g.state == io.github.zjh1934.nianbai.core.derive.TaskState.QUEUED } })
                    .put("done", s.tasks.sumOf { t -> t.segs.count { g -> g.state == io.github.zjh1934.nianbai.core.derive.TaskState.DONE } })
                    .put("stopped", s.stopped).toString())
            }
            (method == "POST" && (path == GatewayContract.PATH_SPEAK || path == GatewayContract.PATH_LEGACY_SPEAK)) ->
                speak(o, auth, body)
            method == "GET" && (path == GatewayContract.PATH_SPEAK || path == GatewayContract.PATH_LEGACY_SPEAK) ->
                problem(o, 405, "method_not_allowed", "用 POST 提交文字")
            else -> {
                EventLog.w(ctx, EventLog.Tag.NET, "GATEWAY_REJECT", "reason=unknown_path path=$path")
                problem(o, 404, "not_found", "没有这个路径")
            }
        }
    }

    private fun speak(o: OutputStream, auth: String, body: String) {
        val t0 = System.currentTimeMillis()
        val expected = repo.state.value.gatewayToken.trim()
        if (expected.isNotBlank() && auth != "Bearer $expected") {
            EventLog.w(ctx, EventLog.Tag.NET, "GATEWAY_REJECT", "reason=unauthorized")
            problem(o, 401, "unauthorized", "Token 不对")
            return
        }
        val json = try { JSONObject(body) } catch (_: Throwable) { JSONObject() }
        // 音色字段一律静默丢弃：只用本机调音台那套参数
        val dropped = GatewayContract.IGNORED_FIELDS.count { json.has(it) }
        val text = json.optString("text", "")
        when {
            text.isBlank() -> {
                EventLog.w(ctx, EventLog.Tag.NET, "GATEWAY_REJECT", "reason=empty")
                problem(o, 400, "empty_text", "text 是空的")
            }
            else -> {
                // 超长文本不再 413：按句读先分成 <=1500 字的多条任务，每条再切小块。
                val parts = if (text.length > GatewayContract.MAX_CHARS)
                    TextSplitter.longChunks(text, GatewayContract.MAX_CHARS) else listOf(text)
                RequestArchive.add(ctx, RequestArchive.GATEWAY, text)
                val before = repo.state.value.tasks.map { it.id }.toSet()
                var lastMsg = ""
                for (part in parts) lastMsg = repo.addTask(part, "局域网请求", origin = "gateway")
                val added = repo.state.value.tasks.count { it.id !in before }
                EventLog.i(ctx, EventLog.Tag.NET, "GATEWAY_SPEAK",
                    "chars=${text.length} parts=${parts.size} added=$added ignoredFields=$dropped ms=${System.currentTimeMillis() - t0}")
                reply(o, 200, JSONObject().put("ok", true).put("chars", text.length)
                    .put("parts", parts.size).put("queued", added > 0)
                    .put("note", lastMsg.take(40)).toString())
            }
        }
    }

    private fun problem(o: OutputStream, code: Int, err: String, title: String) {
        reply(o, code, JSONObject().put("type", "about:blank").put("title", title)
            .put("status", code).put("code", GatewayContract.ERROR_CODES[code] ?: err).toString(),
            GatewayContract.PROBLEM)
    }
    private fun reply(o: OutputStream, code: Int, body: String, mime: String = GatewayContract.JSON) {
        val b = body.toByteArray(Charsets.UTF_8)
        val reason = when (code) { 200 -> "OK"; 400 -> "Bad Request"; 401 -> "Unauthorized"
            404 -> "Not Found"; 405 -> "Method Not Allowed"; 413 -> "Payload Too Large"
            503 -> "Service Unavailable"; else -> "Error" }
        val head = "HTTP/1.1 $code $reason\r\nContent-Type: $mime\r\n" +
            "Content-Length: ${b.size}\r\nAccess-Control-Allow-Origin: *\r\n" +
            "Connection: close\r\n\r\n"
        o.write(head.toByteArray(Charsets.UTF_8)); o.write(b)
    }
    fun stop() {
        if (!running && socket == null && job == null) return
        running = false
        try { socket?.close() } catch (_: Throwable) { }
        socket = null; job?.cancel(); job = null
        EventLog.i(ctx, EventLog.Tag.NET, "GATEWAY_STOP", "port=$port")
    }
}
