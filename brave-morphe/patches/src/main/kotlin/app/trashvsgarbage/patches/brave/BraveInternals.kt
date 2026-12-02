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
import app.morphe.patcher.util.smali.ExternalLabel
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
internal const val COMMAND = "Lorg/chromium/base/CommandLine;"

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
internal val nativeExtraction = patch {
    compatibleWith(braveCompatibility)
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
    val actualStrings = instructions.mapNotNull {
        ((it as? ReferenceInstruction)?.reference as? StringReference)?.string
    }.toSet()
    check(requiredStrings.all { it in actualStrings }) { "Fingerprint changed: $owner->$name" }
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

/** Hide matching keys at inflation time and refuse later attempts to reveal them.
 * Keep actual Preference objects for Brave's internal findPreference lookups.
 * Every selected patch installs only its own keys. */
internal fun hidePreferencesEarly(keys: List<String>) {
    check(keys.isNotEmpty() && keys.all { it.matches(Regex("[a-z0-9_]+")) })
    val clazz = mutableClassDefBy(PREF)
    check(clazz.fields.any { it.name == "G" && it.type == "Ljava/lang/String;" } &&
        clazz.fields.any { it.name == "S" && it.type == "Z" }) { "Preference fields changed" }
    val constructor = clazz.methods.single {
        it.name == "<init>" && it.parameterTypes.map { p -> p.toString() } ==
            listOf("Landroid/content/Context;", "Landroid/util/AttributeSet;", "I")
    }
    val visibility = clazz.methods.single {
        it.name == "J0" && it.returnType == "V" &&
            it.parameterTypes.map { p -> p.toString() } == listOf("Z")
    }
    val keySetter = clazz.methods.single {
        it.name == "t0" && it.returnType == "V" &&
            it.parameterTypes.map { p -> p.toString() } == listOf("Ljava/lang/String;")
    }
    check(checkNotNull(constructor.implementation).registerCount == 9 &&
        checkNotNull(visibility.implementation).registerCount == 3 &&
        checkNotNull(keySetter.implementation).registerCount == 3)

    val helperName = "tvgHide_" + keys.first()
    check(clazz.methods.none { it.name == helperName })
    val helper = MutableMethod(ImmutableMethod(
        PREF, helperName,
        listOf(ImmutableMethodParameter("Ljava/lang/String;", emptySet(), null)),
        "Z", 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(2, listOf(
            com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
            com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x(Opcode.RETURN, 0)
        ), emptyList(), emptyList())
    ))
    val comparisons = keys.joinToString("\n") { key ->
        """
        const-string v0, "$key"
        invoke-virtual {v0, p0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
        move-result v0
        if-nez v0, :tvg_hidden
        """.trimIndent()
    }
    helper.addInstructionsWithLabels(0, "$comparisons\nconst/4 v0, 0x0\nreturn v0\n:tvg_hidden\nconst/4 v0, 0x1\nreturn v0")
    check(clazz.methods.add(helper))

    constructor.beforeVoidReturns("""
        iget-object v0, p0, $PREF->G:Ljava/lang/String;
        invoke-static {v0}, $PREF->$helperName(Ljava/lang/String;)Z
        move-result v0
        if-eqz v0, :tvg_ctor_done
        const/4 v0, 0x0
        iput-boolean v0, p0, $PREF->S:Z
        :tvg_ctor_done
        nop
    """.trimIndent(), 9)

    visibility.addInstructionsWithLabels(0, """
        iget-object v0, p0, $PREF->G:Ljava/lang/String;
        invoke-static {v0}, $PREF->$helperName(Ljava/lang/String;)Z
        move-result v0
        if-eqz v0, :original
        const/4 p1, 0x0
    """.trimIndent(), ExternalLabel("original", 0))

    // R8 reuses p0 for an assertion message near the end of t0.
    // Read the incoming key and receiver at entry, while both are valid.
    keySetter.addInstructionsWithLabels(0, """
        invoke-static {p1}, $PREF->$helperName(Ljava/lang/String;)Z
        move-result v0
        if-eqz v0, :original
        const/4 v0, 0x0
        invoke-virtual {p0, v0}, $PREF->J0(Z)V
    """.trimIndent(), ExternalLabel("original", 0))
}

internal fun hideSettings(owner: String, target: MutableMethod, keys: List<String>) {
    check(target.definingClass == owner)
    hidePreferencesEarly(keys)
}

/** Independent helper per patch. Preserve managed prefs, skip off-the-record profiles. */
internal fun installProfileDefaults(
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
    val body = values.mapIndexed { i, (key, value) ->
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
