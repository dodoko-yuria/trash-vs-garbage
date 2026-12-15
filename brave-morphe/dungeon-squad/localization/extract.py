#!/usr/bin/env python3
"""Extract the pinned Dungeon Squad English source; never modify the APK."""
import argparse
import hashlib
import io
import json
from pathlib import Path
import struct
import zipfile

BUNDLE = 'assets/bin/Data/data.unity3d'
SIGNATURE = b'\x07\0\0\0Strings\0\x1f\0\0\0'
TABLE_SHA = 'c0e58b7c582aac803deb84316c008cb919cd68a399316e0d5004915be99df979'
MAX_BYTES = 256 * 1024 * 1024


def need(condition, message):
    if not condition:
        raise ValueError(message)


def read(stream, length):
    need(0 <= length <= MAX_BYTES, 'Invalid length')
    result = stream.read(length)
    need(len(result) == length, 'Truncated input')
    return result


def unpack(stream, fmt):
    return struct.unpack(fmt, read(stream, struct.calcsize(fmt)))


def cstring(stream):
    data = bytearray()
    while len(data) < 4096:
        ch = read(stream, 1)
        if ch == b'\0':
            return data.decode('utf-8')
        data.extend(ch)
    raise ValueError('Unterminated Unity string')


def align(stream, size):
    read(stream, (-stream.tell()) % size)


def decompress(data, size, kind):
    need(0 <= size <= MAX_BYTES, 'Uncompressed block too large')
    if kind == 0:
        result = data
    elif kind in (2, 3):
        import lz4.block
        result = lz4.block.decompress(data, uncompressed_size=size)
    else:
        raise ValueError(f'Unsupported compression: {kind}')
    need(len(result) == size, 'Invalid decompressed length')
    return result


def sharedassets(apk):
    with zipfile.ZipFile(apk) as archive:
        info = archive.getinfo(BUNDLE)
        need(info.file_size <= MAX_BYTES, 'Unity bundle too large')
        data = archive.read(info)
    stream = io.BytesIO(data)
    need(cstring(stream) == 'UnityFS', 'Not UnityFS')
    need(unpack(stream, '>I') == (8,), 'Unexpected bundle version')
    cstring(stream)
    need(cstring(stream) == '2021.3.45f1', 'Unexpected Unity version')
    size, compressed, expanded, flags = unpack(stream, '>QIII')
    need(size == len(data), 'Bundle size mismatch')
    align(stream, 16)
    end = len(data)
    if flags & 128:
        need(compressed <= end - stream.tell(), 'Invalid trailing directory')
        end -= compressed
        directory = data[end:]
    else:
        directory = read(stream, compressed)
    meta = io.BytesIO(decompress(directory, expanded, flags & 63))
    read(meta, 16)
    count, = unpack(meta, '>I')
    need(0 < count <= 65536, 'Invalid block count')
    blocks = [unpack(meta, '>IIH') for _ in range(count)]
    total = sum(u for u, _, _ in blocks)
    need(total <= MAX_BYTES, 'Bundle expands beyond limit')
    nodes, = unpack(meta, '>I')
    need(0 < nodes <= 65536, 'Invalid node count')
    target = None
    for _ in range(nodes):
        offset, length, _ = unpack(meta, '>QQI')
        name = cstring(meta)
        need(offset + length <= total, 'Invalid node range')
        if name == 'sharedassets0.assets':
            need(target is None, 'Duplicate sharedassets0.assets')
            target = (offset, length)
    need(target is not None, 'Missing sharedassets0.assets')
    if flags & 512:
        align(stream, 16)
    need(sum(c for _, c, _ in blocks) == end - stream.tell(), 'Block directory size mismatch')
    start, length = target
    result = bytearray()
    offset = 0
    for u, c, mode in blocks:
        block = read(stream, c)
        if offset < start + length and offset + u > start:
            raw = decompress(block, u, mode & 63)
            result.extend(raw[max(0, start - offset):min(u, start + length - offset)])
        offset += u
    need(len(result) == length, 'Incomplete assets node')
    return bytes(result)


def extract(apk):
    asset = sharedassets(apk)
    need(asset.count(SIGNATURE) == 1, 'Strings fingerprint not unique')
    start = asset.index(SIGNATURE) + 12
    stream = io.BytesIO(asset)
    stream.seek(start)

    def integer():
        return unpack(stream, '<I')[0]

    def string():
        size = integer()
        need(size <= 1024 * 1024, 'Serialized string too long')
        text = read(stream, size).decode('utf-8')
        align(stream, 4)
        return text

    need(integer() == 31, 'Unexpected sheet count')
    result = {}
    sheets = set()
    for _ in range(31):
        sheet = string()
        need(sheet and '/' not in sheet and sheet not in sheets, 'Invalid or duplicate sheet')
        sheets.add(sheet)
        count = integer()
        need(0 < count <= 4065, 'Invalid row count')
        for _ in range(count):
            key = sheet + '/' + string()
            values = [string() for _ in range(5)]
            need(key not in result, 'Duplicate row: ' + key)
            result[key] = {'en': values[1]}
    need(len(result) == 4065, 'Unexpected row count')
    need(hashlib.sha256(asset[start:stream.tell()]).hexdigest() == TABLE_SHA,
         'Source table fingerprint mismatch')
    need([key for key, row in result.items() if not row['en']] == ['UI/count'], 'Unexpected empty source')
    return result


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('apk', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    args.output.write_text(json.dumps(extract(args.apk), ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
