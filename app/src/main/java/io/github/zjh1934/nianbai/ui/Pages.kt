package io.github.zjh1934.nianbai.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.TransformOrigin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.max
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.drawBehind
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset

@Composable
fun SoftCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.5.dp, Hair, RoundedCornerShape(20.dp))
            .padding(16.dp),
        content = content
    )
}

/**
 * ① 首页：**两个模块物理分开**——列表外钉住的「顶部模块（进度细条 + 分面）」，
 * 和会整个滚走的「内容模块（实时预览大卡 + 任务行）」。
 *
 * 重读 FluxDown `DownloadsScreen.kt` 后补齐上一版漏掉的四件事（这才是「吸附」的本体）：
 * 1. `snapDelta()` + `snapshotFlow { isScrollInProgress }` → **松手二元吸附**：
 *    停在页头与大卡之间时，过半就滚到完全折叠、否则回顶，绝不停在半折叠糊成一团
 * 2. `pin = stripH * collapse()`：细条出现多少，分面吸顶线就下移多少，
 *    **细条和分面是联动的一组顶部模块**，不是两个各自为政的覆盖层
 * 3. `drawBehind { stuck > 0 → 画不透明底 + 底部发丝线 }`：
 *    吸顶后任务行从实底下面穿过，才有「上下两个模块」的硬边界
 * 4. `tailNeed()`：短列表补白，3 条演示任务也能把大卡滚到完全折叠
 *
 * 大卡用 `graphicsLayer` 视差淡出（参考 0.85 系数，保留 0.15 残影缓慢淡出，与细条弹簧入场交叠才自然）。
 * `SwipeRevealCoordinator.nestedScrollConnection` 让列表一滚动就收起所有已展开行。
 *
 * **v0.1.11 修「自然」**：0.1.10 把参考的弹簧机制换成了线性/默认动画——细条 alpha
 * 逐帧线性跟 collapse、snap 用默认 spring、大卡淡出系数被改没、slotY 少基准修正。
 * 这版全部对齐：`TbMotion.page`(420/1.0 临界阻尼) 驱动吸附、`TbMotion.fluid`(380/0.78)
 * + presence 同构驱动细条出入场、大卡 `1f - 0.85f * min(1, s/(0.8h))`、
 * `slotY = offset - origin + topInsetPx`、`pin = topInsetPx + 54dp * collapse`、
 * 吸顶底 8dp 渐入、补白只增不减。
 *
 * 适配（不照搬）：下载器细条是吞吐读数，念白没有下载吞吐 → 正文一行 + 真·纯进度条；
 * 不照搬「下载」大标题与搜索/排序假按钮；右滑＝播放/继续，左滑＝复制文本/删除任务。
 * 四种来源同一套骨架，展开＝全部文本，卡片总高固定。
 */
private val BOOK_TITLE_SP = 20.sp
private val CHAPTER_SP = 15.sp
private val SEG_TEXT_SP = 11.sp
private const val GRID_COLS = 10
private const val DEMO_TOTAL = 76
private const val DEMO_DOING = 10
private val TILE_GAP = 6.dp
private val CARD_H = 264.dp
private val TABS_H = 46.dp
private val STRIP_H = 48.dp

private const val KEY_HERO = "hero"
private const val KEY_TABS = "tabs"
private const val KEY_TAIL = "tail"

/** 演示正文（水浒片段）；真实切块应句读优先、40~50 字为上限，G-3 接引擎时落地。 */
private val DEMO_TEXT = "风雪山神庙那一日，雪下得正紧，林冲把枪挑了酒葫芦踏着碎琼乱玉往东走。" +
    "草厅四下里崩塌了半边，他取了毡笠子戴上，将火炭盖了才推门出去。" +
    "那雪正下得紧，行不上半里多路，看见一座古庙，林冲顶礼道神明庇佑。" +
    "入得庙门，再把门掩上，旁边止有一块大石头，掇将过来靠了门。" +
    "殿上塑着一尊金甲山神，两边一个判官一个小鬼，林冲把枪和酒葫芦放在纸堆上。" +
    "正吃时，只听得外面必必剥剥地爆响，林冲跳起身来就壁缝里看时，只见草料场里火起。"

/** 三项分面：label 与 count 分开渲染，各自着色（参考 `ScopeTabItem`）。 */
private data class Facet(val label: String, val count: Int)
private val FACETS = listOf(Facet("全部", 3), Facet("合成中", 0), Facet("已完成", 3))

