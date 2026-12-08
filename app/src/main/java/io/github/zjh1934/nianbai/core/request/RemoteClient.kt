package io.github.zjh1934.nianbai.core.request

import io.github.zjh1934.nianbai.core.derive.Endpoint
import io.github.zjh1934.nianbai.core.tts.SynthParams
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** 远端请求 / 局域网请求：只向用户在「更多」里填的那个 endpoint 出站，零其他网络行为。 */
object RemoteClient {
    data class Outcome(val ok: Boolean, val error: String? = null)
    data class Ping(val ok: Boolean, val http: Int, val ms: Long, val detail: String)

    /** v0.6.0 · 填完地址先测一下：只发一个 GET，不合成、不落正文。 */
    fun ping(ep: Endpoint): Ping {
        if (ep.url.isBlank()) return Ping(false, 0, 0, "还没填服务地址")
        var conn: HttpURLConnection? = null
        val t0 = System.currentTimeMillis()
        return try {
            conn = (URL(ep.url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"; connectTimeout = 8_000; readTimeout = 12_000
                if (ep.token.isNotBlank()) setRequestProperty("Authorization", "Bearer ${ep.token}")
            }
            val code = conn.responseCode
            Ping(code in 200..499, code, System.currentTimeMillis() - t0,
                if (code in 200..299) "服务可达" else "服务返回 HTTP $code（能连上，未必支持 GET）")
        } catch (t: Throwable) {
            Ping(false, 0, System.currentTimeMillis() - t0, t.javaClass.simpleName)
        } finally { conn?.disconnect() }
    }

    fun synthesize(ep: Endpoint, text: String, p: SynthParams, out: File): Outcome {
        if (ep.url.isBlank()) return Outcome(false, "还没填服务地址")
        var conn: HttpURLConnection? = null
        return try {
            val body = JSONObject().apply {
                put("text", text); put("language", p.lang); put("response_format", "wav")
                if (p.speaker.isNotBlank()) put("voice", p.speaker)
                if (p.instruct.isNotBlank()) put("instruct", p.instruct)
                put("seed", p.seed); put("temperature", p.temperature.toDouble())
                put("max_new_tokens", p.maxNewTokens)
            }.toString()
            conn = (URL(ep.url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; doOutput = true
                connectTimeout = 15_000; readTimeout = 300_000
                setRequestProperty("Content-Type", "application/json")
                if (ep.token.isNotBlank()) setRequestProperty("Authorization", "Bearer ${ep.token}")
            }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) return Outcome(false, "HTTP $code")
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.size < 44 || String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF")
                return Outcome(false, "返回的不是 WAV（${bytes.size} 字节）")
            out.writeBytes(bytes)
            Outcome(true)
        } catch (t: Throwable) {
            Outcome(false, t.javaClass.simpleName + ": " + (t.message ?: ""))
        } finally { conn?.disconnect() }
    }
}
