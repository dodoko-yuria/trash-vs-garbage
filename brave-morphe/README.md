# Trash Vs Garbage — Brave

Experimental companion bundle for Kveld Morphe Patches; Brave 1.100.59
(com.brave.browser), audited BraveMonoarm64.apk. Patcher 2.7.0 / Gradle plugin
2.1.2. Project is isolated in brave-morphe/ on branch brave-patches.

## Patches

- Hide Brave Origin: hide its main settings row, disable its restart launcher.
  No subscription, purchase or licensing checks are changed.
- Disable Brave services: Rewards, News, Wallet, VPN and Leo policy/feature
  gates and profile preference writes. The native implementation and service
  network behavior have not been independently tested.
- External autofill only: set profile defaults for password saving, address
  and payment autofill to false, external autofill to true when allowed.
  Hide three built-in settings entries. Retain the Android Autofill provider
  availability checks, incognito handling and managed preferences. No stored
  data is deleted. This is profile initialization, not an enforcement hook
  for every native write or every possible password-manager entry point.
- Disable Brave Sync: add the Chromium disable-sync command-line switch;
  hide the main settings entry. Verify native Brave Sync with sync-internals;
  not a migration or deletion of previously synced data.

A hidden shared native extraction dependency follows Kveld's approach
(android:extractNativeLibs=true). No native bytes are modified by this bundle.

## Kveld compatibility

Disable Kveld **Brave Origin** (including its subscription spoofing and five
gatekeeper hooks). Enable **Block Telemetry** for P3A, stats and WDP; those
are owned by Kveld, not duplicated here. For the first test use this bundle
with only those necessary Kveld patches, then add other patches one by one.
Disable native slimming for the first test. Other Kveld patches are not
yet runtime-verified in combination. If the Manager cannot select both
bundles together, test separately first; do not patch an already patched APK.

## Build and installation

The branch-specific Build Brave patches workflow builds the MPP and uploads
it as an artifact; a successful build publishes a uniquely numbered Brave
prerelease, without touching main or existing tags. The first run may be
numbered differently from dev.1. Configure MORPHE_PACKAGES_TOKEN if Gradle
cannot access GitHub Packages using the default token.

Back up browser data, including passwords, before installing a differently
signed APK. Use the original APK and configure an Android external autofill
service (e.g. Noctyra) in Android settings. Test HTTPS autofill, restart,
incognito, Shields, local bookmarks/history, and Sync disabled status.
No Android launch or full Morphe compile has been verified at authoring time.

License: GPL-3.0 (repository LICENSE).
Native extraction approach and gatekeeper research adapted from
https://codeberg.org/kveld9/kveld-morphe-patches (kveld9, GPL-3.0).

## Update: telemetry and interface cleanup

- **Disable telemetry preferences** disables P3A, daily usage ping, WDP and crash consent/uploads; writes actual profile/local-state values, blocks re-enabling through the audited Java setters and hides nine settings keys. Kveld **Block Telemetry remains recommended** for its separate native endpoint, variations and referrer blocking. No claim is made about every possible native request or local diagnostic collection; network-level verification is still required. The two Java crash guards are intentionally identical to Kveld's.
- **Hide tab search** intercepts the Hub search-box and search-button visibility properties before show animations. Does not remove normal web search, page find or the tab list.
- **Hide settings search** suppresses the settings search menu and hides the compact/expanded search controls, keeping the settings coordinator intact.
- Origin, Sync, built-in autofill, News, Wallet, VPN, Leo and telemetry preference rows are now hidden during Preference construction; the visibility setter also rejects attempts to show matching keys. The previous late fragment-return hiding is removed. Runtime testing is needed to confirm elimination of the initial flash.
