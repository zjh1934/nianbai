package io.github.zjh1934.nianbai.ui

import io.github.zjh1934.nianbai.core.derive.NbDerive
import io.github.zjh1934.nianbai.core.derive.BookEntry
import io.github.zjh1934.nianbai.core.derive.NbTask
import io.github.zjh1934.nianbai.core.tts.VoiceModes
import io.github.zjh1934.nianbai.core.audio.PlaybackUi
import androidx.compose.material3.Slider

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** 书名与进度都来自 NbState.books / activeBook 与 NbDerive，卡内不写死任何演示值。 */

/** 扇形动作：按从下到上排列，第 0 项最靠近球（照 FluxOrbAction 口径）。 */
data class OrbAction(val kind: GlyphKind, val label: String)

/**
 * 球与扇形层共享的状态。照 FluxOrbState：球的**根坐标矩形**、扇形层原点、
 * 每项的命中矩形都由布局阶段写入；命中判定用 Rect.contains，不是靠 y 阈值猜。
 */
class OrbState {
    var fanOpen: Boolean by mutableStateOf(false)
        internal set
    var hotIndex: Int by mutableIntStateOf(-1)
        internal set
    internal var orbRect: Rect by mutableStateOf(Rect.Zero)
    internal var actions: List<OrbAction> by mutableStateOf(emptyList())
    internal var layerOrigin: Offset = Offset.Zero
    internal var itemRects: List<Rect> = emptyList()

    internal fun hitTest(root: Offset): Int {
        for (i in itemRects.indices) if (itemRects[i].contains(root)) return i
        return -1
    }
}

@Composable
fun rememberOrbState(): OrbState = remember { OrbState() }

/**
 * 顶部条：左上角是**下载器同款主机胶囊**（在线圆点 + 名称 + ⌄，30dp 玻璃胶囊）。
 * 常规页点一下弹「切换来源」；**调音台页**同一个胶囊改成「音色模式」，弹三模式 Sheet
 * （用户 0.7.5：调音台那三个字的标题收进左上角，用这里切三种调音方式）。
 * 不写「下载」那种多余大标题。常规页右上角是「停止 ⇄ 继续」，调音台页换成「保存」。
 * 播放器只在第 3 个 Tab，顶栏没有播放器入口，也没有全屏播放器覆盖层。
 */
@Composable
fun AppTopBar(
    scope: String,
    bookTitle: String = "",
    onScopeClick: () -> Unit,
    stopped: Boolean,
    onToggleStop: () -> Unit,
    modifier: Modifier = Modifier,
    modeLabel: String? = null,
    saveMode: Boolean = false,
    onSave: () -> Unit = {},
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
            // 电子书来源直接显示书名：书名归「切换来源」管，胶囊就是它的入口
            // 调音台页：同一个胶囊承载三种音色模式，页面里不再写第二个标题
            Text(modeLabel ?: if (scope == "电子书") (bookTitle.ifBlank { "还没有导入的书" }) else scope,
                fontSize = 13.sp, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Glyph(GlyphKind.ARROW_DOWN, Muted, 14.dp)
        }
        Spacer(Modifier.weight(1f))
        // 常规页：停止 / 继续；调音台页：保存当前调音台草稿（用户 0.7.5）。
        Box(
            Modifier.height(30.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, Blue, CircleShape)
                .clickable { if (saveMode) onSave() else onToggleStop() }
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(if (saveMode) GlyphKind.CHECK else if (stopped) GlyphKind.PLAY else GlyphKind.PAUSE,
                    BlueHi, 14.dp)
                Spacer(Modifier.width(6.dp))
                Text(if (saveMode) "保存" else if (stopped) "继续" else "停止", fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold, color = BlueHi)
            }
        }
    }
}

/**
 * 下载器 `HostSwitchSheet` 的同构实现：
 * 标题 + 一张卡（每行：图标 / 名称 / 副标题 / 在线点 + 勾，当前项蓝底选中）。点某行＝切换并收起。
 */
