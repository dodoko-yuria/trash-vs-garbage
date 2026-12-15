#!/usr/bin/env bash
# Reproducible source build from the exact ShadowHook 2.0.1 upstream commit.
set -euo pipefail
project="$(cd "$(dirname "$0")/.." && pwd)"
ndk="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
: "${SHADOWHOOK_SOURCE:?Set the path to the pinned ShadowHook git checkout}"
cmake_bin="${CMAKE_BIN:-cmake}"
revision=854c775c2c3676e57a0f383597ebf420b5204161
test -f "$ndk/build/cmake/android.toolchain.cmake" || { echo "Android NDK required" >&2; exit 1; }
test "$(git -C "$SHADOWHOOK_SOURCE" rev-parse HEAD)" = "$revision"
test -z "$(git -C "$SHADOWHOOK_SOURCE" status --porcelain --untracked-files=all)" || { echo "ShadowHook checkout is dirty" >&2; exit 1; }
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/input" "$tmp/payload"
git -C "$SHADOWHOOK_SOURCE" archive "$revision" | tar -xf - -C "$tmp/input"
upstream="$tmp/input/shadowhook/src/main/cpp"
grep -Eq '^#define[[:space:]]+SHADOWHOOK_VERSION[[:space:]]+"2\.0\.1"' "$upstream/include/shadowhook.h"
for abi in arm64-v8a armeabi-v7a; do
    "$cmake_bin" -S "$upstream" -B "$tmp/shadowhook-$abi" \
        -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
        -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-23 -DANDROID_STL=none \
        -DCMAKE_BUILD_TYPE=Release
    "$cmake_bin" --build "$tmp/shadowhook-$abi" --parallel 2
    "$cmake_bin" -S "$project/dungeon-squad/native" -B "$tmp/build-$abi" \
        -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
        -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-23 -DANDROID_STL=c++_static \
        -DCMAKE_BUILD_TYPE=Release \
        -DSHADOWHOOK_INCLUDE_DIR="$upstream/include" \
        -DSHADOWHOOK_LIBRARY="$tmp/shadowhook-$abi/libshadowhook.so"
    "$cmake_bin" --build "$tmp/build-$abi" --parallel 2
    mkdir -p "$tmp/payload/$abi"
    cp "$tmp/build-$abi/libtvg_dungeon_localization.so" "$tmp/payload/$abi/"
    cp "$tmp/shadowhook-$abi/libshadowhook.so" "$tmp/shadowhook-$abi/libshadowhook_nothing.so" "$tmp/payload/$abi/"
done
# Ensure all NDK outputs have the correct ELF class/machine.
python3 - "$tmp/payload" "$project/dungeon-squad/localization/ru.json" <<'PY'
import json, pathlib, struct, sys
root = pathlib.Path(sys.argv[1])
for abi, bits, machine in (("arm64-v8a", 2, 183), ("armeabi-v7a", 1, 40)):
    for library in ("libtvg_dungeon_localization.so", "libshadowhook.so", "libshadowhook_nothing.so"):
        data = (root / abi / library).read_bytes()
        if len(data) < 52 or data[:6] != b"\x7fELF" + bytes([bits, 1]) or struct.unpack_from("<HH", data, 16) != (3, machine):
            raise SystemExit(f"Wrong ELF type or ABI: {abi}/{library}")
def unique(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"Duplicate key {key}")
        result[key] = value
    return result
with open(sys.argv[2], encoding="utf-8") as f:
    dictionary = json.load(f, object_pairs_hook=unique)
if len(dictionary) != 4064 or any(not isinstance(v,str) or not v.strip() for v in dictionary.values()):
    raise SystemExit("Invalid Russian dictionary")
PY
cp "$project/dungeon-squad/localization/ru.json" "$tmp/payload/ru.json"
{
    printf 'ShadowHook 2.0.1 — upstream commit %s\n\n' "$revision"
    cat "$tmp/input/LICENSE"
    for license in "$upstream/third_party/lss/LICENSE" "$upstream/third_party/xdl/LICENSE"; do
        printf '\n\n--- %s ---\n' "$(basename "$(dirname "$license")")"
        cat "$license"
    done
    printf '\n\n--- bundled BSD source notices ---\n'
    find "$upstream/third_party/bsd" -type f -name '*.c' -o -name '*.h' | sort | while IFS= read -r source; do
        printf '\n--- %s ---\n' "$(basename "$source")"
        sed -n '1,/^[[:space:]]*\*\//p' "$source"
    done
} > "$tmp/payload/SHADOWHOOK-LICENSE"
# Keep the exact corresponding source with the existing source archive.
source_dest="$project/dungeon-squad/third-party/shadowhook"
mkdir -p "$(dirname "$source_dest")"
rm -rf "$source_dest"
mkdir -p "$source_dest"
cp -R "$tmp/input/." "$source_dest/"
destination="$project/patches/src/main/resources/tvg-dungeon-squad"
mkdir -p "$(dirname "$destination")"
rm -rf "$destination"
cp -R "$tmp/payload" "$destination"
echo "Dungeon Squad native resource payload ready; run the DocumentsProvider D8 build and then build the MPP"