/** 首页滚动追踪：照参考 ListTracker，全部在 graphicsLayer / draw 阶段读，不触发重组。 */
@androidx.compose.runtime.Stable
private class HomeScrollTracker(
    private val state: LazyListState,
    private val topInsetPx: Float = 0f,
) {
    var heroHeight = 1f
        private set
    private var restTop = Float.NaN
    private var headerRest = Float.NaN

    private fun atRest() = state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0
    private fun find(key: Any) = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    fun heroScroll(): Float {
        val hero = find(KEY_HERO)
            ?: return if (state.firstVisibleItemIndex >= 1) heroHeight * 3f else 0f
        heroHeight = hero.size.toFloat().coerceAtLeast(1f)
        if (atRest()) restTop = hero.offset.toFloat()
        return if (restTop.isNaN()) 0f else (restTop - hero.offset).coerceAtLeast(0f)
    }

    fun collapse(): Float {
        val h = heroHeight
        return ((heroScroll() - 0.35f * h) / (0.5f * h)).coerceIn(0f, 1f)
    }

    /**
     * 粘性分面占位项当前的屏幕 y；已滚过 → 负无穷，尚未出现 → 正无穷。
     * 参考 ListTracker：`slot.offset - origin + topInsetPx`，origin 是静止时页头项的 offset。
     * 0.1.10 漏了这一减一加，分面起始 y 与列表占位不对齐，`max(slotY, pin)` 交接处会「咔」一下。
     */
    fun slotY(): Float {
        if (atRest()) find(KEY_HERO)?.let { headerRest = it.offset.toFloat() }
        val slot = find(KEY_TABS)
            ?: return if (state.firstVisibleItemIndex >= 2) -1e6f else 1e6f
        val origin = if (headerRest.isNaN()) 0f else headerRest
        return slot.offset - origin + topInsetPx
    }

    /**
     * 松手吸附：停在页头与大卡之间时，过半 → 滚到完全折叠（顶部模块就位），
     * 否则回顶。返回需滚动的像素；静止于顶部或已越过大卡 → null。
     * 上一版就是漏了这个，随手一划停中间态，才「感觉上下是同一个模块」。
     */
    fun snapDelta(): Float? {
        val hero = find(KEY_HERO) ?: return null
        val s = heroScroll()
        if (restTop.isNaN()) return null
        val total = restTop + hero.size
        if (s <= 1f || s >= total - 1f) return null
        return if (s >= total / 2f) total - s else -s
    }

    /** 短列表补白（px）：占位项之后的内容至少铺满视口，任务再少也能把大卡滚到完全折叠。 */
    fun tailNeed(): Int? {
        val info = state.layoutInfo
        val slot = find(KEY_TABS) ?: return null
        val end = find(KEY_TAIL)?.offset
            ?: info.visibleItemsInfo.lastOrNull()?.let { it.offset + it.size }
            ?: return null
        val room = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding
        // 估计只会偏大；HomePage 里只取 max 冻结，补白高度在滚动中单调不缩 → 不跳
        return (room - (end - slot.offset)).coerceAtLeast(0)
    }
}