@Composable
fun ScopeSwitchSheet(
    open: Boolean,
    scope: String,
    scopes: List<String>,
    onScope: (String) -> Unit,
    onClose: () -> Unit,
    books: List<BookEntry> = emptyList(),
    activeBook: String = "",
    onBook: (String) -> Unit = {},
    bookProgress: Float = 0f,
    onImportBook: () -> Unit = {},
    onOpenBook: (String) -> Unit = {},
) {
    // 与短按输入页一致：遮罩原地淡入淡出，只有面板滑入滑出。
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = open,
            enter = androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut()
        ) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable { onClose() }
            )
        }
        AnimatedVisibility(
            visible = open,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                Modifier.fillMaxWidth()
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("切换来源", fontSize = 21.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f))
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
                        "输入朗读" to "手动输入的一段文字",
                        "电子书" to "导入的书本章节",
                        "远端请求" to "跨网中继",
                        "局域网请求" to "局域网网关"
                    )
                    scopes.forEachIndexed { i, s ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
                        val on = s == scope
                        // 电子书这一项承载具体书名，书名下面再挂一层整本合成进度（纯条、无数字）
                        val isBook = s == "电子书"
                        Column(
                            Modifier.fillMaxWidth()
                                .height(if (isBook) 80.dp else 66.dp)
                                .background(nbSelectionBg(on))
                                .clickable { onScope(s); onClose() }
                                .padding(horizontal = 14.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().height(66.dp),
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
                                    Text(if (isBook) (activeBook.ifBlank { "还没有导入的书" }) else s,
                                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                                    subtitles[s]?.let {
                                        Spacer(Modifier.height(2.dp))
                                        Text(it, fontSize = 12.sp, color = Muted)
                                    }
                                }
                                if (on) {
                                    Box(Modifier.size(7.dp).clip(CircleShape).background(Good))
                                    Spacer(Modifier.width(10.dp))
                                    Glyph(GlyphKind.CHECK, BlueHi, 20.dp)
                                }
                            }
                            if (isBook) {
                                Spacer(Modifier.weight(1f))
                                // 书名底下的一层：整本合成进度，纯进度条，不标百分比/段数
                                Box(
                                    Modifier.fillMaxWidth().height(4.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surface)
                                ) {
                                    Box(Modifier.fillMaxWidth(bookProgress.coerceIn(0f, 1f)).height(4.dp)
                                        .clip(CircleShape).background(Blue))
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }
                // v0.3.0 · 已导入的书都挂在「切换来源」这一条链路上，点一本就切书。
                if (isBookScopeSelected(scope) || books.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("书架 · ${books.size} 本", fontSize = 12.sp, color = Muted,
                        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(0.5.dp, Hair, RoundedCornerShape(18.dp))) {
                        books.forEachIndexed { i, b ->
                            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
                            Row(Modifier.fillMaxWidth().height(48.dp)
                                .background(if (b.title == activeBook) BlueLo else Color.Transparent)
                                .clickable { onBook(b.title); onScope("电子书"); onClose() }
                                .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Glyph(GlyphKind.FILE, Muted, 18.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(b.title, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f), maxLines = 1)
                                Text("${b.chapterCount} 章", fontSize = 12.sp, color = Muted)
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.clip(RoundedCornerShape(9.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .clickable { onClose(); onBook(b.title); onOpenBook(b.title) }
                                    .padding(horizontal = 9.dp, vertical = 5.dp)) {
                                    Text("目录", fontSize = 12.sp, color = BlueHi)
                                }
                                if (b.title == activeBook) Glyph(GlyphKind.CHECK, BlueHi, 16.dp)
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(44.dp).clickable { onImportBook(); onClose() }
                            .padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                            Text("＋ 导入新书", fontSize = 12.sp, color = BlueHi)
                        }
                    }
                }
            }
        }
    }
}

private fun isBookScopeSelected(scope: String) = scope == "电子书"

/**
 * 0.7.5 · 调音台左上角胶囊弹出的三模式 Sheet。
 * 只列模式名与勾，不写说明句（用户：这一页多余的字不少）。
 * 点一行即切模式并即时写入真值，页面主体立刻换成那一套调音方式。
 */
@Composable
fun VoiceModeSwitchSheet(
    open: Boolean,
    mode: String,
    onMode: (String) -> Unit,
    onClose: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = open,
            enter = androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut()
        ) {
            Box(Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable { onClose() })
        }
        AnimatedVisibility(
            visible = open,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .navigationBarsPadding().imePadding()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 18.dp)
            ) {
                Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(Hair)
                    .align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("音色模式", fontSize = 21.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Box(Modifier.size(34.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.background)
                        .border(0.5.dp, Hair, CircleShape)
                        .clickable { onClose() }, contentAlignment = Alignment.Center) {
                        Text("×", fontSize = 20.sp, color = Muted)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Column(Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .border(0.5.dp, Hair, RoundedCornerShape(18.dp))) {
                    VoiceModes.ALL.forEachIndexed { i, m ->
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
                        val on = m.id == mode
                        Row(Modifier.fillMaxWidth().height(58.dp)
                            .background(nbSelectionBg(on))
                            .clickable { onMode(m.id); onClose() }
                            .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(m.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f), maxLines = 1)
                            if (on) Glyph(GlyphKind.CHECK, BlueHi, 20.dp)
                        }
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
    val labels = listOf("合成", "调音台", "播放器", "更多")
    val kinds = listOf(GlyphKind.HOME, GlyphKind.MIXER, GlyphKind.PLAY, GlyphKind.MORE)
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
                        .background(nbSelectionBg(on))
                        .border(if (on && LocalNbDark.current) 1.dp else 0.dp,
                            if (on && LocalNbDark.current) Blue else Color.Transparent,
                            CircleShape)
                        .clickable {
                            // 换到别的页才 tick；点当前页也回调（G-5 用来回顶）。
                            if (i != tab) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTab(i)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Glyph(kinds[i], nbSelectionFg(on), 20.dp)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            label, fontSize = 12.sp,
                            color = nbSelectionFg(on),
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }
        // 从下到上：第 0 项最靠近球 = 浏览文件；第 1 项在上 = 粘贴去合成。
        val orbActions = listOf(
            OrbAction(GlyphKind.FILE, "浏览文件 · 导入电子书"),
            OrbAction(GlyphKind.CLIPBOARD, "粘贴去合成")
        )
        Orb(Modifier.align(Alignment.CenterEnd), orb, orbActions, onOrbClick, onOrbAction)
    }
}

/**
 * 新建球：短按 = 底部 Sheet；按住 380ms = 扇形展开（FluxOrb 同构）。
 *
 * 与旧版的关键差别：
 * - 命中用 `LayoutCoordinates.localToRoot` 转成根坐标，再和扇形层布局阶段写下的
 *   `itemRects` 做 `Rect.contains` 判定（x/y 都管）；旧版只拿球局部 y 和两个硬编码阈值猜，
 *   一旦三键导航 / 键盘把球顶上去，画出来的项和判据就对不上。
 * - 扇形项位置由自定义 `Layout` 按 `orbRect` 实算（右缘对齐球右缘、球上方 14dp 起、间距 60dp），
 *   旧版是 `padding(bottom = 92/152)` 拍脑袋常数，与球没有坐标关联。
 * - `try/finally` 保证手势被取消时也一定收起扇形（旧版会卡在展开态）。
 * - 球体按压缩放 / 展开放大 / `+` 旋转 135°、遮罩吞事件、读屏 customActions。
 */
@Composable
private fun Orb(
    modifier: Modifier,
    state: OrbState,
    actions: List<OrbAction>,
    onClick: () -> Unit,
    onAction: (Int) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val onClickState = rememberUpdatedState(onClick)
    val onActionState = rememberUpdatedState(onAction)
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val fanEnabled = actions.isNotEmpty()
    SideEffect { state.actions = actions }
    var pressed by remember { mutableStateOf(false) }

    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "orbPress"
    )
    val openScale by animateFloatAsState(
        targetValue = if (state.fanOpen) 1.06f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "orbOpen"
    )
    val rotation by animateFloatAsState(
        targetValue = if (state.fanOpen) 135f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "orbRotate"
    )

    Box(
        modifier.size(62.dp)
            .onGloballyPositioned {
                coords[0] = it
                state.orbRect = it.boundsInRoot()
            }
            .semantics {
                role = Role.Button
                this.contentDescription = "新建：点按输入，长按展开两个入口"
                onClick { onClickState.value(); true }
                if (fanEnabled) {
                    customActions = actions.mapIndexed { i, a ->
                        CustomAccessibilityAction(a.label) { onActionState.value(i); true }
                    }
                }
            }
            .graphicsLayer {
                val sc = pressScale * openScale
                scaleX = sc; scaleY = sc
            }
            .clip(CircleShape)
            .background(Blue)
            .border(0.5.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            .pointerInput(fanEnabled) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    try {
                        if (!fanEnabled) {
                            val up = waitForUpOrCancellation()
                            if (up != null) { up.consume(); onClickState.value() }
                            return@awaitEachGesture
                        }
                        var up: PointerInputChange? = null
                        var held = true
                        withTimeoutOrNull(380L) {
                            up = waitForUpOrCancellation()
                            held = false
                        }
                        if (!held) {
                            up?.let { it.consume(); onClickState.value() }
                            return@awaitEachGesture
                        }
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        state.hotIndex = -1
                        state.fanOpen = true
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val root = coords[0]?.takeIf { it.isAttached }?.localToRoot(change.position)
                            val hot = if (root == null) -1 else state.hitTest(root)
                            if (hot != state.hotIndex) {
                                state.hotIndex = hot
                                if (hot >= 0) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            change.consume()
                            if (!change.pressed) {
                                if (hot >= 0) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onActionState.value(hot)
                                }
                                break
                            }
                        }
                    } finally {
                        // 旧版没有 finally：手势被系统打断时扇形会永远卡在展开态。
                        pressed = false
                        state.fanOpen = false
                        state.hotIndex = -1
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(24.dp).graphicsLayer { rotationZ = rotation },
            contentAlignment = Alignment.Center
        ) {
            Glyph(GlyphKind.PLUS, Color.White, 24.dp)
        }
    }
}

/**
 * 扇形层：必须放在应用最上层。**不套 navigationBarsPadding** ——
 * 位置完全由球的根坐标决定，加 padding 会让画出来的项和手势判据脱钩（旧版真 bug）。
 */
@Composable
fun OrbFanLayer(state: OrbState, modifier: Modifier = Modifier) {
    // 退出动画期间仍组合（照 FluxOrbFanLayer 的 composed），松手瞬间不硬闪。
    var composed by remember { mutableStateOf(false) }
    LaunchedEffect(state.fanOpen) {
        if (state.fanOpen) composed = true
        else { delay(200L); composed = false }
    }
    if (!composed) return              // 未展开时完全不占组合
    val scrim by animateFloatAsState(
        targetValue = if (state.fanOpen) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "fanScrim"
    )
    val actions = state.actions
    Box(
        modifier.fillMaxSize()
            .onGloballyPositioned { state.layerOrigin = it.positionInRoot() }
            .clearAndSetSemantics { }
    ) {
        // 遮罩吞掉所有指针事件，防止穿透点到下层页面（旧版没有，能点穿）。
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = scrim.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = 0.22f))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
        )
        Layout(
            content = {
                actions.forEachIndexed { i, a ->
                    FanItem(index = i, action = a, hot = state.hotIndex == i, open = state.fanOpen)
                }
            },
            modifier = Modifier.fillMaxSize()
        ) { measurables, constraints ->
            val h = 52.dp.roundToPx()
            val spacing = 60.dp.roundToPx()
            val above = 14.dp.roundToPx()
            val orb = state.orbRect
            val origin = state.layerOrigin
            val placeables = measurables.map {
                it.measure(Constraints(minHeight = h, maxHeight = h, maxWidth = constraints.maxWidth))
            }
            layout(constraints.maxWidth, constraints.maxHeight) {
                val rects = ArrayList<Rect>(placeables.size)
                placeables.forEachIndexed { i, p ->
                    val x = (orb.right - origin.x - p.width).toInt()
                    val y = (orb.top - origin.y - above - i * spacing - h).toInt()
                    p.place(x, y)
                    rects.add(Rect(Offset(x + origin.x, y + origin.y),
                        Size(p.width.toFloat(), h.toFloat())))
                }
                state.itemRects = rects
            }
        }
    }
}

