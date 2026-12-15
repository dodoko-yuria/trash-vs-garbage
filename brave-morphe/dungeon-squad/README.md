# Dungeon Squad 1.08.12 (experimental)

The APK inspected has package `com.GameCoaster.DungeonSquad`, Unity 2021.3.45f1, IL2CPP for arm64-v8a and armeabi-v7a. The built-in Strings object in sharedassets0.assets has 31 categories and 4065 records with key + Korean, English, Japanese, simplified and traditional Chinese values. Keep all original languages.

## Documents provider

Opt-in Morphe patch. Build the DEX with `bash brave-morphe/scripts/build-dungeon-documents.sh` (Android SDK with a platform and build-tools installed) before building the patch bundle. CI builds the same DEX in the staged project.

The SAF root "Dungeon Squad — Mods" provides writable files in the application's private tvg-dungeon-squad/{Localization,Fonts,Backups} directories. "Dungeon Squad — Game files" exposes the app-specific external files directory read-only. No whole-device storage permission, preference/database exposure, or save-write access is granted. Access is mediated by MANAGE_DOCUMENTS and user-selected URI grants. Neither a localization loader nor automatic save backup is implemented yet.

## Localization status

The sixth language is not implemented yet: it requires validation of the native language enum, selection handlers, serialized language arrays and TMP fallback assets on both ABIs. Do not append a sixth serialized field blindly: IL2CPP field layouts are fixed. The version-pinned extractor reads the original English table without changing the APK. No original APK or native binaries are committed.

Game runtime validation is pending. Re-signing may require a separate installation and can affect vendor licensing; this project does not modify licensing logic.

## Russian translation draft

`localization/ru.json` contains 4064 non-empty English entries across all 31 categories translated (SKILL_N: 670/670; SKILL_D: 1239/1239). The empty source entry UI/count is intentionally omitted. In-game verification and integration are still pending. This is translation data, not a working sixth-language patch. The original five language columns are unchanged. The draft uses the English source with a project glossary; English is the sole translation source; in-game layout review is pending.

Validate using an extracted source JSON (category/key -> object containing en):
`python3 brave-morphe/dungeon-squad/localization/validate.py strings.json brave-morphe/dungeon-squad/localization/ru.json`

No original game strings or assets are included in this translation data.

## Runtime localization foundation (not yet connected to the game)

`LocalizationDictionary.java` provides immutable key-based snapshots. The built-in dictionary must match the pinned SHA-256 signatures of the 4,064 non-empty source keys and formatting tokens. `DungeonLocalization.java` prepares an independent Russian preference, the expected APK asset `assets/tvg-dungeon-squad/ru.json`, and optional partial overrides from `files/tvg-dungeon-squad/Localization/ru.json` exposed by SAF. Overrides are validated as a whole; invalid files fall back to the built-in dictionary with a diagnostic. Lookup is memory-only and returns null for missing keys or disabled Russian mode. These classes are not yet wired into Morphe/Unity startup. The explicit native bridge below is not called automatically. The asset must be installed by the future runtime patch.

Reproduce source extraction and run dictionary tests using the original APK (Python 3 with `lz4`, JDK 8+ with `--release` support, e.g. JDK 21):

```sh
python3 brave-morphe/dungeon-squad/localization/extract.py original.apk /tmp/strings.json
python3 brave-morphe/dungeon-squad/localization/validate.py /tmp/strings.json brave-morphe/dungeon-squad/localization/ru.json
bash brave-morphe/dungeon-squad/tests/test-localization.sh original.apk
```

The extraction test does not commit English game data. See `native-targets.md` for verified metadata targets and unresolved ABI/font work. No changes to the game language enum, original Unity assets, or save format are made yet.


## Experimental native overlay

Native source in native/bridge.cpp provides the two verified GetString proxies for ARM64/ARMv7. NativeLocalizationBridge verifies the exact original metadata and both IL2CPP library SHA-256 hashes from the full APK before loading the overlay. The native installer checks executable segment bounds and 16-byte entry fingerprints before requesting hooks. All lookups use an immutable UTF-16 snapshot; disabled mode and unknown keys retain the original behavior. A partial installation stays disabled for the lifetime of the process rather than removing active trampolines.