@Composable
fun HomePage(
    scope: String,
    onToast: (String) -> Unit,
) {
    val listState = rememberLazyListState()
    val tracker = remember(listState) { HomeScrollTracker(listState) }
    val coordinator = rememberSwipeRevealCoordinator()
    val density = LocalDensity.current
    val topInsetPx = 0f // HomePage 已在 AppTopBar 之下
    val inset54Px = with(density) { 54.dp.toPx() }
    val fadePx = with(density) { 8.dp.toPx() }
    val minus14Px = with(density) { (-14).dp.toPx() }
    val bgColor = MaterialTheme.colorScheme.background
    val stripVisible by remember(tracker) { derivedStateOf { tracker.collapse() > 0.55f } }
    // 参考 rememberChromePresence：布尔阈值触发，弹簧把 0→1 跑完；退场结束后 composed=false。
    // 不是逐帧线性跟随 collapse —— 那正是 0.1.10「突兀」的主因。
    val presence = remember { Animatable(if (stripVisible) 1f else 0f) }
    var stripComposed by remember { mutableStateOf(stripVisible) }
    var facet by remember { mutableStateOf(0) }
    var tailPx by remember { mutableStateOf(0) }
    val isBook = scope == "电子书"

    LaunchedEffect(stripVisible) {
        if (stripVisible) stripComposed = true
        presence.animateTo(if (stripVisible) 1f else 0f, TbMotion.fluid)
        if (!stripVisible) stripComposed = false
    }
    // 短列表补白：只增不减冻结，滚动中布局不跳
    LaunchedEffect(tracker) {
        snapshotFlow { tracker.tailNeed() }.collect { need ->
            if (need != null && need > tailPx) tailPx = need
        }
    }
    // 松手 / 惯性结束后二元吸附：page 弹簧（临界阻尼无回弹），不是默认 spring
    LaunchedEffect(tracker) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) {
                val delta = tracker.snapDelta()
                if (delta != null) launch { listState.animateScrollBy(delta, TbMotion.page) }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        // ── 内容模块：整个往上滚走（大卡 + 占位 + 分组 + 任务行 + 补白） ──
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize()
                .nestedScroll(coordinator.nestedScrollConnection),
            // v0.1.14：容器**满宽**，不再给整列加 start/end 16dp。
            // 参考下载器是「行容器满屏宽、卡片自己在内部 16dp 内缩」：
            // 滑开时蓝色动作盘从屏幕 x=0 贴边露出，而白卡左缘在 16dp 处；
            // 0.1.13 把整列缩了 16dp，动作盘和卡片左缘齐平、糊在一起，左右两边都对不齐。
            contentPadding = PaddingValues(bottom = 96.dp, top = 6.dp)
        ) {
            item(key = KEY_HERO) {
                Box(
                    Modifier.fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                        .graphicsLayer {
                            val sc = tracker.heroScroll()
                            val h = tracker.heroHeight
                            translationY = 0.18f * sc
                            val k = 1f - 0.06f * min(1f, sc / h)
                            scaleX = k
                            scaleY = k
                            // 参考系数 0.85：保留 0.15 残影、缓慢淡出，与细条弹簧入场交叠才自然
                            alpha = (1f - 0.85f * min(1f, sc / (0.8f * h))).coerceIn(0f, 1f)
                        }
                ) { RealtimePreviewCard(scope = scope, isBook = isBook, onToast = onToast) }
            }
            // 分面区只留占位；真正的分面 UI 在列表外的顶部模块里
            item(key = KEY_TABS) { Spacer(Modifier.height(TABS_H)) }

            item(key = "group") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("3 个任务", fontSize = 12.sp, color = Muted)
                }
            }

            items(3, key = { "row-$it" }) { idx ->
                SwipeReveal(
                    startActions = listOf(
                        // 参考左滑块是「打开」两个实字一行；不写「播放 / 继续」折成两行
                        TbSwipeAction("播放", TbSwipeTone.Accent, showLabel = true) {
                            onToast("空壳：播放在 G-5 接入")
                        }
                    ),
                    endActions = listOf(
                        TbSwipeAction("复制文本", TbSwipeTone.Neutral) {
                            onToast("空壳：复制文本在 G-5 接入")
                        },
                        TbSwipeAction("删除任务", TbSwipeTone.Danger) {
                            onToast("空壳：删除任务在 G-5 接入")
                        }
                    ),
                    coordinator = coordinator,
                    modifier = Modifier.padding(bottom = 8.dp)
                ) { TaskDemoRow(scope = scope, isBook = isBook, idx = idx, onToast = onToast) }
            }
            item(key = KEY_TAIL) { Spacer(Modifier.height(with(density) { tailPx.toDp() })) }
        }

        // ── 顶部模块 A：进度细条（列表外，钉在状态栏下） ──
        // chromeFade 同构：alpha / translateY / scale 全由弹簧 progress 驱动，pivotY=0。
        // 不照搬下载器的吞吐读数：念白没有下载吞吐，细条用自己真正有的正文 + 合成进度。
        if (stripComposed) Box(
            Modifier.align(Alignment.TopCenter)
                .fillMaxWidth().padding(horizontal = 16.dp).height(STRIP_H)
                .graphicsLayer {
                    val raw = presence.value.coerceIn(0f, 1f)
                    alpha = raw
                    translationY = minus14Px * (1f - raw)
                    val k = 0.96f + 0.04f * raw
                    scaleX = k
                    scaleY = k
                    transformOrigin = TransformOrigin(0.5f, 0f)
                }
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(0.5.dp, Hair, CircleShape)
                .clickable(enabled = stripVisible) { onToast("空壳：回到顶部在 G-5 接入") }
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (isBook) "《雪落山河》 · 第 3 章" else DEMO_TEXT,
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("10 / 76", fontSize = 11.sp, color = BlueHi)
                }
                Box(Modifier.fillMaxWidth().height(3.dp)
                    .clip(CircleShape).background(MaterialTheme.colorScheme.background)) {
                    Box(Modifier.fillMaxWidth(0.132f).height(3.dp)
                        .clip(CircleShape).background(Blue))
                }
                Spacer(Modifier.height(5.dp))
            }
        }

        // ── 顶部模块 B：分面（列表外覆盖层），与细条联动 pin = stripH * collapse ──
        // 静止时跟在占位项位置（属于内容模块视觉流）；上滑到 pin 后停住，
        // drawBehind 只在 stuck>0 时画不透明底 + 发丝线，任务行从底下穿过 → 硬边界。
        Column(
            Modifier.align(Alignment.TopStart)
                .fillMaxWidth()
                .graphicsLayer {
                    val pin = topInsetPx + inset54Px * tracker.collapse()
                    translationY = max(tracker.slotY(), pin)
                }
                .drawBehind {
                    val pin = topInsetPx + inset54Px * tracker.collapse()
                    val stuck = ((pin - tracker.slotY()) / fadePx).coerceIn(0f, 1f)
                    if (stuck > 0f) {
                        // 8dp 渐入，只在真正吸顶后显底；不是一上滑就整块变色。
                        // 底部分隔发丝线由 FacetsRow 常驻画（参考 ScopeTabs 任何状态都有线），
                        // 这里不再重复画一条，避免两条线叠在一起。
                        drawRect(
                            color = bgColor,
                            size = androidx.compose.ui.geometry.Size(size.width, size.height),
                            alpha = 0.88f * stuck
                        )
                    }
                }
                .padding(horizontal = 16.dp)
        ) {
            FacetsRow(facet = facet, onFacet = { facet = it })
        }
    }
}