@Composable
private fun FanItem(index: Int, action: OrbAction, hot: Boolean, open: Boolean) {
    // 每项各自弹簧入场 + 30ms 错峰（旧版是整个层一起 slideIn）。
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(30L * index)
        shown = true
    }
    val enter by animateFloatAsState(
        targetValue = if (shown && open) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "fanItem"
    )
    Row(
        Modifier.height(52.dp)
            .graphicsLayer {
                val e = enter.coerceIn(0f, 1f)
                alpha = e
                translationY = (60 + 30 * index).dp.toPx() * (1f - e)
                val sc = 0.5f + 0.5f * e
                scaleX = sc; scaleY = sc
            }
            .clip(RoundedCornerShape(26.dp))
            .background(if (hot) BlueLo else MaterialTheme.colorScheme.surface)
            .border(0.5.dp, if (hot) Blue else Hair, RoundedCornerShape(26.dp))
            .padding(start = 8.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape)
                .background(if (hot) Blue else MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Glyph(action.kind, if (hot) Color.White else Muted, 20.dp)
        }
        Spacer(Modifier.width(10.dp))
        Text(
            action.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            color = if (hot) BlueHi else MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * 短按球弹出的输入页。
 * 遮罩与 Sheet 各自独立动画：遮罩淡入淡出，Sheet 从底部滑入滑出 —— 遮罩不再跟着整层
 * 一起滑，下拽时上面不会多出一条半透明层。高度由内容决定，贴底。
 */
@Composable
fun ComposeSheet(
    open: Boolean,
    onClose: () -> Unit,
    onToast: (String) -> Unit,
    prefill: String = "",
    onSubmit: (String) -> Unit = {},
) {
    var generation by remember { mutableIntStateOf(0) }
    var wasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(open) {
        if (open && !wasOpen) generation++
        wasOpen = open
    }
    Box(Modifier.fillMaxSize()) {
        // 遮罩：只做淡入淡出，不随 Sheet 位移。
        AnimatedVisibility(
            visible = open,
            enter = androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut()
        ) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .clickable { onClose() }
            )
        }
        // Sheet：只滑自己，遮罩留在原地。
        AnimatedVisibility(
            visible = open,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            key(generation) {
                ComposeSheetBody(onClose = onClose, onToast = onToast, prefill = prefill, onSubmit = onSubmit)
            }
        }
    }
}

