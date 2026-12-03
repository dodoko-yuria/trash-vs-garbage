package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import org.w3c.dom.Element

private const val SETTINGS = "Lorg/chromium/chrome/browser/settings/SettingsActivity;"
private const val MAIN_SETTINGS = "Lorg/chromium/chrome/browser/settings/MainSettings;"
private const val TRACKER = "Lorg/chromium/components/feature_engagement/internal/TrackerImpl;"
private const val MENU = "Landroid/view/Menu;"
private const val NS = "http://schemas.android.com/apk/res/android"

@Suppress("unused")
val titaniumHideDefaultBrowser = patch(
    name = "Titanium: Hide default browser setting",
    description = "Hides the default-browser preference in main settings without changing Android's browser role.",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    execute {
        val target = Fingerprint(
            definingClass = MAIN_SETTINGS, name = "e2", returnType = "V",
            parameters = emptyList(), strings = listOf("default_browser")
        ).method
        val body = checkNotNull(target.implementation)
        check(body.registerCount == 7)
        val insns = body.instructions
        val sites = insns.indices.filter { i ->
            if (i < 1 || i + 3 >= insns.size) false else {
                val field = (insns[i - 1] as? ReferenceInstruction)?.reference as? FieldReference
                val call = (insns[i] as? ReferenceInstruction)?.reference as? MethodReference
                val key = (insns[i + 2] as? ReferenceInstruction)?.reference as? StringReference
                insns[i - 1].opcode == Opcode.SGET_OBJECT &&
                    field?.definingClass == "Lsk2;" && field.name == "D0" && field.type == "Lb22;" &&
                    insns[i].opcode == Opcode.INVOKE_VIRTUAL &&
                    call?.definingClass == "Lb22;" && call.name == "b" &&
                    call.returnType == "Z" && call.parameterTypes.isEmpty() &&
                    (insns[i] as FiveRegisterInstruction).registerCount == 1 &&
                    (insns[i] as FiveRegisterInstruction).registerC == 0 &&
                    insns[i + 1].opcode == Opcode.MOVE_RESULT &&
                    (insns[i + 1] as OneRegisterInstruction).registerA == 0 &&
                    key?.string == "default_browser" && insns[i + 3].opcode == Opcode.IF_EQZ &&
                    (insns[i + 3] as OneRegisterInstruction).registerA == 0
            }
        }
        check(sites.size == 1 && insns.any {
            val r = (it as? ReferenceInstruction)?.reference as? MethodReference
            r?.definingClass == MAIN_SETTINGS && r.name == "Y1" &&
                r.returnType == "V" && r.parameterTypes.map { p -> p.toString() } == listOf("Ljava/lang/String;")
        }) { "Default browser preference consumer changed" }
        // The stock false branch removes just this preference by key.
        val i = sites.single()
        body.replaceInstruction(i, BuilderInstruction10x(Opcode.NOP))
        body.replaceInstruction(i + 1, BuilderInstruction11n(Opcode.CONST_4, 0, 0))
    }
}

@Suppress("unused")
val titaniumHideEducation = patch(
    name = "Titanium: Hide in-product tips",
    description = "Suppresses IPH-prefixed Chromium educational prompts, not permission or certificate dialogs.",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    execute {
        val trigger = Fingerprint(
            definingClass = TRACKER, name = "d", returnType = "Z",
            parameters = listOf("Ljava/lang/String;", "Lcr5;"),
            strings = listOf("InProductHelp.ShouldTriggerHelpUI.")
        ).method
        val would = Fingerprint(
            definingClass = TRACKER, name = "wouldTriggerHelpUi", returnType = "Z",
            parameters = listOf("Ljava/lang/String;")
        ).method
        check(checkNotNull(trigger.implementation).registerCount == 11 &&
            checkNotNull(would.implementation).registerCount == 4 &&
            listOf(trigger, would).all { (it.accessFlags and 8) == 0 })
        listOf(trigger, would).forEach { target ->
            target.addInstructionsWithLabels(0, """
                if-eqz p1, :original
                const-string v0, "IPH_"
                invoke-virtual {p1, v0}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z
                move-result v0
                if-eqz v0, :original
                const/4 v0, 0x0
                return v0
            """.trimIndent(), ExternalLabel("original", 0))
        }
    }
}

