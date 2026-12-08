# 声册 · 设计契约（DESIGN.md）

> v0.7.1 起生效 · 唯一真源是 `ui/Theme.kt` 与 `ui/*.kt`，本文写规则与理由，不另造一套值。
> 依据：`docs/界面骨架_v1.md` + GitHub ui-craft 的 390pt 测量口径 + Anthropic frontend-design 的 plan-first / 两轮自查。
> **边界**：静态自检绿 ≠ 编译过 ≠ 真机好用（AGENTS.md §9）。

## 1. 产品与视觉论断

离线端侧把整本书变成章节音频的 Android App。用户常把制作挂在后台，回来只想知道「做到哪了」「还差几块」，偶尔点进章节读原文。

> **一张操作台式的合成界面——异常领先，状态用颜色和数字说话；目录页只回答「读到哪章」，所有会改变状态的操作都在首页。**

Surface mode：**Operate**（工具型），精度优先于表现。Boldness 只花在一处：首页 10 列正方块网格；其余一律克制。不换字体、不换主色、不重新设计已有语言。

## 2. Token（`ui/Theme.kt` 逐字对齐）

| 类别 | Token | 值 | 用途 / 实测 |
|---|---|---|---|
| 主色 | `Blue` / `BlueHi` / `BlueLo` | `#3B82F6` / `#2563EB` / `#DBEAFE` | 主操作 / 文字 / 浅色选中底。`BlueHi` 白底 5.17:1 |
| 地面 | `Paper` / `PaperDark` / `CardDark` | `#F4F5F7` / `#0E1117` / `#1C212B` | 浅底 / 深底 / 深色卡片 |
| 文字 | `Ink` / `InkDark` / `Muted` | `#0E1116` / `#ECEEF2` / `#525866` | `Muted` 白底 7.13:1、Paper 6.53:1；**深色下禁用**（CardDark 2.26:1） |
| 深色语义 | `MutedDark` | `#9AA3B2` | CardDark **6.34:1** / PaperDark **7.43:1** |
| 深色语义 | `HairDark` | `#303845` | 深色结构线（非文本 3:1 口径） |
| 状态文字 | `GoodOnLight` / `BadOnLight` | `#0B7F58` / `#C23B3B` | 白底 5.01:1 / 5.27:1；**色块**仍用 `Good` / `#D64545` |
| 语义 | `Good` / `Warn` / `Hair` | `#0E9F6E` / `#D97706` / `#E2E5EA` | 完成 / 警告 / 浅色分隔线 |

**形状与栅格**：卡片 20dp、Pill 18dp、迷你条 16dp、Tab 坞全圆、方块 7dp（三档圆角，不是一套盖全部）；gutter 16dp；顶栏 56dp、底坞 62dp、迷你条 52dp；行 44–56dp；10 列方块。
**字号**：书名 18sp ＞ 章名 14sp；正文 15sp/26sp 行高；分面 13sp；元数据下限 **12sp**（10sp 只允许纯装饰编号）。
**图标**：`GlyphKind` 全部 Canvas 自绘，24 栅格，零图标库、零 emoji（AGENTS.md §10）。

## 3. 信息架构 · 操作归位（铁律）

| 页面 | 唯一职责 | 改 `NbState` | 入口 |
|---|---|---|---|
| 首页（合成 Tab）= 任务页 | 看进度、停止/继续、多选、选章、导入 | **能，且只有这里** | Tab 0 |
| 目录页 | 三态分组 + 章节名 + 点进去阅读 | 不能 | 切换来源 / 书架 |
| 阅读页 | 正文、断点续读、书签 | 只写阅读位置 | 目录页点章名 |
| 选章制作 | 只写 `onlyChapters` | 单一字段 | 首页「选章」 |
| 成品音频库 | 试听 / 摘除 / 导出 | 只动索引 | 更多页 |
| 更多页 | 设置、诊断、更新、保活 | 设置项 | Tab 3 |
| 播放器 / 通知 / 悬浮球 / 网关网页 | 各自单一职责 | 播放态 / 队列 | 第 3 个 Tab、系统、浏览器 |