/**
 * 三项分面，对齐参考 `ScopeTabs`：
 * - 指示条**宽度 = 整个 tab（label + count）的实测宽度**，**左对齐** `BottomStart + offset(indLeft)`，
 *   不是固定 22dp 居中条；切换用 `liquid`(520/0.66) 滑 left、`fluid`(380/0.78) 滑 width
 * - **底部 0.5dp 发丝线常驻**（`drawBehind`），不是只在吸顶时画
 * - `Row.padding(horizontal=4.dp)` + `spacedBy(22.dp)`、每项 `padding(top=12,bottom=13)`
 * - label 与 count 分开两个 Text，count 选中时 `BlueHi`
 * - 切换 tick 触感、选中项自动滚入可视区
 *
 * 0.1.12 的三项「散着摆、对不齐」就是固定 22dp 居中条 + 18dp 间距 + 无线造成的。
 */
@Composable
private fun FacetsRow(facet: Int, onFacet: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    var viewport by remember { mutableIntStateOf(0) }
    val n = FACETS.size
    val lefts = remember(n) { mutableStateListOf<Int>().apply { repeat(n) { add(-1) } } }
    val widths = remember(n) { mutableStateListOf<Int>().apply { repeat(n) { add(0) } } }
    val indLeft = remember { Animatable(0f) }
    val indWidth = remember { Animatable(0f) }
    var laidOut by remember { mutableStateOf(false) }

    val tLeft = lefts.getOrElse(facet) { -1 }
    val tWidth = widths.getOrElse(facet) { 0 }
    LaunchedEffect(facet, tLeft, tWidth) {
        if (facet < 0 || tLeft < 0 || tWidth <= 0) return@LaunchedEffect
        if (!laidOut) {
            indLeft.snapTo(tLeft.toFloat())
            indWidth.snapTo(tWidth.toFloat())
            laidOut = true
        } else {
            launch { indLeft.animateTo(tLeft.toFloat(), TbMotion.liquid) }
            launch { indWidth.animateTo(tWidth.toFloat(), TbMotion.fluid) }
        }
    }
    LaunchedEffect(facet, tLeft, tWidth, viewport) {
        if (facet < 0 || tLeft < 0 || tWidth <= 0 || viewport <= 0) return@LaunchedEffect
        val edge = with(density) { 16.dp.roundToPx() }
        val target = when {
            tLeft - edge < scroll.value -> tLeft - edge
            tLeft + tWidth + edge > scroll.value + viewport ->
                tLeft + tWidth + edge - viewport
            else -> return@LaunchedEffect
        }.coerceIn(0, scroll.maxValue)
        scroll.animateScrollTo(target, TbMotion.fluid)
    }

    Box(
        Modifier.fillMaxWidth().height(TABS_H)
            .onSizeChanged { viewport = it.width }
            .drawBehind {
                val y = size.height - 0.25.dp.toPx()
                drawLine(Hair, Offset(0f, y), Offset(size.width, y),
                    strokeWidth = 0.5.dp.toPx())
            }
    ) {
        Box(Modifier.horizontalScroll(scroll)) {
            Row(
                Modifier.padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FACETS.forEachIndexed { i, tab ->
                    val on = i == facet
                    Row(
                        Modifier.clickable {
                            if (!on) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onFacet(i)
                        }.padding(top = 12.dp, bottom = 13.dp)
                            .onGloballyPositioned {
                                val l = it.positionInParent().x.roundToInt()
                                val w = it.size.width
                                if (lefts[i] != l) lefts[i] = l
                                if (widths[i] != w) widths[i] = w
                            },
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(tab.label, fontSize = 14.sp,
                            color = if (on) MaterialTheme.colorScheme.onSurface else Muted,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1)
                        Text("${tab.count}", fontSize = 12.sp,
                            color = if (on) BlueHi else Muted, maxLines = 1)
                    }
                }
            }
            if (facet >= 0 && laidOut) {
                Box(
                    Modifier.align(Alignment.BottomStart)
                        .offset { IntOffset(indLeft.value.roundToInt(), 0) }
                        .layout { m, _ ->
                            val w = indWidth.value.roundToInt().coerceAtLeast(0)
                            val p = m.measure(Constraints.fixed(w, 2.dp.roundToPx()))
                            layout(w, p.height) { p.place(0, 0) }
                        }
                        .background(Blue, RoundedCornerShape(2.dp))
                )
            }
        }
    }
}

