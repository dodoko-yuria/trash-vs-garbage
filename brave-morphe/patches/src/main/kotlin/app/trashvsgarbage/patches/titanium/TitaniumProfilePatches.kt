package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference

private const val PROFILE = "Lorg/chromium/chrome/browser/profiles/Profile;"
private const val MANAGER = "Lorg/chromium/chrome/browser/profiles/ProfileManager;"
private const val PREFS = "Lorg/chromium/components/prefs/PrefService;"
private const val PREF = "Landroidx/preference/Preference;"

private val titaniumProfileWrites = linkedMapOf<String, List<Pair<String, Boolean>>>()
private val titaniumSharedProfileDefaults = patch {
    execute { titaniumProfileWrites.clear() }
    finalize {
        try {
            val values = titaniumProfileWrites.values.toList().asReversed().flatten().distinct()
            if (values.isNotEmpty()) {
                applyTitaniumProfileDefaults("tvgSelectedProfileDefaults", values)
                println("[TVG/Titanium] Profile defaults: installed ${values.size} static preference write(s); managed and off-the-record checks retained")
            }
        } finally {
            titaniumProfileWrites.clear()
        }
    }
}

@Suppress("unused")
val titaniumDisableTranslate = patch(
    name = "Titanium: Disable Translate",
    description = "Functionally disables Chromium page translation by setting its profile preference and blocking the tab translation gate. Hides translation controls but keeps language selection. Managed preferences remain under policy control. For UI-only hiding of the menu action use Hide Translate (menu); Hide Languages (settings) hides the entire Languages entry without disabling translation.",
    default = false
) {
    category("Privacy and debloat")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumSharedProfileDefaults)
    execute {
        val gate = Fingerprint(
            definingClass = if (isTitanium159()) titanium159Ref("Lmph;", "Loph;") else "Leoh;", name = "d", returnType = "Z",
            parameters = listOf("Lorg/chromium/chrome/browser/tab/Tab;"),
            strings = listOf("translate.enabled")
        ).method
        check(checkNotNull(gate.implementation).registerCount == 5 && (gate.accessFlags and 8) == 0)
        gate.addInstructions(0, "const/4 v0, 0x0\nreturn v0")
        titaniumProfileDefaults("tvgDisableTranslate", listOf("translate.enabled" to false))
        val setter = Fingerprint(
            definingClass = PREFS, name = "f", returnType = "V",
            parameters = listOf("Ljava/lang/String;", "Z")
        ).method
        check(checkNotNull(setter.implementation).registerCount == 5 && (setter.accessFlags and 8) == 0)
        setter.addInstructionsWithLabels(0, """
            if-eqz p2, :original
            const-string v0, "translate.enabled"
            invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
            move-result v0
            if-eqz v0, :original
            const/4 p2, 0x0
        """.trimIndent(), ExternalLabel("original", 0))
        hideTitaniumPreferences("translate", listOf("translate_switch",
            "translation_settings_section", "translation_advanced_settings_section",
            "translate_settings_target_language", "translate_settings_always_languages",
            "translate_settings_never_languages"))
    }
}

@Suppress("unused")
val titaniumDisableSync = patch(
    name = "Titanium: Disable Sync",
    description = "Sets Chromium sync.managed and disables automatic opening of synced tab groups. Does not remove SyncService, account services, local bookmarks or history.",
    default = false
) {
    category("Privacy and debloat")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumSharedProfileDefaults)
    execute {
        titaniumProfileDefaults("tvgDisableSync", listOf(
            "sync.managed" to true, "auto_open_synced_tab_groups" to false
        ))
        // The account row is not exclusively a sync control in Titanium.
        // Leave sign-in and Google Services rows intact.
    }
}

/** Titanium uses Profile.i() for OTR and Profile.h() for a nonzero native
 * pointer, unlike Brave's obfuscated API. Preserve managed prefs and never
 * recreate services. Selected defaults share one profile callback. */
