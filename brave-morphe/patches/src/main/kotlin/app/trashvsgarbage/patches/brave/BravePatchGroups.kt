package app.trashvsgarbage.patches.brave

import app.morphe.patcher.patch.patch

/** Public Morphe options. Implementation components have no display name
 * and run once through dependencies. Keep Sync and external autofill
 * independently selectable; UI cleanup never silently enables either. */
@Suppress("unused")
val braveDebloat = patch(
    name = "Brave debloat",
    description = "Disables Origin UI, Rewards, News, Wallet, VPN, Leo, built-in translator, privacy-report presentation and Android widgets; hides leftover service rows.",
    default = true
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction, hideBraveOrigin, disableBraveServices,
        disableTranslator, disablePrivacyReport, disableHomeScreenWidget)
    execute {
        hidePreferenceKeys(listOf("brave_origin", "brave_news_v2", "brave_wallet",
            "brave_vpn", "brave_leo", "brave_playlist"))
        println("[Brave debloat] Related service components applied")
    }
}

@Suppress("unused")
val braveTelemetry = patch(
    name = "Disable Brave telemetry",
    description = "Disables P3A, daily ping, Web Discovery, crash uploads and Firebase CCT logging. Keep Kveld Block Telemetry for native endpoints.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction, disableBraveTelemetry, blockFirebaseTelemetry)
}

@Suppress("unused")
val cleanBraveSettings = patch(
    name = "Clean Brave settings",
    description = "Removes settings search, X/help buttons, empty appearance category, default-browser row and education tips; disables settings fragment transitions and enables the darken-websites theme checkbox.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction, hideSettingsSearch, hideSettingsActions,
        hideEmptyAppearanceCategory, enableDarkenWebsitesCheckbox,
        disableSettingsTransitions, hideEducationTips)
    execute {
        hidePreferenceKeys(listOf("default_browser"))
        println("[Clean Brave settings] Default-browser row hidden; Android role unchanged")
    }
}

@Suppress("unused")
val improveBraveTabControls = patch(
    name = "Improve Brave tab controls",
    description = "Hides tab search and its reserved space, disables tab-list transitions, keeps browser panels visible while scrolling, and replaces the claw icon with a trash can.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction, hideTabSearch, disableTabTransitionAnimations,
        keepBrowserControlsVisible, useTrashTabIcon)
}
