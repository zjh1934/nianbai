package io.github.zjh1934.nianbai.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.weight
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
import androidx.compose.ui.graphics.Path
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

@Composable
private fun WaveLine(modifier: Modifier, active: Boolean) {
    Canvas(modifier = modifier) {
        val w = this.size.width
        val h = this.size.height
        val p = Path()
        for (i in 0..60) {
            val x = w * i / 60f
            val env = kotlin.math.sin(Math.PI * i / 60.0).toFloat()
            val y = h * 0.5f + kotlin.math.sin(i * 0.55f) * h * 0.34f * env * (if (active) 1f else 0.22f)
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, color = Blue, style = Stroke(width = 4f))
    }
}

/** ① 首页：作用域决定下面的任务范围（左上角下拉）；吞吐区做实时预览；下面一个输入框。 */
@Composable
fun HomePage(
    scope: String,
    onOpenSheet: () -> Unit,
    onPasteSynth: () -> Unit,
    onToast: (String) -> Unit,
) {
    Column(
        Modifier.fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 96.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        // 吞吐 / 实时预览：照下载器 HeroCard 的大读数 + 波形 + 三格统计。
        SoftCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("实时预览", fontSize = 13.sp, color = Muted)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(BlueLo)
                        .clickable { onToast("空壳：暂停 / 继续在 G-5 接入") }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) { Text("全部暂停", fontSize = 12.sp, color = BlueHi) }
            }
            Spacer(Modifier.height(10.dp))
            Text("0.0", fontSize = 44.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface)
            Text("段 / 分钟 · 当前没有合成中的任务", fontSize = 12.sp, color = Muted)
            Spacer(Modifier.height(12.dp))
            WaveLine(Modifier.fillMaxWidth().height(56.dp), active = false)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                listOf("合成中 0", "排队 0", "已完成 0").forEachIndexed { i, s ->
                    if (i > 0) Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(s, fontSize = 12.sp, color = Muted) }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        // 输入框：点整行展开底部 Sheet，点「粘贴」直接拿剪贴板文本。
        Row(
            Modifier.fillMaxWidth().height(54.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, Hair, RoundedCornerShape(16.dp))
                .clickable { onOpenSheet() }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Glyph(GlyphKind.PLUS, Blue, 18.dp)
            Spacer(Modifier.width(8.dp))
            Text("念一段", fontSize = 14.sp, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(14.dp)).background(BlueLo)
                    .clickable { onPasteSynth() }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) { Text("粘贴", fontSize = 12.sp, color = BlueHi) }
        }
        Spacer(Modifier.height(14.dp))
        SoftCard(Modifier.fillMaxWidth()) {
            Text("当前来源 · $scope", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            Text("这一页只显示该来源的任务。空壳阶段不接数据，G-3 由一次派生供数。",
                fontSize = 12.sp, color = Muted)
            Spacer(Modifier.height(8.dp))
            Text("0 条任务", fontSize = 12.sp, color = Muted)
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

/** ③ 任务页：照下载管理模板，分面 + 任务行占位（G-5 接横滑 / 长按 / 多选 / 请求分面）。 */
@Composable
fun TasksPage(onToast: (String) -> Unit) {
    var facet by remember { mutableStateOf(0) }
    val facets = listOf("全部 0", "合成中 0", "排队 0", "已完成 0", "请求 0", "失败 0")
    Column(Modifier.fillMaxSize().padding(bottom = 96.dp)) {
        SoftCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("任务吞吐", fontSize = 13.sp, color = Muted)
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(32.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .clickable { onToast("空壳：视图选项在 G-5 接入") },
                    contentAlignment = Alignment.Center) {
                    Glyph(GlyphKind.SLIDERS, Muted, 18.dp)
                }
            }
            Spacer(Modifier.height(8.dp))
            WaveLine(Modifier.fillMaxWidth().height(40.dp), active = false)
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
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
        Spacer(Modifier.height(14.dp))
        SoftCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text("还没有任务", fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            Text("空壳阶段不接数据。G-5 这一块会变成下载管理那样的任务行：环形进度、一行元信息、",
                fontSize = 12.sp, color = Muted)
            Text("右滑继续 / 左滑删除、长按锚定菜单、图标盘进多选、选择坞批量动作。",
                fontSize = 12.sp, color = Muted)
            Spacer(Modifier.height(8.dp))
            Text("请求分面会把跨网中继 / 远端请求的排队、失败原因、重试也列进来。",
                fontSize = 12.sp, color = Muted)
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