private fun titaniumProfileDefaults(name: String, values: List<Pair<String, Boolean>>) {
    check(name !in titaniumProfileWrites)
    check(values.all { (key, value) -> titaniumProfileWrites.values.flatten().none { it.first == key && it.second != value } }) {
        "Conflicting Titanium profile defaults"
    }
    titaniumProfileWrites[name] = values
}

private fun applyTitaniumProfileDefaults(name: String, values: List<Pair<String, Boolean>>) {
    val callback = Fingerprint(
        definingClass = MANAGER, name = "onProfileAdded", returnType = "V",
        parameters = listOf(PROFILE)
    ).method
    check(checkNotNull(callback.implementation).registerCount == 3 && (callback.accessFlags and 8) != 0)
    val profile = classDefBy(PROFILE)
    check(profile.fields.any { it.name == "a" &&
        it.type == "Lorg/chromium/chrome/browser/profiles/OtrProfileId;" } &&
        profile.fields.any { it.name == "b" && it.type == "J" })
    val otr = Fingerprint(definingClass = PROFILE, name = "i", returnType = "Z",
        parameters = emptyList()).method
    val alive = Fingerprint(definingClass = PROFILE, name = "h", returnType = "Z",
        parameters = emptyList()).method
    check(checkNotNull(otr.implementation).registerCount == 1 &&
        checkNotNull(alive.implementation).registerCount == 5)
    val profileGetter = if (isTitanium159()) titanium159Ref("Lj4i;", "Ll4i;") else "Lo2i;"
    val getter = Fingerprint(definingClass = profileGetter, name = "b", returnType = PREFS,
        parameters = listOf("Lorg/chromium/content_public/browser/BrowserContextHandle;")).method
    check(checkNotNull(getter.implementation).registerCount == 2 && (getter.accessFlags and 8) != 0)
    val clazz = mutableClassDefBy(MANAGER)
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(
        MANAGER, name, listOf(ImmutableMethodParameter(PROFILE, emptySet(), null)),
        "V", 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(4,
            listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())
    ))
    val init = """
        if-eqz p0, :done
        invoke-virtual {p0}, ${PROFILE}->i()Z
        move-result v0
        if-nez v0, :done
        invoke-virtual {p0}, ${PROFILE}->h()Z
        move-result v0
        if-eqz v0, :done
        invoke-static {p0}, ${profileGetter}->b(Lorg/chromium/content_public/browser/BrowserContextHandle;)${PREFS}
        move-result-object v0
        if-eqz v0, :done
    """.trimIndent()
    val body = values.mapIndexed { i, (key, value) ->
        val externalGuard = if (key == "autofill.using_virtual_view_structure" && value) """
            const-string v1, "autofill.third_party_password_managers_allowed"
            invoke-virtual {v0, v1}, ${PREFS}->b(Ljava/lang/String;)Z
            move-result v2
            if-eqz v2, :next_$i
        """.trimIndent() else ""
        val branch = if (value) "if-nez" else "if-eqz"
        val constant = if (value) "0x1" else "0x0"
        """
            $externalGuard
            const-string v1, "$key"
            invoke-virtual {v0, v1}, ${PREFS}->e(Ljava/lang/String;)Z
            move-result v2
            if-nez v2, :next_$i
            invoke-virtual {v0, v1}, ${PREFS}->b(Ljava/lang/String;)Z
            move-result v2
            $branch v2, :next_$i
            const/4 v2, $constant
            invoke-virtual {v0, v1, v2}, ${PREFS}->f(Ljava/lang/String;Z)V
            :next_$i
            nop
        """.trimIndent()
    }.joinToString("\n")
    helper.addInstructionsWithLabels(0, "$init\n$body\n:done\nreturn-void")
    check(clazz.methods.add(helper))
    callback.addInstructions(0, "invoke-static {p0}, ${MANAGER}->${name}(${PROFILE})V")
}

