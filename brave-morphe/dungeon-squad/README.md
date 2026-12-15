# Dungeon Squad 1.08.12 (experimental)

The APK inspected has package `com.GameCoaster.DungeonSquad`, Unity 2021.3.45f1, IL2CPP for arm64-v8a and armeabi-v7a. The built-in Strings object in sharedassets0.assets has 31 categories and 4065 records with key + Korean, English, Japanese, simplified and traditional Chinese values. Keep all original languages.

## Documents provider

Opt-in Morphe patch. Build the DEX with `bash brave-morphe/scripts/build-dungeon-documents.sh` (Android SDK with a platform and build-tools installed) before building the patch bundle. CI builds the same DEX in the staged project.

The SAF root "Dungeon Squad — Mods" provides writable files in the application's private tvg-dungeon-squad/{Localization,Fonts,Backups} directories. "Dungeon Squad — Game files" exposes the app-specific external files directory read-only. No whole-device storage permission, preference/database exposure, or save-write access is granted. Access is mediated by MANAGE_DOCUMENTS and user-selected URI grants. Neither a localization loader nor automatic save backup is implemented yet.

## Localization status

The sixth language is not implemented yet: it requires validation of the native language enum, selection handlers, serialized language arrays and TMP fallback assets on both ABIs. Do not append a sixth serialized field blindly: IL2CPP field layouts are fixed. The extractor reads the original table without changing it. No original APK or native binaries are committed.

Game runtime validation is pending. Re-signing may require a separate installation and can affect vendor licensing; this project does not modify licensing logic.

## Russian translation draft

`localization/ru.json` contains 4064 non-empty English entries across all 31 categories translated (SKILL_N: 670/670; SKILL_D: 1239/1239). One empty source entry is intentionally omitted. In-game verification and integration are still pending. (the source UI/count is empty and deliberately omitted). This is translation data, not a working sixth-language patch. The original five language columns are unchanged. The draft uses the English source with a project glossary; English is the sole translation source; in-game layout review is pending.

Validate using an extracted source JSON (category/key -> object containing en):
`python3 brave-morphe/dungeon-squad/localization/validate.py strings.json brave-morphe/dungeon-squad/localization/ru.json`

No original game strings or assets are included in this translation data.
