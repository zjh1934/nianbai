package io.github.zjh1934.nianbai

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import io.github.zjh1934.nianbai.ui.AppTopBar
import io.github.zjh1934.nianbai.ui.BottomChrome
import io.github.zjh1934.nianbai.ui.BrowseOverlay
import io.github.zjh1934.nianbai.ui.ComposeSheet
import io.github.zjh1934.nianbai.ui.HomePage
import io.github.zjh1934.nianbai.ui.MixerPage
import io.github.zjh1934.nianbai.ui.MorePage
import io.github.zjh1934.nianbai.ui.NianBaiTheme
import io.github.zjh1934.nianbai.ui.OrbFanLayer
import io.github.zjh1934.nianbai.ui.PlayerOverlay
import io.github.zjh1934.nianbai.ui.ScopeSwitchSheet
import io.github.zjh1934.nianbai.ui.TasksPage
import io.github.zjh1934.nianbai.ui.rememberOrbState

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 15（API 35）起 targetSdk 35 强制 edge-to-edge；显式调用做向后兼容，
        // 让系统栏透明、图标颜色按深浅主题自适应（官方迁移 Step 2）。
        enableEdgeToEdge()
        setContent { NianBaiTheme { AppShell() } }
    }
}

/**
 * 空壳 v0.1.1 —— 只定界面与交互，不接合成 / 网络 / 文件 / 模型。
 *
 * 4 Tab：首页 / 调音台 / 任务 / 更多；右下角独立加号（与坞是兄弟）。
 * 加号短按 → 底部输入 Sheet；长按 380ms → 扇形两项（上＝粘贴去合成，下＝浏览文件导入）。
 * 左上角是下载器同款「主机胶囊」→ 底部 Sheet「切换来源」；右上角播放器四页常驻。
 *
 * 系统栏：根 Box 背景铺满（画到系统栏后面，符合 edge-to-edge 设计），
 * 交互内容用 statusBarsPadding / navigationBarsPadding / safeDrawing 避开状态栏、
 * 三键导航、手势条与刘海；键盘用 imePadding 顶起输入框。不双重 padding。
 */
@Composable
private fun AppShell() {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val orb = rememberOrbState()

    var tab by rememberSaveable { mutableStateOf(0) }
    // 老版本存档里可能还留着已下线的来源名；归一化到当前列表首项，避免出现「一个都没选中」。
    var scopeRaw by rememberSaveable { mutableStateOf("输入朗读") }
    // 单一互斥状态：任何时刻最多一个覆盖层（"" | scope | compose | browse | player）。
    // 旧版五个 bool 各自为政，短按后立刻长按会叠出两层 scrim。
    var overlay by rememberSaveable { mutableStateOf("") }
    var prefill by remember { mutableStateOf("") }

    fun toast(msg: String) {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }

    val scopes = listOf("输入朗读", "电子书", "远端请求", "局域网请求")
    val scope = if (scopeRaw in scopes) scopeRaw else scopes.first()

    // 打开任何覆盖层前先把扇形与其余层收掉，保证 z 序里只有一个。
    fun showOverlay(kind: String) {
        orb.fanOpen = false
        orb.hotIndex = -1
        overlay = kind
    }
    // 返回：先收当前覆盖层 → 扇形 → 回首页。
    BackHandler(enabled = overlay.isNotEmpty() || orb.fanOpen || tab != 0) {
        when {
            overlay.isNotEmpty() -> overlay = ""
            orb.fanOpen -> { orb.fanOpen = false; orb.hotIndex = -1 }
            else -> tab = 0
        }
    }

    fun pasteDirect() {
        val got = clipboard.getText()?.text.orEmpty()
        if (got.isBlank()) {
            toast("剪贴板里没有文字")
        } else {
            toast("已拿到 ${got.length} 字 · 空壳：合成在 G-2 接入")
        }
    }

    fun pasteIntoHomeBox() {
        val got = clipboard.getText()?.text.orEmpty()
        if (got.isBlank()) {
            toast("剪贴板里没有文字")
        } else {
            prefill = got
            showOverlay("compose")
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // 官方 Step 3：主内容整体用 safeDrawing（systemBars + displayCutout +
        // systemGestures + ime），一次性避开状态栏、三键导航、手势条、刘海；
        // 背景仍在根 Box 铺满整屏画到系统栏后面，不双重 padding。
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(Modifier.fillMaxSize()) {
            AppTopBar(
                scope = scope,
                onScopeClick = { showOverlay("scope") },
                onPlayer = { showOverlay("player") }
            )
            Box(Modifier.weight(1f).fillMaxSize()) {
                when (tab) {
                    0 -> HomePage(
                        scope = scope,
                        onOpenSheet = { prefill = ""; showOverlay("compose") },
                        onPasteSynth = { pasteIntoHomeBox() },
                        onToast = { toast(it) }
                    )
                    1 -> MixerPage(onToast = { toast(it) })
                    2 -> TasksPage(onToast = { toast(it) })
                    else -> MorePage(onToast = { toast(it) })
                }
            }
        }

        BottomChrome(
            tab = tab,
            onTab = { tab = it },
            orb = orb,
            onOrbClick = { prefill = ""; showOverlay("compose") },
            onOrbAction = { idx ->
                when (idx) {
                    0 -> showOverlay("browse")      // 下面：浏览文件 · 导入电子书
                    else -> pasteDirect()           // 上面：粘贴去合成
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
        } // /safeDrawing 内容容器

        // 覆盖层在 safeDrawing 容器之外（最上层），各自处理系统栏内边距。
        OrbFanLayer(orb, Modifier.fillMaxSize())
        ScopeSwitchSheet(
            open = overlay == "scope",
            scope = scope,
            scopes = scopes,
            onScope = { scopeRaw = it },
            onClose = { overlay = "" }
        )
        ComposeSheet(
            open = overlay == "compose",
            onClose = { overlay = "" },
            onToast = { toast(it) },
            prefill = prefill
        )
        BrowseOverlay(
            open = overlay == "browse",
            onClose = { overlay = "" },
            onToast = { toast(it) }
        )
        PlayerOverlay(
            open = overlay == "player",
            onClose = { overlay = "" },
            onToast = { toast(it) }
        )
    }
}
