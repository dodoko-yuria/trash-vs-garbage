#include "lookup.hpp"
#include <cassert>
#include <fstream>
#include <iostream>
int main(int argc, char** argv) {
    assert(argc == 2);
    std::ifstream input(argv[1]);
    dungeon::Dictionary entries;
    std::string line;
    while (std::getline(input, line)) entries.push_back({dungeon::Text(line.begin(), line.end()), u"Проверка"});
    assert(dungeon::finalize(entries));
    assert(dungeon::find(entries, u"SKILL_N", u"BlackFeather"));
    assert(dungeon::find(entries, u"skill_n", u"blackfeather"));
    assert(dungeon::find(entries, u"SKILL_N", u"ClimaxResurrection "));
    assert(!dungeon::find(entries, u"SKILL_N", u"ClimaxResurrection"));
    assert(!dungeon::find(entries, u"UI", u"count"));
    assert(!dungeon::find(entries, u"UI", u"nonexistent"));
    assert(!dungeon::find(entries, u"SKILL_N/", u"BlackFeather"));
    assert(!dungeon::find(entries, u"UI", dungeon::Text(129, u'a')));
    auto duplicate = entries;
    duplicate[1].key = duplicate[0].key;
    assert(!dungeon::finalize(duplicate));
    entries.pop_back();
    assert(!dungeon::finalize(entries));
    std::cout << "Native dictionary tests passed (4064 keys, case, spaces, missing keys, length, duplicates, coverage)\n";
}
