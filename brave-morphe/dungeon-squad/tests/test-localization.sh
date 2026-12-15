#!/usr/bin/env bash
set -euo pipefail
project="$(cd "$(dirname "$0")/.." && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
python3 "$project/localization/extract.py" "$1" "$tmp/en.json"
python3 "$project/localization/validate.py" "$tmp/en.json" "$project/localization/ru.json"
bash "$project/tests/test-dictionary.sh"