@Composable
private fun ComposeSheetBody(onClose: () -> Unit, onToast: (String) -> Unit, prefill: String, onSubmit: (String) -> Unit) {
    var text by remember { mutableStateOf(prefill) }
    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current
    val dismissPx = with(density) { 90.dp.toPx() }
    val rawDrag = remember { mutableFloatStateOf(0f) }
    val dragState = rememberDraggableState { rawDrag.floatValue += it }

    Column(
        Modifier.fillMaxWidth().fillMaxHeight(0.75f)
            .navigationBarsPadding().imePadding()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .offset { IntOffset(0, rawDrag.floatValue.coerceAtLeast(0f).toInt()) }
    ) {
        // 把手 + 标题 + 关闭（可下拉区域）
        Column(
            Modifier.draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                onDragStopped = {
                    if (rawDrag.floatValue > dismissPx) onClose()
                    rawDrag.floatValue = 0f
                }
            )
        ) {
            Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(38.dp).height(4.dp).clip(CircleShape).background(Hair))
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("粘贴朗读", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(36.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.background)
                        .border(0.5.dp, Hair, CircleShape)
                        .clickable { onClose() },
                    contentAlignment = Alignment.Center
                ) { Text("×", fontSize = 20.sp, color = Muted) }
            }
        }
        // 输入框：无 label、无字数、无说明文字
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.background)
                .border(1.dp, if (text.isEmpty()) Hair else Blue.copy(alpha = 0.5f),
                    RoundedCornerShape(16.dp))
        ) {
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxSize().padding(14.dp),
                textStyle = TextStyle(fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth()) {
                        if (text.isEmpty()) Text("粘贴或输入文字", fontSize = 15.sp, color = Muted)
                        inner()
                    }
                }
            )
        }
        Spacer(Modifier.height(16.dp))
        // 吸底操作行：粘贴图标 / 删除图标 / 合成
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconAction(GlyphKind.CLIPBOARD, "粘贴") {
                val got = clipboard.getText()?.text.orEmpty()
                if (got.isNotBlank()) {
                    text = if (text.isBlank()) got else text + "\n" + got
                    onToast("已粘贴 ${got.length} 字")
                } else onToast("剪贴板里没有文字")
            }
            IconAction(GlyphKind.TRASH, "清空") { text = "" }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(24.dp))
                    .background(Blue)
                    .clickable {
                        if (text.isBlank()) onToast("先放点文字进来")
                        else { onSubmit(text); onClose() }
                    }
                    .padding(horizontal = 28.dp, vertical = 12.dp)
            ) {
                Text("合成", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = Color.White)
            }
        }
    }
}