/** Filter the visible preference list, retaining real preferences and all
 * listeners. The only modified boolean read is the audited adapter read.
 * Chained wrappers let independent future key filters coexist. */
internal fun hideTitaniumPreferences(suffix: String, keys: List<String>, mainSettingsOnly: Boolean = false) {
    val v159 = isTitanium159()
    val adapter = if (v159) titanium159Ref("Ll7c;", "Ln7c;") else "Lj7c;"
    val group = if (v159) titanium159Ref("Lh7c;", "Lj7c;") else "Lf7c;"
    val lookupName = if (v159) "k0" else "i0"
    val pref = classDefBy(PREF)
    check(pref.fields.any { it.name == "D" && it.type == "Ljava/lang/String;" && (it.accessFlags and 1) != 0 } &&
        pref.fields.any { it.name == "P" && it.type == "Z" && (it.accessFlags and 1) != 0 })
    val target = Fingerprint(
        definingClass = adapter, name = if (v159) "z" else "x", returnType = "Ljava/util/ArrayList;",
        parameters = listOf(group)
    ).method
    val impl = checkNotNull(target.implementation)
    check(impl.registerCount == 15)
    val sites = impl.instructions.mapIndexedNotNull { i, op ->
        val field = (op as? ReferenceInstruction)?.reference as? FieldReference
        val call = (op as? ReferenceInstruction)?.reference as? MethodReference
        i.takeIf { (op.opcode == Opcode.IGET_BOOLEAN &&
            field?.definingClass == PREF && field.name == "P" && field.type == "Z") ||
            (op.opcode == Opcode.INVOKE_STATIC && call?.definingClass == adapter &&
                call.name.startsWith("tvgVisible_") && call.returnType == "Z" &&
                call.parameterTypes.map { p -> p.toString() } == listOf(PREF)) }
    }
    check(sites.size == 1)
    val i = sites.single()
    val old = impl.instructions[i]
    val previous = ((old as? ReferenceInstruction)?.reference as? MethodReference)?.name
    val fallback = if (previous == null) {
        check((old as TwoRegisterInstruction).registerA == 9 && old.registerB == 8)
        "iget-boolean v0, p0, ${PREF}->P:Z"
    } else {
        check((old as FiveRegisterInstruction).registerCount == 1 && old.registerC == 8)
        "invoke-static {p0}, ${adapter}->${previous}(${PREF})Z\nmove-result v0"
    }
    val name = "tvgVisible_$suffix"
    val clazz = mutableClassDefBy(adapter)
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(
        adapter, name, listOf(ImmutableMethodParameter(PREF, emptySet(), null)),
        "Z", 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(3, listOf(
            com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
            com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x(Opcode.RETURN, 0)
        ), emptyList(), emptyList())
    ))
    val tests = keys.distinct().joinToString("\n") { key ->
        """
            const-string v0, "$key"
            invoke-virtual {v0, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
            move-result v0
            if-nez v0, :matched
        """.trimIndent()
    }
    // The main preference screen in Qx.xml contains both unique section
    // markers as direct siblings. The parent lookup does not depend on
    // their visibility, and leaves matching keys on other screens alone.
    val scope = if (mainSettingsOnly) {
        check(pref.fields.any { it.name == "b0" && it.type == group && (it.accessFlags and 1) != 0 })
        val lookup = Fingerprint(definingClass = group, name = lookupName,
            returnType = PREF, parameters = listOf("Ljava/lang/CharSequence;")).method
        check((lookup.accessFlags and 1) != 0)
        """
            iget-object v1, p0, ${PREF}->b0:${group}
            if-eqz v1, :fallback
            const-string v0, "basics_section"
            invoke-virtual {v1, v0}, ${group}->${lookupName}(Ljava/lang/CharSequence;)${PREF}
            move-result-object v0
            if-eqz v0, :fallback
            const-string v0, "advanced_section"
            invoke-virtual {v1, v0}, ${group}->${lookupName}(Ljava/lang/CharSequence;)${PREF}
            move-result-object v0
            if-eqz v0, :fallback
        """.trimIndent()
    } else ""
    helper.addInstructionsWithLabels(0, """
        iget-boolean v0, p0, ${PREF}->P:Z
        if-eqz v0, :hidden
        iget-object v1, p0, ${PREF}->D:Ljava/lang/String;
        $tests
        goto :fallback
        :matched
        $scope
        :hidden
        const/4 v0, 0x0
        return v0
        :fallback
        $fallback
        return v0
    """.trimIndent())
    check(clazz.methods.add(helper))
    impl.replaceInstruction(i, BuilderInstruction35c(
        Opcode.INVOKE_STATIC, 1, 8, 0, 0, 0, 0,
        ImmutableMethodReference(adapter, name, listOf(PREF), "Z")))
    if (previous == null) target.addInstructions(i + 1, "move-result v9")
    println("[TVG/Titanium] Settings visibility: filter=$suffix, mainOnly=$mainSettingsOnly, keys=${keys.distinct().joinToString()}")
}

