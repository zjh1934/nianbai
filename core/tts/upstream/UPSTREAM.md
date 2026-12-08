# 上游核心代码 · 一行未改

本项目「念白」的 TTS 推理核心**全部来自上游开源项目原始源码**，不使用老听本
`app/src/main/cpp/tingben_native.cpp`（572 行 AI 改过的 JNI 胶水）及其 `upstream_include`。
老听本只作只读考古：取模型契约与业务规则，不取任何实现代码。

## 主引擎（本轮编译进 APK）

- **项目**：[ServeurpersoCom/qwentts.cpp](https://github.com/ServeurpersoCom/qwentts.cpp)
- **commit**：`2edb35f87b709a070b2d5379f77e5c52a1daa585`（2026-12-08 浅克隆）
- **许可证**：MIT（见 `qwentts.cpp/LICENSE`）
- **上游模型**：Qwen3-TTS by Qwen team / Alibaba，Apache-2.0
- **选型理由**：
  1. 与 `contracts/model-manifest.json` 已定稿的四份 GGUF 权重**同生态**（共用
     `qwen-tokenizer-12hz-Q8_0.gguf` + 三份 1.7B talker），用户导入的模型不用重下；
  2. 上游公共 C ABI `qwen.h`（`QT_ABI_VERSION 6`），实测与老听本拷走的头文件
     **diff 为 0 行**——听本没改 ABI，改的是外面那层胶水；念白直接用上游 ABI；
  3. C++17 + GGML，Talker LM / Code Predictor MTP / 12Hz codec 全手写实现，
     支持 base 克隆 / customvoice 九音色 / voicedesign 描述造音色、流式解码。
- **目录**：`qwentts.cpp/src/` 为上游 `src/` 原样副本，`CMakeLists.txt`、
  `docs/ARCHITECTURE.md`、`README.md`、`LICENSE` 同为原样。**本仓不对这些文件做任何修改**。
- **构建**：`scripts/build_native.sh` 从本目录（或同 commit 的上游仓库）用
  Android NDK 交叉编译 `QWEN_SHARED=ON` 产出 `libqwen.so` 打进 APK；
  ggml 为上游 submodule，由构建脚本按同 commit 拉取，不塞进本仓。

## 备用引擎（本轮只入库、不编译）

- **项目**：[gabriele-mastrapasqua/qwen3-tts](https://github.com/gabriele-mastrapasqua/qwen3-tts)
- **commit**：`ef339be58a778b062e1c14382347964552eae007`
- **许可证**：MIT（见 `purec/LICENSE`）
- **形态**：纯 C 推理引擎，NEON/AVX SIMD 内核、无 Python/PyTorch/ONNX，
  0.6B/1.7B、9 音色、10 语言、流式、HTTP server，~200KB 二进制。
- **入库范围**：顶层 `*.c / *.h` 共 2.1 MB 核心（含 `qwen_tts_kernels_neon.c`），
  `LICENSE / MODEL.md / README.md`。**原样复制，一行未改**。
- **为何不启用**：它读 HuggingFace 官方 `safetensors` BF16 权重（1.7B 约 3.4 GB / 需约 8 GB 内存），
  与念白已定稿的 GGUF 四文件**不是同一套权重**；换它会让用户已导入的模型全部作废。
  留作第二后端：引擎层 `TtsBackend` 接口已按「同一切块/任务/播放链路、可换实现」设计，
  将来若用户改用官方 safetensors 权重，只需接 `qwen_tts_*` C API，不动任何业务代码。

## 合规

两个上游均为 MIT，保留 LICENSE 与版权声明；Qwen3-TTS 模型权重 Apache-2.0，
**权重不进 APK、不分发**，由用户自行导入 `filesDir/models/`。
