#!/usr/bin/env python3
"""Compile the editable JSON into a bounded, length-prefixed UTF-8 resource."""
import json
from pathlib import Path
import struct
import sys

COUNT = 4064
MAX_BYTES = 2 * 1024 * 1024


def unique(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"Duplicate localization key: {key}")
        result[key] = value
    return result


def pack(dictionary):
    if len(dictionary) != COUNT:
        raise ValueError("Incomplete dictionary")
    result = bytearray(struct.pack('>4sI', b'DSR1', COUNT))
    for key, value in dictionary.items():
        for text, limit in ((key, 128), (value, 65536)):
            if not isinstance(text, str) or not text.strip() or '\0' in text:
                raise ValueError(f"Invalid localization entry: {key}")
            raw = text.encode('utf-8', errors='strict')
            if not 1 <= len(raw) <= limit:
                raise ValueError(f"Invalid localization length: {key}")
            result.extend(struct.pack('>I', len(raw)))
            result.extend(raw)
            if len(result) > MAX_BYTES:
                raise ValueError("Dictionary exceeds size limit")
    return bytes(result)


if __name__ == '__main__':
    source, target = map(Path, sys.argv[1:])
    dictionary = json.loads(source.read_text(encoding='utf-8'), object_pairs_hook=unique)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(pack(dictionary))
    print(f"Packed {len(dictionary)} localization entries into {target.name}")
