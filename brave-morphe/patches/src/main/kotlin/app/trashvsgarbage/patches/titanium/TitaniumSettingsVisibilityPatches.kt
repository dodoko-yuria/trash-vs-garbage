package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.patch.patch

/** Install one scoped filter for all selected main settings entries. */
private val selectedMainSettingsKeys = linkedSetOf<String>()
private val titaniumMainSettingsVisibility = patch {
    execute { selectedMainSettingsKeys.clear() }
    finalize {
        try {
            if (selectedMainSettingsKeys.isNotEmpty())
                hideTitaniumPreferences("mainEntries", selectedMainSettingsKeys.toList(), mainSettingsOnly = true)
        } finally {
            selectedMainSettingsKeys.clear()
        }
    }
}

@Suppress("unused")
val titaniumHideSettingSearchEngine = patch(
    name = "Titanium: Hide Search engine (settings)",
    description = "Hide the Search engine entry in the main settings. The selected engine and search behavior stay unchanged.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("search_engine") }
}

@Suppress("unused")
val titaniumHideSettingAddressBar = patch(
    name = "Titanium: Hide Address bar (settings)",
    description = "Hide the Address bar entry on the main Settings screen only. The Appearance page and toolbar placement remain unchanged.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("address_bar") }
}

@Suppress("unused")
val titaniumHideSettingPasswords = patch(
    name = "Titanium: Hide Autofill and passwords (settings)",
    description = "Hide the Autofill and passwords entry without disabling password saving or Android Autofill. The separate password-manager patch changes behavior.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("autofill_and_passwords") }
}

@Suppress("unused")
val titaniumHideSettingPrivacy = patch(
    name = "Titanium: Hide Privacy and security (settings)",
    description = "Hide the main Privacy and security entry. Existing privacy controls and protection remain active.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("privacy") }
}

@Suppress("unused")
val titaniumHideSettingSafety = patch(
    name = "Titanium: Hide Safety check (settings)",
    description = "Hide the Safety check entry, not the browser security checks themselves.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("safety_hub") }
}

@Suppress("unused")
val titaniumHideSettingStartup = patch(
    name = "Titanium: Hide On startup (settings)",
    description = "Hide On startup. Existing startup behavior is unchanged.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("on_startup") }
}

@Suppress("unused")
val titaniumHideSettingHomepage = patch(
    name = "Titanium: Hide Homepage (settings)",
    description = "Hide the Homepage entry on the main Settings screen only. The configured homepage and its controls elsewhere stay unchanged.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("homepage") }
}

@Suppress("unused")
val titaniumHideSettingNotifications = patch(
    name = "Titanium: Hide Notifications (settings)",
    description = "Hide the Notifications entry on the main Settings screen only. Site permission entries, granted permissions and notification delivery stay unchanged.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("notifications") }
}

@Suppress("unused")
val titaniumHideSettingAppearance = patch(
    name = "Titanium: Hide Appearance (settings)",
    description = "Hide the Appearance entry; the active theme and other visual preferences remain.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("appearance") }
}

@Suppress("unused")
val titaniumHideSettingAccessibility = patch(
    name = "Titanium: Hide Accessibility (settings)",
    description = "Hide the Accessibility entry. Accessibility services and previously configured options remain active.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("accessibility") }
}

@Suppress("unused")
val titaniumHideSettingSiteSettings = patch(
    name = "Titanium: Hide Site settings (settings)",
    description = "Hide the Site settings entry. Existing per-site permission decisions remain unchanged.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("content_settings") }
}

@Suppress("unused")
val titaniumHideSettingLanguages = patch(
    name = "Titanium: Hide Languages (settings)",
    description = "Hide the Languages entry. Does not change the application locale or translation settings.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("languages") }
}

@Suppress("unused")
val titaniumHideSettingDownloads = patch(
    name = "Titanium: Hide Downloads (settings)",
    description = "Hide the Downloads settings entry; download location and download behavior are retained.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("downloads") }
}

@Suppress("unused")
val titaniumHideSettingDeveloper = patch(
    name = "Titanium: Hide Developer options (settings)",
    description = "Hide Developer options from main settings. Existing developer configuration is not reset.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("developer") }
}

@Suppress("unused")
val titaniumHideSettingAbout = patch(
    name = "Titanium: Hide About Titanium (settings)",
    description = "Hide About Titanium. Does not change the installed version or update checks.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("about_chrome") }
}

@Suppress("unused")
val titaniumHideSettingSignIn = patch(
    name = "Titanium: Hide Sign in (settings)",
    description = "Hide the main sign-in entry. Does not sign out an existing account.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("sign_in") }
}

@Suppress("unused")
val titaniumHideSettingGoogleServices = patch(
    name = "Titanium: Hide Google services (settings)",
    description = "Hide the Google services entry. Does not disable Google services or their saved settings.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("google_services") }
}

@Suppress("unused")
val titaniumHideSettingGemini = patch(
    name = "Titanium: Hide Gemini (settings)",
    description = "Hide Gemini in Titanium from main settings. Does not disable the feature.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("glic") }
}

@Suppress("unused")
val titaniumHideSettingPromo = patch(
    name = "Titanium: Hide Settings promo card (settings)",
    description = "Hide the promotional card in main settings; does not affect onboarding elsewhere.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMainSettingsVisibility)
    execute { selectedMainSettingsKeys.add("settings_promo_card") }
}

