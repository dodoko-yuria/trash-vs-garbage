#!/usr/bin/env bash
# Build the native MPP payload. Supply an authenticated ShadowHook 2.0.1 AAR,
# its SHA-256, and the matching MIT license file from the pinned upstream tag.
set -euo pipefail
project="$(cd "$(dirname "$0")/.." && pwd)"
ndk="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
: "${SHADOWHOOK_AAR:?Set SHADOWHOOK_AAR to the verified 2.0.1 AAR}"
: "${SHADOWHOOK_SHA256:?Set the trusted SHA-256 of that AAR}"
: "${SHADOWHOOK_LICENSE:?Set the corresponding MIT license file}"
test -f "$ndk/build/cmake/android.toolchain.cmake" || { echo "Android NDK required" >&2; exit 1; }
test -f "$SHADOWHOOK_AAR" && test -s "$SHADOWHOOK_LICENSE"
[[ "$SHADOWHOOK_SHA256" =~ ^[0-9a-f]{64}$ ]] || { echo "Invalid ShadowHook SHA-256" >&2; exit 1; }
printf '%s  %s\n' "$SHADOWHOOK_SHA256" "$SHADOWHOOK_AAR" | sha256sum --check --status
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/input" "$tmp/payload"
python3 - "$SHADOWHOOK_AAR" "$tmp/input" <<'PY'
import pathlib, re, sys, zipfile
target = pathlib.Path(sys.argv[2])
with zipfile.ZipFile(sys.argv[1]) as archive:
    paths = ["prefab/modules/shadowhook/include/shadowhook.h"]
    for abi in ("arm64-v8a", "armeabi-v7a"):
        for library in ("libshadowhook.so", "libshadowhook_nothing.so"):
            paths.append(f"jni/{abi}/{library}")
    for path in paths:
        info = archive.getinfo(path)
        if not 0 < info.file_size < 32 * 1024 * 1024:
            raise SystemExit("Invalid AAR entry: " + path)
        dest = target / path
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(archive.read(info))
    header = (target / paths[0]).read_text()
    if not re.search(r'#define\s+SHADOWHOOK_VERSION\s+"2\.0\.1"', header):
        raise SystemExit("Unexpected ShadowHook header version")
PY
for abi in arm64-v8a armeabi-v7a; do
    cmake -S "$project/dungeon-squad/native" -B "$tmp/build-$abi" \
        -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
        -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-23 -DANDROID_STL=c++_static \
        -DCMAKE_BUILD_TYPE=Release \
        -DSHADOWHOOK_INCLUDE_DIR="$tmp/input/prefab/modules/shadowhook/include" \
        -DSHADOWHOOK_LIBRARY="$tmp/input/jni/$abi/libshadowhook.so"
    cmake --build "$tmp/build-$abi" --parallel
    mkdir -p "$tmp/payload/$abi"
    cp "$tmp/build-$abi/libtvg_dungeon_localization.so" "$tmp/payload/$abi/"
    cp "$tmp/input/jni/$abi/"*.so "$tmp/payload/$abi/"
done
# Ensure the selected AAR and NDK outputs have the correct ELF class/machine.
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
cp "$SHADOWHOOK_LICENSE" "$tmp/payload/SHADOWHOOK-LICENSE"
destination="$project/patches/src/main/resources/tvg-dungeon-squad"
mkdir -p "$(dirname "$destination")"
rm -rf "$destination"
cp -R "$tmp/payload" "$destination"
echo "Dungeon Squad native resource payload ready; run the DocumentsProvider D8 build and then build the MPP"
