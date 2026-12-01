# Obtainium navigation bar fix

Unofficial patch for [Obtainium #2981](https://github.com/ImranR98/Obtainium/issues/2981), based on upstream v1.7.5 (commit `fe2479d751aba4c787661cfbd313c06db89e606c`).

The patch disables Android's navigation-bar contrast scrim and keeps navigation-button brightness synchronized with the effective Flutter theme, without changing Android 8/9 or Android TV navigation behavior.

## Build and test

Run **Build navigation fix** in the Actions tab. The artifact contains an installable ARM64 debug APK (package `dev.imranr.obtainium.debug`), so the official app can remain installed. Test the dark, pure-black, light and system themes with three-button navigation and gestures, including dialogs, keyboard and returning from the background.

This is a test build, not an official release. Debug signing keys generated on different runners can differ; uninstall only the test app before installing a newer test build if Android reports a signature mismatch. Export settings from the official app if you want to test with your existing app list.

## Source and license

Upstream: https://github.com/ImranR98/Obtainium (GPL-3.0). The complete corresponding patched upstream source is included in a separate build artifact. The patch and build scripts in this repository are provided under GPL-3.0. All original notices are retained. This project is not affiliated with the upstream maintainers.
