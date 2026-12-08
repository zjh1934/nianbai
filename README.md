# 念白

把文字变成声音的离线听书软件。**以 Qwen3-TTS 为核心**，从空目录绿地重写。

- 名字：**念白**（戏曲里「把文字念成声音」那一段，贴 Qwen voice_design）
- 固定包名：`io.github.zjh1934.nianbai`
- 版本：`0.1.12`（新仓起点，不继承「听本」1.1.84）
- Logo：「开卷成声」几何自绘，含 Android 12+ 自适应图标
- 主题：蓝 `#3B82F6` + 冷中性底 `#F4F5F7`
- 模型：`Serveurperso/Qwen3-TTS-GGUF` Q8_0，一份共用底座 + 三份模式主文件，权重用户自行导入、不进 APK
- 界面骨架：4 Tab（首页 / 调音台 / 任务 / 更多）+ 右下独立加号；定义见 [`docs/界面骨架_v1.md`](docs/界面骨架_v1.md)

> **v0.1.12 是界面空壳**：只定界面与交互，不接合成 / 网络 / 文件 / 模型 / 播放。所有按钮为占位提示。
> 老「听本」仓库已冻结为**只读考古层**，停在 1.1.84、不再发版。本仓只取它的契约与业务真值，不搬代码。
> **换包名 = 全新 App，不能覆盖安装老版本**；老数据迁移 zip 通道在 G-7。

## 构建

CI（GitHub Actions）用 JDK 17 + Gradle 8.9 真编译 `assembleDebug`，产出 `nianbai-v0.1.12.apk` 并发布 Release。
本地无 Android SDK 时可跑 `python3 scripts/check_contracts.py` 做契约自检。

## 路线

☑ G-0 立项 → ☑ G-1 空壳可装 → ☐ G-2 引擎竖切 → ☐ G-3 一次派生与切分 → ☐ G-4 反馈层与组件 → ☐ G-5 任务页全套 → ☐ G-6 阅读侧与播放器 → ☐ G-7 迁移与首包

许可与来源见 `NOTICE.md`；项目约定见 `AGENTS.md`。

## 固定签名（覆盖安装）

包名从 `0.1.0` 起就是 `io.github.zjh1934.nianbai`，**从未变过**。`0.1.0` / `0.1.1` 的 CI 没配签名，Android Gradle 在临时 runner 上每次生成随机 `debug.keystore`，**证书每版不同**，覆盖安装报「签名冲突」，只能卸载重装。

从 `0.1.12` 起：CI 从仓库 Secret `NIANBAI_KEYSTORE_B64` 解码同一把固定 keystore，debug / release 都用它；发版前 `aapt2 dump badging` 验包名、`apksigner verify --print-certs` 验证书 SHA-256 与 `contracts/signing.json` 一致，任一不符直接红。私钥与密码**不进仓库**。

> ⚠️ 从 0.1.0 / 0.1.1 升到 0.1.12 **仍需卸载一次**（旧随机 key 已丢失，跨签名覆盖 Android 不允许）；空壳无数据，零损失。**此后所有版本同签名，直接覆盖安装，永不卸载。**

证书 SHA-256：`8F59D86A362225B3D32B70FD39D64C2B7C68B449F6664560303D74385771003E`

## 下载器订阅链接

```
https://cdn.jsdelivr.net/gh/zjh1934/nianbai-apk/updates.atom
```

每次发版由 CI 自动把最新 APK 与 `updates.atom` 同步到分发仓 `zjh1934/nianbai-apk` 并刷新 jsdelivr，订阅源首条 enclosure 永远指向本版 `nianbai-v<版本>.apk`。与老「听本」的订阅机制同构。


## 订阅源

```
https://cdn.jsdelivr.net/gh/zjh1934/nianbai-apk@main/updates.atom
```

固定用 jsdelivr `@main` 别名（CI 每版主动 purge，发版即指向本版）。旧的无别名的 jsdelivr 链接有 12 小时长缓存，
会出现「CI 全绿但订阅源停在旧版」，已弃用。
