package io.github.zjh1934.nianbai.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 滑出动作。参考 FluxDown `SwipeReveal` 的**机制**，代码念白自己写。
 *
 * v0.1.13 修「过渡有问题」——0.1.12 三处硬伤：
 * 1. 外层把容器四角整体削圆 → 露出的蓝色动作块左缘也被削成圆角，
 *    与前景卡交界处出现白缝；参考用 `clipToBounds()` + 动态 [SwipeActionRevealShape]
 *    只裁出「前景实际让出的空间」，动作块左边永远直角贴屏幕、右边严丝合缝被卡片盖住。
 * 2. 动作块全程 100% 显示 → 松手「啪」地全出来；参考每块 `alpha = |x|/块宽`、`scale = 0.6+0.4·rv`
 *    **随手指位移逐帧渐显放大**。
 * 3. 松手用 Compose 默认弹簧且不取消旧 job → 带莫名回弹、连拖会叠动画；
 *    参考 `motion.of(fluid)` = 380f/0.78f，且 `job?.cancel()`。
 *
 * 另补齐：手写 `awaitEachGesture` slop（|dx|>10dp 且 >1.4|dy| 才接管，|dy|>12dp 让给滚动），
 * 只布局当前侧动作（另一侧不测量、不留透明可点区），`isOpen` 时盖 tap-to-close 层。
 */
data class TbSwipeAction(
    val label: String,
    val tone: TbSwipeTone,
    val showLabel: Boolean = false,
    val onClick: () -> Unit,
)

enum class TbSwipeTone { Accent, Neutral, Danger }

/** 同一屏只允许一行展开；列表滚动时全部收回。 */
@Stable
class SwipeRevealCoordinator {
    var openToken by mutableStateOf<Any?>(null)
        private set

    fun claim(token: Any) { openToken = token }
    fun release(token: Any) { if (openToken == token) openToken = null }
    fun clearIf(token: Any) { if (openToken == token) openToken = null }
    fun closeAll() { openToken = null }

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            closeAll()
            return Offset.Zero
        }
    }
}

@Composable
fun rememberSwipeRevealCoordinator(): SwipeRevealCoordinator = remember { SwipeRevealCoordinator() }

val LocalSwipeRevealCoordinator = compositionLocalOf<SwipeRevealCoordinator?> { null }

private val ACTION_W = 56.dp
private val ACTION_LABEL_W = 68.dp
private val ACTION_GAP = 6.dp
private val ACTION_PAD = 6.dp
private val SETTLE = 56.dp
private val FULL_SWIPE_EXTRA = 70.dp

private fun actionWidth(showLabel: Boolean) = if (showLabel) ACTION_LABEL_W else ACTION_W

/**
 * v0.1.16：两侧共用的渐显函数。
 * 0.1.13 用 `|x| / 单块宽` 算 rv，右滑只有一块（68dp）所以渐进明显；
 * 左滑有两块、每块 56dp，手指刚过 56dp 两块就都满显，看着像「动效没做进去」。
 * 现在按**该侧总露出宽度**归一化，多块再依次错峰长出，左右完全对称。
 */
private fun revealProgress(x: Float, full: Float, index: Int, count: Int): Float {
    if (full <= 0f) return 0f
    val p = (abs(x) / full).coerceIn(0f, 1f)
    val stagger = if (count > 1) index * 0.18f else 0f
    return ((p - stagger) / (1f - stagger)).coerceIn(0f, 1f)
}

/** 逐项取整到像素，避免分数密度下先累加 dp 再取整导致按钮欠露。 */
private fun Density.revealWidth(actions: List<TbSwipeAction>): Float =
    if (actions.isEmpty()) 0f
    else actions.sumOf { actionWidth(it.showLabel).toPx().toDouble() }.toFloat() +
        (actions.size - 1) * ACTION_GAP.toPx() + 2 * ACTION_PAD.toPx()

/** 只裁出前景行实际让出的那块矩形，拖动/回弹中动作盘与前景永不透叠。 */
private class SwipeActionRevealShape(private val offset: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val left = if (offset < 0f) (size.width + offset).coerceAtLeast(0f) else 0f
        val right = if (offset > 0f) offset.coerceAtMost(size.width) else if (offset < 0f) size.width else 0f
        return Outline.Rectangle(Rect(left, 0f, right, size.height))
    }
}

@Composable
private fun ActionTile(
    action: TbSwipeAction,
    leading: Boolean,
    index: Int,
    count: Int,
    offset: () -> Float,
    full: () -> Float,
    onAction: () -> Unit,
) {
    val (bg, fg) = when (action.tone) {
        TbSwipeTone.Accent -> Blue to Color.White
        TbSwipeTone.Neutral -> Color(0xFFF1F3F6) to Muted
        TbSwipeTone.Danger -> Color(0xFFFDE8E8) to Color(0xFFD64545)
    }
    Column(
        Modifier.width(actionWidth(action.showLabel))
            .fillMaxHeight()
            .graphicsLayer {
                val x = offset()
                val visible = if (leading) x > 0f else x < 0f
                // 两侧共用同一套 revealProgress：左滑两块也跟着手指依次长出
                val rv = if (visible) revealProgress(x, full(), index, count) else 0f
                alpha = rv
                val s = 0.6f + 0.4f * rv
                scaleX = s
                scaleY = s
            }
            .background(bg, RoundedCornerShape(12.dp))
            .clickable { onAction() }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        Glyph(
            when (action.tone) {
                TbSwipeTone.Accent -> GlyphKind.PLAY
                TbSwipeTone.Neutral -> GlyphKind.CLIPBOARD
                TbSwipeTone.Danger -> GlyphKind.TRASH
            },
            fg, 20.dp
        )
        if (action.showLabel) {
            Text(action.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                color = fg, maxLines = 1)
        }
    }
}

