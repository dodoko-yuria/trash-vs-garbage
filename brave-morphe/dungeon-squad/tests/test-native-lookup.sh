#!/usr/bin/env bash
set -euo pipefail
project="$(cd "$(dirname "$0")/.." && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
python3 - "$project/localization/ru.json" "$tmp/keys.txt" <<'PY'
import json, sys
with open(sys.argv[1], encoding='utf-8') as f:
    data = json.load(f)
with open(sys.argv[2], 'w', encoding='utf-8') as f:
    f.write('\n'.join(data) + '\n')
PY
"${CXX:-clang++}" -std=c++17 -Wall -Wextra -Werror -fsanitize=address,undefined -g \
    "$project/native/lookup_test.cpp" -o "$tmp/lookup-test"
"$tmp/lookup-test" "$tmp/keys.txt"
