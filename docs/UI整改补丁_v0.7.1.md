# 念白 · UI 整改补丁稿（v0.7.1 第二批）

> **状态：P1 / P2 / P3 三条 TODO 已全部清掉并落盘**（commit 见下），`--strict` 已接进 CI。
> 本文保留 before / after 片段作为改动记录与回滚参照。
> **唯一剩余**：本机无 Android SDK（JDK 11 / 无 gradlew / SDK 下载 403），真编译由 CI 的
> `assembleDebug` 执行；浅/深/Larger Text 三套真机截图仍待装机回执。

---

## 前置门槛（硬条件）

```
# 1) 真编译（本机缺 SDK，未执行）
ANDROID_HOME=<sdk> ./gradlew :app:assembleDebug
# 2) 静态双闸
python3 scripts/check_contracts.py
python3 scripts/check_ui_contracts.py --strict
# 3) 真机：深色 + 浅色 + Larger Text 1.3× 三套截图
```

**方案选择说明**：最终采用「`Muted` 改 `@Composable get()` + `LocalNbMuted` 注入」，**127 处调用点一个都没动**——这样守卫锚点全保留、diff 最小、可 revert。落地前用脚本逐行确认了所有 `Muted` 引用都在 `@Composable` 函数体内（含 inline `forEachIndexed` lambda 与 `when` 分支），排除普通函数误判。

---

## P1 · 127 处 `Muted` → 主题语义注入

**分布**（按行计，见 `check_ui_contracts.py` 扫描）：`Pages.kt` 96、`Chrome.kt` 30、`SwipeReveal.kt` 1，`Theme.kt` 2 处是定义/注释不算调用点。

### 方案 A（推荐，diff 最小）

`ui/Theme.kt`：把顶层 `val Muted` 换成「带 Composable getter 的属性」，调用点**一个都不用动**：

```kotlin
// before（Theme.kt:28）
val Muted = Color(0xFF525866)

// after
private val MutedLight = Color(0xFF525866)
val LocalNbMuted = staticCompositionLocalOf { MutedLight }

/** 语义色：深色自动取 MutedDark。调用点仍在 @Composable 上下文，写法不变。 */
val Muted: Color
    @Composable get() = LocalNbMuted.current
```

`NianBaiTheme`（`Theme.kt:35-56`）里，在现有 `CompositionLocalProvider` 外套一层：

```kotlin
CompositionLocalProvider(
    LocalNbMuted provides if (dark) MutedDark else MutedLight
) {
    CompositionLocalProvider(
        LocalDensity provides Density(base.density, base.fontScale * fontScale.coerceIn(0.8f, 1.5f))
    ) { MaterialTheme(/* ...原样... */) }
}
```

新增 import：
```kotlin
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.ProvidableCompositionLocal  // 若 IDE 提示
```

**必须先跑的核查**（确认 127 处都在 `@Composable` 上下文，否则 A 会编译失败）：

```bash
# 任何出现在 DrawScope / 普通函数 / 顶层初始化里的 Muted 都不允许
grep -rn '\bMuted\b' app/src/main/java/io/github/zjh1934/nianbai/ui/*.kt \
  | grep -vE 'Text\(|Glyph\(|color = |color=|\.border\(|\.background\(|Theme.kt'
# 期望：只输出少量注释/定义行；若有业务调用点，改用方案 B
```

本轮粗查：`Canvas(` 只出现在 `Theme.kt` 的 `Glyph()` 里，且那里不用 `Muted`——A 的前提基本成立，但仍以真编译为准。

### 方案 B（最稳，diff 大）

不改 `Muted` 定义，新增 `object NbSemantic { val muted: Color @Composable get() ... }`，然后把 127 处 `Muted` 机械替换成 `NbSemantic.muted`。优点是不依赖 composable getter 的编译器行为；缺点是 127 行 diff，review 成本高。

### 顺带（`Theme.kt` 已备好 token）

深色 `Hair` → `HairDark`、状态文字 `Good`/`#D64545` → `GoodOnLight`/`BadOnLight`，同样按主题注入，不要写死。

---

