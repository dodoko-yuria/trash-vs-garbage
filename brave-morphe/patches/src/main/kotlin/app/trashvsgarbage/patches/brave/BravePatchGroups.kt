package app.trashvsgarbage.patches.brave

import app.morphe.patcher.patch.patch

/** Shared defaults for this Brave-specific patch set. No display name:
 * preserve external autofill, native extraction and automatic empty-category
 * cleanup for any selected Brave feature. Per-key early hiding stays with
 * the relevant feature. Obtainium has no dependency on this patch. */
internal val braveDefaults = patch {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction, externalAutofillOnly, hideEmptyAppearanceCategory)
}

@Suppress("unused")
val braveDebloat = patch(
    name = "Hide Brave Origins",
    description = "Hides Origin, disables Rewards, Wallet, VPN, News and Leo, and hides Playlist. Playlist service is not disabled.",
    default = true
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults, hideBraveOrigin, disableBraveServices)
    execute {
        hidePreferenceKeys(listOf("brave_origin", "brave_news_v2", "brave_wallet",
            "brave_vpn", "brave_leo", "brave_playlist"))
    }
}

@Suppress("unused")
val braveTranslate = patch(
    name = "Disable Brave Translate",
    description = "Disables the built-in translator and hides its settings; keeps language selection.",
    default = true
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults, disableTranslator)
}

@Suppress("unused")
val bravePrivacyReport = patch(
    name = "Hide Privacy Report",
    description = "Hides the privacy report and new-tab statistics presentation; keeps Shields.",
    default = true
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults, disablePrivacyReport)
}

@Suppress("unused")
val braveHomeWidgets = patch(
    name = "Disable Home Screen Widgets",
    description = "Disables Android home-screen widget providers and their settings entry.",
    default = true
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults, disableHomeScreenWidget)
}

@Suppress("unused")
val braveTelemetry = patch(
    name = "Disable Telemetry",
    description = "Disables P3A, PING, WDP, crash uploads and Firebase CCT. Use Kveld Block Telemetry for native endpoints.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults, disableBraveTelemetry, blockFirebaseTelemetry)
}

@Suppress("unused")
val hideDefaultBrowser = patch(
    name = "Hide default browser setting",
    description = "Hides the default-browser preference without changing the Android browser role.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults)
    execute {
        hidePreferenceKeys(listOf("default_browser"))
    }
}

@Suppress("unused")
val hideInProductTips = patch(
    name = "Hide in-product tips",
    description = "Disables audited Chromium IPH educational prompts; preserves security and permission warnings.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults, hideEducationTips)
}

@Suppress("unused")
val replaceClawButton = patch(
    name = "Replace Claw button",
    description = "Replaces the claws icon in the tab overview and Shred site data menu with the stock trash drawable; retains both actions.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults, useTrashTabIcon)
}

@Suppress("unused")
val darkenWebsites = patch(
    name = "Enable Darken Website checkbox",
    description = "Enables the theme checkbox for darkening sites and hides the old Night mode switch.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults, enableDarkenWebsitesCheckbox)
}

@Suppress("unused")
val settingsTransition = patch(
    name = "Disable settings transition",
    description = "Disables settings fragment and fade animations, commits headers before reveal, and finishes programmatic settings pane movement before draw.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults, disableSettingsTransitions)
}

@Suppress("unused")
val persistentPanels = patch(
    name = "Keep Browser Panels Visible",
    description = "Keeps browser controls visible on scroll while preserving stock fullscreen constraints.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults, keepBrowserControlsVisible)
}

