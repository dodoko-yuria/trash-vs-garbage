# Dungeon Squad 1.08.12 — Russian localization

The Morphe patch **Dungeon Squad: Russian language** replaces the English language with Russian in the original UnityFS data bundle. It preserves Korean, Japanese, Simplified and Traditional Chinese, the original language enum and save format. Selecting the former ENGLISH button (renamed РУССКИЙ) uses the original game callback. The previous experimental sixth-language native overlay is retired: it was compiled successfully but did not show a sixth language on the test device. No ShadowHook, JNI bridge, native code changes or startup provider are needed.

The dictionary contains 4,064 non-empty English-source entries in 31 categories; UI/count is intentionally empty. The patch checks the exact original UnityFS SHA-256, all dictionary keys and formatting tokens, literal and actual newlines and tabs before making changes. It rewrites only the Strings object's English fields, the EN button's text, BestTen-DOT multi-atlas flag and the TMP Settings fallback list. Serialized object sizes, aligned offsets and the UnityFS node directory are adjusted; untouched compressed blocks are copied verbatim. Existing source fonts and textures remain intact. Cyrillic generation in the dynamic fallback still requires a device test.

The optional DocumentsProvider remains a separate patch for SAF access. It does not activate or live-reload translations. To change the translation, update localization/ru.json and rebuild/reapply the patch. The four original non-English languages remain available.

## Build and verification

The existing workflow stages ru.json, runs the pinned dictionary validator tests, compiles the optional SAF DEX and builds the MPP. NDK and ShadowHook are no longer required. No game binary, APK or original localization is included in the repository.

Local source verification (original APK, Python lz4, JDK 21):
```sh
bash brave-morphe/dungeon-squad/tests/test-localization.sh original.apk
bash brave-morphe/dungeon-squad/tests/test-font-bundle.sh original.apk
```

The resource rewrite was tested locally using the original APK and a full synthetic Cyrillic dictionary with original formatting tokens. Independent parsing confirmed all 15 UnityFS nodes and 19,981 serialized objects, with only the intended four objects changed. The actual Russian dictionary is checked by CI and revalidated against the original table at patch application. Actual rendering and device behavior remain unverified. The old native-target research is retained in Git history, not used by the current build.
