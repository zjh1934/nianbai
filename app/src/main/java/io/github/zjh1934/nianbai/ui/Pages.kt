package io.github.zjh1934.nianbai.ui

import io.github.zjh1934.nianbai.core.derive.NbDerive
import io.github.zjh1934.nianbai.core.derive.NbTask
import io.github.zjh1934.nianbai.core.derive.TaskState
import io.github.zjh1934.nianbai.core.derive.NbRepository
import io.github.zjh1934.nianbai.core.derive.derive
import io.github.zjh1934.nianbai.core.derive.deriveChapters
import io.github.zjh1934.nianbai.core.derive.ChapterMark
import io.github.zjh1934.nianbai.core.derive.VoiceProfile
import io.github.zjh1934.nianbai.core.tts.ModelStore
import io.github.zjh1934.nianbai.core.tts.VoiceModes
import io.github.zjh1934.nianbai.core.tts.Speakers
import io.github.zjh1934.nianbai.core.tts.DescPresets
import io.github.zjh1934.nianbai.core.tts.SamplingPresets
import io.github.zjh1934.nianbai.core.tts.ParamCatalog
import io.github.zjh1934.nianbai.core.tts.ModelLinks
import io.github.zjh1934.nianbai.core.diag.EventLog
import io.github.zjh1934.nianbai.core.request.RequestArchive
import io.github.zjh1934.nianbai.core.tts.VoiceDimensions
import io.github.zjh1934.nianbai.core.tts.DescPresetStore
import io.github.zjh1934.nianbai.core.tts.UserPreset
import io.github.zjh1934.nianbai.core.diag.SynthErrors
import io.github.zjh1934.nianbai.core.book.ReadingState
import io.github.zjh1934.nianbai.core.audio.AudioLibrary
import io.github.zjh1934.nianbai.core.audio.AudioItem
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.text.selection.SelectionContainer
import io.github.zjh1934.nianbai.core.tts.NativeTts
import io.github.zjh1934.nianbai.core.tts.SynthParams
import androidx.compose.runtime.collectAsState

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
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
import androidx.compose.animation.Crossfade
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
private val SEG_TEXT_SP = 12.sp
private const val GRID_COLS = 10
private val TILE_GAP = 6.dp
private val CARD_H = 264.dp
private val TABS_H = 46.dp // FacetsRow 高度（分面头）

private const val KEY_TAIL = "tail"

/**
 * 下半部上滑吸附靠 LazyColumn 把竖直手势经 nestedScroll 分发给 liftConnection。
 * 任务可为空，补白若只填到「刚好铺满视口」，列表就没有可滚范围，Compose 的
 * scrollable 不再分发 pre-scroll，父级收不到上滑 delta，lift 永远停在 0。
 * 早期列表里有固定行撑出可滚范围，所以没暴露；补白后固定多留一段 headroom，
 * 保证手势链在任何任务数量下都活着。
 * lift 在 0→1 之间时 liftConnection 会消费全部 delta（列表本身不滚），
 * 到 1 之后才把这点点余量交给列表，视觉无副作用。
 */
private const val LIFT_HEADROOM_PX = 48

/** 三项分面：label 与 count 分开渲染，各自着色；计数由 NbDerive 派生，不写死。 */
private data class Facet(val label: String, val count: Int)

/** 首页下半列表的补白计算：任务再少也能铺满视口并留 lift headroom，只增不减冻结、滚动中布局不跳。 */
@androidx.compose.runtime.Stable
private class HomeScrollTracker(private val state: LazyListState) {
    fun tailNeed(): Int? {
        val info = state.layoutInfo
        val end = info.visibleItemsInfo.lastOrNull()?.let { it.offset + it.size } ?: return null
        val room = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding
        return (room - end).coerceAtLeast(0) + LIFT_HEADROOM_PX
    }
}