/** 演示任务行：空壳里给横滑一个真实可滑的对象（参考截图里也是 3 条历史任务）。 */
@Composable
private fun TaskDemoRow(
    scope: String,
    isBook: Boolean,
    idx: Int,
    onToast: (String) -> Unit,
) {
    val title = if (isBook) {
        listOf("第 3 章 · 风雪山神庙", "第 2 章 · 误入白虎堂", "第 1 章 · 东京八十万禁军")[idx]
    } else {
        listOf("粘贴文本 · 第 10 块", "远端请求 · 第 9 块", "局域网请求 · 第 8 块")[idx]
    }
    val meta = listOf("42 字 · 5 分钟前 · 已完成", "38 字 · 1 小时前 · 已完成",
        "45 字 · 1 小时前 · 已完成")[idx]
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp) // 未滑开时白卡左右各 16dp；滑开后动作盘从 x=0 露出
            .height(72.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.5.dp, Hair, RoundedCornerShape(16.dp))
            .clickable { onToast("空壳：打开任务在 G-5 接入") }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(11.dp))
            .background(Color(0xFFF1F3F6)), contentAlignment = Alignment.Center) {
            Glyph(if (isBook) GlyphKind.FILE else GlyphKind.CLIPBOARD, Muted, 22.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(meta, fontSize = 11.sp, color = Muted, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        // 参考下载管理未滑开行右侧常驻的是「↗」外跳描边圆钮，不是 ▶
        Box(Modifier.size(34.dp).clip(CircleShape).border(1.dp, Hair, CircleShape),
            contentAlignment = Alignment.Center) { Glyph(GlyphKind.EXTERNAL, Muted, 16.dp) }
    }
}

/**
 * 四种来源共用同一张实时预览卡。差异只在数据层：
 * 电子书＝书名 + 切书 + 章名/段数行（**v0.1.12 不动**）；
 * 其余三种＝正文一行 + 展开（不写「输入朗读」那种废话），**块数合并进展示文本块的右侧列**，
 * 不再有横跨整卡的「正在合成 ｜ 10/76 块」独立状态行。
 * 展开＝全部文本，卡片总高 [CARD_H] 固定，文字区变高、块区视口变矮，任务管理不移位。
 */
@Composable
fun RealtimePreviewCard(scope: String, isBook: Boolean, onToast: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val textScroll = rememberScrollState()
    val gridScroll = rememberScrollState()
    val subRight = "$DEMO_DOING / $DEMO_TOTAL 段"

    Box(
        Modifier.fillMaxWidth().height(CARD_H)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.5.dp, Hair, RoundedCornerShape(20.dp))
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            if (isBook) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("《雪落山河》", fontSize = BOOK_TITLE_SP, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, modifier = Modifier.weight(1f))
                    Box(
                        Modifier.clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .clickable { onToast("空壳：切书在 G-3 接入") }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) { Text("切换", fontSize = 12.sp, color = Muted) }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (expanded) {
                        Box(Modifier.weight(1f).height(84.dp).verticalScroll(textScroll)) {
                            Text(DEMO_TEXT, fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface, lineHeight = 20.sp)
                        }
                    } else {
                        Text(DEMO_TEXT, fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.width(8.dp))
                    // 红圈那行删掉后，「10 / 76 块」不再横跨整卡单独占一行，
                    // 合并进「展示文本这一块」的右侧列：上展开键、下块数小字。
                    Column(horizontalAlignment = Alignment.End) {
                        Box(
                            Modifier.clip(CircleShape)
                                .background(MaterialTheme.colorScheme.background)
                                .clickable { expanded = !expanded }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) { Text(if (expanded) "收起" else "展开", fontSize = 12.sp, color = BlueHi) }
                        Spacer(Modifier.height(6.dp))
                        Text("$DEMO_DOING / $DEMO_TOTAL 块", fontSize = 11.sp,
                            color = BlueHi, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(5.dp)
                .clip(CircleShape).background(MaterialTheme.colorScheme.background)) {
                Box(Modifier.fillMaxWidth(0.054f).height(5.dp)
                    .clip(CircleShape).background(Blue))
            }
            Spacer(Modifier.height(10.dp))
            if (isBook) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("第 3 章", fontSize = CHAPTER_SP,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, modifier = Modifier.weight(1f))
                    Text(subRight, fontSize = 14.sp, color = BlueHi, maxLines = 1)
                }
                Spacer(Modifier.height(10.dp))
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.fillMaxWidth().verticalScroll(gridScroll)) {
                    val rows = (DEMO_TOTAL + GRID_COLS - 1) / GRID_COLS
                    for (r in 0 until rows) {
                        Row(Modifier.fillMaxWidth()) {
                            for (c in 0 until GRID_COLS) {
                                val seg = r * GRID_COLS + c + 1
                                if (c > 0) Spacer(Modifier.width(TILE_GAP))
                                if (seg > DEMO_TOTAL) {
                                    Spacer(Modifier.weight(1f))
                                    continue
                                }
                                val done = seg < DEMO_DOING
                                val doing = seg == DEMO_DOING
                                val stroke = when {
                                    done -> Good
                                    doing -> Blue
                                    else -> Color(0xFFC9CFD8)
                                }
                                val fill = when {
                                    done -> Color(0xFFEAF7EE)
                                    doing -> BlueLo
                                    else -> Color(0xFFF1F3F6)
                                }
                                Box(
                                    Modifier.weight(1f).aspectRatio(1f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(fill)
                                        .border(1.dp, stroke, RoundedCornerShape(7.dp))
                                        .clickable { onToast("空壳：第 $seg 块在 G-3 接入") },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("$seg", fontSize = SEG_TEXT_SP,
                                        fontWeight = FontWeight.Bold, color = stroke, maxLines = 1)
                                }
                            }
                        }
                        if (r < rows - 1) Spacer(Modifier.height(TILE_GAP))
                    }
                }
                Box(Modifier.fillMaxWidth().height(22.dp).align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(
                        listOf(Color.Transparent, MaterialTheme.colorScheme.surface))))
                Box(Modifier.width(3.dp).fillMaxHeight().align(Alignment.CenterEnd)
                    .clip(CircleShape).background(MaterialTheme.colorScheme.background))
                Box(Modifier.width(3.dp).fillMaxHeight(0.36f).align(Alignment.TopEnd)
                    .clip(CircleShape).background(Blue))
            }
        }
    }
}