/** 圆形图标按钮：48dp 触达、读屏带名称。底部操作行用。 */
@Composable
private fun IconAction(kind: GlyphKind, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp)
            .clip(CircleShape)
            .background(BlueLo)
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Glyph(kind, BlueHi, 20.dp)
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

/** 长按扇形「下面」那项进入的独立入口：浏览文件 → 导入电子书（系统文件选择器）。 */
@Composable
fun BrowseOverlay(
    open: Boolean,
    onClose: () -> Unit,
    onToast: (String) -> Unit,
    onPick: () -> Unit = {},
    books: List<BookEntry> = emptyList(),
    onOpenBook: (String) -> Unit = {},
) {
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
            Spacer(Modifier.height(20.dp))
            // v0.6.0 · 不再是空壳占位：列出已导入的书、章数、进目录页。
            SoftCard(Modifier.fillMaxWidth()) {
                Text("书架（${books.size} 本）", fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                if (books.isEmpty()) {
                    Text("还没有导入过书。点下面「浏览文件」挑一本 txt / epub。",
                        fontSize = 12.sp, color = Muted)
                } else books.forEach { b ->
                    Row(Modifier.fillMaxWidth().clickable { onClose(); onOpenBook(b.title) }
                        .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Glyph(GlyphKind.FILE, BlueHi, 18.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(b.title, fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                            Text("${b.chapterCount} 章 · ${java.text.SimpleDateFormat("MM-dd",
                                java.util.Locale.US).format(java.util.Date(b.importedAt))} 导入",
                                fontSize = 12.sp, color = Muted)
                        }
                        Text("目录 ›", fontSize = 12.sp, color = BlueHi)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(Blue)
                    .clickable { onPick() }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("浏览文件", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = Color.White)
            }
        }
    }
}

