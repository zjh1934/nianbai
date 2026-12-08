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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import io.github.zjh1934.nianbai.core.audio.WavPlayer
import io.github.zjh1934.nianbai.core.derive.BookEntry
import io.github.zjh1934.nianbai.core.book.BookParser
import io.github.zjh1934.nianbai.core.derive.NbRepository
import io.github.zjh1934.nianbai.core.derive.derive
import io.github.zjh1934.nianbai.core.diag.EventLog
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
import io.github.zjh1934.nianbai.ui.rememberOrbState
import java.io.File
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { NianBaiTheme { AppShell() } }
    }
}

/**
 * v0.2.0：界面骨架不动，功能链路全接真值。
 * 上游 qwentts.cpp 原样源码编译的 libqwen.so（有则打进包）+ 极薄 JNI；
 * 文本 → 句读切块 → 任务队列 → 本地/远端/局域网后端合成 → WAV → 播放。
 */
@Composable
private fun AppShell() {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val orb = rememberOrbState()
    val repo = remember { NbRepository(ctx) }
    val runner = remember { SynthRunner(ctx, repo) }
    val player = remember { WavPlayer(ctx) }
    val state by repo.state.collectAsState()
    val d = derive(state, NativeTts.available)

    var tab by rememberSaveable { mutableStateOf(0) }
    var overlay by rememberSaveable { mutableStateOf("") }

    fun toast(msg: String) { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() }

    val scopes = listOf("输入朗读", "电子书", "远端请求", "局域网请求")
    val scope = if (state.scope in scopes) state.scope else scopes.first()

    LaunchedEffect(Unit) { runner.start(); EventLog.log(ctx, "APP_START", "engine=${NativeTts.available}") }
    DisposableEffect(Unit) { onDispose { runner.stop(); player.stop() } }

    fun showOverlay(kind: String) {
        orb.fanOpen = false; orb.hotIndex = -1; overlay = kind
    }
    BackHandler(enabled = overlay.isNotEmpty() || orb.fanOpen || tab != 0) {
        when {
            overlay.isNotEmpty() -> overlay = ""
            orb.fanOpen -> { orb.fanOpen = false; orb.hotIndex = -1 }
            else -> tab = 0
        }
    }

    fun pasteDirect() {
        val got = clipboard.getText()?.text.orEmpty()
        if (got.isBlank()) { toast("剪贴板里没有文字"); return }
        repo.addTask(got, scope)
        EventLog.log(ctx, "PASTE_TASK", "chars=${got.length}")
        toast("已按句读切成任务，队列开始合成")
    }

    // 系统文件选择器：导入电子书（txt / epub），按章建任务。
    val pickBook = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@rememberLauncherForActivityResult
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "未命名"
            val book = if (name.endsWith(".epub", true)) BookParser.parseEpub(name, bytes)
                       else BookParser.parseTxt(name, bytes)
            repo.addBook(BookEntry(UUID.randomUUID().toString(), book.title, book.chapters.size, System.currentTimeMillis()))
            book.chapters.forEach { ch ->
                repo.addTask(ch.text, "电子书", bookTitle = book.title, chapter = ch.title, origin = "book")
            }
            EventLog.log(ctx, "BOOK_IMPORT", "chapters=${book.chapters.size}")
            toast("《${book.title}》已导入 ${book.chapters.size} 章，按章建好任务")
        } catch (t: Throwable) { toast("导入失败：${t.javaClass.simpleName}") }
    }
    // 导入上游 GGUF 权重（不进 APK，由用户自行提供）。
    val pickModel = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val f = ModelStore.import(ctx, uri)
        toast(if (f != null) "已导入 ${f.name}" else "不是有效的 GGUF 文件")
        EventLog.log(ctx, "MODEL_IMPORT", "ok=${f != null}")
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(Modifier.fillMaxSize()) {
                AppTopBar(
                    scope = scope,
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
                            onPlay = { t -> player.play(t.segs.mapNotNull { it.wav }); toast("开始播放 ${t.title}") },
                            onCopy = { t -> clipboard.setText(AnnotatedString(t.fullText)); toast("正文已复制") },
                            onDelete = { t -> repo.removeTask(t.id); toast("任务已移出队列") },
                        )
                        1 -> MixerPage(repo = repo, onToast = { toast(it) })
                        2 -> PlayerPage(
                            d = d,
                            onPlay = { player.play(d.tasks.flatMap { t -> t.segs.mapNotNull { it.wav } }) },
                            onPause = { player.pause() },
                            onStop = { player.stop() },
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
                        )
                    }
                }
            }
            BottomChrome(
                tab = tab,
                onTab = { tab = it },
                orb = orb,
                onOrbClick = { showOverlay("compose") },
                onOrbAction = { idx ->
                    when (idx) {
                        0 -> showOverlay("browse")
                        else -> pasteDirect()
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        OrbFanLayer(orb, Modifier.fillMaxSize())
        ScopeSwitchSheet(
            open = overlay == "scope",
            scope = scope,
            scopes = scopes,
            onScope = { repo.setScope(it) },
            onClose = { overlay = "" }
        )
        ComposeSheet(
            open = overlay == "compose",
            onClose = { overlay = "" },
            onToast = { toast(it) },
            onSubmit = { text ->
                repo.addTask(text, scope)
                EventLog.log(ctx, "COMPOSE_TASK", "chars=${text.length}")
                toast("已按句读切成任务，队列开始合成")
            }
        )
        BrowseOverlay(
            open = overlay == "browse",
            onClose = { overlay = "" },
            onToast = { toast(it) },
            onPick = { pickBook.launch(arrayOf("text/plain", "application/epub+zip", "*/*")) }
        )
    }
}
