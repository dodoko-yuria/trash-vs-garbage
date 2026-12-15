#!/usr/bin/env bash
set -euo pipefail
project="$(cd "$(dirname "$0")/.." && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
python3 "$project/localization/extract.py" "$1" "$tmp/en.json"
python3 "$project/localization/validate.py" "$tmp/en.json" "$project/localization/ru.json"
python3 - "$project/localization/ru.json" "$tmp/fixture.tsv" <<'PY'
import base64, json, sys
with open(sys.argv[1], encoding='utf-8') as f:
    data = json.load(f)
with open(sys.argv[2], 'w', encoding='utf-8') as f:
    for key, value in data.items():
        f.write(key + '\t' + base64.b64encode(value.encode('utf-8')).decode('ascii') + '\n')
PY
javac --release 8 -d "$tmp" "$project/LocalizationDictionary.java" "$project/tests/DictionaryTest.java"
java -cp "$tmp" DictionaryTest "$tmp/fixture.tsv"
