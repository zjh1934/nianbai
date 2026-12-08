package io.github.zjh1934.nianbai.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val Blue = Color(0xFF3B82F6)
val BlueHi = Color(0xFF2563EB)
val BlueLo = Color(0xFFDBEAFE)
val Paper = Color(0xFFF4F5F7)
val PaperDark = Color(0xFF0E1117)
val CardDark = Color(0xFF1C212B)
val Ink = Color(0xFF0E1116)
val InkDark = Color(0xFFECEEF2)
private val MutedLight = Color(0xFF525866)
val Hair = Color(0xFFE2E5EA)
val Good = Color(0xFF0E9F6E)
val Warn = Color(0xFFD97706)

// v0.7.1 · 深色 / 小字语义色。数字是 WCAG 相对亮度实算，不是估的：
// Muted #525866 对 CardDark 仅 2.26:1、对 PaperDark 2.65:1，深色下不达标。
// 这套值只作 token 落盘；调用点切换与真编译由下一批完成（见 docs/UI整改补丁_v0.7.1.md）。
val MutedDark = Color(0xFF9AA3B2)    // CardDark 6.34:1 / PaperDark 7.43:1
val HairDark = Color(0xFF303845)     // 深色结构线（不承担文字，按 3:1 非文本口径）
val GoodOnLight = Color(0xFF0B7F58)  // 白底 5.01:1，用于状态文字，色块仍用 Good
val BadOnLight = Color(0xFFC23B3B)   // 白底 5.27:1，用于状态文字，色块仍用 #D64545

// v0.7.1 第二批 · 语义注入：127 处调用点继续写 Muted，深色自动取 MutedDark。
// 默认值必须直接用 MutedLight，不能引用 getter，否则 provider 缺失时递归。
val LocalNbMuted = staticCompositionLocalOf { MutedLight }
val LocalNbDark = staticCompositionLocalOf { false }
val Muted: Color
    @Composable get() = LocalNbMuted.current

/** 选中态底色：深色不再拍亮蓝底，改表面提亮 + 1dp 主色描边。 */
@Composable
fun nbSelectionBg(on: Boolean): Color = when {
    !on -> Color.Transparent
    LocalNbDark.current -> InkDark.copy(alpha = 0.10f)
    else -> BlueLo
}

/** 选中态图标/文字：深色改用 InkDark，避开 BlueHi 对深蓝底 2.23:1。 */
@Composable
fun nbSelectionFg(on: Boolean): Color = when {
    !on -> Muted
    LocalNbDark.current -> InkDark
    else -> BlueHi
}

