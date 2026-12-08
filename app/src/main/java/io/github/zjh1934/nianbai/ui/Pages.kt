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
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.animate
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import kotlinx.coroutines.Job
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
 * v0.1.16 改口径（用户 13:58 真机图）：上半实时预览卡**固定不动**，
 * 手放在卡片上扒只滚卡片内部的音频方块；只有从下半部往上扒，下半部才向上吸附。
 * 旧的「整页 LazyColumn + 大卡视差淡出 + 塌缩细条 + pin 吸顶」整套删除——
 * 卡片既然固定，就不需要它滚走再补一条细条。
 *
 * 现在的两个模块：
 * 1. 上半：固定卡片，独立 gridScroll；底部渐隐按剩余滚动量淡出、扒到底完全消失
 * 2. 下半：分面头 + 独立 LazyColumn，lift 0→1 二元吸附（TbMotion.page 临界阻尼，沿用 v0.1.11）；
 *    SwipeRevealCoordinator 让列表一滚动就收起已展开行
 *
 * 横滑两侧共用 revealProgress（按整侧宽度归一化 + 多块错峰），左滑不再「啪」地全显。
 * 右滑＝播放，左滑＝复制文本 / 删除任务。四种来源同一套骨架，展开＝全部文本，卡片总高固定。

 */
private val CHAPTER_SP = 15.sp
private val SEG_TEXT_SP = 11.sp
private const val GRID_COLS = 10
private const val DEMO_TOTAL = 76
private const val DEMO_DOING = 10
private val TILE_GAP = 6.dp
private val CARD_H = 264.dp
private val TABS_H = 46.dp // FacetsRow 高度（分面头）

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

