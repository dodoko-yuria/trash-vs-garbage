package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

/** Titanium 158.0.8127.107: all theme, site-menu and WebContents
 * consumers use this feature query. Override exactly one flag. */
@Suppress("unused")
val titaniumDarkenWebsites = patch(
    name = "Titanium: Enable Darken Website checkbox",
    description = "Enables the stock website-darkening checkbox in Theme settings and its existing site controls. Preserves the user's choice.",
    default = false
) {
    category("Appearance")
    compatibleWith(titaniumCompatibility158And159)
    execute {
        val target = Fingerprint(
            definingClass = if (isTitanium159()) titanium159Ref("Lar5;", "Lcr5;") else "Ler5;",
            name = "j",
            returnType = "Z",
            parameters = listOf("Ljava/lang/String;")
        ).method
        val impl = checkNotNull(target.implementation)
        check(impl.registerCount == 4 && (target.accessFlags and 8) == 0 &&
            impl.instructions.count {
                val r = (it as? ReferenceInstruction)?.reference as? MethodReference
                it.opcode == Opcode.INVOKE_STATIC &&
                    r?.definingClass == "LJ/N;" && r.name == "ZJO" &&
                    r.returnType == "Z" &&
                    r.parameterTypes.map { p -> p.toString() } == listOf("I", "J", "Ljava/lang/Object;")
            } == 1) { "Titanium feature query fingerprint changed" }
        target.addInstructionsWithLabels(0, """
            const-string v0, "DarkenWebsitesCheckboxInThemesSetting"
            invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
            move-result v0
            if-eqz v0, :original
            const/4 v0, 0x1
            return v0
        """.trimIndent(), ExternalLabel("original", 0))
    }
}

/** Titanium 158.0.8127.107: sk2.E3 is AndroidToolbarScrollAblation.
 * kx1.A selects the browser controls constraint; its initial fullscreen
 * branch still selects HIDDEN. Replace only this consumer's flag result. */
@Suppress("unused")
val titaniumPersistentPanels = patch(
    name = "Titanium: Keep Browser Panels Visible",
    description = "Keeps browser controls visible when scrolling, retaining the existing fullscreen constraints.",
    default = false
) {
    category("Appearance")
    compatibleWith(titaniumCompatibility158And159)
    execute {
        val v159 = isTitanium159()
        val target = Fingerprint(
            definingClass = if (v159) titanium159Ref("Lcx1;", "Lbx1;") else "Lkx1;",
            name = "A",
            returnType = "V",
            parameters = emptyList()
        ).method
        val impl = checkNotNull(target.implementation)
        val insns = impl.instructions
        check(impl.registerCount == 2 && (target.accessFlags and 8) == 0)
        check(insns.count {
            val r = (it as? ReferenceInstruction)?.reference as? MethodReference
            it.opcode == Opcode.INVOKE_VIRTUAL &&
                r?.definingClass == (if (v159) titanium159Ref("Liw1;", "Lhw1;") else "Lrw1;") && r.name == "u" &&
                r.returnType == "V" && r.parameterTypes.map { p -> p.toString() } == listOf("I")
        } == 1) { "Titanium browser controls constraint consumer changed" }
        val sites = insns.indices.filter { i ->
            if (i == 0 || i + 1 >= insns.size) false else {
                val load = insns[i - 1]
                val field = (load as? ReferenceInstruction)?.reference as? FieldReference
                val call = insns[i]
                val ref = (call as? ReferenceInstruction)?.reference as? MethodReference
                load.opcode == Opcode.SGET_OBJECT &&
                    field?.definingClass == (if (v159) titanium159Ref("Llk2;", "Lkk2;") else "Lsk2;") &&
                    field.name == (if (v159) "K3" else "E3") &&
                    field.type == (if (v159) titanium159Ref("Lzw9;", "Lbx9;") else "Lcw9;") &&
                    call.opcode == Opcode.INVOKE_VIRTUAL &&
                    ref?.definingClass == (if (v159) titanium159Ref("Lzw9;", "Lbx9;") else "Lcw9;") && ref.name == "a" &&
                    ref.returnType == "Z" && ref.parameterTypes.isEmpty() &&
                    call is FiveRegisterInstruction && call.registerCount == 1 &&
                    (load as? OneRegisterInstruction)?.registerA == call.registerC &&
                    insns[i + 1].opcode == Opcode.MOVE_RESULT
            }
        }
        check(sites.size == 1) { "Titanium toolbar scroll flag consumer changed" }
        val i = sites.single()
        val result = (insns[i + 1] as OneRegisterInstruction).registerA
        check(result == 0)
        impl.replaceInstruction(i, BuilderInstruction10x(Opcode.NOP))
        impl.replaceInstruction(i + 1, BuilderInstruction11n(Opcode.CONST_4, result, 1))
    }
}
