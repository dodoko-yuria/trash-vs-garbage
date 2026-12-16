#!/usr/bin/env bash
set -euo pipefail
project="$(cd "$(dirname "$0")/../.." && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
source="$project/patches/src/main/kotlin/app/trashvsgarbage/patches/dungeonsquad"
dictionary="$project/dungeon-squad/localization/ru.json"
python3 "$project/scripts/pack-dungeon-dictionary.py" "$dictionary" "$tmp/ru.bin"
python3 - "$dictionary" "$tmp/fixture.tsv" <<'PY'
import base64, json, sys
with open(sys.argv[1], encoding='utf-8') as f:
    data = json.load(f)
with open(sys.argv[2], 'w', encoding='utf-8') as f:
    for key, value in data.items():
        f.write(key + '\t' + base64.b64encode(value.encode('utf-8')).decode('ascii') + '\n')
PY
kotlinc "$source/DungeonDictionary.kt" "$source/DungeonEnglishTable.kt" "$source/DungeonFontBundle.kt" \
    "$project/dungeon-squad/tests/DictionaryResourceTest.kt" -include-runtime -d "$tmp/test.jar"
if [[ $# -eq 1 ]]; then
    java -Xmx128m -jar "$tmp/test.jar" "$tmp/ru.bin" "$tmp/fixture.tsv" "$1" "$tmp/patched.unity3d"
    python3 "$project/dungeon-squad/tests/verify-font-bundle.py" "$1" "$tmp/patched.unity3d" --dictionary "$dictionary"
    python3 "$project/dungeon-squad/tests/verify-font-bundle.py" "$1" "$tmp/patched.unity3d.basic" --dictionary "$dictionary" --basic
    python3 "$project/dungeon-squad/tests/verify-font-bundle.py" "$1" "$tmp/patched.unity3d.russian-only" --dictionary "$dictionary" --basic --russian-only
    python3 "$project/dungeon-squad/tests/verify-font-bundle.py" "$1" "$tmp/patched.unity3d.russian-only-extra" --dictionary "$dictionary" --russian-only
    python3 "$project/dungeon-squad/tests/verify-font-bundle.py" "$1" "$tmp/patched.unity3d.compact" --dictionary "$dictionary" --scale 0.56
    python3 "$project/dungeon-squad/tests/verify-font-bundle.py" "$1" "$tmp/patched.unity3d.size-only" --scale 0.50
else
    java -Xmx128m -jar "$tmp/test.jar" "$tmp/ru.bin" "$tmp/fixture.tsv"
fi