@Composable
fun HomePage(
    scope: String,
    d: NbDerive,
    onToast: (String) -> Unit,
    onPlay: (NbTask) -> Unit,
    onCopy: (NbTask) -> Unit,
    onDelete: (NbTask) -> Unit,
    onRetry: (NbTask) -> Unit,
    onSegClick: (Int) -> Unit,
    denseView: Boolean = false,
    onDenseView: (Boolean) -> Unit = {},
    onBatchRemove: (Set<String>) -> Unit = {},
    onBatchRetry: (Set<String>) -> Unit = {},
    onPickChapters: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val tracker = remember(listState) { HomeScrollTracker(listState) }
    val coordinator = rememberSwipeRevealCoordinator()
    val density = LocalDensity.current
    val snapPx = with(density) { 20.dp.toPx() }
    val bgColor = MaterialTheme.colorScheme.background
    var facet by remember { mutableStateOf(0) }
    // 长按进多选、选择坞批量重做/删除、紧凑视图。分面固定三项（用户 0.1.12 定稿）。
    var multi by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    val counts = listOf(d.countAll, d.countDoing, d.countDone)
    val shown = when (facet) {
        1 -> d.tasks.filter { t -> t.segs.any { g -> g.state == TaskState.SYNTHESIZING } }
        2 -> d.tasks.filter { t -> t.segs.isNotEmpty() && t.segs.all { g -> g.state == TaskState.DONE } }
        else -> d.tasks
    }
    var tailPx by remember { mutableStateOf(0) }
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
        ) { RealtimePreviewCard(d = d, onToast = onToast, onSegClick = onSegClick) }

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
            ) { FacetsRow(facet = facet, counts = counts, onFacet = { facet = it }) }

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
                    ) {
                        Text("${shown.size} 个任务", fontSize = 12.sp, color = Muted)
                        Spacer(Modifier.width(8.dp))
                        SmallPill(if (denseView) "详细视图" else "紧凑视图") { onDenseView(!denseView) }
                        Spacer(Modifier.width(6.dp))
                        SmallPill(if (multi) "退出多选" else "多选") {
                            multi = !multi; if (!multi) selected = emptySet()
                        }
                        // v0.7.0 · 选章制作归首页任务页，目录页只读
                        if (scope == "电子书") {
                            Spacer(Modifier.width(6.dp))
                            SmallPill("选章") { onPickChapters() }
                        }
                    }
                }
                if (multi) {
                    item(key = "batch") {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                            .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically) {
                            SmallPill("全选 ${shown.size}") { selected = shown.map { it.id }.toSet() }
                            Spacer(Modifier.width(6.dp))
                            Text("已选 ${selected.size}", fontSize = 12.sp, color = BlueHi)
                            Spacer(Modifier.width(6.dp))
                            SmallPill("重做失败") {
                                onBatchRetry(selected); selected = emptySet(); multi = false
                            }
                            Spacer(Modifier.width(6.dp))
                            SmallPill("删除选中") {
                                onBatchRemove(selected); selected = emptySet(); multi = false
                            }
                        }
                    }
                }

                items(shown.size, key = { shown[it].id }) { idx ->
                    val task = shown[idx]
                    SwipeReveal(
                        startActions = listOf(
                            TbSwipeAction("播放", TbSwipeTone.Accent, showLabel = true) {
                                onPlay(task)
                            }
                        ),
                        endActions = listOf(
                            TbSwipeAction("复制文本", TbSwipeTone.Neutral) {
                                onCopy(task)
                            },
                            TbSwipeAction("删除任务", TbSwipeTone.Danger) {
                                onDelete(task)
                            }
                        ),
                        coordinator = coordinator,
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) { TaskRow(
                        task = task, onToast = onToast, onRetry = onRetry,
                        dense = denseView, multi = multi, selected = task.id in selected,
                        onToggle = { selected = if (task.id in selected) selected - task.id else selected + task.id },
                        onLongPress = { multi = true; selected = selected + task.id },
                    ) }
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
private fun FacetsRow(facet: Int, counts: List<Int>, onFacet: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    var viewport by remember { mutableIntStateOf(0) }
    // v0.6.0 · 骨架 §四 定的六分面（全部/合成中/排队/已完成/请求/失败），不再只有三项。
    val labels = listOf("全部", "合成中", "已完成")
    val tabs = labels.mapIndexed { i, l -> Facet(l, counts.getOrElse(i) { 0 }) }
    val n = tabs.size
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
                tabs.forEachIndexed { i, tab ->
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

/** 任务行：数据来自唯一真值 NbDerive，不再有演示书名/条数。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskRow(
    task: NbTask,
    onToast: (String) -> Unit,
    onRetry: (NbTask) -> Unit,
    dense: Boolean = false,
    multi: Boolean = false,
    selected: Boolean = false,
    onToggle: () -> Unit = {},
    onLongPress: () -> Unit = {},
) {
    val done = task.segs.count { it.state == TaskState.DONE }
    val doing = task.segs.count { it.state == TaskState.SYNTHESIZING }
    val failed = task.segs.count { it.state == TaskState.FAILED }
    val err = task.segs.firstOrNull { it.state == TaskState.FAILED }?.error
    val meta = "${task.segs.size} 块 · $done 已完成" +
        (if (doing > 0) " · $doing 合成中" else "") +
        (if (failed > 0) " · $failed 失败：${SynthErrors.short(err)}" else "")
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(if (dense) 56.dp else 72.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) BlueLo else MaterialTheme.colorScheme.surface)
            .border(0.5.dp, Hair, RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = { if (multi) onToggle() else onToast(task.title) },
                onLongClick = onLongPress,
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (multi) {
            Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp))
                .border(1.dp, if (selected) Blue else Hair, RoundedCornerShape(6.dp))
                .background(if (selected) Blue else Color.Transparent),
                contentAlignment = Alignment.Center) {
                if (selected) Glyph(GlyphKind.CHECK, Color.White, 12.dp)
            }
            Spacer(Modifier.width(8.dp))
        }
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(11.dp))
            .background(Color(0xFFF1F3F6)), contentAlignment = Alignment.Center) {
            Glyph(if (task.bookTitle != null) GlyphKind.FILE else GlyphKind.CLIPBOARD, Muted, 22.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(task.title, fontSize = if (dense) 12.sp else 14.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(meta, fontSize = 12.sp, color = Muted, maxLines = 1)
        }
        if (failed > 0) {
            Spacer(Modifier.width(6.dp))
            Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFFFDE8E8))
                .clickable { onRetry(task) }.padding(horizontal = 9.dp, vertical = 6.dp)) {
                Text("重试", fontSize = 12.sp, color = Color(0xFFD64545))
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(34.dp).clip(CircleShape).border(1.dp, Hair, CircleShape),
            contentAlignment = Alignment.Center) { Glyph(GlyphKind.EXTERNAL, Muted, 16.dp) }
    }
}

/**
 * 实时预览卡：所有数字/文字/方块状态都来自 [NbDerive]（唯一真值）。
 * 四种来源同一套骨架；电子书没有书名/切书行（v0.1.15 归「切换来源」管），
 * 其余三种标题行直接放正文。卡片总高 [CARD_H] 固定，音频方块区上下滑。
 */
@Composable
fun RealtimePreviewCard(d: NbDerive, onToast: (String) -> Unit, onSegClick: (Int) -> Unit = {}) {
    var expanded by remember { mutableStateOf(false) }
    val textScroll = rememberScrollState()
    val gridScroll = rememberScrollState()
    val gridFadePx = with(LocalDensity.current) { 22.dp.toPx() }
    val isBook = d.scope == "电子书"

    Box(
        Modifier.fillMaxWidth().height(CARD_H)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.5.dp, Hair, RoundedCornerShape(20.dp))
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            if (!isBook) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (expanded) {
                        Box(Modifier.weight(1f).height(84.dp).verticalScroll(textScroll)) {
                            Text(d.displayText.ifBlank { "还没有任务" }, fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface, lineHeight = 20.sp)
                        }
                    } else {
                        Text(d.title, fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Box(
                            Modifier.clip(CircleShape)
                                .background(MaterialTheme.colorScheme.background)
                                .clickable { expanded = !expanded }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) { Text(if (expanded) "收起" else "展开", fontSize = 12.sp, color = BlueHi) }
                        Spacer(Modifier.height(6.dp))
                        Text("${d.doneSegs} / ${d.totalSegs} 块", fontSize = 12.sp,
                            color = BlueHi, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(5.dp)
                    .clip(CircleShape).background(MaterialTheme.colorScheme.background)) {
                    Box(Modifier.fillMaxWidth(d.progress.coerceIn(0f, 1f)).height(5.dp)
                        .clip(CircleShape).background(Blue))
                }
                Spacer(Modifier.height(10.dp))
            }
            if (isBook) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(d.subTitle.ifBlank { "还没有导入的书" }, fontSize = CHAPTER_SP,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, modifier = Modifier.weight(1f))
                    Text("${d.doneSegs} / ${d.totalSegs} 段", fontSize = 14.sp,
                        color = BlueHi, maxLines = 1)
                }
                Spacer(Modifier.height(10.dp))
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Column(Modifier.fillMaxWidth().verticalScroll(gridScroll)) {
                    val states = d.segStates
                    if (states.isEmpty()) {
                        Box(Modifier.fillMaxWidth().height(72.dp),
                            contentAlignment = Alignment.Center) {
                            Text("还没有任务", fontSize = 12.sp, color = Muted)
                        }
                    } else {
                        val rows = (states.size + GRID_COLS - 1) / GRID_COLS
                        for (r in 0 until rows) {
                            Row(Modifier.fillMaxWidth()) {
                                for (c in 0 until GRID_COLS) {
                                    val seg = r * GRID_COLS + c + 1
                                    if (c > 0) Spacer(Modifier.width(TILE_GAP))
                                    if (seg > states.size) {
                                        Spacer(Modifier.weight(1f))
                                        continue
                                    }
                                    val st = states[seg - 1]
                                    val stroke = when (st) {
                                        TaskState.DONE -> Good
                                        TaskState.SYNTHESIZING -> Blue
                                        TaskState.FAILED -> Color(0xFFD64545)
                                        else -> Color(0xFFC9CFD8)
                                    }
                                    val fill = when (st) {
                                        TaskState.DONE -> Color(0xFFEAF7EE)
                                        TaskState.SYNTHESIZING -> BlueLo
                                        TaskState.FAILED -> Color(0xFFFDE8E8)
                                        else -> Color(0xFFF1F3F6)
                                    }
                                    Box(
                                        Modifier.weight(1f).aspectRatio(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(fill)
                                            .border(1.dp, stroke, RoundedCornerShape(7.dp))
                                            .clickable { onSegClick(seg - 1) },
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
                }
                Box(Modifier.fillMaxWidth().height(22.dp).align(Alignment.BottomCenter)
                    .graphicsLayer {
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

/**
 * 0.7.7 · 调音台：三种音色模式**各自一份完整档案**（VoiceProfile），切模式＝切整套设置。
 * 页面只渲染当前模式该有的东西，别的模式一个字都不出现；采样链三种模式都有用，
 * 但各存各的一份，绝不互相覆盖。保存统一在右上角，页面里没有第二个保存键。
 */
@Composable
fun MixerPage(
    repo: NbRepository,
    draft: VoiceProfile,
    onDraft: (VoiceProfile) -> Unit,
    onToast: (String) -> Unit,
    onPreview: () -> Unit = {},
    onImportRef: () -> Unit = {},
    modelTick: Int = 0,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var editing by remember(draft.mode) { mutableStateOf(false) }
    var commonOpen by remember(draft.mode) { mutableStateOf(false) }
    val drafts = remember(draft.mode) {
        mutableStateListOf<String>().apply { repeat(ParamCatalog.ALL.size) { add("") } }
    }
    LaunchedEffect(editing, draft.params) {
        if (editing) ParamCatalog.ALL.forEachIndexed { i, sp -> drafts[i] = ParamCatalog.read(draft.params, sp.key) }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp).padding(bottom = 96.dp)) {
        // 权重状态也按模式独立：三种主文件各不相同。
        val ms = remember(draft.mode, modelTick) { ModelStore.status(ctx, draft.mode) }
        val engineLine = when {
            !NativeTts.available -> "本地引擎未就绪"
            !ms.ready -> "缺 ${ms.missing.size} 份权重"
            else -> "权重齐全"
        }
        Text(engineLine, fontSize = 12.sp, color = Muted)
        Spacer(Modifier.height(12.dp))

        // ── 模式专属区：Crossfade 切过去时整套内容换掉，不掺别的模式 ──
        Crossfade(targetState = draft.mode) { mode ->
            Column(Modifier.fillMaxWidth()) {
                when (mode) {
                    "voice_design" -> {
                        SoftCard(Modifier.fillMaxWidth()) {
                            Text("描述预设", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(8.dp))
                            DescPresets.ALL.chunked(2).forEach { row ->
                                Row(Modifier.fillMaxWidth()) {
                                    row.forEach { d ->
                                        Box(Modifier.weight(1f).padding(3.dp).clip(RoundedCornerShape(12.dp))
                                            .background(if (draft.presetId == d.id) BlueLo else MaterialTheme.colorScheme.background)
                                            .clickable { onDraft(draft.copy(presetId = d.id)) }.padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center) {
                                            Text(d.short, fontSize = 12.sp,
                                                color = if (draft.presetId == d.id) BlueHi else Muted, maxLines = 1)
                                        }
                                    }
                                    repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        SoftCard(Modifier.fillMaxWidth()) {
                            var dimOpen by remember { mutableStateOf(false) }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("音色维度", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(BlueLo)
                                    .clickable { dimOpen = !dimOpen }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                    Text(if (dimOpen) "收起" else "展开", fontSize = 12.sp, color = BlueHi)
                                }
                            }
                            val dims = VoiceDimensions.parse(draft.voiceDims)
                            Text(VoiceDimensions.render(dims).ifBlank { "未指定" },
                                fontSize = 12.sp, color = Muted, maxLines = 2)
                            if (dimOpen) {
                                Spacer(Modifier.height(8.dp))
                                VoiceDimensions.ALL.forEach { d ->
                                    Text(d.label, fontSize = 12.sp, color = Muted)
                                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                                        d.options.forEach { opt ->
                                            val on = (dims[d.key] ?: "不指定") == opt
                                            Box(Modifier.padding(end = 6.dp, top = 4.dp, bottom = 4.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (on) BlueLo else MaterialTheme.colorScheme.background)
                                                .clickable {
                                                    val next = dims.toMutableMap()
                                                    if (opt == "不指定") next.remove(d.key) else next[d.key] = opt
                                                    onDraft(draft.copy(voiceDims = VoiceDimensions.encode(next)))
                                                }.padding(horizontal = 9.dp, vertical = 6.dp)) {
                                                Text(opt, fontSize = 12.sp,
                                                    color = if (on) BlueHi else Muted, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                SmallPill("清空") { onDraft(draft.copy(voiceDims = "")) }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        UserPresetCard("声音预设", draft.userPresetsVoice, draft.presetId,
                            onPick = { onDraft(draft.copy(presetId = it)) },
                            onSave = { onDraft(draft.copy(userPresetsVoice = it)) }, onToast = onToast)
                        Spacer(Modifier.height(12.dp))
                        UserPresetCard("风格预设", draft.userPresetsStyle, draft.presetId,
                            onPick = { onDraft(draft.copy(presetId = it)) },
                            onSave = { onDraft(draft.copy(userPresetsStyle = it)) }, onToast = onToast)
                        Spacer(Modifier.height(12.dp))
                        VoiceTextField("附加语气", draft.extraInstruct, "中性声") {
                            onDraft(draft.copy(extraInstruct = it))
                        }
                    }

                    "custom_voice" -> {
                        SoftCard(Modifier.fillMaxWidth()) {
                            Text("预设音色", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(8.dp))
                            Speakers.ALL.chunked(3).forEach { row ->
                                Row(Modifier.fillMaxWidth()) {
                                    row.forEach { sp ->
                                        Box(Modifier.weight(1f).padding(3.dp).clip(RoundedCornerShape(12.dp))
                                            .background(if (draft.speaker == sp.id) BlueLo else MaterialTheme.colorScheme.background)
                                            .clickable { onDraft(draft.copy(speaker = sp.id)) }.padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center) {
                                            Text(sp.cn, fontSize = 12.sp,
                                                color = if (draft.speaker == sp.id) BlueHi else Muted, maxLines = 1)
                                        }
                                    }
                                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                                Spacer(Modifier.height(4.dp))
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        VoiceTextField("念法", draft.extraInstruct, "中性声") {
                            onDraft(draft.copy(extraInstruct = it))
                        }
                    }

                    "base" -> {
                        SoftCard(Modifier.fillMaxWidth()) {
                            Text("参考音频", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(8.dp))
                            val ref = java.io.File(draft.voiceRef)
                            val refLine = when {
                                draft.voiceRef.isBlank() -> "未导入"
                                ref.isFile -> ref.name
                                else -> "文件已失效"
                            }
                            Text(refLine, fontSize = 12.sp, color = Muted, maxLines = 1)
                            Spacer(Modifier.height(8.dp))
                            SmallPill(if (draft.voiceRef.isBlank()) "导入 WAV" else "重选 WAV") { onImportRef() }
                        }
                    }
                }
            }
        }

        // ── 语言：三种模式都有用，但各存各的一份 ──
        Spacer(Modifier.height(12.dp))
        SoftCard(Modifier.fillMaxWidth()) {
            Text("语言", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                listOf("Chinese", "English", "auto").forEachIndexed { i, label ->
                    if (i > 0) Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(if (draft.lang == label) BlueLo else MaterialTheme.colorScheme.background)
                        .clickable { onDraft(draft.copy(lang = label)) }.padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center) {
                        Text(label, fontSize = 12.sp, color = if (draft.lang == label) BlueHi else Muted)
                    }
                }
            }
        }

        // ── 采样链：上游 qt_tts_params 对三种模式都生效，但每模式独立一份；收起时应用，无小保存键 ──
        Spacer(Modifier.height(12.dp))
        SoftCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("采样链", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(BlueLo)
                    .clickable {
                        if (!editing) { editing = true }
                        else {
                            var q = draft.params
                            var bad = false
                            ParamCatalog.ALL.forEachIndexed { i, sp ->
                                val v = ParamCatalog.withValue(q, sp.key, drafts[i])
                                if (v == null) { onToast("${sp.label} 范围 ${sp.min}~${sp.max}"); bad = true }
                                else q = v
                            }
                            if (!bad) { onDraft(draft.copy(params = q)); editing = false }
                        }
                    }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(if (editing) "收起" else "编辑", fontSize = 12.sp, color = BlueHi)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SamplingPresets.ALL.forEach { sp ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .clickable { onDraft(draft.copy(params = sp.p.copy(lang = draft.lang))); onToast("已套用") }
                        .padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text(sp.name, fontSize = 12.sp, color = BlueHi, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            ParamCatalog.ALL.forEachIndexed { i, sp ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(sp.label, fontSize = 12.sp, color = Muted, modifier = Modifier.width(96.dp))
                    if (editing) {
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.background).padding(horizontal = 8.dp, vertical = 3.dp)) {
                            BasicTextField(value = drafts[i], onValueChange = { drafts[i] = it },
                                textStyle = TextStyle(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface),
                                modifier = Modifier.fillMaxWidth())
                        }
                    } else Text(ParamCatalog.read(draft.params, sp.key), fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                }
            }
        }

        // ── 通用：默认收起，不展开时页面里只有当前模式该有的东西 ──
        Spacer(Modifier.height(12.dp))
        SoftCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("通用", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(BlueLo)
                    .clickable { commonOpen = !commonOpen }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(if (commonOpen) "收起" else "展开", fontSize = 12.sp, color = BlueHi)
                }
            }
            if (commonOpen) {
                Spacer(Modifier.height(8.dp))
                // base 拒绝 instruct，拟声表达在这一模式不给无效开关。
                if (draft.mode != "base")
                    ToggleRow("拟声表达", draft.nonVerbal) { onDraft(draft.copy(nonVerbal = it)) }
                ToggleRow("站点噪声过滤", draft.siteNoise) { onDraft(draft.copy(siteNoise = it)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("段间静音", fontSize = 12.sp, color = Muted, modifier = Modifier.width(96.dp))
                    listOf(0, 300, 600).forEach { v ->
                        Box(Modifier.padding(end = 6.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (draft.gapMs == v) BlueLo else MaterialTheme.colorScheme.background)
                            .clickable { onDraft(draft.copy(gapMs = v)) }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text("${v}ms", fontSize = 12.sp, color = if (draft.gapMs == v) BlueHi else Muted)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("失败重做", fontSize = 12.sp, color = Muted, modifier = Modifier.width(96.dp))
                    listOf(0, 1, 2).forEach { v ->
                        Box(Modifier.padding(end = 6.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (draft.gateRetries == v) BlueLo else MaterialTheme.colorScheme.background)
                            .clickable { onDraft(draft.copy(gateRetries = v)) }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text("$v 次", fontSize = 12.sp, color = if (draft.gateRetries == v) BlueHi else Muted)
                        }
                    }
                }
            }
        }

        // ── 试听文字：这一模式自己的一句，随右上角保存落盘 ──
        Spacer(Modifier.height(12.dp))
        SoftCard(Modifier.fillMaxWidth()) {
            Text("试听文字", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.background).padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart) {
                BasicTextField(value = draft.previewText,
                    onValueChange = { onDraft(draft.copy(previewText = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface))
            }
            Spacer(Modifier.height(8.dp))
            SmallPill("试听") {
                onPreview()
                onToast("试听中")
            }
        }
    }
}

/** 单行文本卡：附加语气 / 念法共用，不写解释句。 */
@Composable
private fun VoiceTextField(title: String, value: String, hint: String, onValue: (String) -> Unit) {
    SoftCard(Modifier.fillMaxWidth()) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background).padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart) {
            BasicTextField(value = value, onValueChange = onValue, modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface),
                decorationBox = { inner -> if (value.isEmpty()) Text(hint, fontSize = 13.sp, color = Muted); inner() })
        }
    }
}

@Composable
private fun ToggleRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Box(Modifier.width(38.dp).height(22.dp).clip(CircleShape)
            .background(if (on) Blue else Hair), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.size(18.dp).clip(CircleShape).background(Color.White)
                .offset(x = if (on) (-2).dp else (-18).dp))
        }
    }
}

/** ③ 首页下半任务管理（备用骨架；HomePage 内联了同一份派生数据的列表）。 */
@Composable
fun TaskSection(d: NbDerive, onToast: (String) -> Unit, modifier: Modifier = Modifier) {
    var facet by remember { mutableStateOf(0) }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("全部 ${d.countAll}", "合成中 ${d.countDoing}", "已完成 ${d.countDone}")
                .forEachIndexed { i, label ->
                    val on = i == facet
                    Box(Modifier.clip(RoundedCornerShape(18.dp))
                        .background(if (on) BlueLo else MaterialTheme.colorScheme.surface)
                        .border(0.5.dp, if (on) Blue else Hair, RoundedCornerShape(18.dp))
                        .clickable { facet = i }.padding(horizontal = 14.dp, vertical = 9.dp)) {
                        Text(label, fontSize = 12.sp, color = if (on) BlueHi else Muted)
                    }
                }
        }
        Spacer(Modifier.height(12.dp))
        SoftCard(Modifier.fillMaxWidth().weight(1f)) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Glyph(GlyphKind.TASKS, Muted, 36.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(if (d.tasks.isEmpty()) "暂无任务" else "${d.tasks.size} 个任务",
                        fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(4.dp))
                    Text(d.scope, fontSize = 12.sp, color = Muted)
                }
            }
        }
    }
}

/** ④ 更多页：模型 / 连接 / 网关 / 中继 / 请求归档 / 播放 / 设置 / 软件，全部真接。 */
@Composable
fun MorePage(
    repo: NbRepository,
    onToast: (String) -> Unit,
    onImportModel: () -> Unit,
    onExportLog: () -> Unit,
    onCopy: (String) -> Unit,
    onPickExportTree: () -> Unit,
    onExportAudio: () -> Unit,
    onCheckUpdate: () -> Unit,
    onImportVoiceRef: () -> Unit,
    onOpenLog: () -> Unit,
    onOpenAbout: () -> Unit,
    onPullRelay: () -> Unit,
    onUploadLog: () -> Unit,
    onUploadLogImage: () -> Unit,
    onBackup: (Boolean) -> Unit = {},
    onRestore: () -> Unit = {},
    onExportM4a: () -> Unit = {},
    onPing: () -> Unit = {},
    onReplay: (String) -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onOpenKeepAlive: () -> Unit = {},
    onUploadImages: () -> Unit = {},
    onOpenGatewayWeb: () -> Unit = {},
    onSkipUpdate: () -> Unit = {},
    onClearUpdateSkip: () -> Unit = {},
    updateStateText: String = "",
    version: String = "0",
    modelTick: Int = 0,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val state by repo.state.collectAsState()
    val ms = remember(state.voiceMode, modelTick) { ModelStore.status(ctx, state.voiceMode) }
    var remoteUrl by remember { mutableStateOf(state.remote.url) }
    var remoteToken by remember { mutableStateOf(state.remote.token) }
    var lanUrl by remember { mutableStateOf(state.lan.url) }
    var relayRepo by remember { mutableStateOf(state.relayRepo) }
    var relayToken by remember { mutableStateOf(state.relayToken) }
    var archiveAll by remember { mutableStateOf(false) }
    var archiveTab by remember { mutableStateOf(RequestArchive.GATEWAY) }
    // v0.7.0 · 老听本请求留存的多选删除 / 二次确认
    var archiveMulti by remember { mutableStateOf(false) }
    var archiveChecked by remember { mutableStateOf(setOf<String>()) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmMultiDelete by remember { mutableStateOf(false) }
    val gw = if (archiveAll) RequestArchive.list(ctx, archiveTab, 100) else RequestArchive.list(ctx, archiveTab, 10)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp).padding(bottom = 96.dp)) {
        Spacer(Modifier.height(12.dp))
        Text("更多", fontSize = 20.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface)
        GroupLabel("模型 · 上游 qwentts.cpp")
        SoftCard(Modifier.fillMaxWidth()) {
            Text(if (ms.ready) "当前模式权重已齐备" else "缺：" + ms.missing.joinToString("、"),
                fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(if (NativeTts.available) NativeTts.version else "本地引擎未就绪",
                fontSize = 12.sp, color = Muted)
            Spacer(Modifier.height(10.dp))
            Row {
                SmallPill("导入 GGUF") { onImportModel() }
                Spacer(Modifier.width(8.dp))
                SmallPill("复制 4 个地址") { onCopy(ModelLinks.all(true)); onToast("已复制 4 条地址") }
                Spacer(Modifier.width(8.dp))
                SmallPill("备用地址") { onCopy(ModelLinks.all(false)); onToast("已复制") }
            }
            if (state.voiceMode == "base") {
                Spacer(Modifier.height(8.dp))
                SmallPill(if (state.voiceRef.isBlank()) "导入参考音频" else "重选参考音频") { onImportVoiceRef() }
            }
        }
        GroupLabel("连接")
        SoftCard(Modifier.fillMaxWidth()) {
            FieldLine("远端请求 · HTTP 地址", remoteUrl) { remoteUrl = it }
            FieldLine("远端 Token", remoteToken) { remoteToken = it }
            FieldLine("局域网请求 · HTTP 地址", lanUrl) { lanUrl = it }
            FieldLine("网关 Token", state.gatewayToken) { repo.setGatewayToken(it) }
            Spacer(Modifier.height(6.dp))
            Row {
                SmallPill("保存地址") {
                    repo.setRemote(state.remote.copy(url = remoteUrl.trim(), token = remoteToken.trim()))
                    repo.setLan(state.lan.copy(url = lanUrl.trim()))
                    onToast("地址已保存")
                }
                Spacer(Modifier.width(8.dp))
                SmallPill("测一下连通") { onPing() }
            }
            Spacer(Modifier.height(6.dp))
            SmallPill("打开网关内置网页") { onOpenGatewayWeb() }
        }
        GroupLabel("本机网关（默认关，开了才监听）")
        SoftCard(Modifier.fillMaxWidth()) {
            ToggleRow("允许局域网/本机 POST /speak 建任务", state.gatewayEnabled) { repo.setGatewayEnabled(it) }
            Text(if (state.gatewayEnabled) "本机地址 http://127.0.0.1:${state.gatewayPort}/speak"
                else "关着；不用申请权限，也不占端口", fontSize = 12.sp, color = Muted)
            Spacer(Modifier.height(6.dp))
            Row {
                SmallPill("复制地址") { onCopy("http://127.0.0.1:${state.gatewayPort}/speak") }
                Spacer(Modifier.width(8.dp))
                SmallPill("端口 +1") { repo.setGatewayPort((state.gatewayPort + 1).coerceIn(1024, 65535)) }
            }
        }
        GroupLabel("跨网中继（GitHub 私有仓）")
        SoftCard(Modifier.fillMaxWidth()) {
            FieldLine("仓库 owner/repo", relayRepo) { relayRepo = it }
            FieldLine("Token（不进日志）", relayToken) { relayToken = it }
            Spacer(Modifier.height(6.dp))
            SmallPill("保存中继配置") { repo.setRelay(relayRepo.trim(), relayToken.trim()); onToast("已保存") }
        }
        GroupLabel("请求文本留存（只留文字，不留音频）")
        SoftCard(Modifier.fillMaxWidth()) {
            Row {
                Box(Modifier.clip(RoundedCornerShape(10.dp))
                    .background(if (archiveTab == RequestArchive.GATEWAY) BlueLo else MaterialTheme.colorScheme.background)
                    .clickable { archiveTab = RequestArchive.GATEWAY }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("网关", fontSize = 12.sp, color = if (archiveTab == RequestArchive.GATEWAY) BlueHi else Muted)
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.clip(RoundedCornerShape(10.dp))
                    .background(if (archiveTab == RequestArchive.RELAY) BlueLo else MaterialTheme.colorScheme.background)
                    .clickable { archiveTab = RequestArchive.RELAY }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("中继", fontSize = 12.sp, color = if (archiveTab == RequestArchive.RELAY) BlueHi else Muted)
                }
                Spacer(Modifier.weight(1f))
                SmallPill(if (archiveAll) "只留 10 条" else "展开 100 条") { archiveAll = !archiveAll }
            }
            Spacer(Modifier.height(8.dp))
            if (gw.isEmpty()) Text("这一列还没有请求", fontSize = 12.sp, color = Muted)
            else gw.forEach { e ->
                Row(Modifier.fillMaxWidth().clickable {
                    if (archiveMulti) archiveChecked =
                        if (e.id in archiveChecked) archiveChecked - e.id else archiveChecked + e.id
                    else onCopy(e.text)
                }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (archiveMulti) {
                        Box(Modifier.size(18.dp).clip(RoundedCornerShape(5.dp))
                            .border(1.dp, if (e.id in archiveChecked) Blue else Hair,
                                RoundedCornerShape(5.dp))
                            .background(if (e.id in archiveChecked) Blue else Color.Transparent),
                            contentAlignment = Alignment.Center) {
                            if (e.id in archiveChecked) Glyph(GlyphKind.CHECK, Color.White, 11.dp)
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(e.text.take(28).replace('\n', ' '), fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1)
                    Text("${e.text.length} 字", fontSize = 12.sp, color = Muted)
                    if (!archiveMulti) {
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.clip(RoundedCornerShape(8.dp)).background(BlueLo)
                            .clickable { onReplay(e.text); onToast("这条已重新加进队列") }
                            .padding(horizontal = 8.dp, vertical = 4.dp)) {
                            Text("重放", fontSize = 12.sp, color = BlueHi)
                        }
                    }
                }
            }
            if (gw.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SmallPill(if (archiveMulti) "退出多选" else "多选删除") {
                        archiveMulti = !archiveMulti; archiveChecked = emptySet()
                    }
                    Spacer(Modifier.width(6.dp))
                    if (archiveMulti) SmallPill("删除选中 ${archiveChecked.size}") {
                        if (archiveChecked.isNotEmpty()) confirmMultiDelete = true
                    }
                    Spacer(Modifier.width(6.dp))
                    SmallPill("清空这一列") { confirmClear = true }
                }
            }
            if (confirmClear) AlertDialog(
                onDismissRequest = { confirmClear = false },
                title = { Text("清空这一列？") },
                confirmButton = { TextButton(onClick = {
                    RequestArchive.clear(ctx, archiveTab); confirmClear = false; onToast("已清空")
                }) { Text("清空") } },
                dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } })
            if (confirmMultiDelete) AlertDialog(
                onDismissRequest = { confirmMultiDelete = false },
                title = { Text("删除选中的 ${archiveChecked.size} 条？") },
                confirmButton = { TextButton(onClick = {
                    RequestArchive.remove(ctx, archiveTab, archiveChecked)
                    archiveChecked = emptySet(); archiveMulti = false
                    confirmMultiDelete = false; onToast("已删除")
                }) { Text("删除") } },
                dismissButton = { TextButton(onClick = { confirmMultiDelete = false }) { Text("取消") } })
        }
        GroupLabel("制作与反馈")
        SoftCard(Modifier.fillMaxWidth()) {
            ToggleRow("拼好后删除中间小块（省空间）", state.deletePartsAfterMerge) {
                repo.setDeletePartsAfterMerge(it)
            }
            ToggleRow("剪贴板朗读（悬浮球里点「读剪贴板」）", state.clipReadEnabled) {
                repo.setClipRead(it)
            }
            ToggleRow("播放通知 / 锁屏与耳机线控", state.playNotifEnabled) {
                repo.setPlayNotif(it)
            }
            ToggleRow("中继开始 / 完成 / 失败三态震动", state.relayHapticEnabled) {
                repo.setRelayHaptic(it)
            }
        }
        GroupLabel("播放")
        SoftCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("播放模式", fontSize = 12.sp, color = Muted, modifier = Modifier.width(80.dp))
                listOf("顺序", "随机", "循环").forEachIndexed { i, n ->
                    Box(Modifier.padding(end = 6.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (state.playMode == i) BlueLo else MaterialTheme.colorScheme.background)
                        .clickable { repo.setPlayMode(i) }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(n, fontSize = 12.sp, color = if (state.playMode == i) BlueHi else Muted)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("睡眠定时", fontSize = 12.sp, color = Muted, modifier = Modifier.width(80.dp))
                listOf(0, 10, 20, 30, 60).forEach { v ->
                    Box(Modifier.padding(end = 5.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (state.sleepMinutes == v) BlueLo else MaterialTheme.colorScheme.background)
                        .clickable { repo.setSleepMinutes(v) }.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(if (v == 0) "关" else "${v}分", fontSize = 12.sp,
                            color = if (state.sleepMinutes == v) BlueHi else Muted)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("倍速", fontSize = 12.sp, color = Muted, modifier = Modifier.width(80.dp))
                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { v ->
                    Box(Modifier.padding(end = 5.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (state.speed == v) BlueLo else MaterialTheme.colorScheme.background)
                        .clickable { repo.setSpeed(v) }.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text("${v}×", fontSize = 12.sp, color = if (state.speed == v) BlueHi else Muted)
                    }
                }
            }
        }
        GroupLabel("运行与外观")
        SoftCard(Modifier.fillMaxWidth()) {
            ToggleRow("低电保护（<20% 只拦本地电子书制作）", state.lowBatteryGuard) { repo.setLowBatteryGuard(it) }
            ToggleRow("冷启动自动续跑没做完的块", state.autoResume) { repo.setAutoResume(it) }
            ToggleRow("系统悬浮球（显示实时块数，需授权）", state.floatingBall) { repo.setFloatingBall(it) }
            if (state.floatingBall) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("球大小", fontSize = 12.sp, color = Muted, modifier = Modifier.width(80.dp))
                    listOf(40, 52, 64).forEach { v ->
                        Box(Modifier.padding(end = 5.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (state.ballSizeDp == v) BlueLo else MaterialTheme.colorScheme.background)
                            .clickable { repo.setBallSize(v) }.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Text("${v}dp", fontSize = 12.sp,
                                color = if (state.ballSizeDp == v) BlueHi else Muted)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("透明度", fontSize = 12.sp, color = Muted, modifier = Modifier.width(80.dp))
                    listOf(0.6f, 0.8f, 1f).forEach { v ->
                        Box(Modifier.padding(end = 5.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (state.ballAlpha == v) BlueLo else MaterialTheme.colorScheme.background)
                            .clickable { repo.setBallAlpha(v) }.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Text("${(v * 100).toInt()}%", fontSize = 12.sp,
                                color = if (state.ballAlpha == v) BlueHi else Muted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("导出格式", fontSize = 12.sp, color = Muted, modifier = Modifier.width(80.dp))
                listOf("wav" to "WAV", "m4a" to "M4A（AAC）").forEach { (k, n) ->
                    Box(Modifier.padding(end = 5.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (state.exportFormat == k) BlueLo else MaterialTheme.colorScheme.background)
                        .clickable { repo.setExportFormat(k) }.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(n, fontSize = 12.sp, color = if (state.exportFormat == k) BlueHi else Muted)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("主题", fontSize = 12.sp, color = Muted, modifier = Modifier.width(80.dp))
                listOf("跟随系统", "浅色", "深色").forEachIndexed { i, n ->
                    Box(Modifier.padding(end = 5.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (state.theme == i) BlueLo else MaterialTheme.colorScheme.background)
                        .clickable { repo.setTheme(i) }.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(n, fontSize = 12.sp, color = if (state.theme == i) BlueHi else Muted)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("字号", fontSize = 12.sp, color = Muted, modifier = Modifier.width(80.dp))
                listOf(0.9f, 1f, 1.15f, 1.3f).forEach { v ->
                    Box(Modifier.padding(end = 5.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (state.fontScale == v) BlueLo else MaterialTheme.colorScheme.background)
                        .clickable { repo.setFontScale(v) }.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text("${(v * 100).toInt()}%", fontSize = 12.sp, color = if (state.fontScale == v) BlueHi else Muted)
                    }
                }
            }
        }
        GroupLabel("软件")
        SoftCard(Modifier.fillMaxWidth()) {
            MoreRow("运行日志中心") { onOpenLog() }
            MoreRow("复制脱敏诊断摘要") { onCopy(EventLog.summary(ctx, version)) }
            MoreRow("导出完整日志") { onExportLog() }
            MoreRow("上传诊断日志 · 纯文本") { onUploadLog() }
            MoreRow("上传诊断日志 · 带图") { onUploadLogImage() }
            MoreRow("上传诊断日志 · 多图") { onUploadImages() }
            MoreRow("成品音频库") { onOpenLibrary() }
            MoreRow("后台保活设置") { onOpenKeepAlive() }
            MoreRow("选导出目录") { onPickExportTree() }
            MoreRow("导出章成品到已选目录") { onExportAudio() }
            MoreRow("导出章成品为 M4A") { onExportM4a() }
            MoreRow("备份到 zip · 含音频") { onBackup(true) }
            MoreRow("备份到 zip · 不含音频") { onBackup(false) }
            MoreRow("从 zip 恢复") { onRestore() }
            MoreRow("拉取一次中继请求") { onPullRelay() }
            MoreRow("检查更新") { onCheckUpdate() }
            MoreRow("跳过这个版本") { onSkipUpdate() }
            MoreRow("清掉跳过的版本") { onClearUpdateSkip() }
            if (updateStateText.isNotBlank())
                Text(updateStateText, fontSize = 12.sp, color = Muted,
                    modifier = Modifier.padding(vertical = 4.dp))
            if (state.lastExportResult.isNotBlank())
                Text("上次导出：" + state.lastExportResult, fontSize = 12.sp, color = Muted,
                    modifier = Modifier.padding(vertical = 4.dp))
            MoreRow("关于声册") { onOpenAbout() }
        }
    }
}

@Composable
private fun GroupLabel(t: String) {
    Text(t, fontSize = 12.sp, color = Muted,
        modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp))
}
@Composable
private fun FieldLine(label: String, value: String, onValue: (String) -> Unit) {
    Text(label, fontSize = 12.sp, color = Muted)
    Box(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        BasicTextField(value = value, onValueChange = onValue, modifier = Modifier.fillMaxWidth(),
            textStyle = TextStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface),
            decorationBox = { inner -> if (value.isEmpty()) Text("留空", fontSize = 13.sp, color = Muted); inner() })
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
    Spacer(Modifier.height(6.dp))
}
@Composable
private fun MoreRow(name: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(44.dp).clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically) {
        Text(name, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Text("›", fontSize = 15.sp, color = Muted)
    }
}


/** v0.4.0 · 用户自建描述预设：短名给列表，长文才进模型；同名覆盖、可删。 */
@Composable
private fun UserPresetCard(
    title: String,
    raw: String,
    selected: String,
    onPick: (String) -> Unit,
    onSave: (String) -> Unit,
    onToast: (String) -> Unit,
) {
    // 0.7.6 · 新建预设收进折叠：两块输入框不再常驻占一整屏，也不写解释句。
    var open by remember { mutableStateOf(false) }
    var short by remember { mutableStateOf("") }
    var long by remember { mutableStateOf("") }
    val items = DescPresetStore.decode(raw)
    SoftCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(12.dp)).background(BlueLo)
                .clickable { open = !open }.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text(if (open) "收起" else "＋", fontSize = 12.sp, color = BlueHi)
            }
        }
        if (open) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.background).padding(horizontal = 10.dp, vertical = 7.dp)) {
                BasicTextField(value = short, onValueChange = { short = it }, modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface),
                    decorationBox = { inner -> if (short.isEmpty()) Text("短名", fontSize = 12.sp, color = Muted); inner() })
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.background).padding(horizontal = 10.dp, vertical = 7.dp)) {
                BasicTextField(value = long, onValueChange = { long = it }, modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface),
                    decorationBox = { inner -> if (long.isEmpty()) Text("描述", fontSize = 12.sp, color = Muted); inner() })
            }
            Spacer(Modifier.height(8.dp))
            SmallPill("加入") {
                val (next, msg) = DescPresetStore.save(raw, short, long)
                onSave(next); onToast(msg)
                if (msg.startsWith("已加入")) { short = ""; long = ""; open = false }
            }
            Spacer(Modifier.height(8.dp))
        }
        items.forEach { u ->
            Row(Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (selected == u.id) BlueLo else Color.Transparent)
                .clickable { onPick(u.id); onToast("已选") }
                .padding(horizontal = 8.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(u.short, fontSize = 12.sp, color = if (selected == u.id) BlueHi else MaterialTheme.colorScheme.onSurface)
                    Text(u.long.take(26), fontSize = 12.sp, color = Muted, maxLines = 1)
                }
                Text("删", fontSize = 12.sp, color = Color(0xFFD64545),
                    modifier = Modifier.clickable { onSave(DescPresetStore.delete(raw, u.id)) })
            }
        }
    }
}

/**
 * v0.4.0 · 章节目录页（对照老听本 ChapterHub.kt 的「勾要做哪几章」语义重写）。
 * 勾章不删任何数据：只写 onlyChapters，队列跳过没勾的章；已做好的块一个不动。
 * 每章显示真实块数/状态、失败短码，可单章播放成品、重做失败块、读正文、删书。
 */
@Composable
fun ChapterHubPage(
    bookTitle: String,
    repo: NbRepository,
    onClose: () -> Unit,
    onPlayChapter: (NbTask) -> Unit,
    onRead: (NbTask) -> Unit,
    onToast: (String) -> Unit,
) {
    val state by repo.state.collectAsState()
    // v0.7.0 · 唯一真值：老听本把 47 个 remember、勾选、重做、批量、删书、
    // 进度条全塞进 2435 行 ChapterHub；声册这里只留三态 + 章节名 + 点进去阅读。
    // 所有会改变状态的操作都在首页（首页即任务页），目录一个按钮都不放。
    val chapters = deriveChapters(state, bookTitle)
    val groups = listOf(
        Triple("做好的", ChapterMark.DONE, Good),
        Triple("在做的", ChapterMark.MAKING, Blue),
        Triple("没做的", ChapterMark.PLAIN, Muted),
    )
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .clickable { onClose() }, contentAlignment = Alignment.Center) {
                Text("‹", fontSize = 20.sp, color = Muted)
            }
            Spacer(Modifier.width(10.dp))
            Text(bookTitle, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f), maxLines = 1)
            Text("${chapters.size} 章", fontSize = 12.sp, color = Muted)
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 96.dp)) {
            groups.forEach { (label, mark, tint) ->
                val list = chapters.filter { it.mark == mark }
                if (list.isEmpty()) return@forEach
                item(key = "head:$mark") {
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(tint))
                        Spacer(Modifier.width(8.dp))
                        Text("$label · ${list.size}", fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold, color = tint)
                    }
                }
                items(list.size, key = { "ch:$mark:${list[it].task.id}" }) { i ->
                    val c = list[i]
                    Row(Modifier.fillMaxWidth()
                        .clickable { onRead(c.task) }
                        .padding(vertical = 11.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        // v0.7.1 · 三态不只靠颜色：勾 / 空心圆 / 留空，色觉障碍下也分得开。
                        // 纯展示，目录页依旧只读；形状沿用选章页已有的语言。
                        when (c.mark) {
                            ChapterMark.DONE -> Glyph(GlyphKind.CHECK, tint, 14.dp)
                            ChapterMark.MAKING -> Box(Modifier.size(14.dp)
                                .clip(CircleShape).border(2.dp, tint, CircleShape))
                            ChapterMark.PLAIN -> Spacer(Modifier.width(14.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(c.name, fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f), maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        if (c.mark == ChapterMark.MAKING)
                            Text("${c.done}/${c.total}", fontSize = 12.sp, color = tint)
                        if (c.hasFailure) {
                            Spacer(Modifier.width(8.dp))
                            Text("有失败块", fontSize = 12.sp, color = Color(0xFFC23B3B))
                        }
                    }
                }
            }
            if (chapters.isEmpty()) {
                item(key = "empty") {
                    Column(Modifier.fillMaxWidth().padding(top = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Glyph(GlyphKind.FILE, Muted, 30.dp)
                        Spacer(Modifier.height(10.dp))
                        Text("这本书还没有章节任务", fontSize = 13.sp, color = Muted)
                        Spacer(Modifier.height(8.dp))
                        SmallPill("回首页导入") { onClose() }
                    }
                }
            }
        }
    }
}

/**
 * v0.4.0 · 阅读页：每段一个独立 SelectionContainer（整章只包一个容器，
 * 滚动后框架找不到已回收段落会崩，老听本 1.1.83 踩过），段内选词复制照旧；
 * 代价是不能跨多段连续拖选，阅读进度按「书名|章名」记段号。
 */
@Composable
fun ReadPage(task: NbTask, onClose: () -> Unit, onToast: (String) -> Unit = {}) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val book = task.bookTitle ?: task.title
    val chapter = task.chapter ?: "正文"
    val key = "$book|$chapter"
    val start = ReadingState.get(ctx, key)
    val scroll = rememberScrollState(start * 90)
    val scope = rememberCoroutineScope()
    var marks by remember { mutableStateOf(ReadingState.bookmarks(ctx, book)) }
    var marksOpen by remember { mutableStateOf(false) }
    val paras = task.fullText.split(Regex("\\n{1,}")).filter { it.isNotBlank() }
    fun curPara(): Int = (scroll.value / 90).coerceIn(0, paras.lastIndex.coerceAtLeast(0))
    LaunchedEffect(scroll.value) { ReadingState.save(ctx, key, curPara()) }
    fun refreshMarks() { marks = ReadingState.bookmarks(ctx, book) }
    // v0.7.0 · 阅读页也不堆按钮：只有「返回 / 章名 / 段数 / 书签」一行，
    // 书签面板默认收起；正文逐段独立 SelectionContainer（防回收后拖选崩）。
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)
        .verticalScroll(scroll).padding(bottom = 96.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .clickable { onClose() }, contentAlignment = Alignment.Center) {
                Text("‹", fontSize = 20.sp, color = Muted)
            }
            Spacer(Modifier.width(10.dp))
            Text(chapter, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f), maxLines = 1)
            Text("${paras.size} 段", fontSize = 12.sp, color = Muted)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.clip(RoundedCornerShape(10.dp))
                .background(if (marksOpen) BlueLo else MaterialTheme.colorScheme.surface)
                .clickable { marksOpen = !marksOpen }
                .padding(horizontal = 9.dp, vertical = 5.dp)) {
                Text(if (marksOpen) "收起书签" else "书签 ${marks.size}",
                    fontSize = 12.sp, color = if (marksOpen) BlueHi else Muted)
            }
        }
        if (marksOpen) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically) {
                SmallPill("在第 ${curPara() + 1} 段加书签") {
                    ReadingState.addBookmark(ctx, book, chapter, curPara())
                    refreshMarks(); onToast("已加书签")
                }
                marks.forEach { m ->
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(BlueLo)
                        .clickable {
                            scope.launch { scroll.animateScrollTo(m.para * 90) }
                            onToast("跳到「${m.chapter}」第 ${m.para + 1} 段")
                        }.padding(horizontal = 9.dp, vertical = 6.dp)) {
                        Text("${m.chapter.take(4)}·${m.para + 1}", fontSize = 12.sp,
                            color = BlueHi, maxLines = 1)
                    }
                    Spacer(Modifier.width(3.dp))
                    Text("×", fontSize = 12.sp, color = Muted,
                        modifier = Modifier.clickable {
                            ReadingState.removeBookmark(ctx, book, m.chapter, m.para)
                            refreshMarks()
                        })
                }
                if (marks.isEmpty()) Text("还没有书签", fontSize = 12.sp, color = Muted)
            }
        }
        Spacer(Modifier.height(16.dp))
        paras.forEachIndexed { i, para ->
            SelectionContainer {
                Text("${i + 1}.  ${para.trim()}", fontSize = 15.sp, lineHeight = 26.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp))
            }
        }
    }
}


