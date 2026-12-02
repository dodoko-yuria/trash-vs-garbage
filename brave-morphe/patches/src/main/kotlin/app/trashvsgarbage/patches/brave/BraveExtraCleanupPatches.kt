package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.patch
import org.w3c.dom.Element

internal val disableTranslator = patch {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val availability = method("Lizk;", "d", "Z",
            listOf("Lorg/chromium/chrome/browser/tab/Tab;"), "translate.enabled")
        preventPrefEnable(listOf("translate.enabled"))
        installProfileDefaults("tvgDisableTranslate", listOf("translate.enabled" to false))
        availability.forceBoolean(false)
        hidePreferenceKeys(listOf(
            "brave_translate_feature", "translate_switch", "translation_settings_section",
            "translation_advanced_settings_section", "translate_settings_target_language",
            "translate_settings_always_languages", "translate_settings_never_languages"
        ))
        println("[Disable built-in translator] Preference, Java gate and translation settings disabled")
    }
}

internal val disablePrivacyReport = patch {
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

internal val disableHomeScreenWidget = patch {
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


internal val enableDarkenWebsitesCheckbox = patch {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val flag = "DarkenWebsitesCheckboxInThemesSetting"
        val query = method("Ln97;", "j", "Z", listOf("Ljava/lang/String;"))
        val impl = checkNotNull(query.implementation)
        check(impl.registerCount == 4 && (query.accessFlags and 8) == 0 &&
            impl.instructions.any {
                val r = (it as? ReferenceInstruction)?.reference as? MethodReference
                r?.definingClass == "LJ/N;" && r.name == "ZJO" && r.returnType == "Z"
            })
        query.addInstructionsWithLabels(0, """
            const-string v0, "$flag"
            invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
            move-result v0
            if-eqz v0, :original
            const/4 v0, 0x1
            return v0
        """.trimIndent(), ExternalLabel("original", 0))
        hidePreferenceKeys(listOf("brave_night_mode_enabled_key"))
        println("[Enable darken websites checkbox] Effective feature gate enabled; old switch hidden")
    }
}
