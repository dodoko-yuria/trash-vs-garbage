package app.trashvsgarbage.patches.brave

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import org.w3c.dom.Element

internal const val PROFILE = "Lorg/chromium/chrome/browser/profiles/Profile;"
internal const val PROFILE_MANAGER = "Lorg/chromium/chrome/browser/profiles/ProfileManager;"
internal const val PREFS = "Lorg/chromium/components/prefs/PrefService;"
internal const val MAIN_SETTINGS = "Lorg/chromium/chrome/browser/settings/BraveMainPreferencesBase;"
internal const val AUTOFILL_SETTINGS = "Lorg/chromium/chrome/browser/autofill/settings/AutofillAndPasswordsFragment;"
internal const val PREF = "Landroidx/preference/Preference;"

internal val braveCompatibility = Compatibility(
    name = "Brave Browser",
    packageName = "com.brave.browser",
    apkFileType = ApkFileType.APK,
    targets = listOf(AppTarget(version = "1.100.59", description = "Audited BraveMonoarm64.apk; ARM64 only tested statically"))
)

/*
 * Adapted from Kveld's BraveNativeExtractionPatch (GPL-3.0).
 * https://codeberg.org/kveld9/kveld-morphe-patches
 * Keep native libraries extracted on installation; never edit libchrome.so.
 */
private val braveSharedPreferenceHooks = patch {
    execute {
        resetBravePreferenceFilters()
        braveProfileWrites.clear()
    }
    finalize {
        try {
            applyBravePreferenceFilters()
            if (braveProfileWrites.isNotEmpty()) {
                // The old entry hooks were prepended, hence executed in reverse
                // contributor order. Retain that ordering for independent keys.
                val writes = braveProfileWrites.asReversed().flatMap { it.values }
                applyProfileDefaults("tvgSelectedProfileDefaults", writes,
                    braveProfileWrites.any { it.externalAutofill })
            }
        } finally {
            resetBravePreferenceFilters()
            braveProfileWrites.clear()
        }
    }
}

internal val nativeExtraction = patch {
    compatibleWith(braveCompatibility)
    dependsOn(braveSharedPreferenceHooks)
    execute {
        document("AndroidManifest.xml").use { doc ->
            val app = doc.getElementsByTagName("application").item(0) as? Element
                ?: error("Missing application in AndroidManifest.xml")
            app.setAttributeNS("http://schemas.android.com/apk/res/android", "android:extractNativeLibs", "true")
        }
    }
}

/** Resolve the exact audited descriptor. No fallback to a similarly named method. */
internal fun method(
    owner: String, name: String, result: String, args: List<String>,
    vararg requiredStrings: String
): MutableMethod {
    val target = Fingerprint(
        definingClass = owner, name = name, returnType = result,
        parameters = args, strings = requiredStrings.toList().takeIf { it.isNotEmpty() }
    ).method
    val instructions = checkNotNull(target.implementation).instructions
    if (requiredStrings.isNotEmpty()) {
        val actualStrings = instructions.mapNotNull {
            ((it as? ReferenceInstruction)?.reference as? StringReference)?.string
        }.toSet()
        check(requiredStrings.all { it in actualStrings }) { "Fingerprint changed: $owner->$name" }
    }
    return target
}

internal fun Boolean.asSmali() = if (this) "0x1" else "0x0"

/** Use existing registers and do not rewrite the original method's parameter layout. */
internal fun MutableMethod.forceBoolean(value: Boolean) {
    check(returnType == "Z" && checkNotNull(implementation).registerCount > 0)
    addInstructions(0, "const/4 v0, " + value.asSmali() + "\nreturn v0")
}

/** Retain labels at the original return so all normal exits execute the hook. */
internal fun MutableMethod.beforeVoidReturns(smali: String, minRegisters: Int) {
    val impl = checkNotNull(implementation)
    check(returnType == "V" && impl.registerCount >= minRegisters)
    val exits = impl.instructions.mapIndexedNotNull { i, instruction ->
        i.takeIf { instruction.opcode == Opcode.RETURN_VOID }
    }
    check(exits.isNotEmpty()) { "No return-void in $definingClass->$name" }
    for (index in exits.asReversed()) {
        impl.replaceInstruction(index, BuilderInstruction10x(Opcode.NOP))
        addInstructionsWithLabels(index + 1, "$smali\nreturn-void")
    }
}

