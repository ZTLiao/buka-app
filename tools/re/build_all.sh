#!/usr/bin/env bash
# ---------------------------------------------------------------------------
# 可复现构建：为 Android 编译复原后的 BoringSSL 网络栈（libbuka_tls.so）
#
#   源码：boringssl@74646566e93de7551bfdfc5f49de7462f13d1d05
#         (Flutter 3.13.0 引擎 1ac611c64eadbd93c5f5aba5494b8fc3b35ee952 / Dart 3.1.0)
#   入口：app/src/main/cpp/buka_tls_jni.cpp（JNI 桥接 + 句柄引用计数）
#   产物：app/src/main/jniLibs/<abi>/libbuka_tls.so（已入库，一般不需要重编）
#
# 用法：
#   bash tools/re/build_all.sh            # 编译全部 ABI
#   ABI=arm64-v8a bash tools/re/build_all.sh
#
# 依赖：Android SDK（platform-tools 无所谓）、NDK、CMake、Ninja、curl、tar、perl
#      （BoringSSL 的 CMake 即使交叉编译 Android 也会生成 x86 perlasm，需要 perl）
# ---------------------------------------------------------------------------
set -euo pipefail

BORINGSSL_COMMIT="74646566e93de7551bfdfc5f49de7462f13d1d05"
ANDROID_PLATFORM="android-26"

# 项目根目录（脚本所在位置相对路径）
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
WIN_ROOT="$(cd "$ROOT" && pwd -W 2>/dev/null || echo "$ROOT")"

# Git for Windows 自带 perl
if [ -x "/c/Program Files/Git/usr/bin/perl" ]; then
  export PATH="/c/Program Files/Git/usr/bin:$PATH"
fi

# ---------------------------------------------------------------------------
# 定位 Android SDK / NDK / CMake / Ninja
# ---------------------------------------------------------------------------
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ] && [ -f "$ROOT/local.properties" ]; then
  SDK="$(grep -E '^sdk\.dir=' "$ROOT/local.properties" | cut -d= -f2- | tr -d '\r')"
fi
if [ -z "$SDK" ]; then
  echo "未找到 Android SDK：请设置 ANDROID_HOME 或在 local.properties 中写 sdk.dir" >&2
  exit 1
fi

# SDK 路径在 build 工具里用正斜杠即可，Windows 盘符统一成 C:/ 形式
SDK_WIN="$(echo "$SDK" | sed 's#\\#/#g')"

NDK="${ANDROID_NDK_HOME:-}"
if [ -z "$NDK" ]; then
  NDK="$(ls -d "$SDK_WIN"/ndk/* 2>/dev/null | sort -V | tail -1 || true)"
fi
if [ -z "$NDK" ] || [ ! -d "$NDK" ]; then
  echo "未找到 NDK：请设置 ANDROID_NDK_HOME 或用 sdkmanager 安装 ndk" >&2
  exit 1
fi

case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*) HOST_TAG="windows-x86_64" ;;
  Darwin) HOST_TAG="darwin-x86_64" ;;
  *) HOST_TAG="linux-x86_64" ;;
esac

CLANGXX="$NDK/toolchains/llvm/prebuilt/$HOST_TAG/bin/clang++"

# CMake / Ninja：优先用 SDK 里的，其次 PATH 上的
find_tool() {
  local name="$1"
  local hit
  hit="$(ls -d "$SDK_WIN"/cmake/*/bin/"$name"* 2>/dev/null | sort -V | tail -1 || true)"
  if [ -n "$hit" ]; then echo "$hit"; else command -v "$name" || true; fi
}
CM="${CMAKE_EXECUTABLE:-$(find_tool cmake)}"
NIN="${NINJA_EXECUTABLE:-$(find_tool ninja)}"
if [ -z "$CM" ] || [ -z "$NIN" ]; then
  echo "未找到 CMake / Ninja：请用 sdkmanager 安装 cmake，或设置 CMAKE_EXECUTABLE / NINJA_EXECUTABLE" >&2
  exit 1
fi

# ---------------------------------------------------------------------------
# 准备 BoringSSL 源码（首次会从 GitHub 下载指定 commit 的源码包，约 100MB -> 解压后约 130MB）
# ---------------------------------------------------------------------------
SRC="$ROOT/tools/re/boringssl"
if [ ! -f "$SRC/include/openssl/ssl.h" ]; then
  echo "=== 下载 BoringSSL 源码 @ $BORINGSSL_COMMIT ==="
  mkdir -p "$ROOT/tools/re"
  TMP_TGZ="$ROOT/tools/re/boringssl-src.tar.gz"
  curl -L --fail --retry 3 -o "$TMP_TGZ" \
    "https://github.com/google/boringssl/archive/$BORINGSSL_COMMIT.tar.gz"
  TMP_DIR="$ROOT/tools/re/.boringssl-extract"
  rm -rf "$TMP_DIR" "$SRC"
  mkdir -p "$TMP_DIR"
  tar -xzf "$TMP_TGZ" -C "$TMP_DIR" --strip-components=1
  mv "$TMP_DIR" "$SRC"
  rm -f "$TMP_TGZ"
fi

# ---------------------------------------------------------------------------
# Go 生成器替代品：BoringSSL 用 Go 生成 err_data.c，这里用 python 等价实现
# ---------------------------------------------------------------------------
if [ "$HOST_TAG" = "windows-x86_64" ]; then
  GO_SHIM="$ROOT/tools/re/fake_go.bat"
else
  GO_SHIM="$ROOT/tools/re/fake_go.sh"
  chmod +x "$GO_SHIM" 2>/dev/null || true
fi

declare -A TARGETS=(
  [arm64-v8a]="aarch64-linux-android26"
  [armeabi-v7a]="armv7a-linux-androideabi26"
  [x86_64]="x86_64-linux-android26"
)

if [ -n "${ABI:-}" ]; then
  ABIS=("$ABI")
else
  ABIS=(arm64-v8a armeabi-v7a x86_64)
fi

for ABI in "${ABIS[@]}"; do
  echo "=== 编译 BoringSSL: $ABI ==="
  BUILD="$ROOT/tools/re/build/$ABI"
  "$CM" -G Ninja -DCMAKE_MAKE_PROGRAM="$NIN" \
    -S "$SRC" -B "$BUILD" \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="$ABI" -DANDROID_PLATFORM="$ANDROID_PLATFORM" \
    -DCMAKE_BUILD_TYPE=Release -DANDROID_STL=c++_static \
    -DBUILD_SHARED_LIBS=OFF -DBUILD_TESTING=OFF \
    -DGO_EXECUTABLE="$GO_SHIM" >/dev/null
  "$CM" --build "$BUILD" --target ssl crypto -j 8 | tail -5

  OUT_DIR="$ROOT/app/src/main/jniLibs/$ABI"
  mkdir -p "$OUT_DIR"
  echo "=== 链接 libbuka_tls.so ($ABI) ==="
  "$CLANGXX" --target="${TARGETS[$ABI]}" -shared -fPIC -O2 -std=c++17 -static-libstdc++ \
    -I"$SRC/include" \
    "$ROOT/app/src/main/cpp/buka_tls_jni.cpp" \
    -Wl,--start-group "$BUILD/ssl/libssl.a" "$BUILD/crypto/libcrypto.a" -Wl,--end-group \
    -llog -o "$OUT_DIR/libbuka_tls.so"
  ls -lh "$OUT_DIR/libbuka_tls.so"
done

echo "=== 全部完成 ==="
