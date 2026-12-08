package io.github.zjh1934.nianbai

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.unit.dp
import io.github.zjh1934.nianbai.core.audio.AudioExport
import io.github.zjh1934.nianbai.core.audio.AudioLibrary
import io.github.zjh1934.nianbai.core.audio.PlayNotif
import io.github.zjh1934.nianbai.core.audio.PlaySession
import io.github.zjh1934.nianbai.core.backup.BackupIO
import io.github.zjh1934.nianbai.core.diag.SynthErrors
import io.github.zjh1934.nianbai.core.request.RemoteClient
import io.github.zjh1934.nianbai.core.service.FloatingBallService
import io.github.zjh1934.nianbai.core.service.KeepAlive
import io.github.zjh1934.nianbai.core.request.GatewayContract
import io.github.zjh1934.nianbai.core.audio.WavPlayer
import io.github.zjh1934.nianbai.core.book.BookParser
import io.github.zjh1934.nianbai.core.derive.AppGraph
import io.github.zjh1934.nianbai.core.derive.BookEntry
import io.github.zjh1934.nianbai.core.derive.NbTask
import io.github.zjh1934.nianbai.core.derive.TaskState
import io.github.zjh1934.nianbai.core.derive.derive
import io.github.zjh1934.nianbai.core.diag.EventLog
import io.github.zjh1934.nianbai.core.diag.LogUpload
import io.github.zjh1934.nianbai.core.request.RelayClient
import io.github.zjh1934.nianbai.core.request.UpdateChecker
import io.github.zjh1934.nianbai.core.service.ProduceService
import io.github.zjh1934.nianbai.core.tts.ModelStore
import io.github.zjh1934.nianbai.core.tts.NativeTts
import io.github.zjh1934.nianbai.ui.AppTopBar
import io.github.zjh1934.nianbai.ui.BottomChrome
import io.github.zjh1934.nianbai.ui.BrowseOverlay
import io.github.zjh1934.nianbai.ui.ChapterHubPage
import io.github.zjh1934.nianbai.ui.ChapterPickPage
import io.github.zjh1934.nianbai.ui.AudioLibraryPage
import io.github.zjh1934.nianbai.ui.ComposeSheet
import io.github.zjh1934.nianbai.ui.HomePage
import io.github.zjh1934.nianbai.ui.LogCenterPage
import io.github.zjh1934.nianbai.ui.MiniPlayerBar
import io.github.zjh1934.nianbai.ui.MixerPage
import io.github.zjh1934.nianbai.ui.MorePage
import io.github.zjh1934.nianbai.ui.NianBaiTheme
import io.github.zjh1934.nianbai.ui.OrbFanLayer
import io.github.zjh1934.nianbai.ui.PlayerPage
import io.github.zjh1934.nianbai.ui.ReadPage
import io.github.zjh1934.nianbai.ui.ScopeSwitchSheet
import io.github.zjh1934.nianbai.ui.VoiceModeSwitchSheet
import io.github.zjh1934.nianbai.core.derive.VoiceProfile
import io.github.zjh1934.nianbai.core.derive.VoiceProfiles
import io.github.zjh1934.nianbai.core.tts.VoiceModes
import io.github.zjh1934.nianbai.core.tts.PreviewText
import io.github.zjh1934.nianbai.ui.SimpleOverlay
import io.github.zjh1934.nianbai.ui.rememberOrbState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val VER = "0.7.0"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        EventLog.installCrashHandler(this)
        EventLog.i(this, EventLog.Tag.APP, "APP_CREATE", "v=$VER")
        setContent { AppShell() }
    }
    override fun onStart() { super.onStart(); EventLog.i(this, EventLog.Tag.APP, "APP_START_LIFECYCLE", "") }
    override fun onResume() {
        super.onResume()
        EventLog.i(this, EventLog.Tag.APP, "APP_RESUME", "")
        EventLog.state("app", "foreground")
    }
    override fun onPause() {
        EventLog.i(this, EventLog.Tag.APP, "APP_PAUSE", "")
        EventLog.state("app", "background")
        super.onPause()
    }
    override fun onStop() { EventLog.i(this, EventLog.Tag.APP, "APP_STOP", ""); super.onStop() }
    override fun onDestroy() { EventLog.i(this, EventLog.Tag.APP, "APP_DESTROY", ""); super.onDestroy() }
}