/** 底部第 3 个 Tab：播放器整页铺开，播放已完成块的 WAV 队列。 */
/** ③ 播放器 Tab：三态 / 倍速 / 进度 / 断点续听 / 播放列表，全部读同一份 PlaybackUi。 */
@Composable
fun PlayerPage(
    d: NbDerive,
    ui: PlaybackUi,
    onPlayAll: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeek: (Long) -> Unit,
    onMode: (Int) -> Unit,
    onSpeed: (Float) -> Unit,
    onToast: (String) -> Unit,
    onJump: (Int) -> Unit = {},
    sleepMinutes: Int = 0,
    sleepLeftMs: Long = 0L,
) {
    val tracks = d.tasks.flatMap { t ->
        if (t.mergedWav != null) listOf(t.title)
        else t.segs.mapIndexedNotNull { i, g -> if (g.wav != null) "${t.title} · 第 ${i + 1} 块" else null }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp).padding(bottom = 96.dp)) {
        Spacer(Modifier.height(12.dp))
        Text("播放器", fontSize = 20.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(40.dp))
        Text(ui.label.ifBlank { "《还没有在播放》" }, fontSize = 20.sp,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Text(if (tracks.isEmpty()) "还没有合成好的音频块" else "${tracks.size} 块音频就绪 · 章成品优先",
            fontSize = 12.sp, color = Muted)
        Spacer(Modifier.height(24.dp))
        Slider(
            value = if (ui.durationMs > 0) (ui.positionMs.toFloat() / ui.durationMs).coerceIn(0f, 1f) else 0f,
            onValueChange = { onSeek((it * ui.durationMs).toLong()) },
            modifier = Modifier.fillMaxWidth()
        )
        Row(Modifier.fillMaxWidth()) {
            Text(mmss(ui.positionMs), fontSize = 12.sp, color = Muted, modifier = Modifier.weight(1f))
            Text(mmss(ui.durationMs), fontSize = 12.sp, color = Muted)
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background)
                .clickable { onPrev() }, contentAlignment = Alignment.Center) {
                Glyph(GlyphKind.PREV, MaterialTheme.colorScheme.onSurface, 20.dp)
            }
            Box(Modifier.size(66.dp).clip(CircleShape).background(Blue)
                .clickable { if (tracks.isEmpty()) onToast("还没有音频") else if (ui.playing) onPause() else if (ui.index >= 0) onResume() else onPlayAll() },
                contentAlignment = Alignment.Center) {
                Glyph(if (ui.playing) GlyphKind.PAUSE else GlyphKind.PLAY, Color.White, 26.dp)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background)
                .clickable { onNext() }, contentAlignment = Alignment.Center) {
                Glyph(GlyphKind.NEXT, MaterialTheme.colorScheme.onSurface, 20.dp)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background)
                .clickable { onStop() }, contentAlignment = Alignment.Center) {
                Glyph(GlyphKind.TRASH, Muted, 18.dp)
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            listOf("顺序", "随机", "循环").forEachIndexed { i, n ->
                Box(Modifier.padding(end = 6.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (ui.mode == i) BlueLo else MaterialTheme.colorScheme.background)
                    .clickable { onMode(i) }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(n, fontSize = 12.sp, color = if (ui.mode == i) BlueHi else Muted)
                }
            }
            Spacer(Modifier.weight(1f))
            listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { v ->
                Box(Modifier.padding(start = 4.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (ui.speed == v) BlueLo else MaterialTheme.colorScheme.background)
                    .clickable { onSpeed(v) }.padding(horizontal = 7.dp, vertical = 6.dp)) {
                    Text("${v}×", fontSize = 12.sp, color = if (ui.speed == v) BlueHi else Muted)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (sleepMinutes > 0) {
            val left = sleepLeftMs / 1000
            Text("睡眠定时 %02d:%02d 后暂停".format(left / 60, left % 60),
                fontSize = 12.sp, color = BlueHi)
            Spacer(Modifier.height(8.dp))
        }
        SmallPill("从头播放全部") { if (tracks.isEmpty()) onToast("还没有音频") else onPlayAll() }
        Spacer(Modifier.height(16.dp))
        Text("播放列表", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        tracks.take(30).forEachIndexed { i, name ->
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onJump(i) }, verticalAlignment = Alignment.CenterVertically) {
                Text(if (i == ui.index) "▶" else "${i + 1}", fontSize = 12.sp,
                    color = if (i == ui.index) BlueHi else Muted, modifier = Modifier.width(28.dp))
                Text(name, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f), maxLines = 1)
            }
        }
    }
}

