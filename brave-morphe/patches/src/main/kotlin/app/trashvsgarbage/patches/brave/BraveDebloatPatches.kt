package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch

@Suppress("unused")
val hideBraveOrigin = patch(
    name = "Hide Brave Origin",
    description = "Hides the Origin settings entry and its restart launcher. Does not unlock paid features.",
    default = true
) {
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

@Suppress("unused")
val disableBraveServices = patch(
    name = "Disable Brave services",
    description = "Turns off Rewards, News, Wallet, VPN and Leo through profile preferences and Java feature gates. Use Kveld Block Telemetry for telemetry.",
    default = true
) {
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
        // These four rows are present in res/pgv.xml before runtime gate evaluation.
        hidePreferencesEarly(listOf("brave_news_v2", "brave_wallet", "brave_vpn", "brave_leo"))
        println("[Disable Brave services] Five policy gates, two AIChat gates and four settings rows patched")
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
        println("[External autofill only] Profile defaults and three settings entries patched")
    }
}

@Suppress("unused")
val disableBraveSync = patch(
    name = "Disable Brave Sync",
    description = "Adds Chromium's disable-sync switch at command-line initialization and hides the Brave Sync settings entry.",
    default = true
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val init = method(COMMAND, "e", "V", listOf("[Ljava/lang/String;"))
        val main = method(MAIN_SETTINGS, "g4", "V", emptyList(), "brave_sync_layout")
        // CommandLine.d is the audited singleton and a(String,String) appends a switch.
        // Inject after the original initializer released its monitor, before returning.
        init.beforeVoidReturns("""
            sget-object v0, $COMMAND->d:$COMMAND
            const-string v1, "disable-sync"
            const/4 v2, 0x0
            invoke-virtual {v0, v1, v2}, $COMMAND->a(Ljava/lang/String;Ljava/lang/String;)V
        """.trimIndent(), 5)
        hideSettings(MAIN_SETTINGS, main, listOf("brave_sync_layout"))
        println("[Disable Brave Sync] Native startup switch and settings entry patched")
    }
}
