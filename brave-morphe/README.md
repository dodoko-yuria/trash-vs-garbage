# Trash Vs Garbage — Brave

Local Brave additions integrated with Kveld Patches; Brave 1.100.59
(com.brave.browser), audited BraveMonoarm64.apk. Patcher 2.7.0 / Gradle plugin
2.1.2. Project is isolated in brave-morphe/ on branch main.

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
- Disable Brave Sync: set sync.managed=true during profile initialization; retain
  SyncService creation and hide the main settings entry. Verify native Brave Sync
  with sync-internals. No explicit deletion of previously synced data is requested.

A hidden shared native extraction dependency follows Kveld's approach
(android:extractNativeLibs=true). No native bytes are modified by this bundle.

## Kveld integration

The unified build includes the Brave and universal subset of Kveld 2.12.1, with shared Chromium/helper code. Other upstream application-specific packages are excluded. Local TVG patches are retained. Upstream Brave Origin is excluded; our Hide Brave Origins remains authoritative. New Kveld Brave patches are opt-in. Block Telemetry covers upstream native endpoints; the local Disable Telemetry controls local preferences and Firebase. Avoid unnecessary duplicate crash-upload hooks. Keep Hide Top Sites disabled when using Improve Speed Dial. Combined runtime behavior is not yet verified; test optional native slimming separately. Do not load the standalone Kveld source alongside this MPP.

## Build and installation

The main-branch Build and release Morphe patches workflow builds a unified
MPP for Brave and Obtainium. A successful build and Obtainium smoke test
publish a normal, latest GitHub Release without overwriting existing tags. Configure MORPHE_PACKAGES_TOKEN if Gradle
cannot access GitHub Packages using the default token.

Back up browser data, including passwords, before installing a differently
signed APK. Use the original APK and configure an Android external autofill
service (e.g. Noctyra) in Android settings. Test HTTPS autofill, restart,
incognito, Shields, local bookmarks/history, and Sync disabled status.
No Android launch or full Morphe compile has been verified at authoring time.

License: GPL-3.0 (repository LICENSE).
Native extraction approach and gatekeeper research adapted from
https://codeberg.org/kveld9/kveld-morphe-patches (kveld9, GPL-3.0).

## Rollback

The experimental Privacy & Interface Cleanup update was reverted after an Android VerifyError in qbh.H(). The four initial patches are retained. The next development iteration should test new patches individually before enabling them by default.

## Experimental cleanup rework

The four original patches remain unchanged and enabled by default. Seven new/reworked patches are opt-in so a known-working configuration remains available. Enable one at a time and test opening Settings, tabs, a new tab and an HTTPS login. All descriptors are specific to Brave 1.100.59 ARM64.

- Disable telemetry preferences: profile and local-state opt-outs, Java crash-consent/upload guards, hides the known telemetry switches. Keep Kveld Block Telemetry for native endpoint/variations/referrer blocking; no claim of zero network traffic or zero local logs.
- Hide tab search: intercepts the two search visibility properties in the model instead of returning early from the binder. Whether the old empty space disappears must be confirmed on-device.
- Hide settings search: replaces existing visibility invokes with an identically typed static wrapper, keeping caller register types unchanged. No hooks at qbh.H returns or modifications to qbh.G. Removes the search menu item.
- Hide disabled settings early: filters preference visibility before adapter insertion, guards later visibility changes, hides both synced-tab-group settings and writes auto_open_synced_tab_groups=false. Depends on the four original patches. Playlist row is hidden only; no new native Playlist service disabling is claimed.
- Disable built-in translator: disables the audited Java availability gate, profile preference and re-enabling, hides translation settings. Languages remain available.
- Hide privacy report: disables stats presentation and the new-tab stats widget. Does not turn off Shields, change block rules or clear stored statistics; keeps top sites.
- Disable home screen widget: hides the setting and disables the three Android widget receivers. Separate from the in-browser stats widget.

New code is statically targeted; full compilation, patch execution, ART verification and UI/network behavior have not been independently confirmed. Test against the original APK; do not chain patched APKs.

