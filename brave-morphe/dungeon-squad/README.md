# Dungeon Squad 1.08.12 — Russian localization

The Morphe patch **Dungeon Squad: Russian language** replaces the English language with Russian in the original UnityFS data bundle. It preserves Korean, Japanese, Simplified and Traditional Chinese, the original language enum and save format. Selecting the former ENGLISH button (renamed РУССКИЙ) uses the original game callback. The previous experimental sixth-language native overlay is retired: it was compiled successfully but did not show a sixth language on the test device. No ShadowHook, JNI bridge, native code changes or startup provider are needed.

The dictionary contains 4,064 non-empty English-source entries in 31 categories; UI/count is intentionally empty. The patch checks the exact original UnityFS SHA-256, all dictionary keys and formatting tokens, literal and actual newlines and tabs before making changes. It rewrites only the Strings object's English fields, the EN button's text, BestTen-DOT multi-atlas flag and face scale, and the TMP Settings fallback list. Serialized object sizes, aligned offsets and the UnityFS node directory are adjusted; untouched compressed blocks are copied verbatim. Existing source fonts and textures remain intact. Cyrillic rendering has been confirmed on Android with 1.0.88; the revised font scale still requires a device test.

The optional DocumentsProvider remains a separate patch for SAF access. It does not activate or live-reload translations. To change the translation, update localization/ru.json and rebuild/reapply the patch. The four original non-English languages remain available.

## Build and verification

The existing workflow runs the pinned dictionary validator tests, packs ru.json into the length-prefixed UTF-8 resource ru.bin, compiles the optional SAF DEX and builds the MPP. The loader uses only JVM classes (DataInputStream and strict UTF-8 decoding), without Gson or Android-specific dependencies. The release verifier compares the packaged dictionary byte-for-byte against the generated resource. NDK and ShadowHook are no longer required. No game binary, APK or original localization is included in the repository.

Local source verification (original APK, Python lz4, JDK 21):
```sh
bash brave-morphe/dungeon-squad/tests/test-localization.sh original.apk
bash brave-morphe/dungeon-squad/tests/test-font-bundle.sh original.apk
```

The resource rewrite was tested locally using the original APK and a full synthetic Cyrillic dictionary with original formatting tokens. Independent parsing confirmed all 15 UnityFS nodes and 19,981 serialized objects, with only the intended four objects changed. The actual Russian dictionary is checked by CI and revalidated against the original table at patch application. Actual rendering and device behavior remain unverified. The old native-target research is retained in Git history, not used by the current build.

## Runtime compatibility regression test

`bash brave-morphe/dungeon-squad/tests/test-dictionary-resource.sh [original.apk]` exercises the dependency-free loader, duplicate/truncated/oversized/invalid UTF-8 inputs, and optionally the UnityFS rewrite using the actual repository dictionary. Requires kotlinc and JDK 21. The resource format is DSR1, big-endian uint32 entry count, then pairs of big-endian uint32 UTF-8 lengths and bytes. The JSON remains the editable source of truth.

## Compact Cyrillic font

The Russian patch reduces the serialized BestTen-DOT SDF FaceInfo.scale from 0.76 to 0.56 (26.3% smaller nominal glyph scale). This also affects any other glyphs rendered through this same font asset; the primary Galmuri9 and Noto font assets remain untouched. No font files, glyph tables, text panels, scrolling or layout settings are modified. The standalone rewrite was verified against the original APK using the full synthetic dictionary, with all 19,981 serialized objects compared. Device rendering with the new scale remains to be verified.
