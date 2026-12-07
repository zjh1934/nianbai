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
 * ① 首页上半：**四种来源共用同一张实时预览卡**（B1v4 骨架）。
 *
 * 用户 12-08 定稿：套 A 四案作废，输入朗读 / 远端请求 / 局域网请求 不再另造一套卡，
 * 全部套电子书这套。差异只在数据层，不在骨架层：
 * - 电子书：标题＝书名（带切书）、副标题＝「第 3 章 / 10 / 76 段」、块区＝章节音频小块
 * - 其余三种：标题＝来源名、副标题＝「块 10 / 76」占位、块区＝纯音频小块
 *   **非电子书「框里显示什么文字」还没定，本版不写死任何文本呈现逻辑**，等设计确认再填。
 *
 * 骨架四行固定：标题（BOOK_TITLE_SP 20 > CHAPTER_SP 15）→ 纯整本进度条（两端与块区对齐、
 * 不标百分比不标段数）→ 副标题 → 固定高度 10 列正方块区（上下滑、无展开键、底部渐隐）。
 */
private val BOOK_TITLE_SP = 20.sp
private val CHAPTER_SP = 15.sp
private val SEG_TEXT_SP = 11.sp
private const val GRID_COLS = 10
private const val DEMO_TOTAL = 76
private const val DEMO_DOING = 10
private val TILE_GAP = 6.dp
private val TILE_AREA_H = 132.dp

@Composable
fun HomePage(
    scope: String,
    onToast: (String) -> Unit,
) {
    Column(
        Modifier.fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 96.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        RealtimePreviewCard(scope = scope, onToast = onToast)
        Spacer(Modifier.height(14.dp))
        TaskSection(scope = scope, onToast = onToast, modifier = Modifier.weight(1f))
    }
}

@Composable
fun RealtimePreviewCard(scope: String, onToast: (String) -> Unit) {
    val isBook = scope == "电子书"
    val title = if (isBook) "《雪落山河》" else scope
    val subLeft = if (isBook) "第 3 章" else "文本"
    val subRight = if (isBook) "$DEMO_DOING / $DEMO_TOTAL 段" else "$DEMO_DOING / $DEMO_TOTAL 块"
    val scroll = rememberScrollState()

    SoftCard(Modifier.fillMaxWidth()) {
        // ① 标题行：书名是主标题；只有电子书有「切换」（没有书可切就不放这个按钮）
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = BOOK_TITLE_SP, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, modifier = Modifier.weight(1f))
            if (isBook) {
                Box(
                    Modifier.clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .clickable { onToast("空壳：切书在 G-3 接入") }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) { Text("切换", fontSize = 12.sp, color = Muted) }
            }
        }
        Spacer(Modifier.height(8.dp))
        // ② 整本 / 整段合成进度条：纯条，不标百分比、不标段数、不写多少章多少节。
        //    与块区同一个父 Column、同样 fillMaxWidth，所以两端严丝合缝对齐。
        Box(
            Modifier.fillMaxWidth().height(5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Box(
                Modifier.fillMaxWidth(0.054f).height(5.dp)
                    .clip(CircleShape).background(Blue)
            )
        }
        Spacer(Modifier.height(12.dp))
        // ③ 副标题行：章名明显小于书名
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(subLeft, fontSize = CHAPTER_SP, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, modifier = Modifier.weight(1f))
            Text(subRight, fontSize = 14.sp, color = BlueHi, maxLines = 1)
        }
        Spacer(Modifier.height(10.dp))
        // ④ 固定高度块区：10 列正方块带连续段号，上下滑，不做展开键。
        Box(Modifier.fillMaxWidth().height(TILE_AREA_H)) {
            Column(Modifier.fillMaxWidth().verticalScroll(scroll)) {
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
            // 底部渐隐：表示下面还有，可以上下滑（不是「展开」）
            Box(
                Modifier.fillMaxWidth().height(26.dp)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(
                        listOf(Color.Transparent, MaterialTheme.colorScheme.surface)))
            )
            // 右侧细滚动条：滑块长度按「露出 / 总行数」
            val shown = (TILE_AREA_H.value / 34f / 8f).coerceIn(0.12f, 1f)
            Box(
                Modifier.width(3.dp).fillMaxHeight().align(Alignment.CenterEnd)
                    .clip(CircleShape).background(MaterialTheme.colorScheme.background)
            )
            Box(
                Modifier.width(3.dp).fillMaxHeight(shown).align(Alignment.TopEnd)
                    .clip(CircleShape).background(Blue)
            )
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
    val facets = listOf("全部 0", "合成中 0", "排队 0", "已完成 0", "请求 0", "失败 0")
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