/**
 * v0.4.0 · 前台服务 + 章节目录 + 阅读页 + 12 维音色 + 自建预设 + 迷你播放条 +
 * 诊断上传 + 续跑询问，全部接进同一份 NbState 真值。Activity 与前台服务共用 AppGraph
 * 里的同一个 NbRepository / SynthRunner，不会两边各跑一条队列。
 */
@Composable
private fun AppShell() {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val orb = rememberOrbState()
    val repo = remember { AppGraph.repo(ctx) }
    val runner = remember { AppGraph.runner(ctx) }
    // v0.7.0 · 播放器收成进程级单例：Activity、悬浮球、剪贴板朗读共用同一份队列
    val player = remember { AppGraph.player(ctx) }
    val ioScope = rememberCoroutineScope()
    val state by repo.state.collectAsState()
    val playback by player.ui.collectAsState()
    val d = derive(state, NativeTts.available)

    var tab by rememberSaveable { mutableStateOf(0) }
    var overlay by rememberSaveable { mutableStateOf("") }
    var updateText by remember { mutableStateOf("") }
    var miniHidden by rememberSaveable { mutableStateOf(false) }
    var resumeAsked by rememberSaveable { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var restorePreview by remember { mutableStateOf("") }
    var backupWithAudio by remember { mutableStateOf(false) }
    var sleepLeft by remember { mutableLongStateOf(0L) }
    var keepAliveOpen by remember { mutableStateOf(false) }
    // 导入 GGUF 后强制刷新调音台 / 更多页的权重齐备状态
    var modelTick by remember { mutableStateOf(0) }
    // 0.7.7 · 三种模式各一份草稿，切模式先存当前草稿再载入目标那一套，未保存的编辑不丢。
    var mixerDrafts by remember { mutableStateOf(VoiceProfiles.decode(state.profiles, state)) }
    LaunchedEffect(state.profiles) { mixerDrafts = VoiceProfiles.decode(state.profiles, state) }
    fun currentDraft(): VoiceProfile = mixerDrafts[repo.state.value.voiceMode]
        ?: VoiceProfiles.snapshot(repo.state.value)

    fun toast(msg: String) { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() }
    fun copy(text: String) { clipboard.setText(AnnotatedString(text)); toast("已复制") }
    /** 把当前模式这份档案写进唯一真值：右上角「保存」与「试听」都先走这里。 */
    fun applyMixer() { repo.saveProfile(currentDraft()) }
    fun saveMixer() {
        applyMixer()
        EventLog.i(ctx, EventLog.Tag.UI, "MIXER_SAVE", "mode=${repo.state.value.voiceMode}")
        toast("已保存")
    }

    val scopes = listOf("输入朗读", "电子书", "远端请求", "局域网请求")
    val scope = if (state.scope in scopes) state.scope else scopes.first()

    // Android 13+ 通知权限：不授权服务照起，只是通知不展示，不阻断任何功能。
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // 悬浮球授权：声明在使用它的 LaunchedEffect 之前（局部变量不能前向引用）
    val overlayPerm = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()) { }
    LaunchedEffect(Unit) {
        val removed = EventLog.prune(ctx)
        val ms = ModelStore.status(ctx, state.voiceMode)
        EventLog.setSnap(ctx, VER, NativeTts.available, if (ms.ready) "ready" else "missing=${ms.missing.size}")
        EventLog.i(ctx, EventLog.Tag.APP, "APP_START", "v=$VER engine=${NativeTts.available} pruned=$removed")
        EventLog.state("app", "starting")
        runner.start()
        try {
            ctx.startForegroundService(Intent(ctx, ProduceService::class.java))
            EventLog.i(ctx, EventLog.Tag.SVC, "SERVICE_REQUEST", "from=activity")
        } catch (t: Throwable) {
            EventLog.e(ctx, EventLog.Tag.SVC, "SERVICE_REQUEST_FAIL", "err=${t.javaClass.simpleName}")
        }
        if (Build.VERSION.SDK_INT >= 33) {
            try { notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) } catch (_: Throwable) { }
        }
    }
    // 播放会话 / 通知：与制作通知分 channel，锁屏与耳机线控走同一个 WavPlayer
    LaunchedEffect(Unit) { PlaySession.bind(ctx, player) }
    LaunchedEffect(playback, state.playNotifEnabled) {
        PlaySession.sync(ctx, playback, state.playNotifEnabled)
        PlayNotif.show(ctx, playback, state.playNotifEnabled)
    }
    DisposableEffect(Unit) {
        onDispose { PlayNotif.cancel(ctx); PlaySession.release(ctx) }
    }

    // v0.6.0 · 悬浮球开关跟随同一份 NbState；没授权就关回去并只跳一次设置页，不纠缠。
    LaunchedEffect(state.floatingBall) {
        if (state.floatingBall) {
            if (FloatingBallService.canDraw(ctx)) {
                try { ctx.startService(Intent(ctx, FloatingBallService::class.java)) } catch (_: Throwable) { }
            } else {
                repo.setFloatingBall(false)
                toast("需要悬浮窗权限")
                try {
                    overlayPerm.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${ctx.packageName}")))
                } catch (_: Throwable) { }
            }
        } else {
            try { ctx.stopService(Intent(ctx, FloatingBallService::class.java)) } catch (_: Throwable) { }
        }
    }
    LaunchedEffect(state.sleepMinutes) {
        player.setSleep(state.sleepMinutes)
        while (state.sleepMinutes > 0 && player.sleepLeftMs() > 0) {
            sleepLeft = player.sleepLeftMs(); delay(1000)
        }
        sleepLeft = 0L
    }

    fun showOverlay(kind: String) {
        orb.fanOpen = false; orb.hotIndex = -1
        EventLog.i(ctx, EventLog.Tag.UI, "OVERLAY_OPEN", "kind=${kind.substringBefore(':')}")
        overlay = kind
    }
    BackHandler(enabled = overlay.isNotEmpty() || orb.fanOpen || tab != 0) {
        when {
            overlay.isNotEmpty() -> {
                EventLog.i(ctx, EventLog.Tag.UI, "OVERLAY_CLOSE", "kind=${overlay.substringBefore(':')}")
                overlay = ""
            }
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
        miniHidden = false
        EventLog.i(ctx, EventLog.Tag.UI, "PLAY_ALL", "tracks=${ps.size} scope=$scope")
        toast("开始播放 ${ps.size} 段")
    }
    fun pasteDirect() {
        val got = clipboard.getText()?.text.orEmpty()
        if (got.isBlank()) { toast("剪贴板里没有文字"); return }
        toast(repo.addTask(got, scope, origin = "paste"))
        EventLog.i(ctx, EventLog.Tag.UI, "PASTE_TASK", "chars=${got.length} scope=$scope")
    }
    fun exportAudio(format: String = state.exportFormat) {
        val items = mutableListOf<Pair<String, File>>()
        val names = HashMap<String, String>()
        state.tasks.forEachIndexed { i, t ->
            val dir = AudioLibrary.archiveDir(t.bookTitle ?: "输入朗读")
            val chapter = t.chapter ?: t.title
            val m = t.mergedWav?.let(::File)
            if (m != null && m.isFile) {
                items += dir to m
                names[m.absolutePath] = AudioLibrary.archiveName(dir, chapter, i,
                    if (format == "m4a") "m4a" else "wav")
            } else t.segs.mapNotNull { it.wav }.map(::File).filter { it.isFile }.forEach { f ->
                items += dir to f; names[f.absolutePath] = f.name
            }
        }
        val res = AudioExport.export(ctx, items, format, names)
        repo.setLastExportResult(res.summary)
        toast(if (res.ok > 0) "已导出 ${res.ok} 个（跳过 ${res.skipped} 个同名同大小）" else "导出失败：${res.error}")
        EventLog.i(ctx, EventLog.Tag.UI, "EXPORT_AUDIO_CLICK", "ok=${res.ok} skip=${res.skipped}")
    }
    /** 成品库整库导出：按「书名/章号_章名」归档，同名同大小跳过。 */
    fun exportLibrary() {
        val lib = AudioLibrary.list(ctx)
        if (lib.isEmpty()) { toast("还没有章成品"); return }
        val items = lib.map { AudioLibrary.archiveDir(it.book) to File(it.path) }
        val names = lib.associate { a -> a.path to AudioLibrary.archiveName(a.book, a.chapter, a.index) }
        val res = AudioExport.export(ctx, items, "wav", names)
        repo.setLastExportResult("成品库 · " + res.summary)
        toast("成品库导出 ${res.ok} 个 · 跳过 ${res.skipped} 个")
    }
    /** v0.6.0 · 真试听：当前调音台参数立刻合成一句并播，不建任务、不进队列。 */
    fun previewOnce() {
        // 0.7.6 · 念用户自己写、随右上角保存落盘的那句话，不再写死演示文。
        runner.preview(PreviewText.normalize(repo.state.value.previewText), scope) { ok, res ->
            if (ok && res != null) {
                player.play(listOf(res), listOf("试听"), id = "preview")
                miniHidden = false
                toast("已就绪")
            } else toast("试听失败：${SynthErrors.short(res)}")
        }
    }
    fun pingEndpoints() {
        ioScope.launch {
            val a = withContext(Dispatchers.IO) { RemoteClient.ping(state.remote) }
            val b = withContext(Dispatchers.IO) { RemoteClient.ping(state.lan) }
            EventLog.i(ctx, EventLog.Tag.NET, "ENDPOINT_PING",
                "remote=${a.http} lan=${b.http} ms=${a.ms + b.ms}")
            toast("远端 ${a.http} ${a.ms}ms ${a.detail} ｜ 局域网 ${b.http} ${b.ms}ms ${b.detail}")
        }
    }
    fun checkUpdate() {
        ioScope.launch {
            updateText = "检查中…"
            val st = withContext(Dispatchers.IO) { UpdateChecker.checkState(ctx, VER, true) }
            updateText = when (st) {
                is UpdateChecker.State.Checking -> "检查中…"
                is UpdateChecker.State.Latest ->
                    "已是最新 v$VER" + if (st.fromCache) "（24h 缓存）" else "（刚查过）"
                is UpdateChecker.State.Available ->
                    "发现新版 ${st.info.version}" + if (st.info.fromCache) "（缓存）" else "" +
                        "\n${st.info.url}"
                is UpdateChecker.State.Skipped -> "v${st.version} 已跳过，点「清掉跳过的版本」可再看"
                is UpdateChecker.State.Failed -> "检查失败：${st.reason}"
            }
            if (st is UpdateChecker.State.Available)
                repo.setUpdate(st.info.version, System.currentTimeMillis())
            toast(updateText.replace("\n", " · "))
        }
    }
    fun skipUpdate() {
        val v = UpdateChecker.cached(ctx)
        if (v.isBlank()) { toast("还没有查到新版本"); return }
        UpdateChecker.skip(ctx, v); updateText = "v$v 已跳过"; toast("v$v 已跳过")
    }
    fun clearSkip() {
        UpdateChecker.clearSkip(ctx); toast("已清掉跳过记录，再查一次")
        checkUpdate()
    }
    fun pullRelay() {
        ioScope.launch {
            val (n, err) = withContext(Dispatchers.IO) {
                RelayClient.pull(ctx, state.relayRepo, state.relayToken, repo)
            }
            toast(if (err.isBlank()) "拉到 $n 条中继请求，已建任务并留档" else "中继拉取失败：$err")
        }
    }
    fun uploadLog(imageUri: Uri? = null, imageUris: List<Uri> = emptyList()) {
        ioScope.launch {
            val all = mutableListOf<Uri>()
            if (imageUri != null) all += imageUri
            all += imageUris
            val imgs = withContext(Dispatchers.IO) {
                all.take(LogUpload.MAX_IMAGES).mapNotNull { u ->
                    LogUpload.compress(ctx, u)?.let { b -> b to "用户主动附上的截图" }
                }
            }
            val first = imgs.firstOrNull()?.first
            val (ok, msg) = withContext(Dispatchers.IO) {
                LogUpload.upload(ctx, state.relayRepo, state.relayToken, VER, first,
                    if (first != null) "用户主动附上的截图" else "",
                    if (imgs.size > 1) imgs.drop(1) else emptyList())
            }
            toast(if (ok) "诊断日志已传到 $msg（${imgs.size} 张图）" else "上传失败：$msg")
            EventLog.i(ctx, EventLog.Tag.UI, "LOG_UPLOAD_CLICK", "ok=$ok images=${imgs.size}")
        }
    }

    val pickBook = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@rememberLauncherForActivityResult
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "未命名"
            val book = if (name.endsWith(".epub", true)) BookParser.parseEpub(name, bytes) else BookParser.parseTxt(name, bytes)
            repo.addBook(BookEntry(UUID.randomUUID().toString(), book.title, book.chapters.size, System.currentTimeMillis()))
            book.chapters.forEach { ch -> repo.addTask(ch.text, "电子书", bookTitle = book.title, chapter = ch.title, origin = "book") }
            EventLog.i(ctx, EventLog.Tag.BOOK, "BOOK_IMPORT",
                "chapters=${book.chapters.size} chaptersChars=${book.chapters.sumOf { it.text.length }}")
            toast("《${book.title}》已导入 ${book.chapters.size} 章")
        } catch (t: Throwable) {
            EventLog.e(ctx, EventLog.Tag.BOOK, "BOOK_IMPORT_FAIL", "err=${t.javaClass.simpleName}")
            toast("导入失败：${t.javaClass.simpleName}")
        }
    }
    val pickModel = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val f = ModelStore.import(ctx, uri)
        if (f != null) modelTick++
        toast(if (f != null) "已导入 ${f.name}" else "不是有效的 GGUF 文件")
        EventLog.i(ctx, EventLog.Tag.UI, "MODEL_IMPORT_CLICK", "ok=${f != null}")
    }
    val pickVoiceRef = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val b = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@rememberLauncherForActivityResult
            if (b.size < 44 || String(b, 0, 4, Charsets.US_ASCII) != "RIFF") { toast("需要未压缩 WAV"); return@rememberLauncherForActivityResult }
            val out = File(ctx.filesDir, "voice_ref.wav"); out.writeBytes(b)
            repo.setVoiceRef(out.absolutePath)
            // 0.7.7 · 参考 WAV 属于 base 这一份档案，不写进另外两种模式。
            repo.saveProfile(VoiceProfiles.snapshot(repo.state.value))
            toast("已导入")
        } catch (t: Throwable) { toast("导入失败：${t.javaClass.simpleName}") }
    }
    val pickTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        AudioExport.saveTree(ctx, uri)
        EventLog.i(ctx, EventLog.Tag.UI, "EXPORT_TREE_PICK", "saved=true")
        toast("导出目录已记住，点「导出章成品到已选目录」即可")
    }
    val pickLogImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uploadLog(uri)   // 取消选图 = 不带图上传，不阻塞
    }
    val pickLogImages = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()) { uris: List<Uri> ->
        uploadLog(imageUris = uris)  // 最多 3 张由 LogUpload 裁
    }
    val createBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        ioScope.launch {
            val res = withContext(Dispatchers.IO) { BackupIO.export(ctx, uri, backupWithAudio, VER) }
            toast(if (res.ok) "备份已写出 · ${res.counts}" else "备份失败：${res.msg}")
        }
    }
    val pickRestore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        restorePreview = BackupIO.preview(ctx, uri)
        restoreUri = uri
    }

    val bookProgress = run {
        val ts = state.tasks.filter { it.scope == "电子书" && (state.activeBook.isBlank() || it.bookTitle == state.activeBook) }
        val total = ts.sumOf { it.segs.size }
        val done = ts.sumOf { t -> t.segs.count { it.state == TaskState.DONE } }
        if (total == 0) 0f else done.toFloat() / total
    }
    val pendingCount = state.tasks.sumOf { t ->
        t.segs.count { it.state == TaskState.QUEUED || it.state == TaskState.SYNTHESIZING }
    }
    val chapterBook = if (overlay.startsWith("chapters:")) overlay.removePrefix("chapters:") else ""
    val readTask = if (overlay.startsWith("read:")) state.tasks.firstOrNull { it.id == overlay.removePrefix("read:") } else null
    val overlayOpen = overlay == "about" || overlay.startsWith("seg:")
    val overlayTitle = when {
        overlay.startsWith("seg:") -> "这一块的正文"
        overlay == "about" -> "关于声册"
        else -> ""
    }
    val overlayBody = when {
        overlay.startsWith("seg:") -> {
            val i = overlay.substringAfter(":").toIntOrNull() ?: -1
            d.active?.segs?.getOrNull(i)?.text ?: "这一块还没有正文"
        }
        overlay == "about" -> "声册 v$VER\n固定包名 io.github.zjh1934.nianbai\n引擎：上游 qwentts.cpp（Qwen3-TTS 1.7B）\n" +
            "本地引擎：${if (NativeTts.available) NativeTts.version else "未随包编译"}\n" +
            "订阅源：${UpdateChecker.FEED}\n\n$updateText"
        else -> ""
    }

    // 播放器只有一个入口：第 3 个 Tab。顶栏不再放全屏播放器入口。
    val playerContent: @Composable () -> Unit = {
        PlayerPage(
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
            onJump = { player.playAt(it) },
            sleepMinutes = state.sleepMinutes,
            sleepLeftMs = sleepLeft,
        )
    }

    NianBaiTheme(theme = state.theme, fontScale = state.fontScale) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                Column(Modifier.fillMaxSize()) {
                    AppTopBar(
                        scope = scope,
                        bookTitle = state.activeBook,
                        onScopeClick = {
                            if (tab == 1) showOverlay("voicemode") else showOverlay("scope")
                        },
                        stopped = state.stopped,
                        onToggleStop = {
                            val next = !state.stopped
                            repo.setStopped(next)
                            if (next) runner.cancelCurrent()
                            EventLog.i(ctx, EventLog.Tag.UI, "STOP_TOGGLE_CLICK", "stopped=$next")
                            toast(if (next) "已停止 · 当前块收尾后停" else "继续 · 队列接着合成")
                        },
                        // 0.7.5 · 调音台页：左上胶囊变音色模式，右上变保存
                        modeLabel = if (tab == 1) VoiceModes.label(state.voiceMode) else null,
                        saveMode = tab == 1,
                        onSave = { saveMixer() }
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
                                denseView = state.denseView,
                                onDenseView = { repo.setDenseView(it) },
                                onBatchRemove = { ids -> repo.removeTasks(ids); toast("已删除 ${ids.size} 个任务") },
                                onBatchRetry = { ids -> repo.retryTasks(ids); toast("已重做 ${ids.size} 个任务的失败块") },
                                onPickChapters = { showOverlay("pickchapters") },
                            )
                            1 -> MixerPage(
                                repo = repo,
                                draft = currentDraft(),
                                onDraft = { p -> mixerDrafts = mixerDrafts + (p.mode to p) },
                                onToast = { toast(it) },
                                onPreview = { applyMixer(); previewOnce() },
                                onImportRef = { pickVoiceRef.launch(arrayOf("*/*")) },
                                modelTick = modelTick,
                            )
                            2 -> playerContent()
                            else -> MorePage(
                                repo = repo,
                                modelTick = modelTick,
                                onToast = { toast(it) },
                                onImportModel = { pickModel.launch(arrayOf("*/*")) },
                                onExportLog = {
                                    val f = File(ctx.getExternalFilesDir(null), "nianbai.log")
                                    f.writeText(EventLog.exportBundle(ctx, VER))
                                    EventLog.i(ctx, EventLog.Tag.LOG, "LOG_EXPORT", "bytes=${f.length()}")
                                    toast("完整日志已导出到 ${f.absolutePath}")
                                },
                                onCopy = { copy(it) },
                                onPickExportTree = { pickTree.launch(null) },
                                onExportAudio = { exportAudio() },
                                onCheckUpdate = { checkUpdate() },
                                onImportVoiceRef = { pickVoiceRef.launch(arrayOf("audio/*", "*/*")) },
                                onOpenLog = { showOverlay("log") },
                                onOpenAbout = { showOverlay("about") },
                                onPullRelay = { pullRelay() },
                                onUploadLog = { uploadLog(null) },
                                onUploadLogImage = { pickLogImage.launch("image/*") },
                                onBackup = { withAudio ->
                                    backupWithAudio = withAudio
                                    createBackup.launch("nianbai-backup.zip")
                                },
                                onRestore = { pickRestore.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                                onExportM4a = { exportAudio("m4a") },
                                onPing = { pingEndpoints() },
                                onSkipUpdate = { skipUpdate() },
                                onReplay = { text -> toast(repo.addTask(text, "远端请求", origin = "relay")) },
                                onOpenLibrary = { showOverlay("library") },
                                onOpenKeepAlive = { keepAliveOpen = true },
                                onUploadImages = { pickLogImages.launch("image/*") },
                                onOpenGatewayWeb = {
                                    try {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW,
                                            Uri.parse("http://127.0.0.1:${state.gatewayPort}${GatewayContract.PATH_ROOT}"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    } catch (_: Throwable) { toast("没有能打开网页的浏览器") }
                                },
                                onClearUpdateSkip = { clearSkip() },
                                updateStateText = updateText,
                                version = VER,
                            )
                        }
                    }
                }
                BottomChrome(
                    tab = tab, onTab = {
                        EventLog.i(ctx, EventLog.Tag.UI, "TAB_SWITCH", "from=$tab to=$it")
                        tab = it
                    }, orb = orb,
                    onOrbClick = { showOverlay("compose") },
                    onOrbAction = { idx -> if (idx == 0) showOverlay("browse") else pasteDirect() },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
            // 全局迷你播放条：盖在底部坞上方，不占 Column 高度
            MiniPlayerBar(
                ui = playback, show = !miniHidden,
                onOpen = { tab = 2 },
                onPlayPause = {
                    if (playback.playing) player.pause()
                    else if (playback.index >= 0) player.resume() else playAll()
                },
                onNext = { player.next() },
                onClose = { miniHidden = true },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp)
            )
            OrbFanLayer(orb, Modifier.fillMaxSize())
            // 0.7.5 · 调音台左上胶囊：三种音色模式，切了立刻生效（引擎按模式挑 talker）。
            VoiceModeSwitchSheet(
                open = overlay == "voicemode", mode = state.voiceMode,
                onMode = {
                    // 先落当前草稿，再切整套档案；未保存的编辑切走再切回还在。
                    repo.saveProfile(currentDraft())
                    repo.switchProfile(it)
                    EventLog.i(ctx, EventLog.Tag.UI, "VOICE_MODE_SWITCH", "mode=$it")
                },
                onClose = { overlay = "" }
            )
            ScopeSwitchSheet(
                open = overlay == "scope", scope = scope, scopes = scopes,
                onScope = { repo.setScope(it) }, onClose = { overlay = "" },
                books = state.books, activeBook = state.activeBook,
                onBook = { repo.setActiveBook(it) }, bookProgress = bookProgress,
                onImportBook = { pickBook.launch(arrayOf("text/plain", "application/epub+zip", "*/*")) },
                onOpenBook = { title ->
                    repo.setActiveBook(title); repo.setScope("电子书")
                    showOverlay("chapters:$title")
                }
            )
            ComposeSheet(
                open = overlay == "compose", onClose = { overlay = "" },
                onToast = { toast(it) },
                onSubmit = { text ->
                    toast(repo.addTask(text, scope, origin = "paste"))
                    EventLog.i(ctx, EventLog.Tag.UI, "COMPOSE_TASK", "chars=${text.length} scope=$scope")
                }
            )
            BrowseOverlay(
                open = overlay == "browse", onClose = { overlay = "" },
                onToast = { toast(it) },
                onPick = { pickBook.launch(arrayOf("text/plain", "application/epub+zip", "*/*")) },
                books = state.books,
                onOpenBook = { title ->
                    repo.setActiveBook(title); repo.setScope("电子书")
                    showOverlay("chapters:$title")
                }
            )
            SimpleOverlay(
                open = overlayOpen, title = overlayTitle, body = overlayBody,
                onClose = { overlay = "" },
                copyLabel = "复制",
                onCopy = { copy(overlayBody) }
            )
            // v0.5.0 · 日志中心：整页分级筛选 / 搜索 / 快照 / 导出 / 上传 / 清空
            if (overlay == "log") {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    LogCenterPage(
                        version = VER,
                        onClose = { overlay = "" },
                        onToast = { toast(it) },
                        onCopy = { copy(it) },
                        onExport = {
                            val f = File(ctx.getExternalFilesDir(null), "nianbai-v$VER-full.log")
                            f.writeText(EventLog.exportBundle(ctx, VER))
                            EventLog.i(ctx, EventLog.Tag.LOG, "LOG_EXPORT", "bytes=${f.length()}")
                            toast("完整日志已导出到 ${f.absolutePath}")
                        },
                        onUpload = { uploadLog(null) },
                        onUploadImage = { pickLogImage.launch("image/*") },
                    )
                }
            }
            // v0.7.0 · 目录页只读；选章制作归首页任务页，成品库归更多页
            if (overlay == "pickchapters") {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    ChapterPickPage(
                        bookTitle = state.activeBook.ifBlank { "还没有选书" },
                        repo = repo,
                        onClose = { overlay = "" },
                        onToast = { toast(it) },
                    )
                }
            }
            if (overlay == "library") {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    AudioLibraryPage(
                        onClose = { overlay = "" },
                        onPlay = { a ->
                            player.play(listOf(a.path),
                                listOf(AudioLibrary.archiveName(a.book, a.chapter, a.index)),
                                id = "lib:${a.id}")
                            miniHidden = false
                            toast("试听成品")
                        },
                        onExport = { exportLibrary() },
                        onToast = { toast(it) },
                    )
                }
            }
            // 章节目录 / 阅读：整屏页，盖住底部坞与扇形层
            if (chapterBook.isNotEmpty()) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    ChapterHubPage(
                        bookTitle = chapterBook, repo = repo,
                        onClose = { overlay = "" },
                        onPlayChapter = { t -> playTask(t); miniHidden = false; tab = 2; overlay = "" },
                        onRead = { t -> showOverlay("read:${t.id}") },
                        onToast = { toast(it) },
                    )
                }
            }
            if (readTask != null) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    ReadPage(task = readTask,
                        onClose = { showOverlay("chapters:${readTask.bookTitle ?: readTask.title}") },
                        onToast = { toast(it) })
                }
            }
            // 冷启动续跑询问：只问一次，用户说不做就真停（不偷偷自动跑）
            if (!resumeAsked && pendingCount > 0) {
                AlertDialog(
                    onDismissRequest = { resumeAsked = true },
                    title = { Text("还有 $pendingCount 块没做完") },
                    text = { Text("上次退到一半。已做好的块不会重做，接着从缺的那块往下走。") },
                    confirmButton = {
                        TextButton(onClick = {
                            EventLog.i(ctx, EventLog.Tag.UI, "RESUME_ASK", "choice=resume pending=$pendingCount")
                            repo.setStopped(false); resumeAsked = true
                        }) { Text("接着做") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            EventLog.i(ctx, EventLog.Tag.UI, "RESUME_ASK", "choice=defer pending=$pendingCount")
                            repo.setStopped(true); resumeAsked = true
                        }) { Text("先不做") }
                    }
                )
            }
            // v0.6.0 · G-7 恢复前先看一眼包里是什么，点确认才写；当前状态留 .pre-restore。
            if (keepAliveOpen) {
                AlertDialog(
                    onDismissRequest = { keepAliveOpen = false },
                    title = { Text("后台保活设置") },
                    text = { Text(KeepAlive.snapshot(ctx) +
                        "\n\n国产 ROM 可能还会拦后台服务，下面三个入口按需打开；本 App 不绕过系统、不偷偷拉活。") },
                    confirmButton = {
                        TextButton(onClick = {
                            KeepAlive.requestIgnoreBattery(ctx); keepAliveOpen = false
                        }) { Text("忽略电池优化") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            KeepAlive.openAppDetails(ctx); keepAliveOpen = false
                        }) { Text("自启动 / 应用详情") }
                    }
                )
            }
            if (restoreUri != null) {
                AlertDialog(
                    onDismissRequest = { restoreUri = null },
                    title = { Text("从这个 zip 恢复？") },
                    text = { Text(restorePreview +
                        "\n\n会替换当前任务与书架；当前状态会留一份 .pre-restore 备份。") },
                    confirmButton = {
                        TextButton(onClick = {
                            val u = restoreUri ?: return@TextButton
                            ioScope.launch {
                                val res = withContext(Dispatchers.IO) { BackupIO.restore(ctx, u, repo, true) }
                                toast(if (res.ok) "${res.msg} · ${res.counts}" else "恢复失败：${res.msg}")
                            }
                            restoreUri = null
                        }) { Text("确认恢复") }
                    },
                    dismissButton = { TextButton(onClick = { restoreUri = null }) { Text("取消") } }
                )
            }
        }
    }
}
