package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference

/** Override one existing cached flag read at its audited consumer. Replacing
 * both invoke and move-result retains the stock enabled/disabled paths,
 * including transition-completion callbacks and fullscreen handling. */
private fun overrideFlagRead(target: MutableMethod, field: String, enabled: Boolean) {
    val impl = checkNotNull(target.implementation)
    val insns = impl.instructions
    val sites = target.invokes("Lybc;", "a", "Z", emptyList()).filter { i ->
        if (i == 0 || i + 1 >= insns.size) false else {
            val load = insns[i - 1]
            val ref = (load as? ReferenceInstruction)?.reference as? FieldReference
            val reg = load as? OneRegisterInstruction
            val call = insns[i] as FiveRegisterInstruction
            load.opcode == Opcode.SGET_OBJECT && ref?.definingClass == "Lsq3;" &&
                ref.name == field && ref.type == "Lybc;" &&
                call.registerCount == 1 && reg?.registerA == call.registerC &&
                insns[i + 1].opcode == Opcode.MOVE_RESULT
        }
    }
    check(sites.size == 1) { "Feature consumer fingerprint changed: " + target.name + "/" + field }
    val i = sites.single()
    val result = (insns[i + 1] as OneRegisterInstruction).registerA
    check(result in 0..15)
    impl.replaceInstruction(i, BuilderInstruction10x(Opcode.NOP))
    impl.replaceInstruction(i + 1, BuilderInstruction11n(Opcode.CONST_4, result, if (enabled) 1 else 0))
}

@Suppress("unused")
val disableTabTransitionAnimations = patch(
    name = "Disable tab transition animations",
    description = "Uses Chromium's non-animated tab-list transition path (ShowTabListAnimations). Does not disable system or web animations.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        // The APK's sq3.s3 is initialized with ShowTabListAnimations.
        val target = method("Ley8;", "s", "V", listOf("Z"))
        check(checkNotNull(target.implementation).registerCount == 15)
        overrideFlagRead(target, "s3", false)
        println("[Disable tab transition animations] ShowTabListAnimations consumer forced off")
    }
}

@Suppress("unused")
val keepBrowserControlsVisible = patch(
    name = "Keep browser panels visible on scroll",
    description = "Enables the existing AndroidToolbarScrollAblation path for browser controls. Keeps explicit fullscreen and other stock constraints.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        // sq3.G3 is AndroidToolbarScrollAblation. pz2.A checks explicit
        // fullscreen first, then this flag selects SHOWN rather than BOTH.
        val target = method("Lpz2;", "A", "V", emptyList())
        check(checkNotNull(target.implementation).registerCount == 2 &&
            target.invokes("Lwy2;", "t", "V", listOf("I")).size == 1)
        overrideFlagRead(target, "G3", true)
        println("[Keep browser panels visible on scroll] Toolbar scroll-ablation consumer enabled")
    }
}

@Suppress("unused")
val hideEmptyAppearanceCategory = patch(
    name = "Hide empty appearance category",
    description = "Removes the general_section header from the visible preference list only when no visible preference follows it before the next category. Keeps all preference objects and nonempty categories.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val owner = "Lq0f;"
        val list = "Ljava/util/ArrayList;"
        val category = "Landroidx/preference/PreferenceCategory;"
        val group = "Lm0f;"
        // I() obtains the completed visible snapshot from D(group) and stores
        // it in the adapter. D() is recursive and can also be edited by other
        // selected patches. Hook only the outer call, not its return registers.
        val target = method(owner, "I", "V", emptyList())
        val impl = checkNotNull(target.implementation)
        val sites = target.invokes(owner, "D", list, listOf(group))
        check(sites.size == 1) { "Expected one visible-list call in q0f.I; found " + sites.size }
        val index = sites.single()
        val insns = impl.instructions
        check(index + 2 < insns.size && insns[index + 1].opcode == Opcode.MOVE_RESULT_OBJECT) {
            "q0f.I visible-list result is missing"
        }
        val result = (insns[index + 1] as OneRegisterInstruction).registerA
        val store = insns[index + 2]
        val field = (store as? ReferenceInstruction)?.reference as? FieldReference
        val registers = store as? com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
        check(store.opcode == Opcode.IPUT_OBJECT && field?.definingClass == owner &&
            field.type == list && registers?.registerA == result) {
            "q0f.I visible-list result is not stored in the adapter"
        }
        val clazz = mutableClassDefBy(owner)
        val name = "tvgHideEmptyGeneralCategory"
        check(clazz.methods.none { it.name == name })
        val args = listOf(owner, group)
        val helper = MutableMethod(ImmutableMethod(
            owner, name, args.map { ImmutableMethodParameter(it, emptySet(), null) },
            list, 0x000a, emptySet(), emptySet(),
            ImmutableMethodImplementation(7, listOf(
                com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
                ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0)),
                emptyList(), emptyList())
        ))
        // res/3Cm.xml has flat sibling categories and settings. Process
        // the flattened visible snapshot backwards. Do not remove any
        // category other than general_section; never alter persistence.
        helper.addInstructionsWithLabels(0, """
            invoke-virtual {p0, p1}, $owner->D($group)$list
            move-result-object p0
            if-eqz p0, :done
            invoke-virtual {p0}, $list->size()I
            move-result v0
            add-int/lit8 v0, v0, -0x1
            const/4 v1, 0x0
            :loop
            if-ltz v0, :done
            invoke-virtual {p0, v0}, $list->get(I)Ljava/lang/Object;
            move-result-object v2
            instance-of v3, v2, $category
            if-eqz v3, :content
            if-nez v1, :next_category
            check-cast v2, $PREF
            iget-object v3, v2, $PREF->G:Ljava/lang/String;
            const-string v4, "general_section"
            invoke-virtual {v4, v3}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
            move-result v3
            if-eqz v3, :next_category
            invoke-virtual {p0, v0}, $list->remove(I)Ljava/lang/Object;
            :next_category
            const/4 v1, 0x0
            goto :next
            :content
            const/4 v1, 0x1
            :next
            add-int/lit8 v0, v0, -0x1
            goto :loop
            :done
            return-object p0
        """.trimIndent())
        check(clazz.methods.add(helper))
        target.replaceInvoke(index, ImmutableMethodReference(owner, name, args, list))
        println("[Hide empty appearance category] Final adapter snapshot filtered at q0f.I")
    }
}
