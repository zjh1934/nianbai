package io.github.zjh1934.nianbai.core.request

import android.content.Context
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
 * v0.3.0 · 本机网关（对照老听本 gateway/GatewayService.kt 的「手机当服务端」语义重写）。
 * 默认关；开了才监听。只认 POST /speak 的 {"text": "..."}，正文进任务队列与请求留存，
 * 参数一律用手机本地设好的那一套，不接受远端传 voice/seed/model。
 * 零凭据、零其他出站；日志只记字符数，正文一个字不落。
 */
class GatewayServer(
    private val ctx: Context,
    private val repo: NbRepository,
    private val port: Int = 8765,
) {
    private var socket: ServerSocket? = null
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile var running = false
        private set
    val address: String get() = "http://127.0.0.1:$port/speak"

    fun start() {
        if (running) return
        running = true
        job = scope.launch {
            try {
                socket = ServerSocket(port)
                EventLog.log(ctx, "GATEWAY_START", "port=$port")
                while (isActive && socket != null) {
                    val c = try { socket!!.accept() } catch (_: Throwable) { break }
                    launch { handle(c) }
                }
            } catch (t: Throwable) {
                EventLog.log(ctx, "GATEWAY_FAIL", t.javaClass.simpleName)
                running = false
            }
        }
    }
    private fun handle(c: java.net.Socket) {
        try {
            c.soTimeout = 15_000
            val reader = BufferedReader(InputStreamReader(c.getInputStream(), Charsets.UTF_8))
            val req = reader.readLine() ?: return
            var len = 0
            while (true) {
                val h = reader.readLine() ?: break
                if (h.isEmpty()) break
                if (h.startsWith("Content-Length:", true)) len = h.substringAfter(':').trim().toIntOrNull() ?: 0
            }
            val body = if (len > 0) { val b = CharArray(len.coerceAtMost(1 shl 20)); val n = reader.read(b); String(b, 0, n.coerceAtLeast(0)) } else ""
            val out: OutputStream = c.getOutputStream()
            if (req.startsWith("GET /status")) {
                reply(out, 200, JSONObject().put("ok", true).put("engine", "nianbai").toString())
            } else if (req.startsWith("POST /speak")) {
                val text = try { JSONObject(body).optString("text", "") } catch (_: Throwable) { "" }
                if (text.isBlank()) reply(out, 400, """{"ok":false,"error":"text is empty"}""")
                else {
                    RequestArchive.add(ctx, RequestArchive.GATEWAY, text)
                    repo.addTask(text, "局域网请求", origin = "gateway")
                    EventLog.log(ctx, "GATEWAY_SPEAK", "chars=${text.length}")
                    reply(out, 200, JSONObject().put("ok", true).put("chars", text.length).toString())
                }
            } else reply(out, 404, """{"ok":false,"error":"not found"}""")
            out.flush()
        } catch (_: Throwable) { } finally { try { c.close() } catch (_: Throwable) { } }
    }
    private fun reply(o: OutputStream, code: Int, body: String) {
        val b = body.toByteArray(Charsets.UTF_8)
        val head = "HTTP/1.1 $code ${if (code == 200) "OK" else "ERROR"}\r\n" +
            "Content-Type: application/json; charset=utf-8\r\n" +
            "Content-Length: ${b.size}\r\nConnection: close\r\n\r\n"
        o.write(head.toByteArray(Charsets.UTF_8)); o.write(b)
    }
    fun stop() {
        if (!running && socket == null && job == null) return
        running = false
        try { socket?.close() } catch (_: Throwable) { }
        socket = null; job?.cancel(); job = null
        EventLog.log(ctx, "GATEWAY_STOP", "")
    }
}
