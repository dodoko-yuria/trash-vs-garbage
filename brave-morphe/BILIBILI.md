# Bilibili — состояние переноса

Исходный проект: BiliRoamingX, Kofua и участники, GPL-3.0.
https://github.com/BiliRoamingX/BiliRoamingX/tree/ae58109f3acdd53ec2d2b3fb439c2a2ef1886221

## Проверенный образец для статического анализа

- Package: com.bilibili.app.in, 6.10.0, versionCode 9220200.
- XAPK: base APK, config.arm64_v8a.apk, config.xxhdpi.apk; minSdk 29, targetSdk 36.
- SHA256 XAPK: 653a01a6f5f107ef150f0833febcf1510580606ef8dda6c3ddc663ab7208f33a.
- 36 DEX; 5 resource packages. Main package: 10233 simple default strings,
  8482 Russian simple strings, 1173 Chinese default strings without Russian entry.
- Analysis of DEX/ARSC/AXML by static parsing. No APK repack or device runtime
  validation was performed. No proprietary APK/DEX files included in repository.

## BiliRoamingX ports

| Patch | Evidence in Play 6.10.0 |
| --- | --- |
| HideFollowButtonPatch | ReplyControl.getShowFollowBtn, ModuleAuthor/ModuleAuthorForward.getShowFollow |
| UpRcmdAdsPatch | SourceContentDto.getAdContent, hasAdContent, AdDto.getDefaultInstance; non-null default instead of null |
| SharePatch | One matching signature (two strings -> string) with four tracking keys, classes13.dex, last argument v8 |
| ModulePreDownloadHookPatch | ConfigV3.o()V, classes15.dex; force_webview removed in this version |
| KeepDataWhenUninstallPatch | Manifest does not set hasFragileUserData |
| MakeTextSelectablePatch | Existing five theseus layouts, including renamed theseus_ogv_detail_layout_expandable_text |
| TextFoldPatch | Partial port, ReplyControl.getMaxLine()J, 100-line limit |
| PerAppLanguagePatch | No localeConfig in manifest; actual supported primary package locales |
| UidCopyNoPrefixPatch | Old constants absent; unavailable for Play 6.10.0 |
| NoManageSpaceActivityPatch | No manageSpaceActivity in manifest; unavailable for Play 6.10.0 |

Russian localization: 895 dictionary keys plus runtime reuse of unambiguous exact
stock translations. Static analysis found 270 potential reuse candidates before
XML/format/markup checks. Restrict changes to main resource package; preserve
existing Russian strings. Explicitly exclude formatted/markup strings and
resource aliases. Other four resource packages and non-resource UI are not
fully localized. Full translation and UI regression testing remain pending.

The international client is the primary target (6.10.0 / 9220200 experimental).
China/HD legacy compatibility declarations remain, untested.
All Bilibili patches opt-in. No integrations/JNI/protobuf runtime module is
ported; no claim of complete BiliRoamingX coverage. Use original XAPK/split set,
not already modified APK. Source references retained under GPL-3.0.
