package io.github.zjh1934.nianbai

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import io.github.zjh1934.nianbai.core.audio.AudioExport
import io.github.zjh1934.nianbai.core.audio.WavPlayer
import io.github.zjh1934.nianbai.core.book.BookParser
import io.github.zjh1934.nianbai.core.derive.BookEntry
import io.github.zjh1934.nianbai.core.derive.NbRepository
import io.github.zjh1934.nianbai.core.derive.NbTask
import io.github.zjh1934.nianbai.core.derive.derive
import io.github.zjh1934.nianbai.core.diag.EventLog
import io.github.zjh1934.nianbai.core.request.GatewayServer
import io.github.zjh1934.nianbai.core.request.RelayClient
import io.github.zjh1934.nianbai.core.request.UpdateChecker
import io.github.zjh1934.nianbai.core.tts.ModelStore
import io.github.zjh1934.nianbai.core.tts.NativeTts
import io.github.zjh1934.nianbai.core.tts.SynthRunner
import io.github.zjh1934.nianbai.ui.AppTopBar
import io.github.zjh1934.nianbai.ui.BottomChrome
import io.github.zjh1934.nianbai.ui.BrowseOverlay
import io.github.zjh1934.nianbai.ui.ComposeSheet
import io.github.zjh1934.nianbai.ui.HomePage
import io.github.zjh1934.nianbai.ui.MixerPage
import io.github.zjh1934.nianbai.ui.MorePage
import io.github.zjh1934.nianbai.ui.NianBaiTheme
import io.github.zjh1934.nianbai.ui.OrbFanLayer
import io.github.zjh1934.nianbai.ui.PlayerPage
import io.github.zjh1934.nianbai.ui.ScopeSwitchSheet
import io.github.zjh1934.nianbai.ui.SimpleOverlay
import io.github.zjh1934.nianbai.ui.rememberOrbState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val VER = "0.3.0"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppShell() }
    }
}

/**
 * v0.3.0 · 老听本大部分功能按念白「一份 NbState 真值」重写后全部接进来：
 * 音色三模式 / 九预设 / 描述预设 / 九项采样 / 拟声 / 站噪 / 低电 / 失败重做 /
 * 章成品拼接 / 断点续跑与续听 / 播放三态倍速 / 书架切书 / 本机网关 / 跨网中继 /
 * 请求留存 / 检查更新 / 日志筛选 / 导出 / 主题字号。
 */