## Follow-up: search geometry and CCT logging

- Hide settings search now collapses the three exact search view IDs (0x7f010e13, 0x7f010e2a, 0x7f010e33) in the settings coordinator. The new lookup wrapper receives only an existing return-object reference; it does not read a reused receiver register.
- Hide tab search additionally zeroes the dedicated search height (40dp) in the Hub toolbar and hides the 24dp Space in the cfX overview layout. Keeps normal toolbar height and the alternate overview without that Space unchanged. The actual gap must be checked on the device.
- Hide settings close and help buttons removes the audited menu items only in BraveSettingsActivity. The back arrow and tab-card close controls remain.
- Block Firebase logging transport neutralizes the CCT HTTP operation hf3.a(If3) before URL.openConnection. Returns a terminal local 400, not a successful upload. Does not turn off other Firebase functionality, local logcat collection or all possible network telemetry.

The new patches are opt-in. Enable the two revised search patches and the two new patches explicitly in Morphe Manager. The four original patches and other cleanup patches are unchanged. Static checks are not a substitute for ART launch/visual testing.

## Sync crash hotfix

Brave 1.100.59 crashed when opening bookmarks (lv1.t -> SyncService.m)
and recent tabs (ezj.q -> SyncService.i) with the old --disable-sync switch.
The switch is removed; the patch now sets the existing native sync.managed
boolean through the original profile initialization helper. Chromium's
SyncPrefs::IsSyncClientDisabledByPolicy reads that boolean directly. The key
was located in the original ARM64 libchrome.so. This retains the real
SyncService, rather than fabricating a stub or masking two null dereferences.

Test local bookmarks (open/add/edit), recent tabs, a restart and
brave://sync-internals. Existing sync membership and behavior must be checked
on-device; policy-driven sync shutdown can affect synced/account data. Back
up bookmarks and leave an existing sync chain before testing if necessary.
No native library changes, no explicit data deletion and no unrelated UI
changes in this hotfix. Runtime verification is pending.

## Current validation

The user confirmed the bookmark/recent-tabs crash is fixed. The supplied
sync-internals screenshot shows Transport State Disabled, no sign-in,
no attempted server connection and no successful sync session. This does
not independently prove the managed-policy preference took effect on an
already joined sync chain. Remaining tab/settings spacing and intermittent
help-action visibility remain open. No UI patch logic was changed when
combining the previously existing Obtainium patch into this bundle.

## Remaining Brave UI cleanup

The tab overview search patch now also suppresses the separate supplementary-strip gap producer (`Llwj.c(ZZ)`), preserving the second animation argument. Settings search views have zero minimum height and vertical margins; the original layout updates in `qbh.B/K` are wrapped so they cannot restore those search-specific margins. The close/help patch removes the menu items after superclass creation/preparation and when settings fragments inflate the Brave menu. Selected hide-preference patches also filter the adapter's visible snapshot, retaining original preference objects and composing the filters. Enable Hide disabled settings early to apply this to the four original patches.

Disable built-in translator now includes `brave_translate_feature`. New opt-in **Enable darken websites checkbox** hides `brave_night_mode_enabled_key` and overrides only the Java query for `DarkenWebsitesCheckboxInThemesSetting`. It does not write a persistent brave://flags override or force all web content dark; theme and per-site behavior remain stock. No Sync changes or native binary edits. Actual UI behavior and patch application still require device verification.

## Tab controls and remaining UI fixes

The revised Hide tab search patch also removes the 56dp resource read (0x7f0804af) in the tab-list binder Ldvj.d, independently of the earlier toolbar and spacer changes. Hide settings close and help buttons now includes the dynamically added PrivacySettings help item (0x7f0109bf), preserving its MenuItem object for setIcon but making it invisible at creation. Other help entry points, if any, remain unverified.

