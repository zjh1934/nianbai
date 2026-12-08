# 声册 · 现状

- 版本：0.7.7（versionCode 31）
- 基线：v0.7.7 · CI 真编译 + 契约 / UI / AOCI / 本地引擎闸门 / JVM 单测（5 组）全绿
- 线上 0.7.6 已发并核对完毕（main CI / Release / 订阅源 / 直链 206）
- 显示名：声册（0.7.2 起；原名念白）。包名、签名、仓库名、APK 文件名、订阅源 URL 未变
- 包名：`io.github.zjh1934.nianbai`，固定签名证书，覆盖安装不卸载
- 订阅源：`https://raw.githubusercontent.com/zjh1934/nianbai-apk/main/updates.atom`
- 直链：`https://cdn.jsdelivr.net/gh/zjh1934/nianbai-apk/nianbai-v0.7.7.apk`
- 平台：Android / Compose，edge-to-edge；`libqwen.so` + 3 个 `libggml*.so` 已随包，真出声还需导入四份 GGUF
- 调音台：无大标题；左上胶囊切三种音色模式，右上角保存；**每种模式一份 VoiceProfile**，页面零混杂
- 三种主文件：voice_design / custom_voice / base 各一份 talker GGUF，共用 codec；采样参数三种通用但各存各的
- 试听文字：每模式独立，随右上角保存落盘；`PreviewText.normalize` 兜底
- 长文本：>1500 字按句读自动分成多条任务（剪贴板 / 网关），不再 413
- 单测：`TextSplitterTest` / `NbDeriveTest` / `LogErrorsTest` / `PreviewTextTest` / `VoiceProfileTest`
- 认知治理：AOCI 三卷 + `scripts/aoci_check.py`，仓外「声册 · 任务看板」是第二份认知
