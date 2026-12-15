# Dungeon Squad 1.08.12 (experimental)

The APK inspected has package `com.GameCoaster.DungeonSquad`, Unity 2021.3.45f1, IL2CPP for arm64-v8a and armeabi-v7a. The built-in Strings object in sharedassets0.assets has 31 categories and 4065 records with key + Korean, English, Japanese, simplified and traditional Chinese values. Keep all original languages.

## Documents provider

Opt-in Morphe patch. Build the DEX with `bash brave-morphe/scripts/build-dungeon-documents.sh` (Android SDK with a platform and build-tools installed) before building the patch bundle. CI builds the same DEX in the staged project.

The SAF root "Dungeon Squad — Mods" provides writable files in the application's private tvg-dungeon-squad/{Localization,Fonts,Backups} directories. "Dungeon Squad — Game files" exposes the app-specific external files directory read-only. No whole-device storage permission, preference/database exposure, or save-write access is granted. Access is mediated by MANAGE_DOCUMENTS and user-selected URI grants. Neither a localization loader nor automatic save backup is implemented yet.

## Localization status

The sixth language is not implemented yet: it requires validation of the native language enum, selection handlers, serialized language arrays and TMP fallback assets on both ABIs. Do not append a sixth serialized field blindly: IL2CPP field layouts are fixed. The extractor reads the original table without changing it. No original APK or native binaries are committed.

Game runtime validation is pending. Re-signing may require a separate installation and can affect vendor licensing; this project does not modify licensing logic.
