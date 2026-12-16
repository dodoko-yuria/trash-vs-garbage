#!/usr/bin/env bash
set -euo pipefail
project="$(cd "$(dirname "$0")/../.." && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
source="$project/patches/src/main/kotlin/app/trashvsgarbage/patches/dungeonsquad/DungeonFontBundle.kt"
kotlinc "$source" "$(dirname "$source")/DungeonEnglishTable.kt" "$project/dungeon-squad/tests/FontBundleTest.kt" -include-runtime -d "$tmp/font-test.jar"
java -Xmx128m -jar "$tmp/font-test.jar" "$1" "$tmp/patched.unity3d"
python3 "$project/dungeon-squad/tests/verify-font-bundle.py" "$1" "$tmp/patched.unity3d" --fallback
