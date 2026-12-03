package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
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

private const val VIEW = "Landroid/view/View;"
private const val MARGINS = "Landroid/view/ViewGroup\$MarginLayoutParams;"
private const val PARAMS = "Landroid/view/ViewGroup\$LayoutParams;"
private const val RECYCLER = "Landroidx/recyclerview/widget/RecyclerView;"
private const val MAIN = "Lfyd;"
private const val DETAIL = "Led3;"
private const val STYLE = "Lbd3;"
private val offsetArgs = listOf("Landroid/graphics/Rect;", VIEW, RECYCLER, "Lswc;")
private val detailArgs = listOf(VIEW, STYLE)

/** Titanium's settings-specific decorators are instantiated by Ly6e.h.
 * Keep stock row contents, grouping, vertical spacing and backgrounds.
 * Do not change global dimensions or shared dialog styling. */
@Suppress("unused")
val titaniumFullWidthSettings = patch(
    name = "Titanium: Full-width settings",
    description = "Removes the outer horizontal row margins in the main and detail settings panes, keeping stock content padding and vertical spacing.",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    execute {
        val main = Fingerprint(
            definingClass = MAIN, name = "g", returnType = "V", parameters = offsetArgs
        ).method
        val body = checkNotNull(main.implementation)
        check(body.registerCount == 5 && (main.accessFlags and 8) == 0)
        val insns = body.instructions
        val marginCalls = insns.indices.filter { i ->
            val r = (insns[i] as? ReferenceInstruction)?.reference as? MethodReference
            insns[i].opcode == Opcode.INVOKE_VIRTUAL &&
                r?.definingClass == MARGINS && r.name == "setMargins" &&
                r.returnType == "V" && r.parameterTypes.map { it.toString() } == List(4) { "I" }
        }
        check(marginCalls.size == 1)
        val i = marginCalls.single()
        check(i >= 3 && i + 1 < insns.size)
        val call = insns[i] as FiveRegisterInstruction
        val left = insns[i - 3] as? TwoRegisterInstruction
        val right = insns[i - 1] as? TwoRegisterInstruction
        val leftField = (left as? ReferenceInstruction)?.reference as? FieldReference
        val rightField = (right as? ReferenceInstruction)?.reference as? FieldReference
        val apply = insns[i + 1] as? FiveRegisterInstruction
        val applyRef = (apply as? ReferenceInstruction)?.reference as? MethodReference
        check(call.registerCount == 5 && call.registerC == 1 &&
            call.registerD == 3 && call.registerE == 0 &&
            call.registerF == 4 && call.registerG == 0 &&
            left?.opcode == Opcode.IGET && left.registerA == 3 && left.registerB == 0 &&
            leftField?.definingClass == MAIN && leftField.name == "b" && leftField.type == "I" &&
            right?.opcode == Opcode.IGET && right.registerA == 4 && right.registerB == 1 &&
            rightField?.definingClass == MARGINS && rightField.name == "rightMargin" && rightField.type == "I" &&
            apply?.opcode == Opcode.INVOKE_VIRTUAL && apply.registerCount == 2 &&
            apply.registerC == 2 && apply.registerD == 1 &&
            applyRef?.definingClass == VIEW && applyRef.name == "setLayoutParams" &&
            applyRef.returnType == "V" && applyRef.parameterTypes.map { it.toString() } == listOf(PARAMS)
        ) { "Titanium main settings margins changed" }

        // v3 and v4 are already the original integer margin arguments.
        body.replaceInstruction(i - 3, BuilderInstruction11n(Opcode.CONST_4, 3, 0))
        body.replaceInstruction(i - 1, BuilderInstruction11n(Opcode.CONST_4, 4, 0))

        // The shared hd3.b routine is also used outside Settings. Replace
        // only its two callers within the settings-specific detail decorator.
        val clazz = mutableClassDefBy(DETAIL)
        val style = mutableClassDefBy(STYLE)
        check(listOf("c", "d", "g").all { name ->
            style.fields.any { it.name == name && it.type == "I" && (it.accessFlags and 1) != 0 }
        } && style.fields.any {
            it.name == "i" && it.type == STYLE && (it.accessFlags and 9) == 9
        }) { "Titanium detail settings style changed" }
        val helperName = "tvgDetailRowMargins"
        check(clazz.methods.none { it.name == helperName })
        val helper = MutableMethod(ImmutableMethod(
            DETAIL, helperName,
            detailArgs.map { ImmutableMethodParameter(it, emptySet(), null) },
            "V", 0x000a, emptySet(), emptySet(),
            ImmutableMethodImplementation(6,
                listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())
        ))
        helper.addInstructionsWithLabels(0, """
            sget-object v0, ${STYLE}->i:${STYLE}
            if-eq p1, v0, :done
            invoke-virtual {p0}, ${VIEW}->getLayoutParams()${PARAMS}
            move-result-object v0
            instance-of v1, v0, ${MARGINS}
            if-eqz v1, :stock
            check-cast v0, ${MARGINS}
            iget v2, p1, ${STYLE}->c:I
            iget v3, p1, ${STYLE}->d:I
            iget v1, v0, ${MARGINS}->leftMargin:I
            if-nez v1, :change
            iget v1, v0, ${MARGINS}->rightMargin:I
            if-nez v1, :change
            invoke-virtual {v0}, ${MARGINS}->getMarginStart()I
            move-result v1
            if-nez v1, :change
            invoke-virtual {v0}, ${MARGINS}->getMarginEnd()I
            move-result v1
            if-nez v1, :change
            iget v1, v0, ${MARGINS}->topMargin:I
            if-ne v1, v2, :change
            iget v1, v0, ${MARGINS}->bottomMargin:I
            if-eq v1, v3, :height
            :change
            const/4 v1, 0x0
            invoke-virtual {v0, v1, v2, v1, v3}, ${MARGINS}->setMargins(IIII)V
            invoke-virtual {v0, v1}, ${MARGINS}->setMarginStart(I)V
            invoke-virtual {v0, v1}, ${MARGINS}->setMarginEnd(I)V
            invoke-virtual {p0, v0}, ${VIEW}->setLayoutParams(${PARAMS})V
            :height
            iget v1, p1, ${STYLE}->g:I
            const/4 v0, -0x1
            if-eq v1, v0, :done
            invoke-virtual {p0}, ${VIEW}->getMinimumHeight()I
            move-result v0
            if-eq v1, v0, :done
            invoke-virtual {p0, v1}, ${VIEW}->setMinimumHeight(I)V
            :done
            return-void
            :stock
            invoke-static {p0, p1}, Lhd3;->b(${VIEW}${STYLE})V
            return-void
        """.trimIndent())
        check(clazz.methods.add(helper))
        val ref = ImmutableMethodReference(DETAIL, helperName, detailArgs, "V")
        val offsets = Fingerprint(
            definingClass = DETAIL, name = "g", returnType = "V", parameters = offsetArgs
        ).method
        val draw = Fingerprint(
            definingClass = DETAIL, name = "h", returnType = "V",
            parameters = listOf("Landroid/graphics/Canvas;", RECYCLER, "Lswc;")
        ).method
        listOf(Triple(offsets, 5, 2 to 0), Triple(draw, 10, 4 to 5)).forEach { (target, registers, expected) ->
            val impl = checkNotNull(target.implementation)
            check(impl.registerCount == registers && (target.accessFlags and 8) == 0)
            val calls = impl.instructions.mapIndexedNotNull { index, instruction ->
                val method = (instruction as? ReferenceInstruction)?.reference as? MethodReference
                index.takeIf {
                    instruction.opcode == Opcode.INVOKE_STATIC &&
                        instruction is FiveRegisterInstruction && instruction.registerCount == 2 &&
                        method?.definingClass == "Lhd3;" && method.name == "b" &&
                        method.returnType == "V" &&
                        method.parameterTypes.map { it.toString() } == detailArgs
                }
            }
            check(calls.size == 1) { "Titanium detail decorator fingerprint changed" }
            val index = calls.single()
            val old = impl.instructions[index] as FiveRegisterInstruction
            check(old.registerC == expected.first && old.registerD == expected.second)
            impl.replaceInstruction(index, BuilderInstruction35c(
                Opcode.INVOKE_STATIC, 2, old.registerC, old.registerD, 0, 0, 0, ref
            ))
        }
    }
}