/** ② 调音台：整页铺开，不再用悬浮窗（用户口径）。 */
@Composable
fun MixerPage(onToast: (String) -> Unit) {
    var mode by remember { mutableStateOf(0) }
    var desc by remember { mutableStateOf("") }
    var sample by remember { mutableStateOf(0.5f) }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 96.dp)
    ) {
        SoftCard(Modifier.fillMaxWidth()) {
            Text("调音台", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text("模式全局生效 · 保存设置不改模式", fontSize = 11.sp, color = Muted)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                listOf("描述造音色", "预设音色", "参考音频").forEachIndexed { i, label ->
                    if (i > 0) Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (mode == i) BlueLo else MaterialTheme.colorScheme.background)
                            .clickable { mode = i }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, fontSize = 12.sp,
                            color = if (mode == i) BlueHi else Muted,
                            fontWeight = if (mode == i) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        SoftCard(Modifier.fillMaxWidth()) {
            Text("描述想要的音色", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = desc, onValueChange = { desc = it },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface),
                    decorationBox = { inner ->
                        if (desc.isEmpty()) Text("留空就用中性声", fontSize = 13.sp, color = Muted)
                        inner()
                    }
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SmallPill("试听 · 已存配置") { onToast("空壳：试听在 G-2 接入") }
                Spacer(Modifier.width(8.dp))
                SmallPill("保存设置") { onToast("空壳：参数保存在 G-4 接入") }
            }
        }
        Spacer(Modifier.height(12.dp))
        SoftCard(Modifier.fillMaxWidth()) {
            Text("采样参数 · 9 项（占位）", fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            listOf("温度", "重复惩罚", "top_k", "top_p", "速度", "音量", "停顿", "采样步数", "随机种子")
                .forEach { name ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, fontSize = 11.sp, color = Muted, modifier = Modifier.width(78.dp))
                        Slider(
                            value = sample,
                            onValueChange = { sample = it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
        }
    }
}

/** ③ 首页下半的任务管理：分面计数 + 状态筛选 + 任务行（G-5 接横滑 / 长按 / 多选 / 请求分面）。 */
@Composable
fun TaskSection(scope: String, onToast: (String) -> Unit, modifier: Modifier = Modifier) {
    var facet by remember { mutableStateOf(0) }
    val facets = listOf("全部 0", "合成中 0", "已完成 0")
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            facets.forEachIndexed { i, label ->
                val on = i == facet
                Box(
                    Modifier.clip(RoundedCornerShape(18.dp))
                        .background(if (on) BlueLo else MaterialTheme.colorScheme.surface)
                        .border(0.5.dp, if (on) Blue else Hair, RoundedCornerShape(18.dp))
                        .clickable { facet = i }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Text(label, fontSize = 12.sp,
                        color = if (on) BlueHi else Muted,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        SoftCard(Modifier.fillMaxWidth().weight(1f)) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Glyph(GlyphKind.TASKS, Muted, 36.dp)
                    Spacer(Modifier.height(10.dp))
                    Text("暂无任务", fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(4.dp))
                    Text(scope, fontSize = 12.sp, color = Muted)
                }
            }
        }
    }
}

/** ④ 更多页：设置 / 关于 / 跨网中继 / 远端请求，以及没地方塞的功能都放这里。 */
@Composable
fun MorePage(onToast: (String) -> Unit) {
    val groups = listOf(
        "合成" to listOf("制作设置", "模型文件（4 份）", "音频与导出"),
        "连接" to listOf("跨网中继", "远端请求", "语音网关"),
        "软件" to listOf("设置", "悬浮窗外观", "运行日志", "检查更新"),
        "其他" to listOf("关于念白", "没地方塞的功能")
    )
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 96.dp)) {
        groups.forEach { (title, items) ->
            Text(title, fontSize = 12.sp, color = Muted,
                modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp))
            SoftCard(Modifier.fillMaxWidth()) {
                items.forEachIndexed { i, name ->
                    if (i > 0) {
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
                    }
                    Row(
                        Modifier.fillMaxWidth().height(46.dp)
                            .clickable { onToast("空壳：$name") },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(name, fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f))
                        Text("›", fontSize = 15.sp, color = Muted)
                    }
                }
            }
        }
    }
}
