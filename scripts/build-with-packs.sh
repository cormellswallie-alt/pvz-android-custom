#!/usr/bin/env bash
set -euo pipefail

# V3.0 多资源包（支持三版及更多）一键本地直装 APK 构建脚本
# 用法示例：
#   bash scripts/build-with-packs.sh \
#     --pack "pack1|中文年度版|经典简体中文 1.1.0.1056|/path/to/zh_pack" \
#     --pack "pack2|英文原版 GOTY|原生 1.2.0.1073 EN|/path/to/en_pack.zip" \
#     --pack "pack3|Steam/改版资源|第三套自定义版本|/path/to/mod_pack.zip" \
#     --version "3.0.0" \
#     --out "dist/pvz-android-custom-v3.0.0-3packs-arm64-v8a.apk"
#
# 构建结束后自动清理 assets/resource_packs/ 暂存区，避免版权素材残留在 Git 工作区。

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
ASSET_PACKS_DIR="$ROOT_DIR/android/app/src/main/assets/resource_packs"
VERSION_NAME="3.0.0"
OUT_APK=""
DEFAULT_PACK_ID=""
declare -a PACK_SPECS=()
declare -a TMP_DIRS=()

usage() {
  cat <<'EOF'
用法:
  bash scripts/build-with-packs.sh --pack "id|名称|副标题|目录或压缩包路径" [--pack ...] [--version 3.0.0] [--out 输出APK路径]

示例:
  bash scripts/build-with-packs.sh \
    --pack "pack1|中文年度版|1.1.0.1056 中文版|/data/pvz_zh.zip" \
    --pack "pack2|英文原版|1.2.0.1073 英文版|/data/pvz_en.zip" \
    --pack "pack3|改版资源|第三套资源包|/data/pvz_mod"
EOF
  exit 1
}

while [ $# -gt 0 ]; do
  case "$1" in
    --pack)
      [ $# -ge 2 ] || usage
      PACK_SPECS+=("$2")
      shift 2
      ;;
    --version)
      [ $# -ge 2 ] || usage
      VERSION_NAME="$2"
      shift 2
      ;;
    --default)
      [ $# -ge 2 ] || usage
      DEFAULT_PACK_ID="$2"
      shift 2
      ;;
    --out)
      [ $# -ge 2 ] || usage
      OUT_APK="$2"
      shift 2
      ;;
    -h|--help)
      usage
      ;;
    *)
      echo "未知参数: $1"
      usage
      ;;
  esac
done

if [ ${#PACK_SPECS[@]} -eq 0 ]; then
  echo "错误：至少需要提供一个 --pack 参数"
  usage
fi

if [ -z "$OUT_APK" ]; then
  OUT_APK="$ROOT_DIR/dist/pvz-android-custom-v${VERSION_NAME}-${#PACK_SPECS[@]}packs-arm64-v8a.apk"
fi

cleanup() {
  for d in "${TMP_DIRS[@]:-}"; do
    [ -n "$d" ] && [ -d "$d" ] && rm -rf "$d"
  done
  find "$ASSET_PACKS_DIR" -mindepth 1 ! -name 'README.txt' -exec rm -rf {} + 2>/dev/null || true
}
trap cleanup EXIT

mkdir -p "$ASSET_PACKS_DIR"
find "$ASSET_PACKS_DIR" -mindepth 1 ! -name 'README.txt' -exec rm -rf {} + 2>/dev/null || true

STAGE_META_FILE="$(mktemp)"
TMP_DIRS+=("$(dirname "$STAGE_META_FILE")/nonexistent_guard")
rm -f "$STAGE_META_FILE"
STAGE_WORK="$(mktemp -d)"
TMP_DIRS+=("$STAGE_WORK")
MANIFEST_ITEMS="$STAGE_WORK/items.tsv"
: > "$MANIFEST_ITEMS"

idx=0
for spec in "${PACK_SPECS[@]}"; do
  idx=$((idx + 1))
  IFS='|' read -r raw_id p_name p_sub p_src <<< "$spec"
  if [ -z "${raw_id:-}" ] || [ -z "${p_src:-}" ]; then
    echo "错误：--pack 格式无效：$spec（应为 id|名称|副标题|路径）"
    exit 1
  fi
  p_id="$(echo "$raw_id" | tr -cd 'a-zA-Z0-9_-')"
  [ -n "$p_id" ] || p_id="pack${idx}"
  [ -n "${p_name:-}" ] || p_name="资源包 ${idx}"
  [ -n "${p_sub:-}" ] || p_sub="内置资源包 ${idx}"
  [ -n "$DEFAULT_PACK_ID" ] || DEFAULT_PACK_ID="$p_id"

  echo "==> [${idx}/${#PACK_SPECS[@]}] 准备资源包: ${p_id} (${p_name}) <- ${p_src}"
  if [ ! -e "$p_src" ]; then
    echo "错误：资源路径不存在：$p_src"
    exit 1
  fi

  src_root="$p_src"
  if [ -f "$p_src" ]; then
    ext_dir="$STAGE_WORK/extract_${p_id}"
    mkdir -p "$ext_dir"
    case "${p_src,,}" in
      *.zip)
        unzip -q "$p_src" -d "$ext_dir"
        ;;
      *.tar.gz|*.tgz)
        tar -xzf "$p_src" -C "$ext_dir"
        ;;
      *.tar.xz)
        tar -xJf "$p_src" -C "$ext_dir"
        ;;
      *.tar.zst)
        tar --zstd -xf "$p_src" -C "$ext_dir"
        ;;
      *.tar)
        tar -xf "$p_src" -C "$ext_dir"
        ;;
      *)
        echo "错误：暂不支持该压缩包格式：$p_src（请提供目录、.zip 或 .tar.*）"
        exit 1
        ;;
    esac
    src_root="$ext_dir"
  fi

  # 自动定位包含 main.pak 或 properties/ 的真实资源根目录（最多向下搜 4 层）
  found_pak="$(find "$src_root" -maxdepth 4 -iname 'main.pak' -type f | head -n 1 || true)"
  if [ -n "$found_pak" ]; then
    resolved_root="$(dirname "$found_pak")"
  else
    found_props="$(find "$src_root" -maxdepth 4 -iname 'properties' -type d | head -n 1 || true)"
    if [ -n "$found_props" ]; then
      resolved_root="$(dirname "$found_props")"
    else
      echo "错误：在 $p_src 中未找到 main.pak 或 properties/ 目录"
      exit 1
    fi
  fi

  dst_pack="$ASSET_PACKS_DIR/$p_id"
  mkdir -p "$dst_pack"

  # 复制所有游戏相关核心文件与目录并规范化大小写
  python3 - "$resolved_root" "$dst_pack" <<'PY'
