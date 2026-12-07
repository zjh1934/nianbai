package io.github.zjh1934.nianbai.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull

/** 球与扇形层共享的状态。 */
class OrbState {
    var fanOpen by mutableStateOf(false)
    var hot by mutableStateOf(-1)
}

@Composable
fun rememberOrbState(): OrbState = remember { OrbState() }

/**
 * 顶部条：左上角是**下载器同款主机胶囊**（在线圆点 + 名称 + ⌄，30dp 玻璃胶囊），
 * 点一下弹**底部 Sheet「切换来源」**，不是锚定下拉菜单（下载器 `FluxHostPill` → `HostSwitchSheet` 口径）。
 * 不写「下载」那种多余大标题。右上角播放器四个 Tab 常驻。
 */
@Composable
fun AppTopBar(
    scope: String,
    onScopeClick: () -> Unit,
    onPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.height(30.dp)
                .clip(CircleShape)
                .background(BlueLo)
                .border(0.5.dp, BlueLo, CircleShape)
                .clickable { onScopeClick() }
                .padding(start = 10.dp, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 在线圆点：7dp，照 FluxHostPill 的 presence dot
            Box(Modifier.size(7.dp).clip(CircleShape).background(Good))
            Text(scope, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Glyph(GlyphKind.ARROW_DOWN, Muted, 14.dp)
        }
        Spacer(Modifier.weight(1f))
        // 右上角：内置播放器，四个 Tab 都能进（用户口径：集中放在右上角）。
        Box(
            Modifier.size(40.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(0.5.dp, Hair, CircleShape)
                .clickable { onPlayer() },
            contentAlignment = Alignment.Center
        ) {
            Glyph(GlyphKind.PLAY, BlueHi, 20.dp)
        }
    }
}

/**
 * 下载器 `HostSwitchSheet` 的同构空壳：
 * 标题 + 副标题 + 一张玻璃卡（每行：图标 / 名称 / 副标题 / 在线点 + 勾，当前项蓝底选中）
 * + 脚注 + 底部全宽「＋ 添加来源」。点某行＝切换并收起。
 */
@Composable
fun ScopeSwitchSheet(
    open: Boolean,
    scope: String,
    scopes: List<String>,
    onScope: (String) -> Unit,
    onClose: () -> Unit,
    onToast: (String) -> Unit,
) {
    AnimatedVisibility(
        visible = open,
        enter = slideInVertically { it },
        exit = slideOutVertically { it }
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable { onClose() }
            )
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    // Android 15+ edge-to-edge：底部 Sheet 避开三键导航与键盘
                    .navigationBarsPadding().imePadding()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 18.dp)
            ) {
                Box(
                    Modifier.width(36.dp).height(4.dp)
                        .clip(CircleShape).background(Hair)
                        .align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text("切换来源", fontSize = 21.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(4.dp))
                        Text("任务、制作设置与连接都会切换到所选来源", fontSize = 12.sp, color = Muted)
                    }
                    Box(
                        Modifier.size(34.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.background)
                            .border(0.5.dp, Hair, CircleShape)
                            .clickable { onClose() },
                        contentAlignment = Alignment.Center
                    ) { Text("×", fontSize = 20.sp, color = Muted) }
                }
                Spacer(Modifier.height(16.dp))
                // 一张卡，行间发丝线：照 GlassSection 的「行row(hasIcon=true)」口径
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(0.5.dp, Hair, RoundedCornerShape(18.dp))
                ) {
                    val subtitles = mapOf(
                        "全部" to "本机与所有连接",
                        "输入朗读" to "手动输入的一段文字",
                        "粘贴朗读" to "剪贴板直接开念",
                        "远端请求" to "跨网中继 / 局域网网关",
                        "电子书" to "导入的书本章节"
                    )
                    scopes.forEachIndexed { i, s ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
                        val on = s == scope
                        Row(
                            Modifier.fillMaxWidth().height(66.dp)
                                .background(if (on) BlueLo else Color.Transparent)
                                .clickable { onScope(s); onClose() }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(36.dp).clip(RoundedCornerShape(11.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(0.5.dp, Hair, RoundedCornerShape(11.dp)),
                                contentAlignment = Alignment.Center
                            ) { Glyph(GlyphKind.FILE, Muted, 20.dp) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface)
                                subtitles[s]?.let {
                                    Spacer(Modifier.height(2.dp))
                                    Text(it, fontSize = 11.sp, color = Muted)
                                }
                            }
                            if (on) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(Good))
                                Spacer(Modifier.width(10.dp))
                                Glyph(GlyphKind.CHECK, BlueHi, 20.dp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "跨网中继经访问密钥连接；远端请求经局域网网关转发。本机可完整管理其任务与设置。",
                    fontSize = 11.sp, color = Muted
                )
                Spacer(Modifier.height(16.dp))
                Box(
                    Modifier.fillMaxWidth().height(50.dp)
                        .clip(RoundedCornerShape(25.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, Blue, RoundedCornerShape(25.dp))
                        .clickable { onToast("空壳：添加来源在 G-2 接入") },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Glyph(GlyphKind.PLUS, BlueHi, 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("添加来源", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = BlueHi)
                    }
                }
            }
        }
    }
}

