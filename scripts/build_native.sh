#!/usr/bin/env bash
# 从仓内 vendor 的上游 qwentts.cpp 原始源码，交叉编译 libqwen.so 打进 APK。
# 不用老听本的 build_native.sh：它编 llama.cpp 文本模型 + 自己改的 572 行 JNI；
# 念白没有文本模型，只编上游 Qwen3-TTS 引擎与其 ggml submodule。
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SRC="$ROOT/core/tts/upstream/qwentts.cpp"
JNILIBS="$ROOT/app/src/main/jniLibs/arm64-v8a"
WORK="${NIANBAI_NATIVE_WORK:-/tmp/nianbai-native-build}"

ANDROID_HOME="${ANDROID_HOME:-/usr/local/lib/android/sdk}"
NDK="$(ls -d "$ANDROID_HOME"/ndk/* 2>/dev/null | sort -V | tail -1 || true)"
[ -n "$NDK" ] && NDK="${ANDROID_NDK_LATEST_HOME:-$NDK}"
if [ -z "${NDK:-}" ] || [ ! -f "$NDK/build/cmake/android.toolchain.cmake" ]; then
  echo "::warning::找不到 Android NDK，跳过上游引擎编译（本包使用 ABI 桩）"; exit 0
fi
echo "NDK: $NDK"

rm -rf "$WORK"; mkdir -p "$WORK" "$JNILIBS"
# 上游仓库只为拿 ggml submodule 与顶层 CMake/vendor；src/ 一律用仓内 vendor 覆盖，
# 保证「编进 APK 的核心代码」就是 core/tts/upstream/qwentts.cpp/src 里那一份。
git clone --depth 1 --recurse-submodules --shallow-submodules \
  https://github.com/ServeurpersoCom/qwentts.cpp.git "$WORK/upstream"
echo "upstream commit: $(git -C "$WORK/upstream" rev-parse --short HEAD)"
rm -rf "$WORK/upstream/src"
cp -r "$SRC/src" "$WORK/upstream/src"
cp "$SRC/CMakeLists.txt" "$WORK/upstream/CMakeLists.txt"
diff -rq "$SRC/src" "$WORK/upstream/src" || { echo "::error::vendor src 与编译源不一致"; exit 1; }

cmake -S "$WORK/upstream" -B "$WORK/build" \
  -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 \
  -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=ON \
  -DGGML_NATIVE=OFF -DGGML_OPENMP=OFF -DGGML_LLAMAFILE=OFF \
  -DGGML_BLAS=OFF -DGGML_BUILD_TESTS=OFF -DGGML_BUILD_EXAMPLES=OFF \
  -DQWEN_SHARED=ON
cmake --build "$WORK/build" --target qwen -j"$(nproc)"

QWEN_SO="$(find "$WORK/build" -name 'libqwen.so' -type f | head -1 || true)"
[ -n "$QWEN_SO" ] || { echo "::error::没编出 libqwen.so"; exit 1; }
cp "$QWEN_SO" "$JNILIBS/libqwen.so"
find "$WORK/build" -name 'libggml*.so' -type f -exec cp {} "$JNILIBS/" \;
echo "libqwen.so: $(stat -c%s "$JNILIBS/libqwen.so") 字节"
ls -1 "$JNILIBS"/libggml*.so

# 符号自检：libqwen.so 需要的每个 ggml_* 符号都必须由随包的 libggml*.so 提供。
NM="$(find "$NDK" -type f -name 'llvm-nm' 2>/dev/null | head -1 || true)"
if [ -n "$NM" ]; then
  DEFINED="$(mktemp)"; UND="$(mktemp)"
  for g in "$JNILIBS"/libggml*.so; do "$NM" -D --defined-only "$g" 2>/dev/null | awk '{print $NF}'; done | sort -u > "$DEFINED"
  "$NM" -D --undefined-only "$JNILIBS/libqwen.so" 2>/dev/null | awk '{print $NF}' | grep '^ggml_' | sort -u > "$UND" || true
  MISSING="$(comm -23 "$UND" "$DEFINED" || true)"
  echo "ggml 提供 $(wc -l < "$DEFINED") 个符号，libqwen 需要 $(wc -l < "$UND") 个"
  if [ -n "$MISSING" ]; then echo "::error::缺 ggml 符号："; echo "$MISSING" | head -20; exit 1; fi
fi
touch "$JNILIBS/.verified"
echo "===== 上游引擎编译完成 ====="
