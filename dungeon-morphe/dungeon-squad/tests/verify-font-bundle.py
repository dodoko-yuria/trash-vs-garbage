#!/usr/bin/env python3
"""Independent UnityFS and serialized object verification for the exact font patch."""
import argparse
import io
import json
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


def strings(data):
    stream = io.BytesIO(data)
    stream.seek(28)

    def string():
        size, = unpack(stream, '<I')
        value = take(stream, size).decode('utf-8')
        take(stream, (-size) % 4)
        return value

    require(string() == 'Strings', "Wrong localization object")
    result = {}
    sheets, = unpack(stream, '<I')
    require(sheets == 31, "Wrong sheet count")
    for _ in range(sheets):
        sheet = string()
        count, = unpack(stream, '<I')
        for _ in range(count):
            key = sheet + '/' + string()
            require(key not in result, "Duplicate source key")
            result[key] = [string() for _ in range(5)]
    require(stream.tell() == len(data) and len(result) == 4065, "Invalid source table")
    return result


UI_TRANSLATIONS = {
    "FLOATING TEXT": "ВСПЛЫВАЮЩИЙ ТЕКСТ",
    "TypeName": "Тип",
    "InApp NAME": "НАЗВАНИЕ ПОКУПКИ",
    "DESCRIPTION ABOUT CURRENT MODE .": "ОПИСАНИЕ ТЕКУЩЕГО РЕЖИМА.",
    "Build 00056": "Сборка 00056",
    "BN 56": "СБ 56",
    "TEXT_ERROR": "ОШИБКА ТЕКСТА",
    "LONGEST RELIC'S NAME IS HERE!!!": "НАЗВАНИЕ РЕЛИКВИИ",
    "<color=yellow>[TITLE]\nTHIS IS TEMPERAMENT DESC</color>": "<color=yellow>[НАЗВАНИЕ]\nОПИСАНИЕ ТЕМПЕРАМЕНТА</color>",
    "STAGE 01": "ЭТАП 01",
    "DAY 01": "ДЕНЬ 01",
    "DAY 1": "ДЕНЬ 1",
    "VICTORY": "ПОБЕДА",
    "LOADING...": "ЗАГРУЗКА...",
    "WAVE CLEAR REWARD": "НАГРАДА ЗА ВОЛНУ",
    "EQUIPMENT SLOTS": "ЯЧЕЙКИ СНАРЯЖЕНИЯ",
    "PLEASE BUY BATTLE PASS": "ПРИОБРЕТИТЕ БОЕВОЙ ПРОПУСК",
    "LAST SAVED DATE": "ПОСЛЕДНЕЕ СОХРАНЕНИЕ",
    "CHANGE FORMATION": "СМЕНИТЬ ПОСТРОЕНИЕ",
    "SELECT HERO": "ВЫБРАТЬ ГЕРОИНЮ",
    "SCREENSHAKE": "ТРЯСКА ЭКРАНА",
    "AUTO SAVE CLOUD": "АВТОСОХРАНЕНИЕ В ОБЛАКО",
    "BATTLE FX LIMIT": "ЛИМИТ БОЕВЫХ ЭФФЕКТОВ",
    "MINIMIZE EFFECT": "УПРОСТИТЬ ЭФФЕКТЫ",
    "DMGTEXT": "ЧИСЛА УРОНА",
    "Purchase": "Купить",
    "Acquired!": "Получено!",
    "SKILL": "НАВЫК",
    "STAT": "ХАРАКТЕРИСТИКИ",
    "MAX": "МАКС.",
    "EXIT": "ВЫХОД",
    "YES": "ДА",
    "NO": "НЕТ",
    "NAME": "ИМЯ",
    "ITEM NAME": "НАЗВАНИЕ ПРЕДМЕТА",
    "MONSTER NAME": "ИМЯ МОНСТРА",
    "MONSTER_NAME": "ИМЯ МОНСТРА",
    "FORMATION NAME": "НАЗВАНИЕ ПОСТРОЕНИЯ",
    "TITLE": "НАЗВАНИЕ",
    "~ TITLE ~": "~ НАЗВАНИЕ ~",
    "TIP": "СОВЕТ",
    "RELIC": "РЕЛИКВИЯ",
    "~ RELIC ~": "~ РЕЛИКВИЯ ~",
    "Soul of Hero": "Душа героини",
    "FORMATION": "ПОСТРОЕНИЕ",
    "Formation": "Построение",
    "COMMON": "ОБЫЧНЫЙ",
    "Deploy": "Разместить",
    "Character Stat": "Характеристики персонажа",
    "Character Name!": "Имя персонажа!",
    "Detail Item Name": "Название предмета",
    "ASK REMAIN REWARD": "ОСТАВШАЯСЯ НАГРАДА",
    "PANTIES": "ТРУСИКИ",
    "TORTUREING": "ПЫТКИ",
    "INFIELD GRID": "СЕТКА ПОЛЯ",
    "STONEPLATES": "КАМЕННЫЕ ПЛИТЫ",
    "SFX": "ЗВУКИ",
    "BGM": "МУЗЫКА",
    "CORRUPT HEROS": "ОСКВЕРНЁННЫЕ ГЕРОИНИ",
    "FORMATION WEAK EFFECT": "ОСЛАБЛЕНИЕ ПОСТРОЕНИЯ",
    "MASIN": "ТЁМНАЯ БОГИНЯ",
    "MASIN NAME": "ИМЯ ТЁМНОЙ БОГИНИ",
    "~ Season 0 ~": "~ Сезон 0 ~",
    "SEASON 1 ~ FALLEN": "СЕЗОН 1 ~ ПАДШИЕ",
    "DIFFICULT [00] 0-00": "СЛОЖНОСТЬ [00] 0-00",
    "<sprite=0>Stat": "<sprite=0>Характеристики",
    "Setting": "Настройки",
    "Monster": "Монстр",
    "Materials": "Материалы",
    "Corrupt": "Осквернить",
    "DarkGod": "Тёмная богиня",
    "CHANGED MODE": "РЕЖИМ ИЗМЕНЁН",
    "BringStone": "Путеводный камень",
    "EXPANSION": "РАСШИРЕНИЕ",
    "LEVEL.09": "УР.09",
    "DMG RANGE (0)": "РАДИУС УРОНА (0)",
    "POWER (0)": "МОЩНОСТЬ (0)",
    "LASTING (0)": "ДЛИТЕЛЬНОСТЬ (0)",
    "SKILL SPD (0)": "СКОРОСТЬ НАВЫКА (0)",
    "HP (0)": "ЗДОРОВЬЕ (0)",
    "BATCH CHARACTER": "РАЗМЕСТИТЬ ПЕРСОНАЖА",
    "REMOVE CHARACTER": "УБРАТЬ ПЕРСОНАЖА",
    "RESET": "СБРОС",
    "MONSTER STONE": "КАМЕНЬ МОНСТРА",
    "SKILL DESC": "ОПИСАНИЕ НАВЫКА",
    "NAME Lv.00": "ИМЯ Ур.00",
    "Lv.0": "Ур.0",
    "Lv.0 (0000 / 0000)": "Ур.0 (0000 / 0000)",
    "Lv.11 (000/000)": "Ур.11 (000/000)",
    "(EXP 100/100)": "(ОПЫТ 100/100)",
    "[Grade] ": "[Ранг] ",
    "[ELITE SAND ASSASIN]": "[ЭЛИТНАЯ ПЕСЧАНАЯ УБИЙЦА]",
    "[ ELITE SAND ASSASIN ]": "[ ЭЛИТНАЯ ПЕСЧАНАЯ УБИЙЦА ]",
    "Black And White Formation Lv.00": "Чёрно-белое построение Ур.00",
    "Equipment Test Report\n": "Отчёт об испытании снаряжения\n"
}