/** 底部常驻坞（4 项）与右下角新建球：两者是**兄弟**，坞右侧预留 70dp。 */
@Composable
fun BottomChrome(
    tab: Int,
    onTab: (Int) -> Unit,
    orb: OrbState,
    onOrbClick: () -> Unit,
    onOrbAction: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = listOf("首页", "调音台", "任务", "更多")
    val kinds = listOf(GlyphKind.HOME, GlyphKind.MIXER, GlyphKind.TASKS, GlyphKind.MORE)
    val haptics = LocalHapticFeedback.current

    Box(
        modifier.fillMaxWidth()
            // 外层 AppShell 已用 safeDrawingPadding 统一避开三键导航 / 手势条 / 刘海，
            // 这里不再叠加 navigationBarsPadding，避免双重 padding。
            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            .height(62.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(end = 70.dp).height(62.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(0.5.dp, Hair, CircleShape)
        ) {
            labels.forEachIndexed { i, label ->
                val on = i == tab
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .clip(CircleShape)
                        .background(if (on) BlueLo else Color.Transparent)
                        .clickable {
                            // 换到别的页才 tick；点当前页也回调（G-5 用来回顶）。
                            if (i != tab) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTab(i)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Glyph(kinds[i], if (on) BlueHi else Muted, 20.dp)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            label, fontSize = 11.sp,
                            color = if (on) BlueHi else Muted,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }
        Orb(Modifier.align(Alignment.CenterEnd), orb, onOrbClick, onOrbAction)
    }
}

/**
 * 新建球：短按 = 底部 Sheet；长按 380ms = 扇形两项。
 * 扇形**从下到上**排列，第 0 项最靠近球（照 FluxDown 的 DockGeometry 口径）：
 *   下面 = 浏览文件导入电子书，上面 = 直接拿剪贴板文本去合成。
 * 手指滑过命中项 tick，在项上松手 confirm，落空收起。
 */
@Composable
private fun Orb(
    modifier: Modifier,
    state: OrbState,
    onClick: () -> Unit,
    onAction: (Int) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    Box(
        modifier.size(62.dp)
            .clip(CircleShape)
            .background(Blue)
            .border(0.5.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var up: PointerInputChange? = null
                    var held = true
                    withTimeoutOrNull(380L) {
                        up = waitForUpOrCancellation()
                        held = false
                    }
                    if (!held) {
                        up?.let {
                            it.consume()
                            onClick()
                        }
                        return@awaitEachGesture
                    }
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    state.fanOpen = true
                    state.hot = -1
                    val lowEdge = with(density) { (-70).dp.toPx() }
                    val nearEdge = with(density) { (-14).dp.toPx() }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val y = change.position.y
                        val idx = when {
                            y < lowEdge -> 1   // 上面：粘贴去合成
                            y < nearEdge -> 0  // 下面：浏览文件
                            else -> -1
                        }
                        if (idx != state.hot) {
                            state.hot = idx
                            if (idx >= 0) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        change.consume()
                        if (!change.pressed) {
                            if (idx >= 0) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onAction(idx)
                            }
                            break
                        }
                    }
                    state.fanOpen = false
                    state.hot = -1
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Glyph(GlyphKind.PLUS, Color.White, 24.dp)
    }
}

/** 扇形层必须放在应用最上层（所有页面之后）。 */
@Composable
fun OrbFanLayer(state: OrbState, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = state.fanOpen,
        enter = slideInVertically { it / 3 },
        exit = slideOutVertically { it / 3 },
        modifier = modifier
    ) {
        Box(
            Modifier.fillMaxSize().navigationBarsPadding()
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f)))
            FanItem(
                Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 152.dp),
                "粘贴去合成", GlyphKind.CLIPBOARD, state.hot == 1
            )
            FanItem(
                Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 92.dp),
                "浏览文件 · 导入电子书", GlyphKind.FILE, state.hot == 0
            )
        }
    }
}

