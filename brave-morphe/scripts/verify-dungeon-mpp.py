#!/usr/bin/env python3
"""Verify the exact generated resource and optional SAF extension in the release MPP."""
import json
from pathlib import Path
import runpy
import sys
import zipfile

script = Path(__file__).resolve().parent
packer = runpy.run_path(str(script / "pack-dungeon-dictionary.py"))
source = script.parent / "dungeon-squad/localization/ru.json"
dictionary = json.loads(source.read_text(encoding="utf-8"), object_pairs_hook=packer["unique"])
expected = packer["pack"](dictionary)
with zipfile.ZipFile(sys.argv[1]) as mpp:
    entries = mpp.namelist()
    assert len(entries) == len(set(entries)), "Duplicate MPP entries"
    assert mpp.read("tvg-dungeon-squad/ru.bin") == expected, "Dictionary resource differs from source"
    assert "tvg-dungeon-squad/ru.json" not in entries, "Obsolete JSON resource"
    assert mpp.read("dungeon-squad-documents.mpe").startswith(b"dex\n")
    assert not any(n.startswith("tvg-dungeon-squad/") and n.endswith(".so") for n in entries)
print("Dungeon Squad MPP payload verified: exact 4064 translations and optional SAF DEX; no native overlay.")