/** 首页下半列表的补白计算：任务再少也能铺满视口，只增不减冻结、滚动中布局不跳。 */
@androidx.compose.runtime.Stable
private class HomeScrollTracker(private val state: LazyListState) {
    fun tailNeed(): Int? {
        val info = state.layoutInfo
        val end = info.visibleItemsInfo.lastOrNull()?.let { it.offset + it.size } ?: return null
        val room = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding
        return (room - end).coerceAtLeast(0)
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
    val snapPx = with(density) { 20.dp.toPx() }
    val bgColor = MaterialTheme.colorScheme.background
    var facet by remember { mutableStateOf(0) }
    var tailPx by remember { mutableStateOf(0) }
    val isBook = scope == "电子书"
    val liftScope = rememberCoroutineScope()

    // v0.1.16：上半卡片**固定**，下半部才「向上吸附」。
    // lift = 0 原位（卡片下方留 20dp）/ 1 贴紧卡片底边。
    // 松手用 page 弹簧（临界阻尼、无回弹）二元吸附，绝不停在中间态。
    val liftState = remember { mutableFloatStateOf(0f) }
    var liftJob by remember { mutableStateOf<Job?>(null) }
    fun settleLift(to: Float) {
        liftJob?.cancel()
        liftJob = liftScope.launch {
            val from = liftState.floatValue
            animate(from, to, animationSpec = TbMotion.page) { v, _ -> liftState.floatValue = v }
        }
    }
    val liftConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val cur = liftState.floatValue
                val next = (cur - available.y / (snapPx * 1.4f)).coerceIn(0f, 1f)
                if (next != cur) {
                    liftState.floatValue = next
                    // lift 还在两端之间：这段竖向滚动全部用来推下半部，任务列表不动
                    return Offset(0f, available.y)
                }
                // 到端点：交还给任务列表自己滚
                return Offset.Zero
            }
        }
    }
    // 松手 / 惯性结束：二元吸附
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) {
                val v = liftState.floatValue
                if (v > 0f && v < 1f) settleLift(if (v > 0.5f) 1f else 0f)
            }
        }
    }
    // 短列表补白：只增不减冻结，滚动中布局不跳
    LaunchedEffect(tracker) {
        snapshotFlow { tracker.tailNeed() }.collect { need ->
            if (need != null && need > tailPx) tailPx = need
        }
    }

    Column(Modifier.fillMaxSize()) {
        // ── 上半模块：实时预览卡完全固定，不进任何滚动容器 ──
        // 手放在卡片上扒 → 只滚卡片内部的音频方块（gridScroll），
        // 卡片本身、下半部、整页都不跟着动。旧的「整页 LazyColumn + 大卡视差淡出 +
        // 塌缩细条 + pin 吸顶」整套删除：卡片既然固定，就不需要它滚走再补一条细条。
        Box(
            Modifier.fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 20.dp)
        ) { RealtimePreviewCard(scope = scope, isBook = isBook, onToast = onToast) }

        // ── 下半模块：分面头 + 独立任务列表；只有这里的上扒手势会让它向上吸附 ──
        Column(
            Modifier.fillMaxWidth().weight(1f)
                .offset { IntOffset(0, (-snapPx * liftState.floatValue).roundToInt()) }
                .nestedScroll(liftConnection)
                .nestedScroll(coordinator.nestedScrollConnection)
        ) {
            // 分面是下半部自己的常驻头；吸顶实底按 lift 渐入，发丝线由 FacetsRow 常驻画
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    .drawBehind {
                        drawRect(
                            color = bgColor,
                            size = androidx.compose.ui.geometry.Size(size.width, size.height),
                            alpha = 0.88f * liftState.floatValue
                        )
                    }
            ) { FacetsRow(facet = facet, onFacet = { facet = it }) }

            // 容器满宽：白卡自己 16dp 内缩，滑开时动作盘从屏幕 x=0 贴边露出
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 96.dp, top = 6.dp)
            ) {
                item(key = "group") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) { Text("3 个任务", fontSize = 12.sp, color = Muted) }
                }

                items(3, key = { "row-$it" }) { idx ->
                    SwipeReveal(
                        startActions = listOf(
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
 * 电子书（**v0.1.15**）＝书名/切书/整本进度条整块移除，书名登记在「切换来源」，
 *   卡片直接从「第 3 章 ｜ 10 / 76 段」开始，下面就是音频方块区；
 * 其余三种＝正文一行 + 展开（不写「输入朗读」那种废话）+ 纯进度条，
 *   **块数合并进展示文本块的右侧列**，不再有横跨整卡的独立状态行。
 * 展开＝全部文本，卡片总高 [CARD_H] 固定，文字区变高、块区视口变矮，任务管理不移位。
 */
@Composable
fun RealtimePreviewCard(scope: String, isBook: Boolean, onToast: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val textScroll = rememberScrollState()
    val gridScroll = rememberScrollState()
    val subRight = "$DEMO_DOING / $DEMO_TOTAL 段"
    // v0.1.16：底部渐隐按「还剩多少没滚」渐淡，扒到底完全消失，最后排不再被盖住
    val gridFadePx = with(LocalDensity.current) { 22.dp.toPx() }

    Box(
        Modifier.fillMaxWidth().height(CARD_H)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.5.dp, Hair, RoundedCornerShape(20.dp))
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            // v0.1.15：书名 + 切书按钮 + 整本进度条整块砍掉。
            // 书名归「切换来源」管（胶囊显示书名、Sheet 里书名底下挂一层纯进度条），
            // 卡片里不再重复；电子书直接从章行开始，下面就是音频方块区。
            if (!isBook) {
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
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(5.dp)
                    .clip(CircleShape).background(MaterialTheme.colorScheme.background)) {
                    Box(Modifier.fillMaxWidth(0.054f).height(5.dp)
                        .clip(CircleShape).background(Blue))
                }
                Spacer(Modifier.height(10.dp))
            }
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
                    .graphicsLayer {
                        // 只剩不到一屏渐隐高度时逐像素淡出；滚到底 remain=0 → alpha=0，阴影彻底消失
                        val remain = (gridScroll.maxValue - gridScroll.value).coerceAtLeast(0)
                        alpha = (remain.toFloat() / gridFadePx).coerceIn(0f, 1f)
                    }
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