/**
 * 向右滑露出 [startActions]，向左滑露出 [endActions]。
 * 过渡全程由手指位移驱动，松手才用 `fluid` 弹簧收束，无逐帧协程。
 */
@Composable
fun SwipeReveal(
    startActions: List<TbSwipeAction>,
    endActions: List<TbSwipeAction>,
    coordinator: SwipeRevealCoordinator,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val token = remember { Any() }
    val offset = remember { mutableFloatStateOf(0f) }
    val isOpen = remember { mutableStateOf(false) }
    val job = remember { arrayOfNulls<Job>(1) }
    val start by rememberUpdatedState(startActions)
    val end by rememberUpdatedState(endActions)
    val startReveal by rememberUpdatedState(with(density) { revealWidth(startActions) })
    val endReveal by rememberUpdatedState(with(density) { revealWidth(endActions) })

    fun settleTo(target: Float) {
        job[0]?.cancel()
        job[0] = scope.launch {
            animate(offset.floatValue, target, animationSpec = TbMotion.fluid) { v, _ ->
                offset.floatValue = v
            }
            isOpen.value = target != 0f
        }
    }

    // 别的行展开 / 列表滚动收起 → 本行收回（snapshotFlow 比按值重建稳）
    LaunchedEffect(coordinator) {
        snapshotFlow { coordinator.openToken }.collect { open ->
            if (open !== token && offset.floatValue != 0f) settleTo(0f)
        }
    }
    DisposableEffect(coordinator) {
        onDispose { coordinator.clearIf(token) }
    }

    val gesture = Modifier.pointerInput(Unit) {
        val slopX = 10.dp.toPx()
        val slopY = 12.dp.toPx()
        val holdPx = SETTLE.toPx()
        val extraPx = FULL_SWIPE_EXTRA.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val base = offset.floatValue
            var dx = 0f
            var dy = 0f
            var dragging = false
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                // v0.1.16：父级 LazyColumn 消费掉的 move 不再直接放弃手势，
                // 仍累积 dx/dy 交给 slop 判定谁赢——左滑常被竖向滚动抢走就是这个 break 造成的。
                if (!change.pressed) break
                val d = change.positionChange()
                dx += d.x
                dy += d.y
                if (!dragging) {
                    if (abs(dx) > slopX && abs(dx) > abs(dy) * 1.4f) {
                        dragging = true
                        job[0]?.cancel()
                        isOpen.value = false
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        coordinator.claim(token)
                    } else if (abs(dy) > slopY) {
                        break // 竖向先发生，把手势还给列表滚动
                    } else {
                        continue
                    }
                }
                change.consume()
                val raw = base + dx
                offset.floatValue = when {
                    raw > 0f -> when {
                        start.isEmpty() -> raw * 0.18f
                        raw > startReveal -> startReveal + (raw - startReveal) * 0.25f
                        else -> raw
                    }
                    raw < 0f -> when {
                        end.isEmpty() -> raw * 0.18f
                        -raw > endReveal -> -(endReveal + (-raw - endReveal) * 0.25f)
                        else -> raw
                    }
                    else -> 0f
                }
            }
            if (!dragging) return@awaitEachGesture
            val x = offset.floatValue
            val side = if (x > 0f) start else end
            val full = if (x > 0f) startReveal else endReveal
            when {
                side.isNotEmpty() && abs(x) > full + extraPx -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    coordinator.release(token)
                    settleTo(0f)
                    side.first().onClick()
                }
                side.isNotEmpty() && abs(x) > holdPx -> {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    coordinator.claim(token)
                    settleTo(if (x > 0f) full else -full)
                }
                else -> {
                    coordinator.release(token)
                    settleTo(0f)
                }
            }
        }
    }

    Box(
        modifier.fillMaxWidth()
            .clipToBounds() // 只裁边界，不削圆角；圆角由任务卡自己提供
            .then(gesture)
            .semantics {
                customActions = (startActions + endActions).map { a ->
                    CustomAccessibilityAction(a.label) { a.onClick(); true }
                }
            },
        propagateMinConstraints = true,
    ) {
        val revealed by remember { derivedStateOf { offset.floatValue != 0f } }
        val leading by remember { derivedStateOf { offset.floatValue > 0f } }
        if (revealed) {
            // 只布局当前侧：另一侧不参与测量，也不留透明但仍可点的操作盘
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer {
                        shape = SwipeActionRevealShape(offset.floatValue.roundToInt().toFloat())
                        clip = true
                    }
                    .clearAndSetSemantics { },
                contentAlignment = if (leading) AbsoluteAlignment.CenterLeft
                                   else AbsoluteAlignment.CenterRight,
            ) {
                val side = if (leading) startActions else endActions
                val sideFull = if (leading) startReveal else endReveal
                Row(
                    Modifier.fillMaxHeight()
                        .padding(horizontal = ACTION_PAD), // 上下不留白：参考蓝块整行高贴边
                    horizontalArrangement = Arrangement.spacedBy(ACTION_GAP),
                ) {
                    side.forEachIndexed { i, a ->
                        ActionTile(
                            a, leading, i, side.size,
                            { offset.floatValue }, { sideFull }
                        ) {
                            coordinator.release(token)
                            settleTo(0f)
                            a.onClick()
                        }
                    }
                }
            }
        }
        Box(
            Modifier.absoluteOffset { IntOffset(offset.floatValue.roundToInt(), 0) }
                .clipToBounds(),
            contentAlignment = Alignment.CenterStart,
        ) {
            content()
            if (isOpen.value) {
                Box(Modifier.matchParentSize().pointerInput(Unit) {
                    detectTapGestures {
                        coordinator.release(token)
                        settleTo(0f)
                    }
                })
            }
        }
    }
}