private fun mmss(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(s / 60, s % 60)
}

/**
 * 通用文本浮层：点音频小块看该块正文 / 运行日志筛选 / 关于与更新结果共用。
 * 遮罩原地淡入、只有面板滑，不做整屏跟随动画。
 */
@Composable
fun SimpleOverlay(
    open: Boolean,
    title: String,
    body: String,
    onClose: () -> Unit,
    onCopy: (String) -> Unit = {},
    copyLabel: String = "复制",
) {
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = open, enter = androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)).clickable { onClose() })
        }
        AnimatedVisibility(visible = open, enter = slideInVertically { it },
            exit = slideOutVertically { it }, modifier = Modifier.align(Alignment.BottomCenter)) {
            Column(Modifier.fillMaxWidth().heightIn(max = 520.dp)
                .navigationBarsPadding().imePadding()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 18.dp)) {
                Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(Hair)
                    .align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Box(Modifier.size(32.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.background)
                        .clickable { onClose() }, contentAlignment = Alignment.Center) {
                        Text("×", fontSize = 18.sp, color = Muted)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    Text(body, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 20.sp)
                }
                Spacer(Modifier.height(12.dp))
                SmallPill(copyLabel) { onCopy(body) }
            }
        }
    }
}


/**
 * v0.4.0 · 全局迷你播放条（对照老听本 PlayerSheet 常驻条语义，按声册形态收成一条）。
 * 不占底部坞的高度：覆盖在坞上方，有点播历史才出现；点条跳播放器 Tab，
 * 右侧就地播/暂停/下一首。下滑收起交给点 ×，不做整屏跟手动画（那是播放器页的事）。
 */
