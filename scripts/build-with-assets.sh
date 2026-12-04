#!/usr/bin/env bash
set -euo pipefail

# 一键将本地正版 PvZ GOTY 资源 (main.pak + properties/) 内置进 APK 并编译自用直装包。
# 编译完成后自动清理 assets 暂存区，防止版权资源误提交到 Git。

if [ $# -lt 1 ]; then
  echo "用法: $0 <PvZ资源目录或ZIP文件路径>"
  exit 1
fi

INPUT_PATH="$1"
ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
ASSET_DIR="$ROOT_DIR/android/app/src/main/assets/game_resources"
TMP_EXTRACT=""

cleanup() {
  if [ -n "$TMP_EXTRACT" ] && [ -d "$TMP_EXTRACT" ]; then
    rm -rf "$TMP_EXTRACT"
  fi
  find "$ASSET_DIR" -mindepth 1 ! -name 'README.txt' -exec rm -rf {} + 2>/dev/null || true
}
trap cleanup EXIT

mkdir -p "$ASSET_DIR"
find "$ASSET_DIR" -mindepth 1 ! -name 'README.txt' -exec rm -rf {} + 2>/dev/null || true

SRC_DIR="$INPUT_PATH"
if [ -f "$INPUT_PATH" ]; then
  TMP_EXTRACT="$(mktemp -d)"
  unzip -q "$INPUT_PATH" -d "$TMP_EXTRACT"
  if [ -f "$TMP_EXTRACT/main.pak" ]; then
    SRC_DIR="$TMP_EXTRACT"
  else
    FOUND_PAK="$(find "$TMP_EXTRACT" -maxdepth 3 -iname 'main.pak' | head -n 1)"
    if [ -z "$FOUND_PAK" ]; then
      echo "错误：ZIP 内未找到 main.pak"
      exit 1
    fi
    SRC_DIR="$(dirname "$FOUND_PAK")"
  fi
fi

if [ ! -f "$SRC_DIR/main.pak" ]; then
  echo "错误：$SRC_DIR 下未找到 main.pak"
  exit 1
fi

cp "$SRC_DIR/main.pak" "$ASSET_DIR/main.pak"
if [ -d "$SRC_DIR/properties" ]; then
  cp -r "$SRC_DIR/properties" "$ASSET_DIR/properties"
elif [ -d "$SRC_DIR/Properties" ]; then
  cp -r "$SRC_DIR/Properties" "$ASSET_DIR/properties"
else
  echo "错误：$SRC_DIR 下未找到 properties/ 目录"
  exit 1
fi

# 自动尝试生成中文版/Steam年度版文本兼容补丁
python3 "$ROOT_DIR/scripts/make-compat-overrides.py" "$ASSET_DIR/main.pak" -o "$ASSET_DIR/properties/pvz-portable.xml" --force || true

export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
export ANDROID_NDK="${ANDROID_NDK:-/opt/android-sdk/ndk/27.3.13750724}"
export ANDROID_NDK_HOME="$ANDROID_NDK"
export ANDROID_NDK_ROOT="$ANDROID_NDK"
export VCPKG_ROOT="${VCPKG_ROOT:-/opt/vcpkg}"

cd "$ROOT_DIR/android"
./gradlew assembleRelease --no-daemon

mkdir -p "$ROOT_DIR/dist"
OUT_APK="$ROOT_DIR/dist/pvz-android-custom-bundled-arm64-v8a.apk"
cp app/build/outputs/apk/release/app-release.apk "$OUT_APK"
echo "构建完成（已内置资源）：$OUT_APK"
ls -lh "$OUT_APK"
