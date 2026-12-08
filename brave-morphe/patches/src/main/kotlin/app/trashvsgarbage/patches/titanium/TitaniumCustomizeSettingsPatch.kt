package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.patch

/** Main-screen-only exact-key filter. Retain Preference objects,
 * listeners and stored values. Nested preference screens are untouched. */
@Suppress("unused")
val titaniumCustomizeSettings = patch(
    name = "Titanium: Customize settings",
    description = "Hide individual top-level entries on the main Titanium Settings screen, without changing their saved values or the contents of any nested settings page. Use Hide default browser setting for the default-browser entry and Hide tab groups and pane switcher for the Tabs and tab groups entry. All options are off by default.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility)
    val searchEngine by booleanOption(key = "searchEngine", default = false,
        title = "Hide Search engine", description = "Hide the Search engine entry in the main settings. The selected engine and search behavior stay unchanged.", required = true)
    val addressBar by booleanOption(key = "addressBar", default = false,
        title = "Hide Address bar", description = "Hide the Address bar entry on the main Settings screen only. The Appearance page and toolbar placement remain unchanged.", required = true)
    val passwords by booleanOption(key = "passwords", default = false,
        title = "Hide Autofill and passwords", description = "Hide the Autofill and passwords entry without disabling password saving or Android Autofill. The separate password-manager patch changes behavior.", required = true)
    val privacy by booleanOption(key = "privacy", default = false,
        title = "Hide Privacy and security", description = "Hide the main Privacy and security entry. Existing privacy controls and protection remain active.", required = true)
    val safety by booleanOption(key = "safety", default = false,
        title = "Hide Safety check", description = "Hide the Safety check entry, not the browser security checks themselves.", required = true)
    val startup by booleanOption(key = "startup", default = false,
        title = "Hide On startup", description = "Hide On startup. Existing startup behavior is unchanged.", required = true)
    val homepage by booleanOption(key = "homepage", default = false,
        title = "Hide Homepage", description = "Hide the Homepage entry on the main Settings screen only. The configured homepage and its controls elsewhere stay unchanged.", required = true)
    val notifications by booleanOption(key = "notifications", default = false,
        title = "Hide Notifications", description = "Hide the Notifications entry on the main Settings screen only. Site permission entries, granted permissions and notification delivery stay unchanged.", required = true)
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
        }
        if (keys.isNotEmpty()) hideTitaniumPreferences("customSettings", keys.toList(), mainSettingsOnly = true)
    }
}
