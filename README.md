# Trash Vs Garbage

Unofficial collection of Android app fixes compatible with Morphe Patcher.

## Patches

| App | Target | Patch |
| --- | --- | --- |
| Obtainium | 1.7.5 (official APK) | Fix white navigation bar (experimental) |

The Obtainium patch targets [issue #2981](https://github.com/ImranR98/Obtainium/issues/2981). It changes the Android-side Flutter platform-channel decoder so the system navigation bar contrast setting is always false, including when Dart omits that value. It preserves the other overlay settings. It does not modify native Flutter libraries or rebuild Obtainium.

## Build and use

1. Open [Actions](https://github.com/dodoko-yuria/trash-vs-garbage/actions), select **Build Morphe patches**, and run the workflow.
2. Download the `trash-vs-garbage-0.1.0-mpp` artifact and extract the .mpp file.
3. Import the local patch bundle into a compatible version of Morphe Manager, or use Morphe Desktop with the original [Obtainium 1.7.5 ARM64 APK](https://github.com/ImranR98/Obtainium/releases/download/v1.7.5/app-arm64-v8a-release.apk).
4. Select **Fix white navigation bar**, patch and sign the APK.

The patch is experimental until verified on a real HyperOS device. The patched APK keeps the original package name, but signing changes. Export Obtainium's settings and apps before removing an official installation if signatures conflict. Do not remove your existing installation until you have a backup.

CI builds only the patch bundle, then optionally tests patching the official APK using Morphe Desktop. No Flutter or NDK build is involved. If GitHub Packages rejects the workflow token, configure a repository Actions secret named `MORPHE_PACKAGES_TOKEN` with a read:packages token for the public Morphe registry. No token should be committed to the repository.

The previous Flutter source patch remains in history as a reference; it is not used by the current workflow.

## License and credits

Original Obtainium: https://github.com/ImranR98/Obtainium (GPL-3.0).
Build scaffold: https://github.com/MorpheApp/morphe-patches-template, pinned to commit `2ec9a267f653095ecc41b9058766f904ad86c51e`. Original license and notices remain in the scaffold.
Trash Vs Garbage is an independent project, licensed under GPL-3.0; it is not affiliated with Obtainium or Morphe.
