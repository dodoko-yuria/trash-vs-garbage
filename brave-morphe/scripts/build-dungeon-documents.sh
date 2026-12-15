#!/usr/bin/env bash
set -euo pipefail
project="$(cd "$(dirname "$0")/.." && pwd)"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
test -n "$sdk" || { echo "Android SDK is required" >&2; exit 1; }
mapfile -t platforms < <(find "$sdk/platforms" -mindepth 2 -maxdepth 2 -name android.jar | sort -V)
mapfile -t tools < <(find "$sdk/build-tools" -mindepth 2 -maxdepth 2 -name d8 | sort -V)
(( ${#platforms[@]} && ${#tools[@]} )) || { echo "Android platform and D8 required" >&2; exit 1; }
jar="${platforms[-1]}"
d8="${tools[-1]}"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/dex" "$project/patches/src/main/resources"
javac -source 8 -target 8 -bootclasspath "$jar" -d "$tmp/classes" \
  "$project/dungeon-squad/DungeonDocumentsProvider.java" \
  "$project/dungeon-squad/LocalizationDictionary.java" \
  "$project/dungeon-squad/DungeonLocalization.java" \
  "$project/dungeon-squad/NativeLocalizationBridge.java" \
  "$project/dungeon-squad/DungeonStartupProvider.java"
mapfile -t classes < <(find "$tmp/classes" -name '*.class')
"$d8" --min-api 23 --lib "$jar" --output "$tmp/dex" "${classes[@]}"
test -s "$tmp/dex/classes.dex"
cp "$tmp/dex/classes.dex" "$project/patches/src/main/resources/dungeon-squad-documents.mpe"