/**
 * v0.5.0 · 日志中心：把「一个纯文本浮层」换成真能排查的整页。
 * 四态筛选（最近 / 只看报错 / 运行快照 / 搜索）+ 级别与标签二级过滤 +
 * 事件计数 + 复制摘要 / 导出完整日志 / 清空 / 上传 / 刷新。
 * 报错行自动带一条 RUNTIME_STATE（报错前软件在干嘛），不会再「什么都监测不到」。
 */
@Composable
fun LogCenterPage(
    version: String,
    onClose: () -> Unit,
    onToast: (String) -> Unit,
    onCopy: (String) -> Unit,
    onExport: () -> Unit,
    onUpload: () -> Unit,
    onUploadImage: () -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var mode by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var level by remember { mutableStateOf<EventLog.Level?>(null) }
    var tag by remember { mutableStateOf<EventLog.Tag?>(null) }
    val counts = remember(refresh) { EventLog.counts(ctx) }
    val entries = remember(refresh, mode, query, level, tag) {
        EventLog.query(ctx, EventLog.Filter(
            mode = mode, query = query, level = level, tag = tag, limit = 400))
    }
    val modes = listOf("最近事件", "只看报错", "运行快照", "搜索")
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface)
                .clickable { onClose() }, contentAlignment = Alignment.Center) {
                Text("‹", fontSize = 20.sp, color = Muted)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("运行日志", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface)
                Text("共 ${counts.total} 条 · 错误 ${counts.errors} · 警告 ${counts.warns}",
                    fontSize = 12.sp, color = Muted)
            }
            SmallPill("刷新") { EventLog.prune(ctx); refresh++ }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            modes.forEachIndexed { i, m ->
                Box(Modifier.padding(end = 6.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (mode == i) BlueLo else MaterialTheme.colorScheme.surface)
                    .border(0.5.dp, if (mode == i) Blue else Hair, RoundedCornerShape(12.dp))
                    .clickable { mode = i }.padding(horizontal = 11.dp, vertical = 7.dp)) {
                    Text(m, fontSize = 12.sp, color = if (mode == i) BlueHi else Muted)
                }
            }
        }
        if (mode == 3) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(0.5.dp, Hair, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)) {
                BasicTextField(value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text("搜动作 / 详情 / 分类，例如 MERGE、SEG、引擎", fontSize = 13.sp, color = Muted)
                        inner()
                    })
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically) {
            Text("级别", fontSize = 12.sp, color = Muted)
            Spacer(Modifier.width(6.dp))
            EventLog.Level.values().forEach { l ->
                Box(Modifier.padding(end = 5.dp).clip(RoundedCornerShape(9.dp))
                    .background(if (level == l) BlueLo else Color.Transparent)
                    .clickable { level = if (level == l) null else l }
                    .padding(horizontal = 8.dp, vertical = 5.dp)) {
                    Text(l.short, fontSize = 12.sp, color = if (level == l) BlueHi else Muted)
                }
            }
            Spacer(Modifier.width(8.dp))
            Text("分类", fontSize = 12.sp, color = Muted)
            Spacer(Modifier.width(6.dp))
            EventLog.Tag.values().forEach { t ->
                if ((counts.byTag[t] ?: 0) == 0) return@forEach
                Box(Modifier.padding(end = 5.dp).clip(RoundedCornerShape(9.dp))
                    .background(if (tag == t) BlueLo else Color.Transparent)
                    .clickable { tag = if (tag == t) null else t }
                    .padding(horizontal = 8.dp, vertical = 5.dp)) {
                    Text(t.label, fontSize = 12.sp, color = if (tag == t) BlueHi else Muted)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.5.dp, Hair, RoundedCornerShape(16.dp))) {
            if (entries.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Glyph(GlyphKind.SEARCH, Muted, 30.dp)
                        Spacer(Modifier.height(8.dp))
                        Text("这个筛选下还没有事件", fontSize = 13.sp, color = Muted)
                    }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp)) {
                    items(entries.size) { i ->
                        val e = entries[i]
                        val c = when (e.level) {
                            EventLog.Level.ERROR -> Color(0xFFD64545)
                            EventLog.Level.WARN -> Warn
                            EventLog.Level.AUDIT -> BlueHi
                            EventLog.Level.DEBUG -> Muted
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Box(Modifier.width(3.dp).height(30.dp).clip(CircleShape).background(c))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text("${e.level.short}/${e.tag.label} ${e.action}",
                                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c, maxLines = 1)
                                Text(e.detail.ifBlank { "—" }, fontSize = 12.sp, color = Muted, maxLines = 2)
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                                .format(java.util.Date(e.ts)), fontSize = 9.sp, color = Muted)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            SmallPill("复制诊断摘要") { onCopy(EventLog.summary(ctx, version)) }
            Spacer(Modifier.width(6.dp))
            SmallPill("导出完整日志") { onExport() }
            Spacer(Modifier.width(6.dp))
            SmallPill("上传纯文本") { onUpload() }
            Spacer(Modifier.width(6.dp))
            SmallPill("带图上传") { onUploadImage() }
            Spacer(Modifier.width(6.dp))
            SmallPill("清空日志") {
                EventLog.clear(ctx); refresh++
                EventLog.i(ctx, EventLog.Tag.LOG, "LOG_CLEAR", "by=user")
                onToast("已清空，这一条重新开始记")
            }
        }
    }
}