/** Disable password saving and prefer the existing platform autofill
 * implementation. Never clear the password database or spoof availability.
 * Leave payments, addresses and the external provider chooser intact. */
@Suppress("unused")
val titaniumDisablePasswordManager = patch(
    name = "Titanium: Disable built-in password manager",
    description = "Functionally disables built-in password saving, prefers Android Autofill if permitted and hides the Autofill and passwords entry. Existing passwords are not erased. For UI-only hiding use Hide Autofill and passwords (settings) or Hide Passwords and autofill menu; those do not change the selected autofill provider.",
    default = true
) {
    category("Privacy and debloat")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumSharedProfileDefaults)
    execute {
        val provider = Fingerprint(
            definingClass = "Lorg/chromium/chrome/browser/autofill/AutofillClientProviderUtils;",
            name = "getAndroidAutofillFrameworkAvailability", returnType = "I",
            parameters = listOf(PREFS),
            strings = listOf("autofill.third_party_password_managers_allowed",
                "autofill.using_virtual_view_structure")
        ).method
        check(checkNotNull(provider.implementation).registerCount == 5 &&
            (provider.accessFlags and 8) != 0)
        val settings = Fingerprint(
            definingClass = "Lorg/chromium/chrome/browser/autofill/settings/AutofillAndPasswordsFragment;",
            name = if (isTitanium159()) "P1" else "N1", returnType = "V",
            parameters = listOf("Ljava/lang/String;", "Landroid/os/Bundle;"),
            strings = listOf("autofill_and_passwords_gpm", "autofill_and_passwords_settings")
        ).method
        check(checkNotNull(settings.implementation).registerCount == 10)
        titaniumProfileDefaults("tvgExternalPasswordManager", listOf(
            "credentials_enable_service" to false,
            "autofill.using_virtual_view_structure" to true
        ))
        hideTitaniumPreferences("passwordManager", listOf("autofill_and_passwords_gpm", "autofill_and_passwords"))

        // Do not block unrelated preferences or administrator-controlled values.
        val setter = Fingerprint(definingClass = PREFS, name = "f",
            returnType = "V", parameters = listOf("Ljava/lang/String;", "Z")).method
        check(checkNotNull(setter.implementation).registerCount == 5 &&
            (setter.accessFlags and 8) == 0)
        setter.addInstructionsWithLabels(0, """
            if-eqz p2, :original
            const-string v0, "credentials_enable_service"
            invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
            move-result v0
            if-eqz v0, :original
            invoke-virtual {p0, p1}, ${PREFS}->e(Ljava/lang/String;)Z
            move-result v0
            if-nez v0, :original
            const/4 p2, 0x0
        """.trimIndent(), ExternalLabel("original", 0))
    }
}
