package io.github.zjh1934.nianbai.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 滑出动作。参考 FluxDown `SwipeReveal` 的**机制**（方向判定 / 最大露出阻尼 /
 * 松手阈值 / 全幅直执行 / 互斥协调器），代码是念白自己写的，不复制其源码。
 *
 * 映射上的适配：下载器右滑＝「打开文件 / 优先加速」、左滑＝「复制链接 / 删除」；
 * 念白是合成，所以右滑＝**播放 / 继续**，左滑＝**复制文本 / 删除任务**。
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

private val ACTION_W = 60.dp
private val ACTION_LABEL_W = 74.dp
private val ACTION_GAP = 6.dp
private val ACTION_PAD = 6.dp
private val SETTLE = 56.dp
private val FULL_SWIPE_EXTRA = 70.dp

private fun actionsWidth(actions: List<TbSwipeAction>): Float {
    if (actions.isEmpty()) return 0f
    var sum = 2f * ACTION_PAD.value
    actions.forEachIndexed { i, a ->
        if (i > 0) sum += ACTION_GAP.value
        sum += if (a.showLabel) ACTION_LABEL_W.value else ACTION_W.value
    }
    return sum
}

@Composable
private fun ActionTile(action: TbSwipeAction) {
    val (bg, fg) = when (action.tone) {
        TbSwipeTone.Accent -> Blue to Color.White
        TbSwipeTone.Neutral -> Color(0xFFF1F3F6) to Muted
        TbSwipeTone.Danger -> Color(0xFFFDE8E8) to Color(0xFFD64545)
    }
    Column(
        Modifier.width(if (action.showLabel) ACTION_LABEL_W else ACTION_W)
            .fillMaxHeight()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable { action.onClick() }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Glyph(
            when (action.tone) {
                TbSwipeTone.Accent -> GlyphKind.PLAY
                TbSwipeTone.Neutral -> GlyphKind.CLIPBOARD
                TbSwipeTone.Danger -> GlyphKind.TRASH
            },
            fg, 22.dp
        )
        if (action.showLabel) {
            Text(action.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = fg)
        }
    }
}

/**
 * 向右滑露出 [startActions]，向左滑露出 [endActions]。
 * - 触摸斜率交给 detectHorizontalDragGestures：|dx|>10dp 且 |dx|>1.4|dy| 才接管，
 *   竖向先发生则把滚动还回去
 * - 最大露出 = 各动作宽 + 间距 + 内边距；越界阻尼 ×0.25，无该侧动作 ×0.18
 * - 松手 |x|>56dp 展开（tick），> 最大露出+70dp 直接执行该侧首个动作（confirm）
 * - 展开后点行内容＝收起；无障碍把动作暴露成 customActions
 * - 拖动期间只写 Float 状态，松手才起一帧动画，不产生逐帧协程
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
    var offsetPx by remember { mutableFloatStateOf(0f) }

    val maxStartPx = with(density) { actionsWidth(startActions).dp.toPx() }
    val maxEndPx = with(density) { actionsWidth(endActions).dp.toPx() }
    val settlePx = with(density) { SETTLE.toPx() }
    val extraPx = with(density) { FULL_SWIPE_EXTRA.toPx() }

    fun glide(to: Float) {
        val from = offsetPx
        scope.launch {
            animate(from, to, animationSpec = spring()) { v, _ -> offsetPx = v }
        }
    }

    // 互斥：别的行展开 / 列表滚动收起时，本行弹回 0
    LaunchedEffect(coordinator.openToken) {
        if (coordinator.openToken != token && offsetPx != 0f) glide(0f)
    }

    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))) {
        Row(
            Modifier.align(Alignment.CenterStart).padding(start = ACTION_PAD),
            horizontalArrangement = Arrangement.spacedBy(ACTION_GAP)
        ) { startActions.forEach { ActionTile(it) } }
        Row(
            Modifier.align(Alignment.CenterEnd).padding(end = ACTION_PAD),
            horizontalArrangement = Arrangement.spacedBy(ACTION_GAP)
        ) { endActions.forEach { ActionTile(it) } }

        Box(
            Modifier.fillMaxWidth()
                .offset { IntOffset(offsetPx.roundToInt(), 0) }
                .pointerInput(token, maxStartPx, maxEndPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { coordinator.claim(token) },
                        onDragEnd = {
                            val x = offsetPx
                            when {
                                x > maxStartPx + extraPx && startActions.isNotEmpty() -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    coordinator.release(token)
                                    startActions.first().onClick()
                                    glide(0f)
                                }
                                x < -maxEndPx - extraPx && endActions.isNotEmpty() -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    coordinator.release(token)
                                    endActions.first().onClick()
                                    glide(0f)
                                }
                                x > settlePx && startActions.isNotEmpty() -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    glide(maxStartPx)
                                }
                                x < -settlePx && endActions.isNotEmpty() -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    glide(-maxEndPx)
                                }
                                else -> {
                                    coordinator.release(token)
                                    glide(0f)
                                }
                            }
                        },
                        onDragCancel = {
                            coordinator.release(token)
                            glide(0f)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            val raw = offsetPx + dragAmount
                            offsetPx = when {
                                raw > maxStartPx && maxStartPx > 0f ->
                                    maxStartPx + (raw - maxStartPx) * 0.25f
                                raw < -maxEndPx && maxEndPx > 0f ->
                                    -maxEndPx + (raw + maxEndPx) * 0.25f
                                raw > 0f && startActions.isEmpty() -> raw * 0.18f
                                raw < 0f && endActions.isEmpty() -> raw * 0.18f
                                else -> raw
                            }
                            change.consume()
                        }
                    )
                }
                .semantics {
                    customActions = buildList {
                        (startActions + endActions).forEach {
                            add(CustomAccessibilityAction(it.label) { it.onClick(); true })
                        }
                    }
                }
                .clickable {
                    if (offsetPx != 0f) {
                        coordinator.release(token)
                        glide(0f)
                    }
                }
        ) { content() }
    }
}
