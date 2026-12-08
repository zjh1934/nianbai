# 声册 · 项目约定（G-1 起生效）

> 新会话第一件事：按下面的顺序读，不要先翻历史，不要先读归档。

## 🔒 手写铁律（照老听本官方仓库 R418-b 适配）

**代码与认知索引一律手写逐字落盘，不允许用脚本写。**
`.kt` / `AndroidManifest.xml` 等 `.xml` / 守门 `.py` / `ci.yml` / `aoci*.txt` 索引全部手写；
**禁止**用 Python、shell、模板、正则批量替换去生成、改写、注入任何代码或语义条目。
脚本**只允许只读核对**（读、搜、算、验、跑守门、对账、画完自查），一律不得写回代码。
AOCI 的规模标签是机器事实，由 `aoci_check.py --refresh` 按行数校正；F/R/A/S 语义仍由模型创作。

## 🧭 补上下文铁律（照 R421 适配）

做重要决策前自己按需补上下文：项目文件与对话原话、GitHub 线上（仓库 / Release / 订阅源 / CI run）、代码与真值源（`version.txt` / 守门 / 认知索引 / 关键 `.kt`）。判定「凭证失效 / 版本已发 / 功能坏了 / 判据要改 / 要发版 / 要删文件」前必须查一手，查不到就明说查不到，不拿一次失败当事实。

## 阅读顺序

1. `aoci.txt` → `aoci.meta.txt` → `aoci.code.txt`：仓库认知地图，逐文件记着职责、强关系、对外契约和踩过的坑。**别手翻全工程**，先查：

   ```
   python3 scripts/aoci_check.py --lookup <要动的模块或关键字>
   ```

   查不到命中，说明索引该维护了；维护完再打开源码。
2. 仓外看板 `声册_任务看板.md`（待做置顶、每次回复贴全文）→ `工程文件地图.md`（导航，不是验证依据）→ `docs/DESIGN.md`（现行设计契约）。
3. `STATUS.md`（现状）→ `ROADMAP.md`（排期）→ `version.txt`（版本唯一真值源）。
4. 要改哪块，再打开对应源码。改完回到第 1 步核一遍认知是否还对齐。

## 每轮必做

- 进门先读地图与仓外看板，纯只读问答也核一遍现状；有产出就维护受影响 Entry 与看板（待做做完当轮删、每次回复贴全文）。
- 收尾：受影响 Entry 的 F/R/A/S 跟上新事实，`--lookup <本轮主题>` 复查后跑 `aoci_check.py --check` 与 `--selftest`；Baseline 由守门维护，不手改。
- 验证与发版解耦：纯结构轮只跑 rc 真编译、不升版本不发包；出包由用户一句话触发。
- 回复只给结论，不写每轮重复的免责套话；内部判断仍不冒充真机验证。

## 项目硬口径

1. 本仓是**绿地重写**，不是「听本」的重构。老仓只作只读考古：取契约、真值、判据语义与业务规则，**不复制任何实现代码**。只复用 Gradle 构建脚手架的版本组合（AGP 8.7.3 / Kotlin 2.0.21 / Compose BOM 2024.12.01 / Gradle 8.9）。
2. 固定包名 `io.github.zjh1934.nianbai` 与固定签名证书 SHA-256 写在 `contracts/signing.json`，CI 双闸门实查；换包名或换证书会让用户卸载重装。私钥/密码只在 GitHub Secrets（`NIANBAI_*`），不进仓库。
3. **唯一真值在 `core/derive/`**：任务页、首页预览、悬浮球、通知全部读同一份派生结果；段齐不等于章完成。
4. 界面骨架定稿见 `docs/界面骨架_v1.md`：4 Tab（合成 / 调音台 / 播放器 / 更多）+ 右下独立加号球；短按底部 Sheet、长按 380ms 扇形两项；左上角来源 Sheet；右上角只有停止/继续键，**播放器唯一入口是第 3 个 Tab**（0.1.7 砍掉顶栏入口，0.7.2 再次清掉回潮）。
5. 目录页**纯只读**：做好的 / 在做的 / 没做的三态 + 章节名，点章名进阅读页；选章、重做、批量、删除全在首页任务页。
6. 引擎细节只在 `core/tts/`：Qwen3-TTS-GGUF 四文件，权重由用户导入、不进 APK；上游核心用 qwentts.cpp 原码，不用老听本 AI 改过的实现。
7. 判据体系是契约自检 + UI 门禁 + AOCI 守门，不继承老仓任何正则守门。
8. 教程、箭头流程、图文步骤、长解释**不进 App 界面**。
9. 版本从 `0.1.0` 起，不继承 1.1.84；`versionCode` 逐版递增；每轮独立 commit、可 revert。
10. FluxDown（AGPL-3.0）只作交互范式参考，不复制其源码、字体、图标与文案，所有图标几何自绘。
11. 零出站白名单只有三处；运行日志 24h、脱敏、不落正文与书名。
12. 静态自检绿 ≠ 编译过 ≠ 真机好用；真编译由 CI 的 `assembleDebug` 执行。

## 噪声边界（不读、不作认知证据）

`core/tts/upstream/`（上游第三方副本）、`app/src/main/res/`、`gradle/`、界面图集与历史回执、`scripts/__pycache__/`、顶层 `R*_落地报告.md`。

<!-- aoci:begin -->
## AOCI Repository Cognition

AOCI maintains a stable, versioned, incrementally updatable repository-level cognition layer so models can reuse their understanding of this system across tasks and sessions. `aoci.txt` is the Root Manifest; `aoci.meta.txt` holds the tag dictionary and FRAS discipline; `aoci.code.txt` assigns one independent Entry to every managed object. Together they form the Whole-Index: a high-density view of responsibilities, strong relationships, public contracts, and non-obvious constraints.

At the start of every new Agent Run, read `aoci.txt`, then `aoci.meta.txt`, then `aoci.code.txt` before opening source. Reuse that cognition while it remains reliable; after host context compaction, treat prior model cognition as unreliable and reload the Whole-Index from these assets. Do not substitute historical memory, archives, or landing reports for current repository-bound cognition.

Entry semantics must come from the model's understanding of actual evidence. Never derive, prefill, assemble, or rewrite index semantics solely from paths, filenames, extensions, an AST, symbol lists, dependency scans, regular expressions, fixed templates, or rule engines. `R` names strong relationships as `code:<repository-relative-path>`; `S` records only non-inferable, error-preventing constraints. Scale tags are machine facts derived from line counts; importance tags reflect architectural weight, not file size.

When managed objects change, close the task by refreshing the governed baseline and updating only the affected Entries. After alignment, do not repeat maintenance. Purely read-only questions need no maintenance. AOCI is not an AI Agent, RAG replacement, AST replacement, LSP replacement, daemon, or cloud service: agents still inspect real source and tests. Directory section headers are historical coordinates, not runtime roots; readers logically relocate them, and a public repository must keep hostnames, user names, and secrets out of them.

This repository uses the official `aoci` CLI v0.1.1 as the governance authority; `scripts/aoci_check.py` is an auxiliary format guard only. If an official `aoci` binary is installed, its `verify` and `check` remain authoritative and the live Guide and tool schema override this block.
<!-- aoci:end -->