The backend is ShadowHook 2.0.1 (https://github.com/bytedance/android-inline-hook, MIT license), to be provided externally. No third-party binaries are committed. Build separately with the Android NDK CMake toolchain for each supported ABI, ANDROID_PLATFORM=android-23, ANDROID_STL=c++_static, SHADOWHOOK_INCLUDE_DIR pointing to the release header directory and SHADOWHOOK_LIBRARY pointing to that ABI's libshadowhook.so. Package both shared libraries only after validating their runtime and license requirements.

Host lookup test: bash tests/test-native-lookup.sh (from this directory). Full Android/NDK linking, actual hook behavior, complete overload coverage, Unity menu, font fallback and Morphe startup/packaging still require validation. DungeonLocalization.installNative(context) is an explicit worker-thread entry point: 0 installed, 1 target library not loaded, negative refusal. Do not call it from an unverified startup path or enable Russian before testing glyph support.


## Experimental Cyrillic fallback patch

Enable the separate opt-in Morphe patch "Dungeon Squad: Cyrillic font fallback" only for the inspected 1.08.12 APK. It checks the complete original UnityFS SHA-256, adds the existing BestTen-DOT dynamic TMP font to the global fallback list, enables multi-atlas, and adjusts the serialized file object offsets and bundle node directory. Original fonts, texture data, language strings and the default font are unchanged. Only the affected blocks are expanded; original compressed blocks elsewhere are copied verbatim. No Unity bundle, font or original game data is shipped.

The standalone Kotlin engine was compiled and exercised against the supplied APK with a 128 MiB JVM heap. An independent Python/LZ4 decoder verified all 15 nodes and 1,318 objects in resources.assets. The original bundle is 33,095,523 bytes; the modified bundle is 33,614,892 bytes. Reproduce with JDK, kotlinc and Python lz4 installed:

    bash brave-morphe/dungeon-squad/tests/test-font-bundle.sh original.apk

The Morphe adapter is not compiled against the real patcher in this environment. Runtime Cyrillic rendering, actual application of the MPP and the sixth language menu remain unverified. The font patch alone does not activate Russian translations.

## Sixth language (experimental implementation)

The native bridge now includes menu.hpp. It clones the stock EN button only after all translation and menu hooks are installed, reuses the game's existing VerticalLayoutGroup and language change/refresh handler, and stores the Russian overlay selection independently. The original five buttons are unchanged. Android NDK linkage and device verification remain pending. The startup/packaging path is still separate work; do not describe the current code as a ready-to-install Russian patch.

## Experimental end-to-end Morphe integration

The opt-in patch "Dungeon Squad: Russian language" depends on the SAF and Cyrillic patches, verifies the exact original IL2CPP binaries, copies ru.json plus the native libraries for both ABIs, and registers a private startup provider. The provider starts the worker only for unityplayer.UnityActivity and waits at most 30 seconds for libil2cpp. Language selection uses the Unity popup, not a second Android launcher. No licensing, purchase or security components are altered.

To prepare a test MPP, stage the combined project as usual, then run scripts/build-dungeon-documents.sh (now includes all extension Java classes), and scripts/build-dungeon-localization.sh with ANDROID_NDK_HOME, SHADOWHOOK_AAR, SHADOWHOOK_SHA256 and SHADOWHOOK_LICENSE set. Use the ShadowHook 2.0.1 AAR from Maven Central (com.bytedance.android:shadowhook:2.0.1) and the corresponding MIT license. The native script validates input digest, header version, architecture and dictionary size, and generates the resource payload. Then build :patches:buildAndroid. The existing CI has deliberately not been changed to automatically fetch and build the untested native dependency yet; without that resource payload the Russian patch refuses to apply. Do not select the Russian patch in a bundle that was built without this step.

Full Android SDK/D8/NDK build, Morphe integration and live-device tests remain outstanding. The new startup and menu code has not been executed on Android. No workflow was started as part of this change.

## CI source build

The release workflow now builds ShadowHook 2.0.1 directly from commit `854c775c2c3676e57a0f383597ebf420b5204161` using the upstream-pinned NDK 23.2.8568313 and CMake 4.1.2. This replaces the earlier manually supplied AAR procedure. For manual builds, set SHADOWHOOK_SOURCE to a clean checkout of that exact commit, ANDROID_NDK_HOME and optionally CMAKE_BIN. The source archive includes the exact ShadowHook source and notices. CI runs host dictionary tests and checks the final MPP contains the complete dual-ABI payload before publishing. The existing Obtainium smoke test is retained. An MPP build does not verify Russian rendering or Unity callbacks at runtime.
