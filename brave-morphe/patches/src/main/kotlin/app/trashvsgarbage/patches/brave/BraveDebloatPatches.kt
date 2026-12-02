package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch

internal val hideBraveOrigin = patch {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val main = method(MAIN_SETTINGS, "g4", "V", emptyList(), "brave_origin")
        val launcher = method(
            "Lorg/chromium/chrome/browser/brave_origin/BraveOriginSettingsLauncherHelper;",
            "showOriginSettingsForRestart", "V", emptyList()
        )
        hideSettings(MAIN_SETTINGS, main, listOf("brave_origin"))
        launcher.addInstructions(0, "return-void")
        println("[Hide Brave Origin] Settings and restart entry points patched")
    }
}

private data class Gate(val owner: String, val name: String, val pref: String)
private val gates = listOf(
    Gate("Lbl2;", "a", "brave.rewards.disabled_by_policy"),
    Gate("Lbf2;", "a", "brave.news.disabled_by_policy"),
    Gate("Lqu2;", "a", "brave.wallet.disabled_by_policy"),
    Gate("Lxr2;", "a", "brave.brave_vpn.disabled_by_policy"),
    // The audited Java gate negates enabled_by_policy, so true means disabled.
    Gate("Lka2;", "c", "brave.ai_chat.enabled_by_policy")
)

internal val disableBraveServices = patch {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val methods = gates.map { method(it.owner, it.name, "Z", listOf(PROFILE), it.pref) }
        val leoFlag = method("Lka2;", "d", "Z", emptyList(), "AIChat")
        val leoProfile = method("Lka2;", "a", "Z", listOf(PROFILE), "AIChat")
        installProfileDefaults("tvgDisableServices", gates.map {
            it.pref to (it.pref != "brave.ai_chat.enabled_by_policy")
        })
        methods.forEach { it.forceBoolean(true) }
        leoFlag.forceBoolean(false)
        leoProfile.forceBoolean(false)
        println("[Disable Brave services] Five policy gates and two AIChat gates patched")
    }
}

@Suppress("unused")
val externalAutofillOnly = patch(
    name = "External autofill only",
    description = "Disables Brave password saving, address and card autofill; selects Android external autofill when allowed. Existing saved data is not deleted.",
    default = true
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val settings = method(AUTOFILL_SETTINGS, "J4", "V",
            listOf("Ljava/lang/String;", "Landroid/os/Bundle;"),
            "autofill_and_passwords_gpm", "autofill_and_passwords_payments", "autofill_and_passwords_addresses")
        // Validate the actual API in the audited build. Do not spoof its result.
        method("Lorg/chromium/chrome/browser/autofill/BraveAutofillClientProviderUtils;",
            "getAndroidAutofillFrameworkAvailability", "I", listOf(PREFS),
            "autofill.using_virtual_view_structure")
        installProfileDefaults("tvgExternalAutofill", listOf(
            "credentials_enable_service" to false,
            "autofill.profile_enabled" to false,
            "autofill.credit_card_enabled" to false,
            "autofill.using_virtual_view_structure" to true
        ), externalAutofill = true)
        hideSettings(AUTOFILL_SETTINGS, settings, listOf(
            "autofill_and_passwords_gpm", "autofill_and_passwords_payments",
            "autofill_and_passwords_addresses"
        ))
        hidePreferenceKeys(listOf("autofill_and_passwords_gpm",
            "autofill_and_passwords_payments", "autofill_and_passwords_addresses"))
        println("[External autofill only] Profile defaults and three settings entries patched")
    }
}

@Suppress("unused")
val disableBraveSync = patch(
    name = "Disable Brave Sync",
    description = "Disables sync through the native sync.managed preference while retaining SyncService for local bookmarks and recent tabs. Hides the sync settings entry.",
    default = true
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val main = method(MAIN_SETTINGS, "g4", "V", emptyList(), "brave_sync_layout")
        // Do not append --disable-sync. It prevents SyncService creation;
        // Brave's bookmark and recent-tabs screens dereference the service
        // without checking for null (lv1.t and ezj.q in 1.100.59).
        // Chromium SyncPrefs::IsSyncClientDisabledByPolicy reads this boolean
        // directly, so the existing profile initialization helper can set it.
        // Leave the service object, JNI, observers and local models intact.
        installProfileDefaults("tvgDisableSync", listOf("sync.managed" to true))
        hideSettings(MAIN_SETTINGS, main, listOf("brave_sync_layout"))
        preventPrefEnable(listOf("auto_open_synced_tab_groups"))
        installProfileDefaults("tvgDisableSyncedGroups", listOf("auto_open_synced_tab_groups" to false))
        hidePreferenceKeys(listOf("brave_sync_layout", "show_synced_tab_groups_switch",
            "auto_open_synced_tab_groups_switch"))
        println("[Disable Brave Sync] Managed preference enabled; SyncService creation retained")
    }
}