`scripts/check_contracts.py` 已把「目录页只读」写成机器判据：出现 `setOnlyChapters(` / `retryFailed(` / `removeBook(` / `onPlayChapter(t)` / 进度条即判红。

## 4. 状态语义矩阵（唯一真值，不许各页各算）

| 面 | 状态 | 判定 |
|---|---|---|
| 章节三态 | 做好的 / 在做的 / 没做的 | `deriveChapters()`：`mergedWav!=null` 或全 DONE → DONE；有 SYNTHESIZING 或「做了一半还剩队列」→ MAKING；其余（含勾选待做）→ PLAIN |
| 块四色 | 已完成 / 排队 / 合成中 / 失败 | `TaskState` 单一枚举 |
| 检查更新 | 检查中 / 已是最新 / 有新版本 / 已跳过 / 失败 | `UpdateChecker.State`，含 `staleByUpgrade` |
| 网关 | 200 / 400 / 401 / 404 / 405 / 413 / 503 | `GatewayContract.ERROR_CODES`，错误体恒 `problem+json` |
| 悬浮球 | 空闲 / 合成中 / 出错 | 三态底色，制作期半透明让位 |
| 四态兜底 | 空 / 加载 / 失败 / 成功 | 每个异步面一行文案 + 一个动作；加载用骨架不用 spinner |

**选中态不能只靠颜色**（ui-craft done-checklist）：Tab 坞 = 实底 + 字重双重；选章 = 勾选框 + ✓；目录三态 = 勾 / 空心圆 / 留空（v0.7.1 补）。

## 5. 验收判据（两个脚本，都能真跑）

| 脚本 | 管什么 | 当前 |
|---|---|---|
| `scripts/check_contracts.py` | 契约 / 包名 / 版本 / IA / 目录只读 / **v0.7.1 新增：深色 token 存在、三态形状、目录页 12sp 下限** | 绿 |
| `scripts/check_ui_contracts.py` | WCAG 实算、10/11sp 扫描、`Muted` 注入判定、深色选中态、三态形状 | **`--strict` 绿（exit 0）** |

`--strict` 已接进 `.github/workflows/ci.yml`，位于契约自检之后、`assembleDebug` 之前。
本机无 Android SDK（JDK 11 / 无 gradlew / SDK 下载 403），真编译由 CI 执行；深色真机截图仍待装机复核。

## 6. 已落地 / 待落地

**已落地（v0.7.1 第一批）**
- `Theme.kt`：新增 4 个深色 / 小字语义 token（纯新增，不动现有引用）
- `Pages.kt` 目录页：三态加形状差异；提示 / 章进度 / 「有失败块」11→12sp；失败红换 `#C23B3B`
- `check_contracts.py`：以上全部写成可回溯判据
- `check_ui_contracts.py`：视觉门禁（实算对比度 + 源码扫描）

**第二批已落地（v0.7.1）**
1. `Muted` → `@Composable get()` + `LocalNbMuted`（深色取 `MutedDark`），**127 处调用点零改动**
2. 71 处 10/11sp 语义文字全量 → 12sp；守卫锚点同步刷新，并新增「全站不许回潮」判据
3. 两处亮 `BlueLo` 选中底 → `nbSelectionBg/nbSelectionFg`，深色改表面提亮 + 1dp 主色描边
4. `check_ui_contracts.py --strict` 三条 TODO 全清（exit 0），已接 CI

**仍待（需真机 / CI）**
- `assembleDebug` 真编译回执（CI 有 JDK 17 + Gradle 8.9 + SDK）
- 浅色 / 深色 / Larger Text 1.3× 三套真机截图复核

## 7. 不要做的事

- 不要为了「显得有设计感」换字体 / 换主色 / 加阴影 / 加渐变：现有克制是项目语言，不是待修的默认值。
- 不要在目录页放任何按钮、勾选、批量、重做、进度条。
- 不要用 emoji 当图标，不要引入图标库。
- 不要在没有真编译的条件下批量替换 128 处调用点——每轮要独立 commit、可 revert。
