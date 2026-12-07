package io.github.zjh1934.nianbai.ui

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
import androidx.compose.foundation.gestures.awaitPointerEventScope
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
import androidx.compose.ui.layout.localToRoot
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
 * 短按球弹出的输入页 —— 照 `FluxSheet(detent = Full)` + `NewDownloadSheet` 的结构：
 * 把手区（可下拉关闭）→ Header（标题 + 副标题 + X）→ 可滚正文（输入框 + 提示）→ **吸底 Footer**（主按钮）。
 *
 * 旧版是一张贴底 wrap 小卡：没有 X、把手不能拖、按钮和输入框挤在一起不滚动、
 * 点遮罩直接丢草稿、关了再开还留着上次的字、没有状态栏内缩。
 */
@Composable
fun ComposeSheet(
    open: Boolean,
    onClose: () -> Unit,
    onToast: (String) -> Unit,
    prefill: String = "",
) {
    var generation by remember { mutableIntStateOf(0) }
    var wasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(open) {
        if (open && !wasOpen) generation++
        wasOpen = open
    }
    AnimatedVisibility(
        visible = open,
        enter = slideInVertically { it },
        exit = slideOutVertically { it }
    ) {
        // 每次从关闭到打开都重建一份表单（照 OpenTracker + key(generation)）。
        key(generation) {
            ComposeSheetBody(onClose = onClose, onToast = onToast, prefill = prefill)
        }
    }
}

@Composable
private fun ComposeSheetBody(onClose: () -> Unit, onToast: (String) -> Unit, prefill: String) {
    var text by remember { mutableStateOf(prefill) }
    var showDiscard by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current
    val dismissPx = with(density) { 90.dp.toPx() }
    val rawDrag = remember { mutableFloatStateOf(0f) }
    val dragState = rememberDraggableState { rawDrag.floatValue += it }

    fun requestClose() {
        if (text.isBlank()) onClose() else showDiscard = true
    }

    Box(Modifier.fillMaxSize()) {
        // 遮罩：吞事件，点一下请求关闭（有草稿先问）。
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = 0.32f))
                .clickable { requestClose() }
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.92f)
                .statusBarsPadding()
                .navigationBarsPadding().imePadding()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(MaterialTheme.colorScheme.surface)
                .offset { IntOffset(0, rawDrag.floatValue.coerceAtLeast(0f).toInt()) }
        ) {
            // ── 把手 + Header：整体可拖动 ──
            Column(
                Modifier.draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    onDragStopped = {
                        if (rawDrag.floatValue > dismissPx) requestClose()
                        rawDrag.floatValue = 0f
                    }
                )
            ) {
                Box(
                    Modifier.fillMaxWidth().height(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.width(38.dp).height(4.dp).clip(CircleShape).background(Hair))
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 22.dp, end = 16.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("念一段", fontSize = 21.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(2.dp))
                        Text("粘贴或输入正文；一行或多段都可以", fontSize = 12.sp, color = Muted)
                    }
                    Box(
                        Modifier.size(36.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.background)
                            .border(0.5.dp, Hair, CircleShape)
                            .clickable { requestClose() },
                        contentAlignment = Alignment.Center
                    ) { Text("×", fontSize = 20.sp, color = Muted) }
                }
            }
            // ── 可滚正文 ──
            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("正文", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Text("${text.length} 字", fontSize = 12.sp, color = Muted)
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 180.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, if (text.isEmpty()) Hair else Blue.copy(alpha = 0.5f),
                            RoundedCornerShape(16.dp))
                ) {
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp).padding(14.dp),
                        textStyle = TextStyle(fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface),
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxWidth()) {
                                if (text.isEmpty()) Text("粘贴或输入要念的正文",
                                    fontSize = 15.sp, color = Muted)
                                inner()
                            }
                        }
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("空壳阶段不接合成；G-2 接 Qwen 引擎后这里会把文字念出来。",
                    fontSize = 12.sp, color = Muted)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SmallPill("粘贴剪贴板") {
                        val got = clipboard.getText()?.text.orEmpty()
                        if (got.isNotBlank()) {
                            text = if (text.isBlank()) got else text + "\n" + got
                            onToast("已粘贴 ${got.length} 字")
                        } else onToast("剪贴板里没有文字")
                    }
                    SmallPill("清空") { text = "" }
                }
                Spacer(Modifier.height(20.dp))
            }
            // ── 吸底 Footer：顶发丝线，不随正文滚走（旧版没有） ──
            Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("改动不会自动保存", fontSize = 11.sp, color = Muted, modifier = Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(24.dp))
                        .background(Blue)
                        .clickable {
                            onToast(if (text.isBlank()) "先放点文字进来" else "空壳：合成能力在 G-2 接入")
                        }
                        .padding(horizontal = 28.dp, vertical = 12.dp)
                ) {
                    Text("合成", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = Color.White)
                }
            }
        }
        // ── 草稿保护：有字时点 X / 遮罩 / 下拉先问 ──
        if (showDiscard) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
                    .clickable { showDiscard = false },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 32.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(0.5.dp, Hair, RoundedCornerShape(20.dp))
                        .padding(20.dp)
                ) {
                    Text("改动还没保存", fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(8.dp))
                    Text("离开会丢掉这次输入的 ${text.length} 字。", fontSize = 13.sp, color = Muted)
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .clickable { showDiscard = false }
                            .padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                            Text("继续编辑", fontSize = 13.sp, color = Muted)
                        }
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                            .background(BlueLo)
                            .clickable { showDiscard = false; onClose() }
                            .padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                            Text("丢弃", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = BlueHi)
                        }
                    }
                }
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
