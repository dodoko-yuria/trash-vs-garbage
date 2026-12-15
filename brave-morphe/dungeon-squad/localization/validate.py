#!/usr/bin/env python3
"""Check translation keys and format tokens against an extracted source JSON."""
import argparse
from collections import Counter
import json
from pathlib import Path
import re

TOKEN = re.compile(r'\{[^{}\r\n]+\}|<[^<>\r\n]+>|%(?:\d+\$)?[sdif]|%%')

def unique(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"Duplicate key: {key}")
        result[key] = value
    return result

def load(path):
    return json.loads(path.read_text(encoding="utf-8"), object_pairs_hook=unique)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("translation", type=Path)
    args = parser.parse_args()
    source, translation = load(args.source), load(args.translation)
    errors = []
    expected = {key for key, row in source.items() if row['en']}
    for key in sorted(expected - translation.keys()):
        errors.append(f"{key}: missing translation")
    for key in sorted(translation.keys() - expected):
        errors.append(f"{key}: unexpected or empty source key")
    for key, value in translation.items():
        if key not in source:
            errors.append(f"{key}: unknown key")
            continue
        if not isinstance(value, str) or not value.strip() or "\0" in value:
            errors.append(f"{key}: invalid translation")
            continue
        original = source[key]["en"]
        if Counter(TOKEN.findall(original)) != Counter(TOKEN.findall(value)):
            errors.append(f"{key}: placeholder/tag mismatch")
        if original.count(r"\n") != value.count(r"\n"):
            errors.append(f"{key}: literal newline mismatch")
        if original.count("\n") != value.count("\n"):
            errors.append(f"{key}: newline mismatch")
        if original.count("\t") != value.count("\t"):
            errors.append(f"{key}: tab mismatch")
    if errors:
        raise SystemExit("\n".join(errors))
    nonempty = sum(bool(v["en"]) for v in source.values())
    counts = Counter(k.split("/", 1)[0] for k in translation)
    print(f"{len(translation)}/{len(source)} entries ({nonempty} nonempty English source entries)")
    print(dict(sorted(counts.items())))

if __name__ == "__main__":
    main()