/**
 * v0.7.0 · 选章制作：目录页砍掉的操作落到这里，而这里是「首页任务页」的延伸。
 * 老听本把勾选、批量、重做、删书全塞进目录页（ChapterHub 2435 行 / 47 个状态）；
 * 声册分工：目录只读三态 + 点进去阅读，改动状态一律在任务侧。
 */
@Composable
fun ChapterPickPage(
    bookTitle: String,
    repo: NbRepository,
    onClose: () -> Unit,
    onToast: (String) -> Unit,
) {
    val state by repo.state.collectAsState()
    val chapters = deriveChapters(state, bookTitle)
    var picked by remember(state.onlyChapters) {
        mutableStateOf(state.onlyChapters.split(',').map { it.trim() }
            .filter { it.isNotEmpty() }.toSet())
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .clickable { onClose() }, contentAlignment = Alignment.Center) {
                Text("‹", fontSize = 20.sp, color = Muted)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("选章制作", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface)
                Text(bookTitle, fontSize = 12.sp, color = Muted, maxLines = 1)
            }
            Text("${chapters.size} 章", fontSize = 12.sp, color = Muted)
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(chapters.size, key = { chapters[it].task.id }) { i ->
                val c = chapters[i]
                val on = c.name in picked
                Row(Modifier.fillMaxWidth().clickable {
                    picked = if (on) picked - c.name else picked + c.name
                }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp))
                        .border(1.dp, if (on) Blue else Hair, RoundedCornerShape(6.dp))
                        .background(if (on) Blue else Color.Transparent),
                        contentAlignment = Alignment.Center) {
                        if (on) Glyph(GlyphKind.CHECK, Color.White, 12.dp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(c.name, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f), maxLines = 1)
                    Text(when (c.mark) {
                        ChapterMark.DONE -> "做好"
                        ChapterMark.MAKING -> "${c.done}/${c.total}"
                        ChapterMark.PLAIN -> "没做"
                    }, fontSize = 12.sp, color = when (c.mark) {
                        ChapterMark.DONE -> Good
                        ChapterMark.MAKING -> Blue
                        ChapterMark.PLAIN -> Muted
                    })
                }
            }
            if (chapters.isEmpty()) item {
                Text("这本书还没有章节任务", fontSize = 13.sp, color = Muted,
                    modifier = Modifier.padding(top = 32.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SmallPill("全选") { picked = chapters.map { it.name }.toSet() }
            Spacer(Modifier.width(6.dp))
            SmallPill("清空") { picked = emptySet() }
            Spacer(Modifier.weight(1f))
            SmallPill("只做选中 ${picked.size} 章") {
                repo.setPickedChapters(picked)
                repo.setStopped(false)
                onToast(if (picked.isEmpty()) "改回全部章" else "只做选中的 ${picked.size} 章")
                onClose()
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** v0.7.0 · 老听本 AudioLibrary 的语义重写：成品按书归档、可试听 / 摘除 / 导出。 */
@Composable
fun AudioLibraryPage(
    onClose: () -> Unit,
    onPlay: (AudioItem) -> Unit,
    onExport: () -> Unit,
    onToast: (String) -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var items by remember { mutableStateOf(AudioLibrary.list(ctx)) }
    val fmt = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .clickable { onClose() }, contentAlignment = Alignment.Center) {
                Text("‹", fontSize = 20.sp, color = Muted)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("成品音频", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface)
                Text("按书名分目录 · 章号_章名命名", fontSize = 12.sp, color = Muted)
            }
            Text("${items.size} 个", fontSize = 12.sp, color = Muted)
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 24.dp)) {
            items(items.size, key = { items[it].id }) { i ->
                val a = items[i]
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Glyph(GlyphKind.FILE, BlueHi, 20.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(AudioLibrary.archiveName(a.book, a.chapter, a.index),
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                        Text("${a.book} · ${a.bytes / 1024} KB · ${fmt.format(java.util.Date(a.createdAt))}",
                            fontSize = 12.sp, color = Muted, maxLines = 1)
                    }
                    SmallPill("试听") { onPlay(a) }
                    Spacer(Modifier.width(6.dp))
                    Text("移除", fontSize = 12.sp, color = Muted,
                        modifier = Modifier.clickable {
                            AudioLibrary.remove(ctx, a.id)
                            items = AudioLibrary.list(ctx)
                            onToast("已从成品库摘掉（原文件还在）")
                        })
                }
            }
            if (items.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(top = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Glyph(GlyphKind.FILE, Muted, 30.dp)
                    Spacer(Modifier.height(10.dp))
                    Text("还没有章成品", fontSize = 13.sp, color = Muted)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        SmallPill("导出全部成品") { onExport() }
        Spacer(Modifier.height(24.dp))
    }
}
