package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.stringOption
import app.morphe.patcher.patch.patch

/** UI-only exact-key filters. Retain the actual Preference objects,
 * listeners and stored values. Existing dedicated patches still win. */
@Suppress("unused")
val titaniumCustomizeSettings = patch(
    name = "Titanium: Customize settings",
    description = "Hide individual settings rows and controls on main, privacy, tabs, inactive tabs, appearance, Google services, language and autofill screens. Hiding never changes a saved value. Shared keys affect every matching screen. For the default-browser entry use Hide default browser setting; for the Tabs and tab groups parent entry use Hide tab groups and pane switcher.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility)
    val searchEngine by booleanOption(key = "searchEngine", default = false,
        title = "Hide Search engine", description = "Hide the Search engine entry in the main settings. The selected engine and search behavior stay unchanged.", required = true)
    val addressBar by booleanOption(key = "addressBar", default = false,
        title = "Hide Address bar", description = "Hide the Address bar entry wherever this key is used, including Appearance. Does not change toolbar placement.", required = true)
    val passwords by booleanOption(key = "passwords", default = false,
        title = "Hide Autofill and passwords", description = "Hide the Autofill and passwords entry without disabling password saving or Android Autofill. The separate password-manager patch changes behavior.", required = true)
    val privacy by booleanOption(key = "privacy", default = false,
        title = "Hide Privacy and security", description = "Hide the main Privacy and security entry. Existing privacy controls and protection remain active.", required = true)
    val safety by booleanOption(key = "safety", default = false,
        title = "Hide Safety check", description = "Hide the Safety check entry, not the browser security checks themselves.", required = true)
    val startup by booleanOption(key = "startup", default = false,
        title = "Hide On startup", description = "Hide On startup. Existing startup behavior is unchanged.", required = true)
    val homepage by booleanOption(key = "homepage", default = false,
        title = "Hide Homepage", description = "Hide the Homepage entry from main settings and Appearance. The configured homepage stays unchanged.", required = true)
    val notifications by booleanOption(key = "notifications", default = false,
        title = "Hide Notifications", description = "Hide entries using the notifications key, including the main settings and site-permission list. Does not revoke permissions or silence notifications.", required = true)
    val appearance by booleanOption(key = "appearance", default = false,
        title = "Hide Appearance", description = "Hide the Appearance entry; the active theme and other visual preferences remain.", required = true)
    val accessibility by booleanOption(key = "accessibility", default = false,
        title = "Hide Accessibility", description = "Hide the Accessibility entry. Accessibility services and previously configured options remain active.", required = true)
    val siteSettings by booleanOption(key = "siteSettings", default = false,
        title = "Hide Site settings", description = "Hide the Site settings entry. Existing per-site permission decisions remain unchanged.", required = true)
    val languages by booleanOption(key = "languages", default = false,
        title = "Hide Languages", description = "Hide the Languages entry. Does not change the application locale or translation settings.", required = true)
    val downloads by booleanOption(key = "downloads", default = false,
        title = "Hide Downloads", description = "Hide the Downloads settings entry; download location and download behavior are retained.", required = true)
    val developer by booleanOption(key = "developer", default = false,
        title = "Hide Developer options", description = "Hide Developer options from main settings. Existing developer configuration is not reset.", required = true)
    val about by booleanOption(key = "about", default = false,
        title = "Hide About Titanium", description = "Hide About Titanium. Does not change the installed version or update checks.", required = true)
    val signIn by booleanOption(key = "signIn", default = false,
        title = "Hide Sign in", description = "Hide the main sign-in entry. Does not sign out an existing account.", required = true)
    val googleServices by booleanOption(key = "googleServices", default = false,
        title = "Hide Google services", description = "Hide the Google services entry. Does not disable Google services or their saved settings.", required = true)
    val gemini by booleanOption(key = "gemini", default = false,
        title = "Hide Gemini", description = "Hide Gemini in Titanium from main settings. Does not disable the feature.", required = true)
    val promo by booleanOption(key = "promo", default = false,
        title = "Hide Settings promo card", description = "Hide the promotional card in main settings; does not affect onboarding elsewhere.", required = true)
    val closeTabs by booleanOption(key = "closeTabs", default = false,
        title = "Hide Close tabs on exit", description = "Hide the Close tabs on exit switch on the additional privacy page. Does not change the existing session persistence setting.", required = true)
    val referrer by booleanOption(key = "referrer", default = false,
        title = "Hide Cross-origin referrer policy", description = "Hide the cross-origin Referrer policy entry and its corresponding selector. The configured referrer policy remains in effect.", required = true)
    val externalIncognito by booleanOption(key = "externalIncognito", default = false,
        title = "Hide Open external links in Incognito", description = "Hide the Open external links in Incognito switch. External-link routing remains as configured.", required = true)
    val webRtc by booleanOption(key = "webRtc", default = false,
        title = "Hide WebRTC policy", description = "Hide the WebRTC IP handling policy entry and its corresponding selector. Does not change WebRTC network behavior.", required = true)
    val suggestions by booleanOption(key = "suggestions", default = false,
        title = "Hide Search suggestions", description = "Hide Improve search suggestions in privacy and Google services settings. Does not stop sending queries if the option was enabled.", required = true)
    val incognitoLock by booleanOption(key = "incognitoLock", default = false,
        title = "Hide Incognito lock", description = "Hide the Lock Incognito tabs setting. Existing lock and authentication requirements remain active.", required = true)
    val clearData by booleanOption(key = "clearData", default = false,
        title = "Hide Clear browsing data", description = "Hide the Delete browsing data entry in privacy settings. Does not clear stored data; the browser menu shortcut is controlled separately.", required = true)
    val thirdPartyCookies by booleanOption(key = "thirdPartyCookies", default = false,
        title = "Hide Third-party cookies", description = "Hide the third-party-cookie settings entry in privacy and site settings. Does not change cookie permissions.", required = true)
    val doNotTrack by booleanOption(key = "doNotTrack", default = false,
        title = "Hide Do Not Track", description = "Hide Do Not Track and its switch/description. Does not change the stored request preference.", required = true)
    val universalOptOut by booleanOption(key = "universalOptOut", default = false,
        title = "Hide Universal opt-out", description = "Hide the universal opt-out entry and its switch/description. Does not change the stored opt-out preference.", required = true)
    val preload by booleanOption(key = "preload", default = false,
        title = "Hide Preload pages", description = "Hide the Preload pages entry and selector. Does not stop preloading if enabled.", required = true)
    val payment by booleanOption(key = "payment", default = false,
        title = "Hide Allow payment methods", description = "Hide Access payment methods. The existing permission for sites to check saved payment methods remains unchanged.", required = true)
    val safeBrowsing by booleanOption(key = "safeBrowsing", default = false,
        title = "Hide Safe Browsing", description = "Hide Safe Browsing settings and the matching Safety check module. Does not disable malicious-site protection.", required = true)
    val secureDns by booleanOption(key = "secureDns", default = false,
        title = "Hide Secure DNS", description = "Hide Use secure DNS and its provider controls. The configured DNS mode and provider remain active.", required = true)
    val httpsFirst by booleanOption(key = "httpsFirst", default = false,
        title = "Hide Always use secure connections", description = "Hide the secure-connections entry and its switch or mode selector. Does not disable HTTPS-first protection.", required = true)
    val privacyGuide by booleanOption(key = "privacyGuide", default = false,
        title = "Hide Privacy guide", description = "Hide the Privacy Guide shortcut. Existing privacy settings are not changed.", required = true)
    val passwordLeak by booleanOption(key = "passwordLeak", default = false,
        title = "Hide Password leak detection", description = "Hide the password-leak warning switch. Does not disable the underlying check.", required = true)
    val javascriptOptimizer by booleanOption(key = "javascriptOptimizer", default = false,
        title = "Hide JavaScript optimizer", description = "Hide JavaScript optimization and security entries in privacy and site settings. Does not change JIT compilation policy.", required = true)
    val syncLink by booleanOption(key = "syncLink", default = false,
        title = "Hide Sync and services link", description = "Hide the explanatory Sync and Google services link on the privacy screen. Does not disable sync or sign-in.", required = true)
    val translate by booleanOption(key = "translate", default = false,
        title = "Hide Translation", description = "Hide translation settings and all language-specific translation controls without changing the saved translation preferences. Disable Translate is the separate functional patch.", required = true)
    val appLanguage by booleanOption(key = "appLanguage", default = false,
        title = "Hide App language", description = "Hide the application-language selector. The current app locale remains unchanged.", required = true)
    val contentLanguages by booleanOption(key = "contentLanguages", default = false,
        title = "Hide Content languages", description = "Hide preferred-content-language controls and their explanatory text. Existing language preferences are preserved.", required = true)
    val autofillAddresses by booleanOption(key = "autofillAddresses", default = false,
        title = "Hide Autofill addresses", description = "Hide Contact info in Autofill and passwords. Stored addresses and autofill behavior remain intact.", required = true)
    val autofillPayments by booleanOption(key = "autofillPayments", default = false,
        title = "Hide Autofill payments", description = "Hide Payments in Autofill and passwords. Stored payment data is retained.", required = true)
    val autofillGpm by booleanOption(key = "autofillGpm", default = false,
        title = "Hide Google Password Manager", description = "Hide the built-in password-manager entry without disabling saving. The functional password-manager patch is independent.", required = true)
    val autofillProvider by booleanOption(key = "autofillProvider", default = false,
        title = "Hide Autofill provider selection", description = "Hide Autofill settings, including the provider-selection entry. Does not switch or disable the active provider.", required = true)
    val archiveEntry by booleanOption(key = "archiveEntry", default = false,
        title = "Hide Tabs: inactive tabs", description = "Hide the Move to inactive section entry in Tabs and tab groups. Archiving remains configured as before.", required = true)
    val syncedGroups by booleanOption(key = "syncedGroups", default = false,
        title = "Hide Tabs: open synced groups", description = "Hide the switch that automatically opens groups from other devices. Does not change sync or group-opening behavior.", required = true)
    val shareTabsWithOs by booleanOption(key = "shareTabsWithOs", default = false,
        title = "Hide Tabs: share titles and URLs with Android", description = "Hide the OS-sharing switch and its Learn more link. Does not change the existing data-sharing preference.", required = true)
    val otherAppSuggestions by booleanOption(key = "otherAppSuggestions", default = false,
        title = "Hide Tabs: suggestions in other apps", description = "Hide the switch for Titanium suggestions in other apps. Does not change the current on-device data-sharing setting.", required = true)
    val customTabs by booleanOption(key = "customTabs", default = false,
        title = "Hide Tabs: always open custom tabs in Titanium", description = "Hide the custom-tab routing switch. The existing routing behavior is retained.", required = true)
    val archiveTime by booleanOption(key = "archiveTime", default = false,
        title = "Hide Inactive tabs: archive interval", description = "Hide the selector for when tabs become inactive. The existing interval stays unchanged.", required = true)
    val archiveDuplicates by booleanOption(key = "archiveDuplicates", default = false,
        title = "Hide Inactive tabs: archive duplicate tabs", description = "Hide the duplicate-tab archiving switch. Does not change the configured behavior.", required = true)
    val archiveAutoDelete by booleanOption(key = "archiveAutoDelete", default = false,
        title = "Hide Inactive tabs: automatically close inactive items", description = "Hide the auto-close switch. Does not delete any tabs or change the stored setting.", required = true)
    val archiveDescription by booleanOption(key = "archiveDescription", default = false,
        title = "Hide Inactive tabs: explanatory text", description = "Hide only the introduction describing how inactive-tab archiving works.", required = true)
    val tabPosition by booleanOption(key = "tabPosition", default = false,
        title = "Hide Appearance: tab position", description = "Hide the tab-position entry, its description and card selector. Does not move the tab bar.", required = true)
    val tabHover by booleanOption(key = "tabHover", default = false,
        title = "Hide Appearance: expand tabs on hover", description = "Hide automatic expansion of the side tab bar when a pointer hovers. Does not change the saved setting.", required = true)
    val theme by booleanOption(key = "theme", default = false,
        title = "Hide Appearance: theme", description = "Hide the Theme entry and theme selector. The active theme is not reset.", required = true)
    val toolbarShortcut by booleanOption(key = "toolbarShortcut", default = false,
        title = "Hide Appearance: toolbar shortcut", description = "Hide the shortcut entry, switch and selector. Does not remove the selected toolbar shortcut itself.", required = true)
    val bottomToolbar by booleanOption(key = "bottomToolbar", default = false,
        title = "Hide Appearance: bottom toolbar", description = "Hide the switch that displays navigation and tools at the bottom. Does not change the current toolbar layout.", required = true)
    val bookmarkBar by booleanOption(key = "bookmarkBar", default = false,
        title = "Hide Appearance: bookmarks bar", description = "Hide bookmark-bar entries and switch. Does not change the current bookmarks bar state.", required = true)
    val addressBarPosition by booleanOption(key = "addressBarPosition", default = false,
        title = "Hide Address bar: position controls", description = "Hide the position selector and its illustration/description in Address bar settings. Does not move the address bar.", required = true)
    val allowSignIn by booleanOption(key = "allowSignIn", default = false,
        title = "Hide Google services: allow sign-in", description = "Hide the switch allowing Titanium sign-in prompts. Does not sign out or block sign-in.", required = true)
    val usageReports by booleanOption(key = "usageReports", default = false,
        title = "Hide Google services: usage and crash reports", description = "Hide the usage-statistics and crash-report setting. Does not disable telemetry; use the dedicated functional patch for that.", required = true)
    val urlData by booleanOption(key = "urlData", default = false,
        title = "Hide Google services: searches and browsing", description = "Hide the URL-keyed anonymized data switch. Does not change its saved value.", required = true)
    val priceTracking by booleanOption(key = "priceTracking", default = false,
        title = "Hide Google services: track prices", description = "Hide the price-tracking switch and notification settings entry. Does not cancel current tracking.", required = true)
    val touchSearch by booleanOption(key = "touchSearch", default = false,
        title = "Hide Google services: Touch to Search", description = "Hide the contextual-search entry and associated controls. Does not change the active feature.", required = true)
    val digitalWellbeing by booleanOption(key = "digitalWellbeing", default = false,
        title = "Hide Google services: Digital Wellbeing", description = "Hide the shortcut to remove Titanium activity from Digital Wellbeing. Does not erase existing activity.", required = true)
    val extraKeys by stringOption(key = "extraKeys", default = "",
        title = "Additional preference keys",
        description = "Advanced: comma-separated exact AndroidX preference keys. Applies to every screen using those keys.",
        required = false, validator = { value -> value == null ||
            (value.length <= 2048 && value.split(',').all {
                it.trim().isEmpty() || it.trim().matches(Regex("[A-Za-z0-9_.-]{1,80}"))
            }) })
    execute {
        val keys = buildSet {
            if (searchEngine == true) addAll(listOf("search_engine"))
            if (addressBar == true) addAll(listOf("address_bar"))
            if (passwords == true) addAll(listOf("autofill_and_passwords"))
            if (privacy == true) addAll(listOf("privacy"))
            if (safety == true) addAll(listOf("safety_hub"))
            if (startup == true) addAll(listOf("on_startup"))
            if (homepage == true) addAll(listOf("homepage"))
            if (notifications == true) addAll(listOf("notifications"))
            if (appearance == true) addAll(listOf("appearance"))
            if (accessibility == true) addAll(listOf("accessibility"))
            if (siteSettings == true) addAll(listOf("content_settings"))
            if (languages == true) addAll(listOf("languages"))
            if (downloads == true) addAll(listOf("downloads"))
            if (developer == true) addAll(listOf("developer"))
            if (about == true) addAll(listOf("about_chrome"))
            if (signIn == true) addAll(listOf("sign_in"))
            if (googleServices == true) addAll(listOf("google_services"))
            if (gemini == true) addAll(listOf("glic"))
            if (promo == true) addAll(listOf("settings_promo_card"))
            if (closeTabs == true) addAll(listOf("close_tabs_on_exit"))
            if (referrer == true) addAll(listOf("cross_origin_referrer_policy"))
            if (externalIncognito == true) addAll(listOf("open_links_in_incognito"))
            if (webRtc == true) addAll(listOf("webrtc_policy"))
            if (suggestions == true) addAll(listOf("search_suggestions"))
            if (incognitoLock == true) addAll(listOf("incognito_lock"))
            if (clearData == true) addAll(listOf("clear_browsing_data"))
            if (thirdPartyCookies == true) addAll(listOf("third_party_cookies"))
            if (doNotTrack == true) addAll(listOf("do_not_track", "do_not_track_switch", "do_not_track_description"))
            if (universalOptOut == true) addAll(listOf("universal_opt_out", "universal_opt_out_switch", "universal_opt_out_info_text"))
            if (preload == true) addAll(listOf("preload_pages", "preload_pages_radio_button_group"))
            if (payment == true) addAll(listOf("can_make_payment"))
            if (safeBrowsing == true) addAll(listOf("safe_browsing", "safe_browsing_radio_button_group"))
            if (secureDns == true) addAll(listOf("secure_dns", "secure_dns_switch", "secure_dns_provider"))
            if (httpsFirst == true) addAll(listOf("https_first_mode", "https_first_mode_legacy", "https_first_mode_switch", "https_first_mode_variant"))
            if (privacyGuide == true) addAll(listOf("privacy_guide"))
            if (passwordLeak == true) addAll(listOf("password_leak_detection"))
            if (javascriptOptimizer == true) addAll(listOf("javascript_optimizer"))
            if (syncLink == true) addAll(listOf("sync_and_services_link"))
            if (translate == true) addAll(listOf("translate_switch", "translation_settings_section", "translation_advanced_settings_section", "translate_settings_target_language", "translate_settings_always_languages", "translate_settings_never_languages"))
            if (appLanguage == true) addAll(listOf("app_language_preference", "app_language_section"))
            if (contentLanguages == true) addAll(listOf("content_languages_preference", "content_languages_section", "languages_list_description_preference", "preferred_languages"))
            if (autofillAddresses == true) addAll(listOf("autofill_and_passwords_addresses"))
            if (autofillPayments == true) addAll(listOf("autofill_and_passwords_payments"))
            if (autofillGpm == true) addAll(listOf("autofill_and_passwords_gpm"))
            if (autofillProvider == true) addAll(listOf("autofill_and_passwords_settings"))
            if (archiveEntry == true) addAll(listOf("archive_settings_entrypoint"))
            if (syncedGroups == true) addAll(listOf("auto_open_synced_tab_groups_switch"))
            if (shareTabsWithOs == true) addAll(listOf("share_titles_and_urls_with_os_switch", "share_titles_and_urls_with_os_learn_more"))
            if (otherAppSuggestions == true) addAll(listOf("chrome_suggestions_in_other_apps_switch"))
            if (customTabs == true) addAll(listOf("cct_always_open_in_browser"))
            if (archiveTime == true) addAll(listOf("tab_archive_time_delta"))
            if (archiveDuplicates == true) addAll(listOf("tab_archive_include_duplicate_tabs"))
            if (archiveAutoDelete == true) addAll(listOf("tab_archive_allow_autodelete"))
            if (archiveDescription == true) addAll(listOf("tab_archive_settings_description"))
            if (tabPosition == true) addAll(listOf("tab_position", "tab_position_description", "tab_position_card_selector"))
            if (tabHover == true) addAll(listOf("expand_tabs_on_hover_switch"))
            if (theme == true) addAll(listOf("ui_theme", "ui_theme_pref"))
            if (toolbarShortcut == true) addAll(listOf("toolbar_shortcut", "toolbar_shortcut_switch", "adaptive_toolbar_header", "adaptive_toolbar_radio_group"))
            if (bottomToolbar == true) addAll(listOf("bottom_bar_switch"))
            if (bookmarkBar == true) addAll(listOf("bookmark_bar", "bookmark_bar_switch"))
            if (addressBarPosition == true) addAll(listOf("address_bar_header", "address_bar_title", "address_bar_preference"))
            if (allowSignIn == true) addAll(listOf("allow_signin"))
            if (usageReports == true) addAll(listOf("usage_and_crash_reports"))
            if (urlData == true) addAll(listOf("url_keyed_anonymized_data"))
            if (priceTracking == true) addAll(listOf("price_tracking_annotations", "price_notifications_section"))
            if (touchSearch == true) addAll(listOf("contextual_search", "contextual_search_switch", "see_better_results_switch", "contextual_search_description"))
            if (digitalWellbeing == true) addAll(listOf("usage_stats_reporting"))
            val custom = extraKeys.orEmpty()
            require(custom.length <= 2048)
            custom.split(',').map(String::trim).filter(String::isNotEmpty).forEach {
                require(it.matches(Regex("[A-Za-z0-9_.-]{1,80}"))) {
                    "Invalid Titanium preference key"
                }
                add(it)
            }
        }
        if (keys.isNotEmpty()) hideTitaniumPreferences("customSettings", keys.toList())
    }
}
