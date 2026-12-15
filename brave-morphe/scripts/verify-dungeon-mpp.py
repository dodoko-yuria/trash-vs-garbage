#!/usr/bin/env python3
"""Verify the resource-only Dungeon Squad dictionary and optional SAF extension."""
import json
import sys
import zipfile

with zipfile.ZipFile(sys.argv[1]) as mpp:
    entries = mpp.namelist()
    assert len(entries) == len(set(entries)), "Duplicate MPP entries"
    dictionary = json.loads(mpp.read("tvg-dungeon-squad/ru.json"))
    assert len(dictionary) == 4064
    assert all(isinstance(v, str) and v.strip() for v in dictionary.values())
    assert mpp.read("dungeon-squad-documents.mpe").startswith(b"dex\n")
    assert not any(n.startswith("tvg-dungeon-squad/") and n.endswith(".so") for n in entries)
print("Dungeon Squad MPP payload verified: 4064 translations and optional SAF DEX; no native overlay.")