@Suppress("unused")
val titaniumDisableWidgets = patch(
    name = "Titanium: Disable home screen widgets",
    description = "Disables the four original Android widget providers (search, quick search, Dino and bookmarks).",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    execute {
        val providers = setOf(
            "org.chromium.chrome.browser.quickactionsearchwidget.QuickActionSearchWidgetProvider\$QuickActionSearchWidgetProviderSearch",
            "org.chromium.chrome.browser.quickactionsearchwidget.QuickActionSearchWidgetProvider\$QuickActionSearchWidgetProviderDino",
            "com.google.android.apps.chrome.appwidget.bookmarks.BookmarkThumbnailWidgetProvider",
            "org.chromium.chrome.browser.searchwidget.SearchWidgetProvider"
        )
        document("AndroidManifest.xml").use { doc ->
            val receivers = doc.getElementsByTagName("receiver")
            val matches = (0 until receivers.length).mapNotNull { receivers.item(it) as? Element }
                .filter { it.getAttributeNS(NS, "name") in providers }
            check(matches.size == providers.size &&
                matches.map { it.getAttributeNS(NS, "name") }.toSet() == providers) {
                "Titanium widget providers changed"
            }
            matches.forEach { it.setAttributeNS(NS, "android:enabled", "false") }
        }
    }
}

@Suppress("unused")
val titaniumDisableSettingsTransitions = patch(
    name = "Titanium: Disable settings fragment transitions",
    description = "Removes the eight stock phone/tablet fragment enter and exit animation assignments. Keeps navigation and fragment transactions intact.",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    execute {
        val target = Fingerprint(
            definingClass = SETTINGS, name = "q1", returnType = "V",
            parameters = listOf("Lk01;", "Lqa6;")
        ).method
        val body = checkNotNull(target.implementation)
        check(body.registerCount == 4 && (target.accessFlags and 8) != 0)
        val ids = setOf(0x7f030028, 0x7f030029, 0x7f03002a, 0x7f03002b,
            0x7f020051, 0x7f020052, 0x7f020053, 0x7f020054)
        val insns = body.instructions
        val sites = insns.mapIndexedNotNull { i, op ->
            if (op.opcode != Opcode.CONST || i + 1 >= insns.size ||
                (op as? NarrowLiteralInstruction)?.narrowLiteral !in ids) return@mapIndexedNotNull null
            val store = insns[i + 1] as? TwoRegisterInstruction ?: return@mapIndexedNotNull null
            val field = (store as? ReferenceInstruction)?.reference as? FieldReference
            if ((op as OneRegisterInstruction).registerA == 3 && store.opcode == Opcode.IPUT &&
                store.registerA == 3 && store.registerB == 2 && field?.definingClass == "Lk01;" &&
                field.type == "I" && field.name in setOf("b", "c", "d", "e")) i to field.name else null
        }
        check(sites.size == 8 && sites.groupingBy { it.second }.eachCount() ==
            mapOf("b" to 2, "c" to 2, "d" to 2, "e" to 2)) {
            "Settings animation assignments changed"
        }
        sites.forEach { (i, _) ->
            body.replaceInstruction(i, BuilderInstruction11n(Opcode.CONST_4, 3, 0))
        }
    }
}

@Suppress("unused")
val titaniumHideSettingsHelp = patch(
    name = "Titanium: Hide settings help",
    description = "Hides settings help and feedback actions, including fragment-specific help. Preserves back navigation and other menu items.",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    execute {
        val create = Fingerprint(
            definingClass = "Lc8e;", name = "b", returnType = "V",
            parameters = listOf(MENU, "Lsi2;", "Lb8e;")
        ).method
        val prepare = Fingerprint(
            definingClass = "Lc8e;", name = "d", returnType = "V",
            parameters = listOf(MENU, "Lb8e;")
        ).method
        val createBody = checkNotNull(create.implementation)
        val prepareBody = checkNotNull(prepare.implementation)
        check(createBody.registerCount == 6 && prepareBody.registerCount == 4 &&
            listOf(create, prepare).all { (it.accessFlags and 8) != 0 })
        fun hasLiteral(value: Int, instructions: List<com.android.tools.smali.dexlib2.iface.instruction.Instruction>) =
            instructions.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == value }
        check(hasLiteral(0x7f0107ab, createBody.instructions) &&
            createBody.instructions.count {
                val r = (it as? ReferenceInstruction)?.reference as? MethodReference
                r?.definingClass == MENU && r.name == "add" &&
                    r.parameterTypes.map { p -> p.toString() } == List(4) { "I" }
            } == 1)
        val ids = listOf(0x7f0107ab, 0x7f0107ae, 0x7f0107ad, 0x7f010642)
        check(ids.all { hasLiteral(it, prepareBody.instructions) })
        // The create helper only adds the default Help item and its icon.
        create.addInstructions(0, "return-void")
        // Prepare helper also updates presentation of other items. Remove
        // only help IDs at entry, then run all original logic.
        prepare.addInstructions(0, ids.joinToString("\n") { id ->
            "const v0, 0x" + id.toString(16) +
                "\ninvoke-interface {p0, v0}, ${MENU}->removeItem(I)V"
        })
    }
}