/** v0.3.0：主题三态（跟随系统 / 浅 / 深）与字号缩放都从 NbState 读，全 App 一处生效。 */
@Composable
fun NianBaiTheme(theme: Int = 0, fontScale: Float = 1f, content: @Composable () -> Unit) {
    val dark = when (theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val base = LocalDensity.current
    CompositionLocalProvider(
        LocalNbMuted provides if (dark) MutedDark else MutedLight,
        LocalNbDark provides dark
    ) {
        CompositionLocalProvider(
            LocalDensity provides Density(base.density, base.fontScale * fontScale.coerceIn(0.8f, 1.5f))
        ) {
            MaterialTheme(
                colorScheme = if (dark) {
                    darkColorScheme(
                        primary = Blue, background = PaperDark, surface = CardDark,
                        onSurface = InkDark, onBackground = InkDark,
                        onSurfaceVariant = MutedDark
                    )
                } else {
                    lightColorScheme(
                        primary = Blue, background = Paper, surface = Color.White,
                        onSurface = Ink, onBackground = Ink,
                        onSurfaceVariant = MutedLight
                    )
                },
                content = content
            )
        }
    }
}

/** 全部图标几何自绘：零图标库依赖，也不复制任何第三方素材。 */
enum class GlyphKind {
    HOME, MIXER, TASKS, MORE, PLAY, PAUSE, PLUS, ARROW_DOWN,
    FILE, CLIPBOARD, SLIDERS, SEARCH, PREV, NEXT, CHECK, TRASH, EXTERNAL
}

@Composable
fun Glyph(kind: GlyphKind, tint: Color, iconSize: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(iconSize)) {
        val w = iconSize.toPx()
        val h = w
        val sw = w * 0.085f
        val stroke = Stroke(width = sw)
        when (kind) {
            GlyphKind.HOME -> {
                drawPath(
                    Path().apply {
                        moveTo(w * 0.10f, h * 0.50f)
                        lineTo(w * 0.50f, h * 0.14f)
                        lineTo(w * 0.90f, h * 0.50f)
                        moveTo(w * 0.24f, h * 0.42f)
                        lineTo(w * 0.24f, h * 0.88f)
                        lineTo(w * 0.76f, h * 0.88f)
                        lineTo(w * 0.76f, h * 0.42f)
                    }, color = tint, style = stroke
                )
            }
            GlyphKind.MIXER -> {
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.12f, h * 0.30f), androidx.compose.ui.geometry.Offset(w * 0.88f, h * 0.30f), sw)
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.12f, h * 0.55f), androidx.compose.ui.geometry.Offset(w * 0.88f, h * 0.55f), sw)
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.12f, h * 0.80f), androidx.compose.ui.geometry.Offset(w * 0.88f, h * 0.80f), sw)
                drawCircle(tint, radius = w * 0.09f, center = androidx.compose.ui.geometry.Offset(w * 0.34f, h * 0.30f))
                drawCircle(tint, radius = w * 0.09f, center = androidx.compose.ui.geometry.Offset(w * 0.68f, h * 0.55f))
                drawCircle(tint, radius = w * 0.09f, center = androidx.compose.ui.geometry.Offset(w * 0.46f, h * 0.80f))
            }
            GlyphKind.TASKS -> {
                for (i in 0..2) {
                    val y = h * (0.28f + i * 0.24f)
                    drawCircle(tint, radius = w * 0.055f, center = androidx.compose.ui.geometry.Offset(w * 0.20f, y))
                    drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.36f, y), androidx.compose.ui.geometry.Offset(w * 0.86f, y), sw)
                }
            }
            GlyphKind.MORE -> {
                for (r in 0..1) for (c in 0..1) {
                    drawRect(
                        tint,
                        topLeft = androidx.compose.ui.geometry.Offset(w * (0.18f + c * 0.42f), h * (0.18f + r * 0.42f)),
                        size = androidx.compose.ui.geometry.Size(w * 0.26f, h * 0.26f),
                        style = stroke
                    )
                }
            }
            GlyphKind.PLAY -> {
                drawPath(
                    Path().apply {
                        moveTo(w * 0.30f, h * 0.18f)
                        lineTo(w * 0.84f, h * 0.50f)
                        lineTo(w * 0.30f, h * 0.82f)
                        close()
                    }, color = tint
                )
            }
            GlyphKind.PAUSE -> {
                drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(w * 0.28f, h * 0.20f), size = androidx.compose.ui.geometry.Size(w * 0.16f, h * 0.60f))
                drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(w * 0.58f, h * 0.20f), size = androidx.compose.ui.geometry.Size(w * 0.16f, h * 0.60f))
            }
            GlyphKind.PLUS -> {
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.50f, h * 0.22f), androidx.compose.ui.geometry.Offset(w * 0.50f, h * 0.78f), sw * 1.3f)
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.22f, h * 0.50f), androidx.compose.ui.geometry.Offset(w * 0.78f, h * 0.50f), sw * 1.3f)
            }
            GlyphKind.ARROW_DOWN -> {
                drawPath(
                    Path().apply {
                        moveTo(w * 0.24f, h * 0.40f)
                        lineTo(w * 0.50f, h * 0.66f)
                        lineTo(w * 0.76f, h * 0.40f)
                    }, color = tint, style = stroke
                )
            }
            GlyphKind.FILE -> {
                drawPath(
                    Path().apply {
                        moveTo(w * 0.24f, h * 0.14f)
                        lineTo(w * 0.62f, h * 0.14f)
                        lineTo(w * 0.80f, h * 0.32f)
                        lineTo(w * 0.80f, h * 0.86f)
                        lineTo(w * 0.24f, h * 0.86f)
                        close()
                    }, color = tint, style = stroke
                )
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.62f, h * 0.14f), androidx.compose.ui.geometry.Offset(w * 0.62f, h * 0.34f), sw)
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.62f, h * 0.34f), androidx.compose.ui.geometry.Offset(w * 0.80f, h * 0.34f), sw)
            }
            GlyphKind.CLIPBOARD -> {
                drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(w * 0.24f, h * 0.22f), size = androidx.compose.ui.geometry.Size(w * 0.52f, h * 0.62f), style = stroke)
                drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(w * 0.38f, h * 0.14f), size = androidx.compose.ui.geometry.Size(w * 0.24f, h * 0.14f))
            }
            GlyphKind.SLIDERS -> {
                for (i in 0..1) {
                    val y = h * (0.36f + i * 0.30f)
                    drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.12f, y), androidx.compose.ui.geometry.Offset(w * 0.88f, y), sw)
                    drawCircle(tint, radius = w * 0.10f, center = androidx.compose.ui.geometry.Offset(w * (0.36f + i * 0.30f), y))
                }
            }
            GlyphKind.SEARCH -> {
                drawCircle(tint, radius = w * 0.26f, center = androidx.compose.ui.geometry.Offset(w * 0.44f, h * 0.44f), style = stroke)
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.63f, h * 0.63f), androidx.compose.ui.geometry.Offset(w * 0.84f, h * 0.84f), sw)
            }
            GlyphKind.PREV -> {
                drawPath(Path().apply {
                    moveTo(w * 0.70f, h * 0.20f); lineTo(w * 0.32f, h * 0.50f); lineTo(w * 0.70f, h * 0.80f); close()
                }, color = tint)
                drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(w * 0.24f, h * 0.20f), size = androidx.compose.ui.geometry.Size(w * 0.09f, h * 0.60f))
            }
            GlyphKind.NEXT -> {
                drawPath(Path().apply {
                    moveTo(w * 0.30f, h * 0.20f); lineTo(w * 0.68f, h * 0.50f); lineTo(w * 0.30f, h * 0.80f); close()
                }, color = tint)
                drawRect(tint, topLeft = androidx.compose.ui.geometry.Offset(w * 0.68f, h * 0.20f), size = androidx.compose.ui.geometry.Size(w * 0.09f, h * 0.60f))
            }
            GlyphKind.CHECK -> {
                drawPath(Path().apply {
                    moveTo(w * 0.20f, h * 0.52f); lineTo(w * 0.42f, h * 0.74f); lineTo(w * 0.82f, h * 0.28f)
                }, color = tint, style = stroke)
            }
            GlyphKind.TRASH -> {
                // 垃圾桶：盖、提手、桶身、两道竖线
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.16f, h * 0.26f), androidx.compose.ui.geometry.Offset(w * 0.84f, h * 0.26f), sw)
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.40f, h * 0.26f), androidx.compose.ui.geometry.Offset(w * 0.44f, h * 0.14f), sw)
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.44f, h * 0.14f), androidx.compose.ui.geometry.Offset(w * 0.60f, h * 0.14f), sw)
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.60f, h * 0.14f), androidx.compose.ui.geometry.Offset(w * 0.64f, h * 0.26f), sw)
                drawPath(Path().apply {
                    moveTo(w * 0.24f, h * 0.26f); lineTo(w * 0.28f, h * 0.86f)
                    lineTo(w * 0.72f, h * 0.86f); lineTo(w * 0.76f, h * 0.26f)
                }, color = tint, style = stroke)
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.42f, h * 0.40f), androidx.compose.ui.geometry.Offset(w * 0.42f, h * 0.72f), sw)
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.58f, h * 0.40f), androidx.compose.ui.geometry.Offset(w * 0.58f, h * 0.72f), sw)
            }
            GlyphKind.EXTERNAL -> {
                // 外跳：右下开口方框 + 右上斜出箭头（参考下载管理任务行右侧常驻圆钮）
                drawPath(Path().apply {
                    moveTo(w * 0.20f, h * 0.42f); lineTo(w * 0.20f, h * 0.82f); lineTo(w * 0.60f, h * 0.82f)
                }, color = tint, style = stroke)
                drawLine(tint, androidx.compose.ui.geometry.Offset(w * 0.40f, h * 0.62f), androidx.compose.ui.geometry.Offset(w * 0.82f, h * 0.20f), sw)
                drawPath(Path().apply {
                    moveTo(w * 0.56f, h * 0.20f); lineTo(w * 0.82f, h * 0.20f); lineTo(w * 0.82f, h * 0.46f)
                }, color = tint, style = stroke)
            }
        }
    }
}
