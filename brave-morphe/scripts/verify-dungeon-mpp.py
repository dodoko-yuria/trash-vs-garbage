#!/usr/bin/env python3
"""Ensure release MPP includes the complete experimental Dungeon Squad payload."""
import json
import struct
import sys
import zipfile

with zipfile.ZipFile(sys.argv[1]) as mpp:
    entries = mpp.namelist()
    assert len(entries) == len(set(entries)), "Duplicate MPP entries"
    dictionary = json.loads(mpp.read("tvg-dungeon-squad/ru.json"))
    assert len(dictionary) == 4064
    assert all(isinstance(v, str) and v.strip() for v in dictionary.values())
    assert mpp.read("dungeon-squad-documents.mpe").startswith(b"dex\n")
    assert b"MIT License" in mpp.read("tvg-dungeon-squad/SHADOWHOOK-LICENSE")
    for abi, bits, machine in (("arm64-v8a", 2, 183), ("armeabi-v7a", 1, 40)):
        for library in ("libtvg_dungeon_localization.so", "libshadowhook.so", "libshadowhook_nothing.so"):
            binary = mpp.read(f"tvg-dungeon-squad/{abi}/{library}")
            assert binary[:6] == b"\x7fELF" + bytes([bits, 1])
            assert struct.unpack_from("<HH", binary, 16) == (3, machine)
print("Dungeon Squad MPP payload verified: 4064 translations, DEX, six native libraries and notices.")
