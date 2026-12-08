package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.stringOption
import app.morphe.patcher.patch.patch

/** UI-only exact-key filters. Retain the actual Preference objects,
 * listeners and stored values. Existing dedicated patches still win. */
@Suppress("unused")
val titaniumCustomizeSettings = patch(
    name = "Titanium: Customize settings",
    description = "Independently hides settings entries by their original preference keys. Does not change saved values or disable features. Some keys also occur on related screens.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility)
    val searchEngine by booleanOption(key = "searchEngine", default = false,
        title = "Hide Search engine", description = "Hide the preference without changing its saved value.", required = true)
    val addressBar by booleanOption(key = "addressBar", default = false,
        title = "Hide Address bar", description = "Hide the preference without changing its saved value.", required = true)
    val defaultBrowser by booleanOption(key = "defaultBrowser", default = false,
        title = "Hide Default browser", description = "Hide the preference without changing its saved value.", required = true)
    val passwords by booleanOption(key = "passwords", default = false,
        title = "Hide Autofill and passwords", description = "Hide the preference without changing its saved value.", required = true)
    val privacy by booleanOption(key = "privacy", default = false,
        title = "Hide Privacy and security", description = "Hide the preference without changing its saved value.", required = true)
    val safety by booleanOption(key = "safety", default = false,
        title = "Hide Safety check", description = "Hide the preference without changing its saved value.", required = true)
    val tabs by booleanOption(key = "tabs", default = false,
        title = "Hide Tabs and tab groups", description = "Hide the preference without changing its saved value.", required = true)
    val startup by booleanOption(key = "startup", default = false,
        title = "Hide On startup", description = "Hide the preference without changing its saved value.", required = true)
    val homepage by booleanOption(key = "homepage", default = false,
        title = "Hide Homepage", description = "Hide the preference without changing its saved value.", required = true)
    val notifications by booleanOption(key = "notifications", default = false,
        title = "Hide Notifications", description = "Hide the preference without changing its saved value.", required = true)
    val appearance by booleanOption(key = "appearance", default = false,
        title = "Hide Appearance", description = "Hide the preference without changing its saved value.", required = true)
    val accessibility by booleanOption(key = "accessibility", default = false,
        title = "Hide Accessibility", description = "Hide the preference without changing its saved value.", required = true)
    val siteSettings by booleanOption(key = "siteSettings", default = false,
        title = "Hide Site settings", description = "Hide the preference without changing its saved value.", required = true)
    val languages by booleanOption(key = "languages", default = false,
        title = "Hide Languages", description = "Hide the preference without changing its saved value.", required = true)
    val downloads by booleanOption(key = "downloads", default = false,
        title = "Hide Downloads", description = "Hide the preference without changing its saved value.", required = true)
    val developer by booleanOption(key = "developer", default = false,
        title = "Hide Developer options", description = "Hide the preference without changing its saved value.", required = true)
    val about by booleanOption(key = "about", default = false,
        title = "Hide About Titanium", description = "Hide the preference without changing its saved value.", required = true)
    val signIn by booleanOption(key = "signIn", default = false,
        title = "Hide Sign in", description = "Hide the preference without changing its saved value.", required = true)
    val googleServices by booleanOption(key = "googleServices", default = false,
        title = "Hide Google services", description = "Hide the preference without changing its saved value.", required = true)
    val gemini by booleanOption(key = "gemini", default = false,
        title = "Hide Gemini", description = "Hide the preference without changing its saved value.", required = true)
    val promo by booleanOption(key = "promo", default = false,
        title = "Hide Settings promo card", description = "Hide the preference without changing its saved value.", required = true)
    val closeTabs by booleanOption(key = "closeTabs", default = false,
        title = "Hide Close tabs on exit", description = "Hide the preference without changing its saved value.", required = true)
    val referrer by booleanOption(key = "referrer", default = false,
        title = "Hide Cross-origin referrer policy", description = "Hide the preference without changing its saved value.", required = true)
    val externalIncognito by booleanOption(key = "externalIncognito", default = false,
        title = "Hide Open external links in Incognito", description = "Hide the preference without changing its saved value.", required = true)
    val webRtc by booleanOption(key = "webRtc", default = false,
        title = "Hide WebRTC policy", description = "Hide the preference without changing its saved value.", required = true)
    val suggestions by booleanOption(key = "suggestions", default = false,
        title = "Hide Search suggestions", description = "Hide the preference without changing its saved value.", required = true)
    val incognitoLock by booleanOption(key = "incognitoLock", default = false,
        title = "Hide Incognito lock", description = "Hide the preference without changing its saved value.", required = true)
    val clearData by booleanOption(key = "clearData", default = false,
        title = "Hide Clear browsing data", description = "Hide the preference without changing its saved value.", required = true)
    val thirdPartyCookies by booleanOption(key = "thirdPartyCookies", default = false,
        title = "Hide Third-party cookies", description = "Hide the preference without changing its saved value.", required = true)
    val doNotTrack by booleanOption(key = "doNotTrack", default = false,
        title = "Hide Do Not Track", description = "Hide the preference without changing its saved value.", required = true)
    val universalOptOut by booleanOption(key = "universalOptOut", default = false,
        title = "Hide Universal opt-out", description = "Hide the preference without changing its saved value.", required = true)
    val preload by booleanOption(key = "preload", default = false,
        title = "Hide Preload pages", description = "Hide the preference without changing its saved value.", required = true)
    val payment by booleanOption(key = "payment", default = false,
        title = "Hide Allow payment methods", description = "Hide the preference without changing its saved value.", required = true)
    val safeBrowsing by booleanOption(key = "safeBrowsing", default = false,
        title = "Hide Safe Browsing", description = "Hide the preference without changing its saved value.", required = true)
    val secureDns by booleanOption(key = "secureDns", default = false,
        title = "Hide Secure DNS", description = "Hide the preference without changing its saved value.", required = true)
    val httpsFirst by booleanOption(key = "httpsFirst", default = false,
        title = "Hide Always use secure connections", description = "Hide the preference without changing its saved value.", required = true)
    val privacyGuide by booleanOption(key = "privacyGuide", default = false,
        title = "Hide Privacy guide", description = "Hide the preference without changing its saved value.", required = true)
    val passwordLeak by booleanOption(key = "passwordLeak", default = false,
        title = "Hide Password leak detection", description = "Hide the preference without changing its saved value.", required = true)
    val javascriptOptimizer by booleanOption(key = "javascriptOptimizer", default = false,
        title = "Hide JavaScript optimizer", description = "Hide the preference without changing its saved value.", required = true)
    val syncLink by booleanOption(key = "syncLink", default = false,
        title = "Hide Sync and services link", description = "Hide the preference without changing its saved value.", required = true)
    val translate by booleanOption(key = "translate", default = false,
        title = "Hide Translation", description = "Hide the preference without changing its saved value.", required = true)
    val appLanguage by booleanOption(key = "appLanguage", default = false,
        title = "Hide App language", description = "Hide the preference without changing its saved value.", required = true)
    val contentLanguages by booleanOption(key = "contentLanguages", default = false,
        title = "Hide Content languages", description = "Hide the preference without changing its saved value.", required = true)
    val autofillAddresses by booleanOption(key = "autofillAddresses", default = false,
        title = "Hide Autofill addresses", description = "Hide the preference without changing its saved value.", required = true)
    val autofillPayments by booleanOption(key = "autofillPayments", default = false,
        title = "Hide Autofill payments", description = "Hide the preference without changing its saved value.", required = true)
    val autofillGpm by booleanOption(key = "autofillGpm", default = false,
        title = "Hide Google Password Manager", description = "Hide the preference without changing its saved value.", required = true)
    val autofillProvider by booleanOption(key = "autofillProvider", default = false,
        title = "Hide Autofill provider selection", description = "Hide the preference without changing its saved value.", required = true)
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
            if (defaultBrowser == true) addAll(listOf("default_browser"))
            if (passwords == true) addAll(listOf("autofill_and_passwords"))
            if (privacy == true) addAll(listOf("privacy"))
            if (safety == true) addAll(listOf("safety_hub"))
            if (tabs == true) addAll(listOf("tabs"))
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
            if (doNotTrack == true) addAll(listOf("do_not_track"))
            if (universalOptOut == true) addAll(listOf("universal_opt_out"))
            if (preload == true) addAll(listOf("preload_pages"))
            if (payment == true) addAll(listOf("can_make_payment"))
            if (safeBrowsing == true) addAll(listOf("safe_browsing"))
            if (secureDns == true) addAll(listOf("secure_dns"))
            if (httpsFirst == true) addAll(listOf("https_first_mode", "https_first_mode_legacy"))
            if (privacyGuide == true) addAll(listOf("privacy_guide"))
            if (passwordLeak == true) addAll(listOf("password_leak_detection"))
            if (javascriptOptimizer == true) addAll(listOf("javascript_optimizer"))
            if (syncLink == true) addAll(listOf("sync_and_services_link"))
            if (translate == true) addAll(listOf("translate_switch", "translation_settings_section", "translation_advanced_settings_section", "translate_settings_target_language", "translate_settings_always_languages", "translate_settings_never_languages"))
            if (appLanguage == true) addAll(listOf("app_language_preference"))
            if (contentLanguages == true) addAll(listOf("content_languages_preference"))
            if (autofillAddresses == true) addAll(listOf("autofill_and_passwords_addresses"))
            if (autofillPayments == true) addAll(listOf("autofill_and_passwords_payments"))
            if (autofillGpm == true) addAll(listOf("autofill_and_passwords_gpm"))
            if (autofillProvider == true) addAll(listOf("autofill_and_passwords_settings"))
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
