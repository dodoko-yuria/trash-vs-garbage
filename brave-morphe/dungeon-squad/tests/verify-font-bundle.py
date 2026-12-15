#!/usr/bin/env python3
"""Independent UnityFS and serialized object verification for the exact font patch."""
import io
import struct
import sys
import zipfile
from pathlib import Path
import lz4.block


def require(condition, message):
    if not condition:
        raise ValueError(message)


def take(stream, n):
    b = stream.read(n)
    require(len(b) == n, "Truncated UnityFS")
    return b


def unpack(stream, fmt):
    return struct.unpack(fmt, take(stream, struct.calcsize(fmt)))


def cstring(stream):
    out = bytearray()
    while len(out) < 4096:
        b = take(stream, 1)
        if b == b'\0':
            return out.decode('utf-8')
        out.extend(b)
    raise ValueError("Invalid UnityFS string")


def align(stream):
    take(stream, (-stream.tell()) % 16)


def decode(b, size, mode):
    if mode == 0:
        data = b
    elif mode in (2, 3):
        data = lz4.block.decompress(b, uncompressed_size=size)
    else:
        raise ValueError("Unsupported compression")
    require(len(data) == size, "Wrong expanded length")
    return data


def bundle(path_bytes):
    f = io.BytesIO(path_bytes)
    require(cstring(f) == 'UnityFS' and unpack(f, '>I') == (8,), "Wrong UnityFS")
    require(cstring(f) == '5.x.x' and cstring(f) == '2021.3.45f1', "Wrong engine")
    length, packed, expanded, flags = unpack(f, '>QIII')
    require(length == len(path_bytes) and flags in (0x243, 0x240), "Wrong header")
    align(f)
    meta = io.BytesIO(decode(take(f, packed), expanded, flags & 63))
    require(take(meta, 16) == bytes(16), "Unexpected bundle checksum")
    count, = unpack(meta, '>I')
    blocks = [unpack(meta, '>IIH') for _ in range(count)]
    n, = unpack(meta, '>I')
    nodes = [(*unpack(meta, '>QQI'), cstring(meta)) for _ in range(n)]
    require(meta.tell() == expanded and n == 15, "Invalid directory")
    align(f)
    raw = bytearray()
    for u, c, mode in blocks:
        raw.extend(decode(take(f, c), u, mode & 63))
    require(f.tell() == length, "Bundle length mismatch")
    result = {}
    previous = 0
    for off, size, flags, name in nodes:
        require(off == previous and off + size <= len(raw) and name not in result, "Invalid node")
        result[name] = (flags, bytes(raw[off:off+size]))
        previous = off + size
    require(previous == len(raw), "Unexpected node padding")
    return result


def objects(data):
    require(struct.unpack_from('>I', data, 8)[0] == 22, "Wrong serialized file version")
    _, size, offset = struct.unpack_from('>IQQ', data, 20)
    require(size == len(data), "Wrong serialized file length")
    pos = data.index(b'\0', 48) + 1
    _, tree, type_count = struct.unpack_from('<i?i', data, pos)
    require(not tree, "Unexpected type tree")
    pos += 9
    types = []
    for _ in range(type_count):
        cl, _, _ = struct.unpack_from('<i?h', data, pos)
        pos += 7 + (16 if cl == 114 else 0) + 16
        types.append(cl)
    count, = struct.unpack_from('<I', data, pos)
    pos += 4
    result = {}
    for _ in range(count):
        pos = (pos + 3) & ~3
        pid, rel, length, ti = struct.unpack_from('<qQIi', data, pos)
        pos += 24
        require(pid not in result and rel % 8 == 0 and offset + rel + length <= len(data), "Invalid object")
        result[pid] = (types[ti], data[offset+rel:offset+rel+length])
    return result


def main():
    with zipfile.ZipFile(sys.argv[1]) as apk:
        original = bundle(apk.read('assets/bin/Data/data.unity3d'))
    patched = bundle(Path(sys.argv[2]).read_bytes())
    require(original.keys() == patched.keys(), "Nodes changed")
    for name, (flags, before) in original.items():
        new_flags, after = patched[name]
        require(flags == new_flags, "Node flags changed")
        if name == 'sharedassets0.assets':
            index = 73786176 + 0x87b4
            require(before[index] == 0 and after == before[:index] + b'\x01' + before[index+1:], "Unexpected font edits")
        elif name == 'resources.assets':
            old, new = objects(before), objects(after)
            require(old.keys() == new.keys() and len(old) == 1318, "Object table changed")
            for pid in old:
                if pid != 917:
                    require(old[pid] == new[pid], f"Unexpected changed object {pid}")
                else:
                    cl, source = old[pid]
                    expected = source[:0x98] + struct.pack('<iiq', 1, 3, 14545) + source[0x9c:]
                    require(new[pid] == (cl, expected), "Incorrect TMP fallback PPtr")
        else:
            require(before == after, f"Unexpected changed node {name}")
    print("All 15 UnityFS nodes and 1,318 resources.assets objects verified; only intended font fields changed.")


if __name__ == '__main__':
    main()