@Composable
fun MiniPlayerBar(
    ui: PlaybackUi,
    show: Boolean = true,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = show && ui.total > 0,
        enter = slideInVertically { it } + androidx.compose.animation.fadeIn(),
        exit = slideOutVertically { it } + androidx.compose.animation.fadeOut(),
        modifier = modifier
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(0.5.dp, Hair, RoundedCornerShape(16.dp))
                .clickable { onOpen() }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(BlueLo),
                contentAlignment = Alignment.Center) {
                Glyph(if (ui.playing) GlyphKind.PAUSE else GlyphKind.PLAY, BlueHi, 15.dp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(ui.label.ifBlank { "还没有在播放" }, fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                Text("${ui.index + 1} / ${ui.total} · ${mmss(ui.positionMs)} / ${mmss(ui.durationMs)}",
                    fontSize = 12.sp, color = Muted, maxLines = 1)
            }
            Box(Modifier.size(32.dp).clip(CircleShape)
                .clickable { onPlayPause() }, contentAlignment = Alignment.Center) {
                Glyph(if (ui.playing) GlyphKind.PAUSE else GlyphKind.PLAY, Muted, 16.dp)
            }
            Spacer(Modifier.width(2.dp))
            Box(Modifier.size(32.dp).clip(CircleShape)
                .clickable { onNext() }, contentAlignment = Alignment.Center) {
                Glyph(GlyphKind.NEXT, Muted, 16.dp)
            }
            Spacer(Modifier.width(2.dp))
            Box(Modifier.size(28.dp).clip(CircleShape)
                .clickable { onClose() }, contentAlignment = Alignment.Center) {
                Text("×", fontSize = 15.sp, color = Muted)
            }
        }
    }
}


