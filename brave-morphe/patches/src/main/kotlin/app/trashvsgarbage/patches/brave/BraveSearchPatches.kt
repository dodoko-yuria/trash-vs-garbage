package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference

private const val MODEL = "Lorg/chromium/ui/modelutil/PropertyModel;"
private const val SEARCH = "Lqbh;"
private const val VIEW = "Landroid/view/View;"

@Suppress("unused")
val hideTabSearch = patch(
    name = "Hide tab search",
    description = "Disables both Hub search visibility properties at the model level, preserving stock layout transitions.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val setter = method(MODEL, "o", "V", listOf("Lebf;", "Z"))
        check(checkNotNull(setter.implementation).registerCount == 6 &&
            (setter.accessFlags and 8) == 0)
        setter.addInstructionsWithLabels(0, """
            sget-object v0, Lj09;->d:Lebf;
            if-eq p1, v0, :hide
            sget-object v0, Lj09;->f:Lebf;
            if-ne p1, v0, :original
            :hide
            const/4 p2, 0x0
        """.trimIndent(), ExternalLabel("original", 0))
        println("[Hide tab search] Search model properties forced off; original binder retained")
    }
}

@Suppress("unused")
val hideSettingsSearch = patch(
    name = "Hide settings search",
    description = "Removes the settings search menu and forces the original search-view visibility calls to GONE. No receiver hooks at returns.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val create = method("Lx9h;", "b", "V", listOf("Landroid/view/Menu;", "Luo3;", "Lw9h;"))
        val prepare = method("Lx9h;", "d", "V", listOf("Landroid/view/Menu;", "Lw9h;"))
        val update = method(SEARCH, "H", "V", emptyList())
        val init = method(SEARCH, "r", "V", listOf("Landroid/os/Bundle;"))
        check(checkNotNull(create.implementation).registerCount == 6 &&
            (create.accessFlags and 8) != 0 &&
            checkNotNull(create.implementation).instructions.any {
                (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f0109bc
            } && checkNotNull(prepare.implementation).registerCount == 4 &&
            (prepare.accessFlags and 8) != 0)
        check(checkNotNull(update.implementation).registerCount == 2 &&
            checkNotNull(init.implementation).registerCount == 14)
        val updates = update.invokes(VIEW, "setVisibility", "V", listOf("I"))
        check(updates.size == 1) { "Settings search H fingerprint changed" }
        val original = checkNotNull(init.implementation).instructions
        val initial = init.invokes(VIEW, "setVisibility", "V", listOf("I")).filter { i ->
            if (i < 2) false else {
                val lookup = original[i - 2]
                val ref = (lookup as? ReferenceInstruction)?.reference as? MethodReference
                val result = original[i - 1] as? OneRegisterInstruction
                val call = original[i] as? FiveRegisterInstruction
                lookup.opcode == Opcode.INVOKE_VIRTUAL && ref?.definingClass == SEARCH &&
                    ref.name == "k" && ref.returnType == VIEW &&
                    ref.parameterTypes.map { it.toString() } == listOf("I") &&
                    original[i - 1].opcode == Opcode.MOVE_RESULT_OBJECT &&
                    result?.registerA == 3 && call?.registerC == 3
            }
        }
        check(initial.size == 1) { "Settings search initial visibility fingerprint changed" }
        val clazz = mutableClassDefBy(SEARCH)
        val name = "tvgHideSearchView"
        val args = listOf(VIEW, "I")
        check(clazz.methods.none { it.name == name })
        val helper = MutableMethod(ImmutableMethod(
            SEARCH, name, args.map { ImmutableMethodParameter(it, emptySet(), null) },
            "V", 0x000a, emptySet(), emptySet(),
            ImmutableMethodImplementation(2, listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())
        ))
        // Both argument registers match the original invoke. The integer can
        // safely be replaced inside the new frame without changing caller state.
        helper.addInstructions(0, """
            const/16 p1, 0x8
            invoke-virtual {p0, p1}, $VIEW->setVisibility(I)V
        """.trimIndent())
        check(clazz.methods.add(helper))
        val ref = ImmutableMethodReference(SEARCH, name, args, "V")
        update.replaceInvoke(updates.single(), ref)
        init.replaceInvoke(initial.single(), ref)
        create.addInstructions(0, "return-void")
        prepare.addInstructions(0, """
            const v0, 0x7f0109bc
            invoke-interface {p0, v0}, Landroid/view/Menu;->removeItem(I)V
        """.trimIndent())
        println("[Hide settings search] Original visibility calls replaced; qbh.G and return registers untouched")
    }
}
