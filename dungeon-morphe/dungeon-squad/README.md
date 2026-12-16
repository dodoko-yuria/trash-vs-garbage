# Dungeon Squad Patches

Standalone Morphe patchset for the original Dungeon Squad 1.08.12 APK. Same repository, independent Gradle project and release channel. No Kveld, Gson, native hooks or NDK.

| Patch | Function |
| --- | --- |
| Dungeon Squad: Russian language | Replaces English with Russian (4,064 non-empty strings), changes the EN button and enables Cyrillic fallback. Other four languages and original size are preserved. |
| Dungeon Squad: Text size | Optional BestTen-DOT scale slider 0.40–1.00, step 0.01, default 0.56 (original 0.76). |
| Dungeon Squad: Documents provider | Optional SAF access; does not live-reload localization. |

Russian and Text size are independent selections. A shared unnamed dependency collects their requested edits and finalizes once, starting from the exact original SHA-256-pinned UnityFS. The scale option changes only the BestTen-DOT font asset; other font assets, layout, scrolling and game saves stay unchanged. It affects all glyphs rendered through BestTen-DOT, not all game fonts. Reapply to the original APK to change the setting.

Use the standalone MPP, not an earlier unified TVG release containing Dungeon Squad. The independent stable feed is:
https://github.com/dodoko-yuria/trash-vs-garbage/releases/download/dungeon-feed/patches-bundle.json

Versioned releases use dungeon-v1.0.<run-number> tags and are not marked as latest, preserving the main TVG update channel. The feed points to the immutable versioned release. For private repositories, use authorized manual downloads if the manager cannot authenticate.

## Build and tests

The separate workflow stages ru.bin, builds the optional SAF DEX, compiles the MPP and verifies its payload. The editable localization JSON and glossary are unchanged from the last unified release.

```sh
bash dungeon-morphe/dungeon-squad/tests/test-localization.sh original.apk
bash dungeon-morphe/dungeon-squad/tests/test-font-bundle.sh original.apk
bash dungeon-morphe/dungeon-squad/tests/test-dictionary-resource.sh original.apk
```

Tests cover strict dictionary loading, original source matching, Cyrillic fallback alone, Russian alone (original scale), Russian with compact scale, font size alone and invalid scale rejection. Requires JDK, kotlinc and Python lz4. Runtime validation of the new independent options is pending. No APK, game asset or signing key is published.

### Shared interface localization

The Russian patch also translates pinned TextMeshPro UI defaults in sharedassets0.assets and all three scenes, and nine IL2CPP string literals. The four non-English dictionary columns remain byte-identical; common labels and loading messages are Russian regardless of selected language. Only the exact original 1.08.12 bundle and metadata are accepted. Editor assets, brand names, debug placeholders and unrelated runtime strings are not globally replaced. Device verification is still required.