Three new opt-in patches: Disable tab transition animations overrides the ShowTabListAnimations consumer (Ley8.s); Keep browser panels visible on scroll enables AndroidToolbarScrollAblation at Lpz2.A while keeping the original explicit fullscreen path; Hide empty appearance category removes only the general_section heading when the final visible list has no following content before the next category. These are Morphe options, not new runtime settings toggles. Existing successful settings-search and Sync logic is unchanged. Actual ART verification, transition completion, fullscreen behavior and spacing still require device tests.

## Empty category patching hotfix

Morphe 2.7.0 reported a failed check at BraveTabControlsPatches.kt:102 in 1.0.10. The category patch previously assumed an exact single return-object v0 in q0f.D. It now wraps the one call to D(group) in q0f.I(), after verifying that its result is stored in the adapter. The wrapper calls the original recursive builder and filters its completed visible snapshot. It retains the original invoke registers and move-result, and leaves D untouched so the other visibility guards compose independently. The call and store sequence were checked against the original Brave 1.100.59 APK. Other patch code is unchanged; compilation and Android testing are pending.

## Consolidated patch groups

This version replaces the seventeen named Brave options with six: Brave debloat (enabled by default), External autofill only (enabled), Disable Brave Sync (enabled), Disable Brave telemetry (opt-in), Clean Brave settings (opt-in), and Improve Brave tab controls (opt-in). Implementation components stay separate and are shared as unnamed dependencies; the native extraction prerequisite runs once. The previous Hide disabled settings early option is scoped to the corresponding debloat, Sync and autofill patches instead of automatically enabling all three. No change to the working sync.managed mechanism. Debloat now includes the previously optional translator, privacy-report presentation and Android widget patches. Playlist remains a hidden row only.

Clean Brave settings also filters default_browser before display without changing Android's default browser role, disables the verified IPH_ education gates (not ordinary security/permission dialogs), and clears the eight fragment-transition resource assignments in SettingsActivity.U2. Improve Brave tab controls reuses the original 0x7f0904cd delete icon for the 0x7f010ef6 claw button; its action and accessibility label stay unchanged. These new hooks were checked against BraveMonoarm64.apk; Android runtime and combined-group compatibility still require validation. No global animation settings or native binary changes. Kveld Block Telemetry and Block Popups & Ratings remain recommended; not all arbitrary native tips or promo channels are covered by the IPH filter.

## Fourteen independently selectable Brave patches (current)

Replaces the six-group layout. Hide Brave Origins combines Origin and the five existing service gates plus Playlist row hiding. Sync, Translate, Privacy Report, Widgets, Telemetry (including Firebase), search, settings buttons, default-browser setting, IPH tips, Claw icon, darken checkbox, settings transition and persistent panels are independent. Search and settings buttons expose two boolean options each (default true). Shared defaults are mandatory dependencies of selected Brave patches: external autofill only, native extraction, empty appearance category; early preference visibility is still applied to each relevant key. No Android browser role or stored password data is deleted. Tab overview transition animations are left stock; their old component remains in source but is not selected by any public patch. Previously enabled Origins, Sync, Translate, Privacy Report and Widgets remain default enabled; other patches are opt-in. The old six-group selections need to be reconfigured.

Settings transition additionally reduces ViewDragHelper's OverScroller.startScroll duration to 1ms only for the settings SlidingPaneLayout with preferences_detail_pane (0x7f010c71). The stock fragment animations remain disabled. The original Brave 1.100.59 ARM64 DEX shows MultiColumnSettings calling Luwh.c/n, which call Luwh.s and then Lltl.k; k uses the audited six-register startScroll range. The log shows nested navigation in the same BraveSettingsActivity. This is a plausible remaining animation source, not a confirmed runtime fix. No global animation or scrolling changes. Device validation and compilation pending.

## 022 — Settings transition flicker

The user confirmed that the 1ms patch removed visible sliding animations, but a flicker remained. The transition component now requests a zero-duration OverScroller scroll and runs the existing SlidingPaneLayout.computeScroll synchronously at the single postInvalidateOnAnimation call in Luwh.s(F), after the original child visibility loop. Both hooks are restricted to the pane containing preferences_detail_pane (0x7f010c71). The stock redraw request, position callback and queued idle completion remain intact. The original Brave 1.100.59 DEX confirms the settle, setVisibility and invalidate order and the computeScroll-to-drag-helper path. No global animation or other public patch behavior is changed. The log does not prove the cause of the flicker; this change targets a plausible intermediate-frame source and requires compilation and device testing.

