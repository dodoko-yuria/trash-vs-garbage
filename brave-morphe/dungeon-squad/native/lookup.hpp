#pragma once
#include <algorithm>
#include <array>
#include <cstdint>
#include <string>
#include <string_view>
#include <vector>

namespace dungeon {
using Text = std::u16string;
using View = std::u16string_view;
struct Entry { Text key; Text value; };
using Dictionary = std::vector<Entry>;
constexpr size_t MaxKey = 128;
constexpr size_t Count = 4064;

inline bool normalize(char16_t& ch) {
    if (ch >= u'A' && ch <= u'Z') ch += u'a' - u'A';
    return ch >= 0x20 && ch <= 0x7e;
}
inline bool finalize(Dictionary& entries) {
    if (entries.size() != Count) return false;
    for (auto& e : entries) {
        if (e.key.empty() || e.key.size() > MaxKey || e.value.empty() || e.value.size() > 16384) return false;
        auto slash = e.key.find(u'/');
        if (slash == Text::npos || !slash || slash + 1 == e.key.size() || e.key.find(u'/', slash + 1) != Text::npos) return false;
        for (auto& ch : e.key) if (!normalize(ch)) return false;
    }
    std::sort(entries.begin(), entries.end(), [](const Entry& a, const Entry& b) { return a.key < b.key; });
    return std::adjacent_find(entries.begin(), entries.end(), [](const Entry& a, const Entry& b) { return a.key == b.key; }) == entries.end();
}
inline const Text* find(const Dictionary& entries, View category, View key) {
    if (category.empty() || key.empty() || category.size() >= MaxKey || key.size() > MaxKey - category.size() - 1) return nullptr;
    std::array<char16_t, MaxKey> buf{};
    size_t i = 0;
    for (auto ch : category) { if (ch == u'/' || !normalize(ch)) return nullptr; buf[i++] = ch; }
    buf[i++] = u'/';
    for (auto ch : key) { if (ch == u'/' || !normalize(ch)) return nullptr; buf[i++] = ch; }
    View target(buf.data(), i);
    auto found = std::lower_bound(entries.begin(), entries.end(), target, [](const Entry& e, View k) { return View(e.key) < k; });
    return found != entries.end() && View(found->key) == target ? &found->value : nullptr;
}
}