import os, shutil, sys

src, dst = sys.argv[1], sys.argv[2]
KNOWN_DIRS = {"properties", "images", "reanim", "particles", "sounds", "data", "compiled", "music"}
copied_any_data = False
copied_props = False

for entry in os.listdir(src):
    full = os.path.join(src, entry)
    low = entry.lower()
    if os.path.isfile(full) and low == "main.pak":
        shutil.copy2(full, os.path.join(dst, "main.pak"))
        copied_any_data = True
    elif os.path.isdir(full) and low in KNOWN_DIRS:
        target_name = "properties" if low == "properties" else entry
        shutil.copytree(full, os.path.join(dst, target_name), dirs_exist_ok=True)
        if low == "properties":
            copied_props = True
        else:
            copied_any_data = True

if not copied_props:
    print(f"错误：{src} 缺少 properties/ 目录", file=sys.stderr)
    sys.exit(1)
if not copied_any_data:
    print(f"错误：{src} 缺少 main.pak 或解包资源目录（images/reanim/compiled）", file=sys.stderr)
    sys.exit(1)
PY

  # 若存在 main.pak，自动预生成中文/Steam 年度版文本兼容补丁 pvz-portable.xml
  if [ -f "$dst_pack/main.pak" ]; then
    python3 "$ROOT_DIR/scripts/make-compat-overrides.py" "$dst_pack/main.pak" \
      -o "$dst_pack/properties/pvz-portable.xml" --force || true
  fi

  printf '%s\t%s\t%s\t%s\n' "$p_id" "$p_name" "$p_sub" "内置包 ${idx}" >> "$MANIFEST_ITEMS"
done

# 生成 assets/resource_packs/packs.json（含精确体积与 SHA-256 指纹）
python3 - "$ASSET_PACKS_DIR" "$MANIFEST_ITEMS" "$DEFAULT_PACK_ID" <<'PY'
import hashlib, json, os, sys

packs_root, items_file, default_id = sys.argv[1], sys.argv[2], sys.argv[3]
packs = []

with open(items_file, "r", encoding="utf-8") as f:
    for line in f:
        line = line.rstrip("\n")
        if not line:
            continue
        p_id, p_name, p_sub, p_tag = line.split("\t")
        p_dir = os.path.join(packs_root, p_id)
        total_bytes = 0
        h = hashlib.sha256()
        for root, dirs, files in os.walk(p_dir):
            dirs.sort()
            files.sort()
            for fn in files:
                fp = os.path.join(root, fn)
                rel = os.path.relpath(fp, p_dir).replace("\\", "/")
                sz = os.path.getsize(fp)
                total_bytes += sz
                h.update(rel.encode("utf-8"))
                h.update(str(sz).encode("utf-8"))
                with open(fp, "rb") as rf:
                    while True:
                        chunk = rf.read(1024 * 1024)
                        if not chunk:
                            break
                        h.update(chunk)
        packs.append({
            "id": p_id,
            "name": p_name,
            "subtitle": p_sub,
            "tag": p_tag,
            "sizeBytes": total_bytes,
            "fingerprint": h.hexdigest()[:16],
        })

manifest = {
    "schemaVersion": 3,
    "defaultPackId": default_id,
    "packs": packs,
}
out_path = os.path.join(packs_root, "packs.json")
with open(out_path, "w", encoding="utf-8") as wf:
    json.dump(manifest, wf, ensure_ascii=False, indent=2)

print("=== 生成 packs.json 清单 ===")
print(json.dumps(manifest, ensure_ascii=False, indent=2))
PY

export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
export ANDROID_NDK="${ANDROID_NDK:-/opt/android-sdk/ndk/27.3.13750724}"
export ANDROID_NDK_HOME="$ANDROID_NDK"
export ANDROID_NDK_ROOT="$ANDROID_NDK"
export VCPKG_ROOT="${VCPKG_ROOT:-/opt/vcpkg}"

cd "$ROOT_DIR/android"
./gradlew assembleRelease --no-daemon "-PpvzVersionName=${VERSION_NAME}"

mkdir -p "$(dirname "$OUT_APK")"
cp app/build/outputs/apk/release/app-release.apk "$OUT_APK"
echo "=== 构建完成（内置 ${#PACK_SPECS[@]} 版资源包）==="
ls -lh "$OUT_APK"
