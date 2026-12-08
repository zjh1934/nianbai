package io.github.zjh1934.nianbai.core.request

/**
 * v0.7.0 · 老听本 gateway/GatewayContract.kt 的契约语义重写（念白只做「建任务」形态）。
 * 单一常量真值：端口、路径、上限、错误码、内置网页都在这里收口，不散在 handler 里。
 * 调用方带来的音色字段一律静默丢弃，绝不回显、绝不覆盖本机预设。
 */
object GatewayContract {
    const val DEFAULT_PORT = 8765
    const val DEFAULT_BIND = "127.0.0.1"
    const val MAX_CHARS = 1500
    const val JSON = "application/json; charset=utf-8"
    const val PROBLEM = "application/problem+json; charset=utf-8"
    const val HTML = "text/html; charset=utf-8"

    const val PATH_ROOT = "/"
    const val PATH_HEALTH = "/v1/health"
    const val PATH_OPENAPI = "/v1/openapi.json"
    const val PATH_SPEAK = "/v1/speak"
    const val PATH_JOBS = "/v1/jobs"
    const val PATH_LEGACY_SPEAK = "/speak"
    const val PATH_LEGACY_STATUS = "/status"

    val IGNORED_FIELDS = setOf("voice", "speaker", "speed", "seed", "temperature",
        "topK", "topP", "mode", "knobs", "instruct", "style", "refText", "lang", "model")

    val ERROR_CODES = mapOf(
        400 to "empty_text", 401 to "unauthorized", 404 to "not_found",
        405 to "method_not_allowed", 413 to "text_too_long", 503 to "engine_unavailable")

    /** 内置单文件网页：浏览器打开网关地址就能输文字、填 Token、提交到本机队列。 */
    val INDEX_HTML = """<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>念白 · 语音网关</title></head>
<body style="font:15px/1.6 system-ui;padding:24px;max-width:640px;margin:auto">
<h2>念白语音网关</h2>
<p>音色用这台手机上调音台设好的那一套，这里只填文字。提交后加入 App 的任务队列，回到念白里听。</p>
<textarea id="t" rows="5" style="width:100%;box-sizing:border-box">你好，这是一段测试文字。</textarea>
<p>Token（没设就留空）<input id="k" style="width:70%"></p>
<button onclick="go()">加入合成队列</button>
<pre id="s"></pre>
<script>
function go(){const el=document.getElementById('s');el.textContent='提交中…';
fetch('/v1/speak',{method:'POST',headers:{'Content-Type':'application/json',
 'Authorization':'Bearer '+document.getElementById('k').value.trim()},
 body:JSON.stringify({text:document.getElementById('t').value})})
 .then(async r=>{const j=await r.json();if(!r.ok)throw new Error(j.title||('HTTP '+r.status));return j})
 .then(j=>{el.textContent='已加入队列：'+j.chars+' 字，回念白里听'})
 .catch(e=>{el.textContent='失败：'+e.message})}
</script></body></html>"""
}
