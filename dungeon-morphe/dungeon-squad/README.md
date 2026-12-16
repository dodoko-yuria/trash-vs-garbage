# Dungeon Squad Patches

Standalone Morphe patchset for the original Dungeon Squad 1.08.12 APK. Same repository, independent Gradle project and release channel. No Kveld, Gson, native hooks or NDK.

| Patch | Function |
| --- | --- |
| Dungeon Squad: Russian language | Replaces English with Russian (4,064 non-empty strings), changes the EN button and enables Cyrillic fallback. Extra translation option is on by default; disable it to keep shared labels and IL2CPP literals unchanged. Original size is preserved. |
| Dungeon Squad: Remove other languages | Requires Russian. Replaces all five technical language columns with Russian and hides the four other buttons and main menu language shortcut. Existing language indices remain valid. |
| Dungeon Squad: Text size | Optional BestTen-DOT scale slider 0.40–1.00, step 0.01, default 0.56 (original 0.76). |
| Dungeon Squad: Documents provider | SAF access to four app-owned directories: android_data, android_obb, data, user_de_data; read/write, file copy/move, rename, creation and deletion of files or empty directories. Unavailable OS storage is omitted. |

Russian and Text size are independent selections. A shared unnamed dependency collects their requested edits and finalizes once, starting from the exact original SHA-256-pinned UnityFS. The scale option changes only the BestTen-DOT font asset; other font assets, layout, scrolling and game saves stay unchanged. It affects all glyphs rendered through BestTen-DOT, not all game fonts. Reapply to the original APK to change the setting.

Use the standalone MPP, not an earlier unified TVG release containing Dungeon Squad. The independent stable feed is:
https://github.com/dodoko-yuria/trash-vs-garbage/releases/download/dungeon-feed/patches-bundle.json

Versioned releases use dungeon-v1.0.<run-number> tags and are not marked as latest, preserving the main TVG update channel. The feed points to the immutable versioned release. For private repositories, use authorized manual downloads if the manager cannot authenticate.

## Build and tests

The separate workflow stages ru.bin, builds the optional SAF DEX, compiles the MPP and verifies its payload. The editable localization JSON is revised against English; all 4,064 keys and formatting tokens are retained.

```sh
bash dungeon-morphe/dungeon-squad/tests/test-localization.sh original.apk
bash dungeon-morphe/dungeon-squad/tests/test-font-bundle.sh original.apk
bash dungeon-morphe/dungeon-squad/tests/test-dictionary-resource.sh original.apk
```

Tests cover strict dictionary loading, original source matching, Cyrillic fallback alone, Russian alone (original scale), Russian with compact scale, font size alone and invalid scale rejection. Requires JDK, kotlinc and Python lz4. Runtime validation of the new independent options is pending. No APK, game asset or signing key is published.

### Shared interface localization

When extra translation is enabled, the Russian patch also translates pinned TextMeshPro UI defaults in sharedassets0.assets and all three scenes, and nine IL2CPP string literals. Unless Remove other languages is enabled, the four non-English dictionary columns remain byte-identical; common labels and loading messages are Russian regardless of selected language. Only the exact original 1.08.12 bundle and metadata are accepted. Editor assets, brand names, debug placeholders and unrelated runtime strings are not globally replaced. Device verification is still required.

### Russian-only limitations

The four language buttons and the main menu language shortcut are inactive in the pinned menu; the Russian button stays available to complete first-run setup. Original non-Russian text columns are replaced, not deleted structurally. This avoids invalid saved language indices but does not force the game's internal language enum or remove the first-run popup. Runtime layout and language-specific font selection require device verification.

### SAF security

Access remains restricted to the game's own package directories. Root directories cannot be removed or renamed, symlinks and path traversal are rejected, and directory deletion requires an empty directory. Directory copies can be handled by the file manager via creation and individual file transfers. Existing old provider document IDs are not reused. Internal game data is sensitive; only grant access to trusted file managers.