internal fun hideSettings(owner: String, target: MutableMethod, keys: List<String>) {
    check(target.definingClass == owner)
    // Keep preference objects in the hierarchy: Brave looks them up without null checks.
    val code = keys.mapIndexed { i, key ->
        """
        move-object/from16 v0, p0
        const-string v1, "$key"
        invoke-virtual {v0, v1}, $owner->F4(Ljava/lang/CharSequence;)$PREF
        move-result-object v1
        if-eqz v1, :hide_done_$i
        const/4 v2, 0x0
        invoke-virtual {v1, v2}, $PREF->J0(Z)V
        :hide_done_$i
        nop
        """.trimIndent()
    }.joinToString("\n")
    target.beforeVoidReturns(code, 4)
}

/** Collect selected profile writes; preserve managed prefs and OTR checks. */
private data class BraveProfileWrite(val name: String, val values: List<Pair<String, Boolean>>, val externalAutofill: Boolean)
private val braveProfileWrites = mutableListOf<BraveProfileWrite>()

internal fun installProfileDefaults(
    helperName: String,
    values: List<Pair<String, Boolean>>,
    externalAutofill: Boolean = false
) {
    check(braveProfileWrites.none { it.name == helperName })
    check(values.all { (key, value) -> braveProfileWrites.flatMap { it.values }.none { it.first == key && it.second != value } }) { "Conflicting Brave profile defaults" }
    braveProfileWrites.add(BraveProfileWrite(helperName, values, externalAutofill))
}

private fun applyProfileDefaults(
    helperName: String,
    values: List<Pair<String, Boolean>>,
    externalAutofill: Boolean = false
) {
    val callback = method(PROFILE_MANAGER, "onProfileAdded", "V", listOf(PROFILE))
    check(checkNotNull(callback.implementation).registerCount == 3)
    val clazz = mutableClassDefBy(PROFILE_MANAGER)
    check(clazz.methods.none { it.name == helperName }) { "Duplicate helper $helperName" }

    val helper = MutableMethod(ImmutableMethod(
        PROFILE_MANAGER, helperName,
        listOf(ImmutableMethodParameter(PROFILE, emptySet(), null)),
        "V", 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(4, listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())
    ))
    val init = """
        if-eqz p0, :defaults_end
        invoke-virtual {p0}, $PROFILE->h()Z
        move-result v0
        if-nez v0, :defaults_end
        invoke-static {p0}, Lzil;->b(Lorg/chromium/content_public/browser/BrowserContextHandle;)$PREFS
        move-result-object v0
        if-eqz v0, :defaults_end
    """.trimIndent()
    val body = values.distinct().mapIndexed { i, (key, value) ->
        val externalGuard = if (externalAutofill && key == "autofill.using_virtual_view_structure") """
            const-string v1, "autofill.third_party_password_managers_allowed"
            invoke-virtual {v0, v1}, $PREFS->b(Ljava/lang/String;)Z
            move-result v2
            if-eqz v2, :pref_done_$i
        """.trimIndent() else ""
        val branch = if (value) "if-nez" else "if-eqz"
        val constant = value.asSmali()
        """
        $externalGuard
        const-string v1, "$key"
        invoke-virtual {v0, v1}, $PREFS->e(Ljava/lang/String;)Z
        move-result v2
        if-nez v2, :pref_done_$i
        invoke-virtual {v0, v1}, $PREFS->b(Ljava/lang/String;)Z
        move-result v2
        $branch v2, :pref_done_$i
        const/4 v2, $constant
        invoke-virtual {v0, v1, v2}, $PREFS->f(Ljava/lang/String;Z)V
        :pref_done_$i
        nop
        """.trimIndent()
    }.joinToString("\n")
    helper.addInstructionsWithLabels(0, "$init\n$body\n:defaults_end\nnop")
    check(clazz.methods.add(helper)) { "Unable to install $helperName" }
    callback.addInstructions(0, "invoke-static {p0}, $PROFILE_MANAGER->$helperName($PROFILE)V")
}
