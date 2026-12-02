# Trash Vs Garbage

Unofficial Morphe patch collection for Android. One MPP supports both apps.

| App | Target | Patches |
| --- | --- | --- |
| Brave Browser | 1.100.59 ARM64 | 16 configurable debloat, privacy and UI patches |
| Obtainium | 1.7.5 (official APK) | Fix white navigation bar (experimental) |

## Download and use

1. Download the newest `patches-<version>.mpp` from [Releases](https://github.com/dodoko-yuria/trash-vs-garbage/releases/latest).
2. Import it into Morphe Manager as a local patch source, or use Morphe Desktop.
3. Patch an original APK for the supported application. For Brave, see [Brave patch documentation](brave-morphe/README.md).
4. Sign and install with your own existing Morphe signing key. Back up browser data or export Obtainium settings before uninstalling any differently signed installation.

The unified bundle uses the name **Trash Vs Garbage**. Existing local sources
named **Trash Vs Garbage — Brave** or the older standalone Obtainium source
may be listed separately; disable or remove the superseded source after
importing the combined bundle to avoid duplicate patches.

The repository is private; access to Releases requires an authorized GitHub
account. A public remote Morphe source is not assumed to be available.
Obtainium is an app targeted by this patch set, not an installer for MPP files.

## Obtainium patch

[Fix white navigation bar](brave-morphe/patches/src/main/kotlin/app/trashvsgarbage/patches/obtainium/NavigationBarPatch.kt)
targets [issue #2981](https://github.com/ImranR98/Obtainium/issues/2981).
The original working patch source is carried over unchanged. It changes the
Android-side Flutter platform-channel decoder so the system navigation bar
contrast setting is always false, including when Dart omits that value.
It preserves the other overlay settings. It does not modify native Flutter
libraries or rebuild Obtainium.

Use the original [Obtainium 1.7.5 ARM64 APK](https://github.com/ImranR98/Obtainium/releases/download/v1.7.5/app-arm64-v8a-release.apk).
Do not patch an already patched APK.

## Build and release

[Build and release Morphe patches](https://github.com/dodoko-yuria/trash-vs-garbage/actions/workflows/brave-patches.yml)
runs on changes to the unified project on main, or manually. It compiles
one MPP, uploads it and performs the original Obtainium patch smoke test.
Only then does it publish a normal, latest GitHub Release with a unique
`v1.0.<run-number>` tag, MPP, SHA256SUMS and patches-bundle.json.
Existing tags and releases remain untouched. CI does not publish patched
APKs or signing keys. No Flutter or Chromium build is involved.

If GitHub Packages rejects the workflow token, configure a repository
Actions secret named MORPHE_PACKAGES_TOKEN with read:packages access to
the Morphe registry. Never commit credentials.

## License and credits

GPL-3.0. Original Obtainium: https://github.com/ImranR98/Obtainium.
Kveld: https://codeberg.org/kveld9/kveld-morphe-patches.
Build scaffold: https://github.com/MorpheApp/morphe-patches-template.
Independent project, not affiliated with Obtainium, Brave, Kveld or Morphe.

## Brave patch groups

Sixteen visible Brave patches; search and settings buttons each have two
independent boolean options in Morphe Manager, both enabled by default when
their patch is selected. External autofill, early preference visibility,
empty appearance category cleanup and native extraction are automatic
components. Selecting any Brave patch enables the common defaults, including
external autofill. Existing password data is not deleted. Sync remains an
independent option. Tab overview transition animations are left stock in
this version; the old implementation remains available in source. Settings
transitions have their own opt-in patch. Obtainium is unchanged.

`Improve Speed Dial` is an optional appearance patch: full-width shortcut strip and smaller Add icon. Leave Kveld's Hide Top Sites option disabled to use shortcuts.

`Full-width settings` is an optional UI patch that removes the outer horizontal margins of preference rows and category headings in the main and detail settings panes, with 16dp root content padding. Toolbar and settings transitions remain unchanged.