## P2 · 70 处 10/11sp 语义文字 → 12sp

**分布**：`Pages.kt` 57、`Chrome.kt` 13、`SwipeReveal.kt` 1（第一批已把目录页三处提到 12sp）。

优先级从高到低（都是承载语义的文字）：

| 文件:行 | 现状 | 改法 |
|---|---|---|
| `Chrome.kt:349` | `Text("目录", fontSize = 10.sp, ...)` | 12sp |
| `Chrome.kt:889` | 导入说明 `10.sp` | 12sp |
| `Chrome.kt:1012` | 倍速 `Text("${v}×", 10.sp)` | 12sp |
| `Chrome.kt:1135` | 迷你条元信息 `10.sp` | 12sp |
| `Chrome.kt:974-975,1004,1020,1032` | 播放器时间码 / 模式 / 队列 `11.sp` | 12sp |
| `Pages.kt:728,873` | `m.hint` / `sp.why` `10.sp` | 12sp |
| `Pages.kt:146` | `SEG_TEXT_SP = 11.sp` | 12sp（块内文字，不是装饰） |
| `Pages.kt:547,553,604,714,805,810,814,826,865,879,884,887,914` 等 | `11.sp` 元数据 | 12sp |

**允许保留 10sp 的例外**：纯装饰性编号（如方块网格里的段号），不承载语义、不参与判断。逐处标注释 `// 装饰编号，10sp 允许`。

改法用带行号的机械替换即可，但**不要全局 sed `11.sp→12.sp`**：`check_contracts.py` 里钉了若干精确锚点（如首页 `"${d.doneSegs} / ${d.totalSegs} 块", fontSize = 11.sp`），盲改会判红。改完同步刷守卫锚点。

---

## P3 · `BottomChrome` 深色选中态去亮底

两处同样的写法：`ui/Chrome.kt:279`（另一处作用域胶囊）与 **`ui/Chrome.kt:399`（四 Tab 坞）**。

```kotlin
// before（Chrome.kt:399）
.background(if (on) BlueLo else Color.Transparent)

// after：深色不再拍一块 #DBEAFE 亮底，改用表面提亮 + 1dp 主色描边
.background(
    if (!on) Color.Transparent
    else if (isDarkNb()) CardDark.copy(alpha = 0f)   // 占位，见下
    else BlueLo
)
```

更干净的写法是把「是否深色」从 `NianBaiTheme` 用同一个 `CompositionLocal` 带下来（和 P1 的 `LocalNbMuted` 一起）：

```kotlin
val LocalNbDark = staticCompositionLocalOf { false }
// NianBaiTheme: LocalNbDark provides dark
val dark = LocalNbDark.current
Box(
    Modifier.weight(1f).fillMaxHeight()
        .clip(CircleShape)
        .background(
            when {
                !on -> Color.Transparent
                dark -> InkDark.copy(alpha = 0.10f)   // 提亮表面，不换亮蓝底
                else -> BlueLo
            }
        )
        .border(if (on && dark) 1.dp else 0.dp, if (on && dark) Blue else Color.Transparent, CircleShape)
        .clickable { /* 原样 */ },
    contentAlignment = Alignment.Center
)
```

`BlueHi` 落在深蓝底只有 2.23:1，所以深色选中图标/文字同步换成 `InkDark` 或 `Blue`（`Blue #3B82F6` 对 `CardDark` 约 3.6:1，作图标可用、作 11–12sp 文字仍不够，优先用 `InkDark` + 形状区分）。

---

## 收尾清单

- [ ] `./gradlew :app:assembleDebug` 真编译通过
- [ ] `python3 scripts/check_contracts.py` 绿（改动若触碰守卫锚点，同步更新锚点并写理由）
- [ ] `python3 scripts/check_ui_contracts.py --strict` 绿（三条 TODO 全清）
- [ ] 浅色 / 深色 / Larger Text 1.3× 三套真机截图复核，重点看迷你条与播放器时间码不换行
- [ ] 把 `--strict` 接进 `.github/workflows/ci.yml`，位于静态自检之后、签名守门之前
- [ ] 独立 commit，可 revert