@Composable
private fun AppShell() {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val orb = rememberOrbState()
    val repo = remember { NbRepository(ctx) }
    val runner = remember { SynthRunner(ctx, repo) }
    val player = remember { WavPlayer(ctx) { val s = repo.state.value; s.playMode to s.speed } }
    val ioScope = rememberCoroutineScope()
    val state by repo.state.collectAsState()
    val playback by player.ui.collectAsState()
    val d = derive(state, NativeTts.available)

    var tab by rememberSaveable { mutableStateOf(0) }
    var overlay by rememberSaveable { mutableStateOf("") }
    var logMode by remember { mutableStateOf(0) }
    var updateText by remember { mutableStateOf("") }

    fun toast(msg: String) { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() }
    fun copy(text: String) { clipboard.setText(AnnotatedString(text)); toast("已复制") }

    val scopes = listOf("输入朗读", "电子书", "远端请求", "局域网请求")
    val scope = if (state.scope in scopes) state.scope else scopes.first()

    // 本机网关：默认关；端口或开关变化时先停旧的再起新的。
    val gateway = remember(state.gatewayPort) { GatewayServer(ctx, repo, state.gatewayPort) }
    LaunchedEffect(state.gatewayEnabled, gateway) {
        if (state.gatewayEnabled) gateway.start() else gateway.stop()
    }
    DisposableEffect(gateway) { onDispose { gateway.stop() } }
    LaunchedEffect(Unit) {
        EventLog.prune(ctx)
        runner.start()
        EventLog.log(ctx, "APP_START", "v=$VER engine=${NativeTts.available}")
    }
    DisposableEffect(Unit) { onDispose { runner.stop(); player.release() } }

    fun showOverlay(kind: String) { orb.fanOpen = false; orb.hotIndex = -1; overlay = kind }
    BackHandler(enabled = overlay.isNotEmpty() || orb.fanOpen || tab != 0) {
        when {
            overlay.isNotEmpty() -> overlay = ""
            orb.fanOpen -> { orb.fanOpen = false; orb.hotIndex = -1 }
            else -> tab = 0
        }
    }

    fun tracks(): Pair<List<String>, List<String>> {
        val ps = mutableListOf<String>(); val ns = mutableListOf<String>()
        state.tasks.filter { it.scope == scope && (scope != "电子书" || state.activeBook.isBlank() || it.bookTitle == state.activeBook) }
            .forEach { t ->
                val m = t.mergedWav?.let(::File)
                if (m != null && m.isFile) { ps += m.absolutePath; ns += t.title }
                else t.segs.forEachIndexed { i, g -> g.wav?.let(::File)?.takeIf { it.isFile }?.let {
                    ps += it.absolutePath; ns += "${t.title} · 第 ${i + 1} 块" } }
            }
        return ps to ns
    }
    fun playTask(t: NbTask) {
        val m = t.mergedWav?.let(::File)
        if (m != null && m.isFile) player.play(listOf(m.absolutePath), listOf(t.title), id = t.id)
        else {
            val ps = t.segs.mapNotNull { it.wav }
            player.play(ps, ps.mapIndexed { i, _ -> "${t.title} · 第 ${i + 1} 块" }, id = t.id)
        }
        toast("开始播放 ${t.title}")
    }
    fun playAll() {
        val (ps, ns) = tracks()
        if (ps.isEmpty()) { toast("还没有合成好的音频"); return }
        player.play(ps, ns, id = "scope:$scope:${state.activeBook}")
        toast("开始播放 ${ps.size} 段")
    }
    fun pasteDirect() {
        val got = clipboard.getText()?.text.orEmpty()
        if (got.isBlank()) { toast("剪贴板里没有文字"); return }
        toast(repo.addTask(got, scope, origin = "paste"))
        EventLog.log(ctx, "PASTE_TASK", "chars=${got.length}")
    }
    fun exportAudio() {
        val items = mutableListOf<Pair<String, File>>()
        state.tasks.forEach { t ->
            val dir = t.bookTitle ?: "输入朗读"
            val m = t.mergedWav?.let(::File)
            if (m != null && m.isFile) items += dir to m
            else t.segs.mapNotNull { it.wav }.map(::File).filter { it.isFile }.forEach { items += dir to it }
        }
        val (n, err) = AudioExport.export(ctx, items)
        toast(if (n > 0) "已导出 $n 个音频到所选目录" else "导出失败：$err")
        EventLog.log(ctx, "EXPORT_AUDIO", "ok=$n")
    }
    fun checkUpdate() {
        ioScope.launch {
            val info = withContext(Dispatchers.IO) { UpdateChecker.check(ctx, VER, true) }
            updateText = if (info == null) "已是最新 v$VER，或订阅源暂时不可达"
                else "发现新版 ${info.version}\n${info.url}"
            if (info != null) repo.setUpdate(info.version, System.currentTimeMillis())
            toast(updateText.replace("\n", " · "))
        }
    }
    fun pullRelay() {
        ioScope.launch {
            val (n, err) = withContext(Dispatchers.IO) {
                RelayClient.pull(ctx, state.relayRepo, state.relayToken, repo)
            }
            toast(if (err.isBlank()) "拉到 $n 条中继请求，已建任务并留档" else "中继拉取失败：$err")
        }
    }

    // 系统文件选择器：导入电子书（txt / epub），按章建任务，书名进书架。
    val pickBook = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@rememberLauncherForActivityResult
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "未命名"
            val book = if (name.endsWith(".epub", true)) BookParser.parseEpub(name, bytes) else BookParser.parseTxt(name, bytes)
            repo.addBook(BookEntry(UUID.randomUUID().toString(), book.title, book.chapters.size, System.currentTimeMillis()))
            book.chapters.forEach { ch -> repo.addTask(ch.text, "电子书", bookTitle = book.title, chapter = ch.title, origin = "book") }
            EventLog.log(ctx, "BOOK_IMPORT", "chapters=${book.chapters.size}")
            toast("《${book.title}》已导入 ${book.chapters.size} 章")
        } catch (t: Throwable) { toast("导入失败：${t.javaClass.simpleName}") }
    }
    val pickModel = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val f = ModelStore.import(ctx, uri)
        toast(if (f != null) "已导入 ${f.name}" else "不是有效的 GGUF 文件")
        EventLog.log(ctx, "MODEL_IMPORT", "ok=${f != null}")
    }
    val pickVoiceRef = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val b = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@rememberLauncherForActivityResult
            if (b.size < 44 || String(b, 0, 4, Charsets.US_ASCII) != "RIFF") { toast("请选一段未压缩 WAV"); return@rememberLauncherForActivityResult }
            val out = File(ctx.filesDir, "voice_ref.wav"); out.writeBytes(b)
            repo.setVoiceRef(out.absolutePath); toast("参考音频已导入")
        } catch (t: Throwable) { toast("导入失败：${t.javaClass.simpleName}") }
    }
    val pickTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        AudioExport.saveTree(ctx, uri)
        toast("导出目录已记住，点「导出章成品到已选目录」即可")
    }

    val bookProgress = run {
        val ts = state.tasks.filter { it.scope == "电子书" && (state.activeBook.isBlank() || it.bookTitle == state.activeBook) }
        val total = ts.sumOf { it.segs.size }
        val done = ts.sumOf { t -> t.segs.count { it.state == io.github.zjh1934.nianbai.core.derive.TaskState.DONE } }
        if (total == 0) 0f else done.toFloat() / total
    }
    val overlayOpen = overlay == "log" || overlay == "about" || overlay.startsWith("seg:")
    val overlayTitle = when {
        overlay.startsWith("seg:") -> "这一块的正文"
        overlay == "log" -> "运行日志（24 小时）"
        overlay == "about" -> "关于念白"
        else -> ""
    }
    val overlayBody = when {
        overlay.startsWith("seg:") -> {
            val i = overlay.substringAfter(":").toIntOrNull() ?: -1
            d.active?.segs?.getOrNull(i)?.text ?: "这一块还没有正文"
        }
        overlay == "log" -> EventLog.filtered(ctx, logMode).ifBlank { "近 24 小时没有事件" }
        overlay == "about" -> "念白 v$VER\n固定包名 io.github.zjh1934.nianbai\n引擎：上游 qwentts.cpp（Qwen3-TTS 1.7B）\n" +
            "本地引擎：${if (NativeTts.available) NativeTts.version else "未随包编译"}\n" +
            "订阅源：${UpdateChecker.FEED}\n\n$updateText"
        else -> ""
    }

    NianBaiTheme(theme = state.theme, fontScale = state.fontScale) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                Column(Modifier.fillMaxSize()) {
                    AppTopBar(
                        scope = scope,
                        bookTitle = state.activeBook,
                        onScopeClick = { showOverlay("scope") },
                        stopped = state.stopped,
                        onToggleStop = {
                            val next = !state.stopped
                            repo.setStopped(next)
                            if (next) runner.cancelCurrent()
                            EventLog.log(ctx, "STOP_TOGGLE", "stopped=$next")
                            toast(if (next) "已停止 · 当前块收尾后停" else "继续 · 队列接着合成")
                        }
                    )
                    Box(Modifier.weight(1f).fillMaxSize()) {
                        when (tab) {
                            0 -> HomePage(
                                scope = scope, d = d,
                                onToast = { toast(it) },
                                onPlay = { t -> playTask(t) },
                                onCopy = { t -> copy(t.fullText) },
                                onDelete = { t -> repo.removeTask(t.id); toast("任务已移出队列") },
                                onRetry = { t -> repo.retryFailed(t.id); toast("失败块重新排队") },
                                onSegClick = { i -> showOverlay("seg:$i") },
                            )
                            1 -> MixerPage(repo = repo, onToast = { toast(it) })
                            2 -> PlayerPage(
                                d = d, ui = playback,
                                onPlayAll = { playAll() },
                                onPause = { player.pause() },
                                onResume = { player.resume() },
                                onStop = { player.stop() },
                                onNext = { player.next() },
                                onPrev = { player.prev() },
                                onSeek = { player.seekTo(it) },
                                onMode = { repo.setPlayMode(it) },
                                onSpeed = { repo.setSpeed(it) },
                                onToast = { toast(it) },
                            )
                            else -> MorePage(
                                repo = repo,
                                onToast = { toast(it) },
                                onImportModel = { pickModel.launch(arrayOf("*/*")) },
                                onExportLog = {
                                    val f = File(ctx.getExternalFilesDir(null), "nianbai.log")
                                    f.writeText(EventLog.text(ctx))
                                    toast("日志已导出到 ${f.absolutePath}")
                                },
                                onCopy = { copy(it) },
                                onPickExportTree = { pickTree.launch(null) },
                                onExportAudio = { exportAudio() },
                                onCheckUpdate = { checkUpdate() },
                                onImportVoiceRef = { pickVoiceRef.launch(arrayOf("audio/*", "*/*")) },
                                onOpenLog = { showOverlay("log") },
                                onOpenAbout = { showOverlay("about") },
                                onPullRelay = { pullRelay() },
                            )
                        }
                    }
                }
                BottomChrome(
                    tab = tab, onTab = { tab = it }, orb = orb,
                    onOrbClick = { showOverlay("compose") },
                    onOrbAction = { idx -> if (idx == 0) showOverlay("browse") else pasteDirect() },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
            OrbFanLayer(orb, Modifier.fillMaxSize())
            ScopeSwitchSheet(
                open = overlay == "scope", scope = scope, scopes = scopes,
                onScope = { repo.setScope(it) }, onClose = { overlay = "" },
                books = state.books, activeBook = state.activeBook,
                onBook = { repo.setActiveBook(it) }, bookProgress = bookProgress,
                onImportBook = { pickBook.launch(arrayOf("text/plain", "application/epub+zip", "*/*")) }
            )
            ComposeSheet(
                open = overlay == "compose", onClose = { overlay = "" },
                onToast = { toast(it) },
                onSubmit = { text ->
                    toast(repo.addTask(text, scope, origin = "paste"))
                    EventLog.log(ctx, "COMPOSE_TASK", "chars=${text.length}")
                }
            )
            BrowseOverlay(
                open = overlay == "browse", onClose = { overlay = "" },
                onToast = { toast(it) },
                onPick = { pickBook.launch(arrayOf("text/plain", "application/epub+zip", "*/*")) }
            )
            SimpleOverlay(
                open = overlayOpen, title = overlayTitle, body = overlayBody,
                onClose = { overlay = "" },
                copyLabel = if (overlay == "log") (if (logMode == 0) "只看报错" else "看全部") else "复制",
                onCopy = {
                    if (overlay == "log") logMode = if (logMode == 0) 1 else 0
                    else copy(overlayBody)
                }
            )
        }
    }
}
