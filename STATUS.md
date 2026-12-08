# 声册 · 现状

- 版本：0.7.6（versionCode 30）
- 基线：v0.7.6 · CI 真编译 + 契约 / UI / AOCI / 本地引擎闸门 / JVM 单测（4 组）全绿
- 线上 0.7.5 已发并核对完毕（main CI / Release / 订阅源 / 直链 206）
- 显示名：声册（0.7.2 起；原名念白）。包名、签名、仓库名、APK 文件名、订阅源 URL 未变
- 包名：`io.github.zjh1934.nianbai`，固定签名证书，覆盖安装不卸载
- 订阅源：`https://raw.githubusercontent.com/zjh1934/nianbai-apk/main/updates.atom`
- 直链：`https://cdn.jsdelivr.net/gh/zjh1934/nianbai-apk/nianbai-v0.7.6.apk`
- 平台：Android / Compose，edge-to-edge；`libqwen.so` + 3 个 `libggml*.so` 已随包，真出声还需导入四份 GGUF
- 调音台：无大标题；左上胶囊切三种音色模式，右上角保存；三种模式各有专属调音主体
- 试听文字：`NbState.previewText` 可编辑、随右上角保存落盘，`PreviewText.normalize` 兜底；写死演示文已清
- 自建预设：新建收进折叠（＋），不再常驻输入框与解释句
- 长文本：>1500 字按句读自动分成多条任务（剪贴板 / 网关），不再 413
- 单测：`TextSplitterTest` / `NbDeriveTest` / `LogErrorsTest` / `PreviewTextTest`，CI 跑 `testDebugUnitTest`
- 认知治理：AOCI 三卷 + `scripts/aoci_check.py`，仓外「声册 · 任务看板」是第二份认知