@Composable
private fun FanItem(modifier: Modifier, label: String, kind: GlyphKind, hot: Boolean) {
    Row(
        modifier.height(52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(if (hot) BlueLo else MaterialTheme.colorScheme.surface)
            .border(0.5.dp, if (hot) Blue else Hair, RoundedCornerShape(26.dp))
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Glyph(kind, if (hot) BlueHi else Muted, 20.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            color = if (hot) BlueHi else MaterialTheme.colorScheme.onSurface
        )
    }
}

/** 短按球弹出的底部输入页：输入框 + 一键粘贴 + 清除 + 合成（空壳占位）。 */
@Composable
fun ComposeSheet(
    open: Boolean,
    onClose: () -> Unit,
    onToast: (String) -> Unit,
    prefill: String = "",
) {
    var text by remember { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(prefill) {
        if (prefill.isNotBlank()) text = prefill
    }
    AnimatedVisibility(
        visible = open,
        enter = slideInVertically { it },
        exit = slideOutVertically { it }
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable { onClose() }
            )
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    // 键盘弹出时输入框跟着上移，不被盖住；底部避开三键导航
                    .navigationBarsPadding().imePadding()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(20.dp)
            ) {
                Box(
                    Modifier.width(36.dp).height(4.dp)
                        .clip(CircleShape).background(Hair)
                        .align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("念一段", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.weight(1f))
                    Text("${text.length} 字", fontSize = 12.sp, color = Muted)
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().height(180.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, Hair, RoundedCornerShape(16.dp))
                ) {
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        textStyle = TextStyle(fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface),
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxSize()) {
                                if (text.isEmpty()) {
                                    Text("粘贴或输入要念的正文", fontSize = 15.sp, color = Muted)
                                }
                                inner()
                            }
                        }
                    )
                }
                Spacer(Modifier.height(14.dp))
                val clipboard = LocalClipboardManager.current
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SmallPill("粘贴") {
                        val got = clipboard.getText()?.text.orEmpty()
                        if (got.isNotBlank()) text = got else onToast("剪贴板里没有文字")
                    }
                    Spacer(Modifier.width(8.dp))
                    SmallPill("清除") { text = "" }
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.clip(RoundedCornerShape(20.dp))
                            .background(Blue)
                            .clickable {
                                onToast(if (text.isBlank()) "先放点文字进来" else "空壳：合成能力在 G-2 接入")
                            }
                            .padding(horizontal = 24.dp, vertical = 11.dp)
                    ) {
                        Text("合成", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = Color.White)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
fun SmallPill(label: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(18.dp))
            .background(BlueLo)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(label, fontSize = 13.sp, color = BlueHi, fontWeight = FontWeight.Medium)
    }
}

/** 长按扇形「下面」那项进入的独立入口：浏览文件 → 导入电子书（空壳占位）。 */
@Composable
fun BrowseOverlay(open: Boolean, onClose: () -> Unit, onToast: (String) -> Unit) {
    if (!open) return
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("导入电子书", fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(0.5.dp, Hair, RoundedCornerShape(16.dp))
                        .clickable { onClose() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) { Text("返回", fontSize = 13.sp, color = Muted) }
            }
            Spacer(Modifier.height(24.dp))
            SoftCardPlaceholder()
            Spacer(Modifier.height(20.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(Blue)
                    .clickable { onToast("空壳：文件选择器在 G-2 接入") }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("浏览文件", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = Color.White)
            }
            Spacer(Modifier.height(10.dp))
            Text("支持 txt / epub；导入后书本页会出现这本书。", fontSize = 12.sp, color = Muted)
        }
    }
}

@Composable
private fun SoftCardPlaceholder() {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.5.dp, Hair, RoundedCornerShape(20.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Glyph(GlyphKind.FILE, BlueHi, 40.dp)
        Spacer(Modifier.height(12.dp))
        Text("从这里挑一本书", fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(6.dp))
        Text("空壳阶段不读文件、不建书；G-2 接系统文件选择器，G-3 接切分。",
            fontSize = 12.sp, color = Muted)
    }
}

/** 右上角进入的全屏播放器（空壳占位，G-6 接真实播放队列）。 */
@Composable
fun PlayerOverlay(open: Boolean, onClose: () -> Unit, onToast: (String) -> Unit) {
    if (!open) return
    Box(Modifier.fillMaxSize().background(PaperDark.copy(alpha = 0.98f))) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("播放器", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = InkDark)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(16.dp))
                        .background(CardDark)
                        .clickable { onClose() }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) { Text("关闭", fontSize = 13.sp, color = InkDark) }
            }
            Spacer(Modifier.height(72.dp))
            Text("《还没有在播放》", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = InkDark)
            Spacer(Modifier.height(8.dp))
            Text("空壳：G-6 接真实播放队列与章音频", fontSize = 13.sp, color = Muted)
            Spacer(Modifier.height(36.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(CardDark))
            Spacer(Modifier.height(36.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(CardDark)
                    .clickable { onToast("空壳：上一章") }, contentAlignment = Alignment.Center) {
                    Glyph(GlyphKind.PREV, InkDark, 22.dp)
                }
                Box(Modifier.size(68.dp).clip(CircleShape).background(Blue)
                    .clickable { onToast("空壳：播放 / 暂停") }, contentAlignment = Alignment.Center) {
                    Glyph(GlyphKind.PLAY, Color.White, 28.dp)
                }
                Box(Modifier.size(48.dp).clip(CircleShape).background(CardDark)
                    .clickable { onToast("空壳：下一章") }, contentAlignment = Alignment.Center) {
                    Glyph(GlyphKind.NEXT, InkDark, 22.dp)
                }
            }
        }
    }
}