def expected_ui(source):
    if len(source) < 96 or struct.unpack_from('<iq', source, 16) != (1, 2153):
        return source
    n, = struct.unpack_from('<I', source, 88)
    if n > len(source) - 92:
        return source
    old = source[92:92+n].decode('utf-8', errors='replace')
    if old not in UI_TRANSLATIONS:
        return source
    value = UI_TRANSLATIONS[old].encode('utf-8')
    return source[:88] + struct.pack('<I', len(value)) + value + bytes((-len(value)) % 4) + source[92+((n+3)&~3):]

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk")
    parser.add_argument("bundle")
    parser.add_argument("--dictionary")
    parser.add_argument("--fallback", action="store_true")
    parser.add_argument("--scale", type=float)
    parser.add_argument("--basic", action="store_true")
    parser.add_argument("--russian-only", action="store_true")
    args = parser.parse_args()
    dictionary = json.loads(Path(args.dictionary).read_text(encoding="utf-8")) if args.dictionary else None
    fallback = args.fallback or dictionary is not None
    extra = dictionary is not None and not args.basic
    language_buttons = {4628,3918,3019,4318} if args.russian_only else set()
    with zipfile.ZipFile(args.apk) as apk:
        original = bundle(apk.read('assets/bin/Data/data.unity3d'))
    patched = bundle(Path(args.bundle).read_bytes())
    require(original.keys() == patched.keys(), "Nodes changed")
    for name, (flags, before) in original.items():
        new_flags, after = patched[name]
        require(flags == new_flags, "Node flags changed")
        if name == 'sharedassets0.assets':
            old, new = objects(before), objects(after)
            require(old.keys() == new.keys() and len(old) == 18663, "Shared object table changed")
            expected_changed = ({14538, 17130} if dictionary is not None else set())
            if fallback or (args.scale is not None and args.scale != 0.76):
                expected_changed.add(14545)
            expected_changed.update(language_buttons)
            if extra:
                expected_changed.update(pid for pid, (cl, src) in old.items() if cl == 114 and expected_ui(src) != src)
            changed = set()
            for pid, (cl, src) in old.items():
                new_cl, dst = new[pid]
                require(cl == new_cl, "Object type changed")
                if src == dst:
                    continue
                changed.add(pid)
                if pid == 14538 and dictionary is not None:
                    x, y = strings(src), strings(dst)
                    require(list(x) == list(y) and set(dictionary) == {k for k, v in x.items() if v[1]}, "Localization keys changed")
                    for k, v in x.items():
                        ru = dictionary.get(k, v[1])
                        expected = [ru]*5 if args.russian_only else [v[0], ru, *v[2:]]
                        require(y[k] == expected, f"Incorrect translation: {k}")
                elif pid == 14545:
                    expected = bytearray(src)
                    require(src[0xa8:0xac] == struct.pack('<f', 0.76), "Unexpected original face scale")
                    if args.scale is not None:
                        struct.pack_into('<f', expected, 0xa8, args.scale)
                    if fallback:
                        require(src[0x87b4] == 0, "Unexpected original atlas flag")
                        expected[0x87b4] = 1
                    require(dst == expected, "Unexpected font scale/atlas edit")
                elif pid == 17130 and dictionary is not None:
                    require(dst == src[:88] + struct.pack('<I', 14) + 'РУССКИЙ'.encode('utf-8') + b'\0\0' + src[100:], "Incorrect label")
                elif pid in language_buttons:
                    require(cl == 1 and len(src) == 67 and src[-1] == 1 and dst == src[:-1] + bytes(1), "Incorrect disabled language button")
                elif extra and cl == 114 and expected_ui(src) != src:
                    require(dst == expected_ui(src), f"Incorrect UI translation: {pid}")
                else:
                    raise ValueError(f"Unexpected shared object edit: {pid}")
            require(changed == expected_changed, "Missing or unexpected shared object edits")
        elif name in ('level0', 'level1', 'level2') and (extra or args.russian_only):
            old, new = objects(before), objects(after)
            require(old.keys() == new.keys(), "Scene object table changed")
            for pid, (cl, src) in old.items():
                expected = expected_ui(src) if extra and cl == 114 else src
                if args.russian_only and name == 'level1' and pid == 100:
                    require(cl == 1 and len(src) == 79 and src[60:73] == b'Menu_Language' and src[-1] == 1, "Wrong menu language object")
                    expected = src[:-1] + bytes(1)
                require(new[pid] == (cl, expected), f"Unexpected scene object edit: {name}/{pid}")
        elif name == 'resources.assets' and fallback:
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
    print("All 15 UnityFS nodes verified; only intended font and optional translation objects changed.")


if __name__ == '__main__':
    main()