## 023 — Settings navigation stale detail

The zero-duration synchronous computeScroll hotfix did not eliminate the reported flash of the previously visited settings detail. Re-audited the uploaded stock BraveMonoarm64.apk (1.100.59): MultiColumnSettings.Q4(Lzv7;ZLjava/lang/String;)V has eight registers; Lt61.f() queues the replacement, Lzv7.P3() tests state 7, Lix7.F() executes C(false) then I(), and Luwh.n() opens the pane. v0 holds the child manager, v6 the predicate. Lix7.B(Z) rejects reentrant execution, absent host, wrong thread, and saved state. Replace only the Q4 predicate with an audited guard for those conditions, destroyed host and an active predictive-back transaction; leave original commit/flush/back stack/open sequence in place. Restore stock asynchronous computeScroll scheduling, retain zero-duration pane motion and cleared fragment animation IDs. Debug messages tagged TVG_Settings distinguish safe flush from queued path. This is a targeted hypothesis, not a confirmed visual fix; the combined patch must be built and tested on Android. No other visible patch changes.

## 024 — App menu cleanup

Hide settings button now has a third independent boolean option, Hide customize menu (default true when selected). It redirects the existing exemption for menu ID 0x7f010288 in jp2.f() to the stock iterator removal branch, preserving the Appearance preference, customization fragment and saved menu order. This option executes even when the close/help options are both off. Replace Claw button now also substitutes drawable 0x7f09069b with 0x7f0904cd in the same method for Shred site data (0x7f01029b, title 0x7f1406c5); the existing action, title and feature gating are unchanged. Both sites were checked in the stock Brave 1.100.59 ARM64 DEX. No new visible patches, and the 023 settings-transition implementation is unchanged pending device feedback. Compilation, patch application and runtime behavior require verification.

## 025 — Header navigation stale detail (video evidence)

The 8.787s recording shows the previous tab-groups settings detail under the main Settings title at 2.282s, the new Media title with an empty body at 2.351s, and correct Media content at 2.423s; the pattern repeats at 4.227–4.345s. Stock Brave 1.100.59 ARM64 DEX independently confirms the header preference handler Lu0f.t0(Lj0f;Landroidx/preference/Preference;)Z uses 10 registers, and invokes Luwh.n() on v7 immediately BEFORE Lt61.f() on v0 in the header branch; its second commit is a separate detail-navigation branch. The previous Q4-only hook did not cover this path. This patch restores stock Q4 and wraps only the first open/commit pair. For the settings pane containing 0x7f010c71, commit first, execute pending transactions when the original manager safety checks allow (live host, current looper, not saved, no executing/predictive-back transaction), and then open. The guard logs the actual successful flush or deferred case as TVG_Settings; other preference headers retain the original order. Existing 0ms scroller and fragment animation changes retained. No menu, other public patch, or back-stack operations changed. This targets the verified early open sequence; the remaining empty frame from content layout may require separate work. Compilation and device validation pending.

## 026 — Speed Dial and remaining settings flash

The new recording confirms the previous detail is gone. Blank content appears at approximately 0.479–0.523, 1.823–1.888, 3.069–3.114 and 4.486–4.544 seconds. Stock Lu0f.t0 also sets transaction transit 0x1003 (AndroidX fragment fade) in two branches; Lfq5.b resolves that fallback when no explicit animation is set. Clear the local transit value, retain the successful header commit-first fix and zero-duration scrolling. After a successful flush with an attached pane and created detail child, request layout with a one-shot instance tag; consume it at the end of stock Luwh.onLayout, then open and settle the pane. Other paths retain the previous fallback. This is a targeted attempt to eliminate the remaining empty frame, not a runtime-verified fix.

