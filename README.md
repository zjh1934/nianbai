# 声册 · ShengCe

把书变成声音的本地朗读 Android App，核心是上游 Qwen3-TTS 1.7B 原码。

**0.7.2 起显示名改为「声册」**（原名「念白」）。只有显示层改了：
`app_name`、通知、网关网页、订阅源标题、文档标题。
**固定包名 `io.github.zjh1934.nianbai`、签名证书、仓库名、APK 文件名 `nianbai-v<版本>.apk`、
订阅源 URL 全都不动**——这些是覆盖安装与下载器链接的契约，改了就得卸载重装或换链接。

## 下载器订阅链接

```
https://raw.githubusercontent.com/zjh1934/nianbai-apk/main/updates.atom
```

每版由 CI 把带版本号的 APK 与 `updates.atom` 同步到分发仓 `zjh1934/nianbai-apk`，
首条 enclosure 永远指向本版。固定走 `raw.githubusercontent.com`（jsdelivr 可变引用有 12h
边缘缓存，实测会把订阅源钉在旧版）；附件用「无别名 + 版本文件名」，每版都是新路径。

## 固定签名（覆盖安装）

包名从 `0.1.0` 起一字未变。`0.1.0` / `0.1.1` 的 CI 没配签名，临时 runner 上每版随机
`debug.keystore`，证书不同导致只能卸载重装。**从 `0.1.2` 起**用仓库 Secret
`NIANBAI_KEYSTORE_B64` 解出同一把 keystore，debug / release 都挂它；发版前
`aapt2 dump badging` 验包名、`apksigner verify --print-certs` 验证书 SHA-256 与
`contracts/signing.json` 一致，任一不符直接红。私钥与密码不进仓库。

> 从 0.1.0 / 0.1.1 升到 0.1.2 需卸载一次（旧随机 key 已丢失，跨签名覆盖 Android 不允许）；
> 此后所有版本同签名，直接覆盖安装。

证书 SHA-256：`8F59D86A362225B3D32B70FD39D64C2B7C68B449F6664560303D74385771003E`

## 引擎

`core/tts/upstream/qwentts.cpp/` 是 ServeurpersoCom/qwentts.cpp（MIT）`src/` 一行未改的副本，
不用老听本那套 AI 改过的 JNI 胶水，也不用 llama 文本模型，只留一层极薄 `qt_*` 转发。
`scripts/build_native.sh` 从仓内 vendor 源码交叉编译 `libqwen.so` + `libggml*.so` 打进包；
**缺库直接判红，不再用 ABI 桩假装成功发版**。四份 GGUF 权重由用户在「更多」里导入
`filesDir/models/`，不进 APK。详见 `core/tts/upstream/UPSTREAM.md`。

## 构建

CI（GitHub Actions）用 JDK 17 + Gradle 8.9 真编译 `assembleDebug`，依次跑契约自检 /
UI 视觉门禁 / AOCI 认知索引守门 / 本地引擎闸门 / `testDebugUnitTest` / 包名签名双校验 /
APK 内原生库清单，再发 Release 同步订阅源。
本地无 Android SDK 时可跑 `python3 scripts/check_contracts.py`。

## 路线

☑ G-0 立项 → ☑ G-1 空壳可装 → ◐ G-2 引擎竖切（CI 闸门已过，真机短句待验）→
◐ G-3 派生与切分（长文本分段 + 4 组单测已接，拖选与续跑节错位仍欠）→
◐ G-4 组件与深浅（调音台三模式 / 试听文字真值 / 预设折叠已落）→ ◐ G-5 任务页 → ◐ G-6 阅读侧 → ◐ G-7 迁移 →
◐ P1 界面收口（废话已清，真值形态对拍仍欠）/ ◐ P2 功能对账 / ☑ P3 身份重定

许可与来源见 `NOTICE.md`；项目约定见 `AGENTS.md`；逐文件认知见 `aoci.code.txt`；
活儿清单见仓外 `声册_任务看板.md`。
