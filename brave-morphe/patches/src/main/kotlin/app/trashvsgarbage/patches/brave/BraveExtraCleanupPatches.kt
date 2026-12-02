package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.patch
import org.w3c.dom.Element

@Suppress("unused")
val hideDisabledSettingsEarly = patch(
    name = "Hide disabled settings early",
    description = "Prevents the initial settings flash and hides remaining Sync and disabled service rows, including synced tab groups. Requires the four original patches.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction, hideBraveOrigin, disableBraveServices, externalAutofillOnly, disableBraveSync)
    execute {
        preventPrefEnable(listOf("auto_open_synced_tab_groups"))
        installProfileDefaults("tvgDisableSyncedGroups", listOf("auto_open_synced_tab_groups" to false))
        hidePreferenceKeys(listOf(
            "brave_origin", "brave_sync_layout", "brave_news_v2", "brave_wallet",
            "brave_vpn", "brave_leo", "brave_playlist", "show_synced_tab_groups_switch",
            "auto_open_synced_tab_groups_switch", "autofill_and_passwords_gpm",
            "autofill_and_passwords_payments", "autofill_and_passwords_addresses"
        ))
        println("[Hide disabled settings early] Hidden keys filtered before adapter insertion")
    }
}

@Suppress("unused")
val disableTranslator = patch(
    name = "Disable built-in translator",
    description = "Persists translate.enabled=false, prevents re-enabling, disables the audited translation availability gate and hides translation settings. Retains language selection.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val availability = method("Lizk;", "d", "Z",
            listOf("Lorg/chromium/chrome/browser/tab/Tab;"), "translate.enabled")
        preventPrefEnable(listOf("translate.enabled"))
        installProfileDefaults("tvgDisableTranslate", listOf("translate.enabled" to false))
        availability.forceBoolean(false)
        hidePreferenceKeys(listOf(
            "translate_switch", "translation_settings_section",
            "translation_advanced_settings_section", "translate_settings_target_language",
            "translate_settings_always_languages", "translate_settings_never_languages"
        ))
        println("[Disable built-in translator] Preference, Java gate and translation settings disabled")
    }
}

@Suppress("unused")
val disablePrivacyReport = patch(
    name = "Hide privacy report",
    description = "Disables Brave privacy-report presentation and hides its new-tab statistics widget. Does not disable Shields or change blocking rules.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val getter = method("Lu9d;", "c", "Z", emptyList(), "brave_stats")
        val setter = method("Lu9d;", "d", "V", listOf("Z"), "brave_stats")
        check(checkNotNull(setter.implementation).registerCount == 3 &&
            (setter.accessFlags and 8) == 0)
        val init = method("Lkd2;", "run", "V", emptyList(), "show_brave_stats")
        val listener = method("Lqd2;", "onSharedPreferenceChanged", "V",
            listOf("Landroid/content/SharedPreferences;", "Ljava/lang/String;"), "show_brave_stats")
        // These wrappers only force show_brave_stats off, preserving show_top_sites.
        forceSharedPreferenceReadFalse(init, "show_brave_stats", 2)
        forceSharedPreferenceReadFalse(listener, "show_brave_stats", 3)
        getter.forceBoolean(false)
        setter.addInstructions(0, "const/4 p1, 0x0")
        hidePreferenceKeys(listOf("brave_stats", "show_brave_stats",
            "brave_stats_notification", "clear_brave_stats"))
        println("[Hide privacy report] Presentation and NTP statistics guarded; Shields untouched")
    }
}

@Suppress("unused")
val disableHomeScreenWidget = patch(
    name = "Disable home screen widget",
    description = "Hides the Home screen widget setting and disables the three audited Android app-widget providers. Keeps normal browser search and bookmarks.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val providers = setOf(
            "org.chromium.chrome.browser.widget.quickactionsearchandbookmark.QuickActionSearchAndBookmarkWidgetProvider",
            "com.google.android.apps.chrome.appwidget.bookmarks.BookmarkThumbnailWidgetProvider",
            "org.chromium.chrome.browser.searchwidget.SearchWidgetProvider"
        )
        val ns = "http://schemas.android.com/apk/res/android"
        document("AndroidManifest.xml").use { doc ->
            val receivers = doc.getElementsByTagName("receiver")
            val matches = (0 until receivers.length).mapNotNull { receivers.item(it) as? Element }
                .filter { it.getAttributeNS(ns, "name") in providers }
            check(matches.size == providers.size &&
                matches.map { it.getAttributeNS(ns, "name") }.toSet() == providers) {
                "Widget provider manifest fingerprint changed"
            }
            matches.forEach { it.setAttributeNS(ns, "android:enabled", "false") }
        }
        hidePreferenceKeys(listOf("home_screen_widget"))
        println("[Disable home screen widget] Three Android widget receivers disabled")
    }
}