New opt-in Improve Speed Dial removes the horizontal margins inherited by the NTP top-sites stub (0x7f010a80, res/9k0.xml, res/K-D.xml) from the inflated scroll view in BraveNewTabPageLayout.onFinishInflate. Keep original wrapping grid, tile pitch, vertical margins, order and hit targets. Scale only the Add tile ImageView z to 60% in the verified Lifk.a factory (drawable 0x7f090888); site favicons and label unchanged. No PNG edits, no Kveld changes. Total 15 Brave patches and one Obtainium patch. Static DEX audit only; build and device validation pending.

## 027 — Speed Dial verifier and settings idle callback

Device reported VerifyError at 0x4A because onFinishInflate overwrites p0/v4 with a String at the final log call. Stock DEX confirms ViewStub.inflate result v1, checked cast and IPUT_OBJECT x (v1,v4) before that overwrite. Inject a static helper immediately after that store; use v1 only and private helper locals, preserve all original registers. Add tile hook retained: stock Lifk.a returns v5 and public z ImageView field. No PNG changes. The settings logs confirm layout wait (30–62 ms) but flicker remains. Stock Lltl.h posts Lhtl.run even when 0ms scroller reaches its final position; Lhtl.run invokes r(0), which removes pending callbacks and dispatches idle state through Lkwh.j. Wrap only that post to dispatch inline for settings pane 0x7f010c71. In Luwh.s, after original children visibility loop, computeScroll before the stock postInvalidateOnAnimation, so both opening and closing complete the position and idle callback in the same call. Keep successful commit-first, fallback fade and layout guard; remove redundant computeScroll from layout helper. This is a new targeted attempt, not verified on Android. No changes to other features or patch count.

## 028 — Tile margins and settings settle rollback

The supplied screenshot confirms the Add icon is scaled but the leading grid offset remains. Stock Lmc2.c() (7 registers) publishes q5c.b outer tile margins from g/h/q (16/12/20dp), and q5c.c inter-tile gaps from r/l. Lg5c.d() applies the first property to the first child start and last child end; the second applies intermediate margins. Clear only the three g/h/q reads, retaining r/l and the original grid logic. Make the existing outer-margin helper idempotent and call it both after inflation and at entry to NTP onMeasure using verified receiver v6 and scratch v0. Preserve vertical margins, width and hit targets. No change to Add icon. New TVG_SpeedDial message logs when outer margins actually need clearing. The 3.389s recording shows correct Media detail at 2.726s, a blank body at 2.763s and content returning at 2.793s, i.e. a flash after the first correct draw. Remove experimental 026 onLayout reveal and 027 synchronous idle/computeScroll hooks; retain proven 025 commit-first sequence and local fade removal, and use the previously working 1ms settle duration with the original asynchronous callbacks. This is a conservative rollback of unverified reentrant hooks, not a confirmed flicker fix. No changes to other features or count; compile and device test pending.


## 029 — Preserve Speed Dial margins across tab switches

The stock NTP RecyclerView adapter `Lah2.t(Lwtf;I)V` rebinds the top-sites view stored in `Lah2.z` using fresh LinearLayout.LayoutParams and `setMargins(16dp, 16dp, 16dp, 0)`. Change only its left/right arguments to the existing zero register, leaving the vertical spacing intact. Remove the corrective NTP onMeasure hook so it cannot schedule redundant layout passes; keep the initial inflation helper, tile margin model and 60% Add icon. Settings transitions and all other patches are unchanged. Static DEX verification only; build and device validation pending.

## 030 — Complete programmatic settings pane before draw
Retain the proven commit-first header sequence and 1ms scoped settle fallback. In stock Brave 1.100.59 ARM64, Luwh.n()/c() call s(F), which starts the drag-helper settle and restores child visibility; they then write the requested D state. At that final state assignment only, finish the active settings settle with OverScroller.abortAnimation(), stock Lltl.h() (applies final offsets and dispatches the position callback) and Lltl.r(0) (removes the posted idle callback and dispatches the stock idle state). Skip first layout, non-slideable panes, active layout, non-settings panes and non-settling states; do not terminate a new settle launched by a callback. No global interception of idle callbacks, no computeScroll or forced layout in onLayout, no visibility/alpha masking and no changes to Speed Dial. Static DEX inspection confirms fields, calls and register layout. Compilation and actual flicker removal remain to be tested.

