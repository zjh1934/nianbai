# 念白 · NianBai

以 Qwen3-TTS 1.7B 为核心的本地朗读 Android App。固定包名 `io.github.zjh1934.nianbai`。

> **v0.7.0**：目录页收敛成「做好的 / 在做的 / 没做的」三态 + 章节名 + 点进去阅读，
> 任务操作全归首页；阅读页同步简化。续接老听本一批功能：剪贴板朗读、播放通知与线控、
> 成品音频库、拼章删小块、网关 v1 契约、三态震动、更新五态、多图日志上传、
> 开机恢复、保活引导、请求留存多选删除。
>
> **v0.6.0**：把骨架里欠着的接齐：G-7 老数据迁移与备份恢复 zip、系统悬浮球、
> 右上角全屏播放器、任务页六分面/多选/批量/紧凑视图、真·试听一句、M4A 导出、
> 文件浏览页真实书架、睡眠定时、地址探测、请求重放、阅读书签与跳段。
>
> **v0.5.0**：日志补全。全链路埋点（每块合成耗时/失败原因、引擎、播放、服务、
> 网关/中继/更新、任务与设置、崩溃）、分级结构化日志、报错自动附运行快照、
> 日志中心整页四态筛选与搜索、完整导出与脱敏摘要、24h 保留与手机号误报回归。
>
> **v0.4.0**：继续接老听本剩余功能：前台制作服务与进度通知（后台续跑）、章节目录页
> 勾章制作、阅读页分段选中与进度、12 维音色编辑、自建描述预设、全局迷你播放条、
> 诊断日志上传（可带压缩截图）、失败短码、冷启动续跑询问。
>
> **v0.3.0**：老听本大部分功能按新架构重写接进来：音色三模式 / 九预设音色 /
> 描述预设 / 九项采样参数 / 拟声 / 站点噪声 / 章成品拼接 / 断点续跑与续听 /
> 失败重做 / 低电保护 / 播放三态倍速 / 书架切书 / 本机网关 / 跨网中继 /
> 请求留存 / 检查更新 / 日志筛选 / 导出 / 主题字号。核心仍是上游 qwentts.cpp 原码。
>
> **v0.2.1**：修回首页下半部「上滑向上吸附」（真实任务为空时补白铺满视口，
> 列表无可滚范围导致 nestedScroll 断链，lift 收不到上滑 delta；补白改为固定多留 48px headroom）。
>
> **v0.2.0**：核心代码全部换成上游原码，功能链路补全。
> - **上游**：`core/tts/upstream/qwentts.cpp/`（ServeurpersoCom/qwentts.cpp，MIT，`src/` 一行未改），
>   备用纯 C 引擎 `gabriele-mastrapasqua/qwen3-tts` 核心 2.1 MB 也入库（NEON）。
> - **不用**老听本 572 行 AI 改过的 JNI 胶水、不用 llama 文本模型；只留一层极薄 `qt_*` 转发。
> - **功能**：句读切块 → 任务队列 → 本地 / 远端 / 局域网后端合成 → WAV → 播放，全部读 `derive()` 单一真值。
> - **权重**：四份 GGUF 由用户在「更多」里导入 `filesDir/models/`，不进 APK；
>   引擎 `libqwen.so` 由 `scripts/build_native.sh` 从仓内 vendor 源码交叉编译打进包。
> - 详见 `core/tts/upstream/UPSTREAM.md`（含 commit、许可证、选型理由）。

## 构建

CI（GitHub Actions）用 JDK 17 + Gradle 8.9 真编译 `assembleDebug`，产出 `nianbai-v0.1.16.apk` 并发布 Release。
本地无 Android SDK 时可跑 `python3 scripts/check_contracts.py` 做契约自检。

## 路线

☑ G-0 立项 → ☑ G-1 空壳可装 → ☐ G-2 引擎竖切 → ☐ G-3 一次派生与切分 → ☐ G-4 反馈层与组件 → ☐ G-5 任务页全套 → ☐ G-6 阅读侧与播放器 → ☐ G-7 迁移与首包

许可与来源见 `NOTICE.md`；项目约定见 `AGENTS.md`。

## 固定签名（覆盖安装）

包名从 `0.1.0` 起就是 `io.github.zjh1934.nianbai`，**从未变过**。`0.1.0` / `0.1.1` 的 CI 没配签名，Android Gradle 在临时 runner 上每次生成随机 `debug.keystore`，**证书每版不同**，覆盖安装报「签名冲突」，只能卸载重装。

从 `0.1.16` 起：CI 从仓库 Secret `NIANBAI_KEYSTORE_B64` 解码同一把固定 keystore，debug / release 都用它；发版前 `aapt2 dump badging` 验包名、`apksigner verify --print-certs` 验证书 SHA-256 与 `contracts/signing.json` 一致，任一不符直接红。私钥与密码**不进仓库**。

> ⚠️ 从 0.1.0 / 0.1.1 升到 0.1.16 **仍需卸载一次**（旧随机 key 已丢失，跨签名覆盖 Android 不允许）；空壳无数据，零损失。**此后所有版本同签名，直接覆盖安装，永不卸载。**

证书 SHA-256：`8F59D86A362225B3D32B70FD39D64C2B7C68B449F6664560303D74385771003E`

## 下载器订阅链接

```
https://raw.githubusercontent.com/zjh1934/nianbai-apk/main/updates.atom
```

每次发版由 CI 自动把最新 APK 与 `updates.atom` 同步到分发仓 `zjh1934/nianbai-apk`，订阅源首条 enclosure 永远指向本版 `nianbai-v<版本>.apk`。v0.2.0 起固定链接走 raw.githubusercontent.com（jsdelivr 的 `@main`/无别名有 12h 边缘缓存，实测被钉在旧版）；附件用「无别名 + 版本文件名」，每版都是 CDN 没缓存过的新路径。与老「听本」的订阅机制同构。


## 订阅源

```
https://raw.githubusercontent.com/zjh1934/nianbai-apk/main/updates.atom
```

固定用 jsdelivr `@main` 别名（CI 每版主动 purge，发版即指向本版）。旧的无别名的 jsdelivr 链接有 12 小时长缓存，
会出现「CI 全绿但订阅源停在旧版」，已弃用。
