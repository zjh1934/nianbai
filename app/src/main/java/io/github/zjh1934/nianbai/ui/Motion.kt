package io.github.zjh1934.nianbai.ui

import androidx.compose.animation.core.spring

/**
 * 动效规格，对齐 FluxDown `FluxMotion`（读过源码）：
 * - `page` = FluxSpring(420f, 1.00f)：**临界阻尼、无回弹**，用于滚动吸附 / 页面推入
 * - `fluid` = FluxSpring(380f, 0.78f)：细条出入场
 *
 * 参考注释原话：「一切动画规格经此取得」「只用弹簧不写时长曲线」。
 * 0.1.9/0.1.10 的「突兀」就是把这些换成了线性 alpha 与 Compose 默认 spring。
 */
object TbMotion {
    val page = spring<Float>(dampingRatio = 1f, stiffness = 420f)
    val fluid = spring<Float>(dampingRatio = 0.78f, stiffness = 380f)
    /** 指示条 left：参考 `liquid` = 520f / 0.66f（略带回弹的滑移）。 */
    val liquid = spring<Float>(dampingRatio = 0.66f, stiffness = 520f)
}
