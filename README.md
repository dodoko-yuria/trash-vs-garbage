# Trash Vs Garbage

Independent Android patch collection compatible with Morphe, derived from Kveld Patches and extended by Trash Vs Garbage. One unified MPP for the main collection; Dungeon Squad is distributed separately.

| App | Target | Patches |
| --- | --- | --- |
| Brave Browser | 1.100.59 ARM64 | 16 configurable debloat, privacy and UI patches |
| Titanium Browser | 158.0.8127.107 / 159.0.8154.58 / 159.0.8154.107 ARM64 | Local privacy and UI patches (experimental diagnostics excluded) |
| Obtainium | 1.7.5 / 1.7.6 (official ARM64 APK) | Fix white navigation bar (experimental) |
| Bilibili (Google Play) | 6.10.0 (9220200, ARM64 XAPK; runtime unverified) | 11 app-specific ports and 2 Russian localization patches |
| Universal | App-dependent | Optional Kveld patches |

## Dungeon Squad

[Standalone Dungeon Squad Patches](https://github.com/dodoko-yuria/trash-vs-garbage/tree/dungeon-squad) contains Russian localization, adjustable text size and the optional DocumentsProvider. Its source is maintained exclusively on the `dungeon-squad` branch, with independent releases and an update feed. It is not included in the unified TVG build.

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

## Bilibili (experimental)

The uploaded original Bilibili 6.10.0 (9220200) ARM64 XAPK was statically analyzed. Eleven app-specific ports and two partial Russian localization patches are exposed for this version; all are opt-in. The obsolete storage-screen patch remains available only for legacy China/HD clients. The Russian patch fills missing primary-package labels without replacing the existing Russian translation. v1.0.76 patch application was confirmed by the user; new changes and individual runtime behavior remain unverified. See [port status and credits](brave-morphe/BILIBILI.md).

## Obtainium patch

[Fix white navigation bar](brave-morphe/patches/src/main/kotlin/app/trashvsgarbage/patches/obtainium/NavigationBarPatch.kt)
targets [issue #2981](https://github.com/ImranR98/Obtainium/issues/2981).
The original working patch source is carried over unchanged. It changes the
Android-side Flutter platform-channel decoder so the system navigation bar
contrast setting is always false, including when Dart omits that value.
It preserves the other overlay settings. It does not modify native Flutter
libraries or rebuild Obtainium.

Use the original [Obtainium 1.7.6 ARM64 APK](https://github.com/ImranR98/Obtainium/releases/download/v1.7.6/app-arm64-v8a-release.apk) or [1.7.5 ARM64 APK](https://github.com/ImranR98/Obtainium/releases/download/v1.7.5/app-arm64-v8a-release.apk).
Do not patch an already patched APK.

## Build and release

[Build and release Morphe patches](https://github.com/dodoko-yuria/trash-vs-garbage/actions/workflows/brave-patches.yml)
runs on changes to the unified project on main, or manually. It compiles
one MPP from the pinned Kveld source and local patches, performs Obtainium patch smoke tests for both supported versions and publishes the release.
Only then does it publish a normal, latest GitHub Release with a unique
`v1.0.<run-number>` tag, MPP, corresponding source archive, SHA256SUMS and patches-bundle.json.
Existing tags and releases remain untouched. CI does not publish patched
APKs or signing keys. No Flutter or Chromium build is involved.

If GitHub Packages rejects the workflow token, configure a repository
Actions secret named MORPHE_PACKAGES_TOKEN with read:packages access to
the Morphe registry. Never commit credentials.

## License and credits

GPL-3.0. Original Obtainium: https://github.com/ImranR98/Obtainium.
Kveld: https://codeberg.org/kveld9/kveld-morphe-patches.
Build scaffold: https://github.com/MorpheApp/morphe-patches-template.
Independent derivative project; not an official release of Obtainium, Brave, Kveld or Morphe. Upstream copyright and license notices are preserved.

## Brave patch groups

Sixteen visible Brave patches; search and settings buttons each have two
independent boolean options in Morphe Manager, both enabled by default when
their patch is selected. External autofill, early preference visibility,
empty appearance category cleanup and native extraction are automatic
components. Selecting any Brave patch enables the common defaults, including
external autofill. Existing password data is not deleted. Sync remains an
independent option. Tab overview transition animations are left stock in
this version; the old implementation remains available in source. Settings
transitions have their own opt-in patch.

`Improve Speed Dial` is an optional appearance patch: full-width shortcut strip and smaller Add icon. Leave Kveld's Hide Top Sites option disabled to use shortcuts.

`Full-width settings` is an optional UI patch that removes the outer horizontal margins of preference rows and category headings in the main and detail settings panes, with 16dp root content padding. Toolbar and settings transitions remain unchanged.

## Integrated upstream (Kveld 2.12.1)

The build uses `brave-morphe/kveld-upstream.lock.json` to fetch the exact audited Kveld commit, never a floating branch. The staging script copies its Kotlin patches and Android extension into a separate Gradle project alongside TVG code. The resulting single MPP does not require the separate Kveld bundle. Upstream Brave Origin is intentionally excluded; our Hide Brave Origins remains authoritative. The existing Brave compatibility and native extraction dependency are shared. Only Kveld Brave and universal patches are imported, with shared Chromium support and helper sources. Gboard Lite, TikTok and TikTok Lite patches are excluded. Newly imported Brave patches are opt-in; universal defaults are retained. All non-experimental local TVG patches remain. Do not enable all universal patches indiscriminately, especially network, native, signature or permission modifications. The source archive includes the staged project, Kveld GPLv3 license, NOTICE and modification record. The original Kveld catalog is a reference, not a generated TVG catalog. Compatibility beyond the listed upstream targets and combined runtime behavior are unverified.

To build locally: `python3 brave-morphe/scripts/prepare-kveld.py --output .combined/brave-morphe`, then `gradle -p .combined/brave-morphe :patches:buildAndroid -Pversion=1.0.0-local`. The script can use the exact audited ZIP offline with `--archive /path/to/kveld-morphe-patches-main.zip`. Build in a fresh output directory each time.

## Titanium Browser

Targets: original Titanium 158.0.8127.107, 159.0.8154.58 and 159.0.8154.107 ARM64 (`io.github.jqssun.helium`). The earlier 158.0.8127.92 target is replaced, not advertised as compatible with the new fingerprints. The unified bundle retains the existing Kveld universal AMOLED patch; no duplicate Titanium AMOLED implementation. Most Titanium-specific patches are opt-in, do not depend on Brave defaults and do not modify native library contents. The search-spacing and settings-pane hotfixes are included. Static migration compares the DEX method signatures, instruction structures, register layouts and referenced resource IDs in both APKs; runtime compatibility still requires device testing.

### Titanium Speed Dial and password manager

`Titanium: Improve Speed Dial` is opt-in and reduces new-tab shortcut outer margins without changing tile pitch. `Titanium: Disable built-in password manager` is enabled by default for Titanium; it turns off built-in password saving, selects Android Autofill when allowed, and hides the built-in manager preference. Existing password data, provider availability checks, addresses and payments are retained. The system autofill provider must be configured separately. Runtime validation pending.

The experimental Integrated extension, Test manifest repack and Test native extraction patches are removed. Titanium's original extension mechanism remains unchanged by the bundle's own patches.

### Titanium Russian UI

The existing opt-in Russian settings translations patch now adds 436 missing Android strings and 284 Chromium Russian DataPack entries from the audited .107 APK. Only Russian locale resources are changed; third-party extensions, untranslated enterprise policy descriptions and remaining internal text are outside this pass. No patch-manager localization or DEX text interception. Device validation pending.

### Titanium granular patch selection

The former `Titanium: Clean browser menu` and `Titanium: Customize settings` aggregate patches are replaced by individual menu and main-settings visibility patches. Reselect patches in Morphe Manager; previous selections and options are not automatically migrated. Related submenu options remain inside the corresponding parent-menu patch (Extensions, History, Passwords and autofill, Save and share, More tools). Turn off the parent hide option to keep the submenu and select individual child commands. The separate default-browser and tab-group patches remain. All newly exposed patches are opt-in. The shared visibility dependency aggregates selected IDs/keys and applies each filter once; hiding does not disable features or change saved preferences. Nested Settings controls are not targeted. If filtering would leave a menu empty, the existing filter keeps its original entries.

### Titanium 159.0.8154.58 ARM64

All 72 local Titanium patches now declare compatibility with both audited ARM64 versions. Version-specific DEX fingerprints, instruction registers and resource mappings preserve the existing patch names and options. Russian localization on 159 uses 383 Android string and 234 Chromium DataPack mappings verified against the original English resources. Unmatched, removed or already localized entries are not forcibly replaced. Compilation and the existing Obtainium smoke test do not validate patch application or runtime behavior on Titanium; Android testing is still required.

### Titanium 159.0.8154.107 ARM64

All 72 existing local Titanium patches retain their names, defaults, and options. The updated original APK was verified against its official SHA-256 (`87ef509d97c81625ef52df6364d4e95b3a769c8797f839a4594fc213ac6bec94`) and ZIP entry CRCs. The preference-parent fingerprint distinguishes all three supported releases. The new revision changes obfuscated DEX descriptors; Android resource IDs and the English/Russian Chromium PAKs used by the patches retain their mappings. The 159 compact menu still uses the 800dp maximum in register v3 (not the 200dp minimum). Existing validation and diagnostic messages remain intact.

CI now applies a representative 32-patch profile (the reported menu, settings, privacy, localization and Speed Dial selection, with default options), checks each applied patch name, ZIP integrity, and unchanged native libraries before publishing. This is APK application testing, not Android device/runtime validation. Older ARM64 targets remain available.