## 031 — Retain stable settings transition and audit native bloat
Device testing confirmed Speed Dial 029 is stable across tab switches. The 030 synchronous settle hook ran on both open and back, but did not remove the remaining flash. Restore only the settings transition source and description from 029; retain all Speed Dial changes.

Stock BraveMonoarm64.apk (1.100.59 ARM64) contains nine native libraries. No standalone translation library is present. The 226,036,296-byte libchrome.so is the monolithic core, not a removable translation library. ELF DT_NEEDED inspection shows no optional companion library is a direct dependency of libchrome.so; dynamic loading still needs runtime validation. libarcore_sdk_jni.so depends on libarcore_sdk_c.so, and libchrome.so contains the libarcore_sdk_c.so name. The five XR/AR libraries total 20,065,016 bytes (19.14 MiB); libwg-go.so adds 3,366,160 bytes (3.21 MiB). The supplied Kveld bundle already provides Remove Unused AI & VPN, with an opt-in WireGuard option: it replaces the selected native files with zero-byte stubs, rather than deleting the ZIP entries. Use this existing patch separately with Hide Brave Origins; test without VPN removal first. Do not duplicate its native changes in this companion bundle. Core libchrome.so, Chromium linker, Crashpad trampoline, ICU data and shared PAK files are retained. The original APK contains 324 locale PAK entries totaling 30,105,547 bytes; locale slimming is not implemented because native fallback and Android locale selection require separate validation. No binary slimming or runtime test is claimed in this commit.

## 032 — Full-width settings

New opt-in Full-width settings. Stock Brave 1.100.59 ARM64 DEX: ryg.g assigns main settings row margins via setMargins and setLayoutParams; am4.g/h call dm4.b to assign detail row margins. Replace only the main pair and two detail calls, restricted to preference RecyclerView ID 0x7f010d41 on the detail path. Preserve top/bottom margins, minimum height rules, child geometry and the toolbar; apply 0 outer horizontal margins and 16dp root content padding (stock dimension 0x7f080c29). Avoid repeat layout requests when geometry is already correct. No global dimension, native library, Speed Dial or transition edits. Sixteen Brave patches and one Obtainium patch. Static DEX audit only; build and on-device layout validation pending.

## 033 — Full-width settings verifier hotfix

Android rejected am4.g at 0x20 because its RecyclerView parameter v3 is overwritten with integer -1 and later ArrayList.size() before the original dm4.b(View, xl4) call. Re-audited both original DEX call sites: g at 0x20 uses v2/v0; h at 0x6f uses v4/v5. Replace each invoke with a static helper of the exact same two-argument descriptor and registers. Scope the helper by walking the row's ViewParent chain to the nearest RecyclerView and checking preference-list ID 0x7f010d41. For unattached rows or unrelated parents call the original dm4.b unchanged. Existing main-row geometry, 16dp padding, vertical margins, transition, Speed Dial and native code are unchanged. Static verification only; ART/device validation pending.

## 034 — Conservative patch cleanup

Removed injected TVG_Settings / TVG_SpeedDial debug logging and redundant patch-time success prints. Boolean preference write and visibility guards now skip key comparisons when the supplied value is already false. Sync profile initialization uses a single helper, retaining the previous execution order, managed-pref and off-the-record checks. Descriptor validation remains mandatory; string scans run only for fingerprints that require strings. Removed the unused COMMAND constant. No animation behavior, row geometry, Speed Dial behavior, native libraries, compatibility targets or selectable patch defaults changed. Original app/system logging is not suppressed. Device regression testing remains required.

## 035 — Kveld integration

The unified MPP is built from a pinned Kveld 2.12.1 source snapshot, local patches and the upstream extension. See the root README and lock file for source provenance, build instructions and intentional compatibility changes. The upstream GPL license and notices accompany the release source archive.
