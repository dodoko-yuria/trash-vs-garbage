package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference

private const val ROW = "Landroid/view/View;"
private const val MARGINS = "Landroid/view/ViewGroup\$MarginLayoutParams;"
private const val PARAMS = "Landroid/view/ViewGroup\$LayoutParams;"
private const val RECYCLER = "Landroidx/recyclerview/widget/RecyclerView;"
private const val MAIN_DECORATION = "Lryg;"
private const val DETAIL_DECORATION = "Lam4;"
private const val ROW_STYLE = "Lxl4;"
private val offsetArgs = listOf("Landroid/graphics/Rect;", ROW, RECYCLER, "Lttf;")
private val rowArgs = listOf(ROW, MARGINS, "I", "I")
private const val ROW_HELPER = "tvgFullWidthRow"

/**
 * Brave 1.100.59: ryg.g assigns main settings margins every decoration pass.
 * am4.g/h use dm4.b for detail settings, also during drawing. Intercept
 * those calls, not shared dm4.b: unrelated dialogs also use that routine.
 * No global dimension changes, no layout/animation/toolbar hooks.
 */
@Suppress("unused")
val fullWidthSettings = patch(
    name = "Full-width settings",
    description = "Expands settings rows and category headers to the pane edges with 16dp content padding. Keeps vertical spacing and the toolbar.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults)
    execute {
        val main = method(MAIN_DECORATION, "g", "V", offsetArgs)
        val impl = checkNotNull(main.implementation)
        check(impl.registerCount == 5 && (main.accessFlags and 8) == 0)
        val sites = main.invokes(MARGINS, "setMargins", "V", List(4) { "I" })
        check(sites.size == 1) { "Main settings row margins changed" }
        val index = sites.single()
        val margins = impl.instructions[index] as FiveRegisterInstruction
        val apply = impl.instructions[index + 1] as FiveRegisterInstruction
        val applyRef = (apply as ReferenceInstruction).reference as MethodReference
        check(margins.registerCount == 5 && margins.registerC == 1 &&
            margins.registerD == 3 && margins.registerE == 0 &&
            margins.registerF == 4 && margins.registerG == 0 &&
            apply.opcode == Opcode.INVOKE_VIRTUAL && apply.registerCount == 2 &&
            apply.registerC == 2 && apply.registerD == 1 &&
            applyRef.definingClass == ROW && applyRef.name == "setLayoutParams" &&
            applyRef.returnType == "V" && applyRef.parameterTypes.map { it.toString() } == listOf(PARAMS))

        // 16dp is the stock settings horizontal dimension (0x7f080c29).
        // Avoid redundant requestLayout calls when a recycled row is already correct.
        val shared = widthHelper(MAIN_DECORATION, ROW_HELPER, rowArgs, 9, 0x0009, """
            iget v0, p1, ${MARGINS}->leftMargin:I
            if-nez v0, :change_margins
            iget v0, p1, ${MARGINS}->rightMargin:I
            if-nez v0, :change_margins
            invoke-virtual {p1}, ${MARGINS}->getMarginStart()I
            move-result v0
            if-nez v0, :change_margins
            invoke-virtual {p1}, ${MARGINS}->getMarginEnd()I
            move-result v0
            if-nez v0, :change_margins
            iget v0, p1, ${MARGINS}->topMargin:I
            if-ne v0, p2, :change_margins
            iget v0, p1, ${MARGINS}->bottomMargin:I
            if-ne v0, p3, :change_margins
            iget v0, p1, ${PARAMS}->width:I
            const/4 v1, -0x1
            if-eq v0, v1, :padding
            :change_margins
            const/4 v0, 0x0
            invoke-virtual {p1, v0, p2, v0, p3}, ${MARGINS}->setMargins(IIII)V
            invoke-virtual {p1, v0}, ${MARGINS}->setMarginStart(I)V
            invoke-virtual {p1, v0}, ${MARGINS}->setMarginEnd(I)V
            const/4 v1, -0x1
            iput v1, p1, ${PARAMS}->width:I
            invoke-virtual {p0, p1}, ${ROW}->setLayoutParams(${PARAMS})V
            :padding
            invoke-virtual {p0}, ${ROW}->getResources()Landroid/content/res/Resources;
            move-result-object v0
            const v1, 0x7f080c29
            invoke-virtual {v0, v1}, Landroid/content/res/Resources;->getDimensionPixelSize(I)I
            move-result v1
            invoke-virtual {p0}, ${ROW}->getPaddingStart()I
            move-result v0
            if-ne v0, v1, :change_padding
            invoke-virtual {p0}, ${ROW}->getPaddingEnd()I
            move-result v0
            if-eq v0, v1, :done
            :change_padding
            invoke-virtual {p0}, ${ROW}->getPaddingTop()I
            move-result v2
            invoke-virtual {p0}, ${ROW}->getPaddingBottom()I
            move-result v3
            invoke-virtual {p0, v1, v2, v1, v3}, ${ROW}->setPaddingRelative(IIII)V
            :done
            return-void
        """.trimIndent())
        check(mutableClassDefBy(MAIN_DECORATION).methods.add(shared))

        // Replace the exact setMargins + setLayoutParams pair, retaining stock top/bottom.
        impl.replaceInstruction(index, BuilderInstruction35c(
            Opcode.INVOKE_STATIC, 4, 2, 1, 0, 0, 0,
            ImmutableMethodReference(MAIN_DECORATION, ROW_HELPER, rowArgs, "V")
        ))
        impl.replaceInstruction(index + 1, BuilderInstruction10x(Opcode.NOP))

        val detailArgs = listOf(ROW, ROW_STYLE)
        val detailName = "tvgFullWidthDetail"
        val detail = widthHelper(DETAIL_DECORATION, detailName, detailArgs, 9, 0x000a, """
            # The original g() overwrites its RecyclerView parameter (v3).
            # Derive the nearest RecyclerView from the original View argument.
            # This also handles nested rows on the h() drawing path.
            invoke-virtual {p0}, ${ROW}->getParent()Landroid/view/ViewParent;
            move-result-object v0
            :parent_loop
            if-eqz v0, :stock
            instance-of v1, v0, ${RECYCLER}
            if-nez v1, :found_recycler
            instance-of v1, v0, ${ROW}
            if-eqz v1, :stock
            check-cast v0, ${ROW}
            invoke-virtual {v0}, ${ROW}->getParent()Landroid/view/ViewParent;
            move-result-object v0
            goto :parent_loop
            :found_recycler
            check-cast v0, ${RECYCLER}
            invoke-virtual {v0}, ${ROW}->getId()I
            move-result v0
            const v1, 0x7f010d41
            if-ne v0, v1, :stock
            invoke-virtual {p0}, ${ROW}->getLayoutParams()${PARAMS}
            move-result-object v0
            instance-of v1, v0, ${MARGINS}
            if-eqz v1, :stock
            check-cast v0, ${MARGINS}
            sget-object v1, ${ROW_STYLE}->i:${ROW_STYLE}
            if-eq p1, v1, :unchanged_vertical
            iget v2, p1, ${ROW_STYLE}->c:I
            iget v3, p1, ${ROW_STYLE}->d:I
            invoke-static {p0, v0, v2, v3}, ${MAIN_DECORATION}->${ROW_HELPER}(${ROW}${MARGINS}II)V
            iget v2, p1, ${ROW_STYLE}->g:I
            const/4 v1, -0x1
            if-eq v2, v1, :done
            invoke-virtual {p0}, ${ROW}->getMinimumHeight()I
            move-result v1
            if-eq v1, v2, :done
            invoke-virtual {p0, v2}, ${ROW}->setMinimumHeight(I)V
            goto :done
            :unchanged_vertical
            iget v2, v0, ${MARGINS}->topMargin:I
            iget v3, v0, ${MARGINS}->bottomMargin:I
            invoke-static {p0, v0, v2, v3}, ${MAIN_DECORATION}->${ROW_HELPER}(${ROW}${MARGINS}II)V
            :done
            return-void
            :stock
            invoke-static {p0, p1}, Ldm4;->b(${ROW}${ROW_STYLE})V
            return-void
        """.trimIndent())
        check(mutableClassDefBy(DETAIL_DECORATION).methods.add(detail))
        val ref = ImmutableMethodReference(DETAIL_DECORATION, detailName, detailArgs, "V")
        val offsets = method(DETAIL_DECORATION, "g", "V", offsetArgs)
        val draw = method(DETAIL_DECORATION, "h", "V", listOf("Landroid/graphics/Canvas;", RECYCLER, "Lttf;"))
        listOf(offsets to 5, draw to 10).forEach { (target, registers) ->
            val body = checkNotNull(target.implementation)
            check(body.registerCount == registers && (target.accessFlags and 8) == 0)
            val calls = body.instructions.mapIndexedNotNull { i, insn ->
                val call = (insn as? ReferenceInstruction)?.reference as? MethodReference
                i.takeIf { insn.opcode == Opcode.INVOKE_STATIC &&
                    insn is FiveRegisterInstruction && insn.registerCount == 2 &&
                    call?.definingClass == "Ldm4;" && call.name == "b" &&
                    call.returnType == "V" && call.parameterTypes.map { it.toString() } == listOf(ROW, ROW_STYLE) }
            }
            check(calls.size == 1) { "Detail settings row margins changed: ${target.name}" }
            val i = calls.single()
            val old = body.instructions[i] as FiveRegisterInstruction
            val expected = if (registers == 5) 2 to 0 else 4 to 5
            check(old.registerC == expected.first && old.registerD == expected.second)
            // Exact original two-argument register list and descriptor.
            // Never consume an additional caller register.
            target.replaceInvoke(i, ref)
        }
        println("[Full-width settings] Main and detail row margins cleared; 16dp content inset retained")
    }
}

private fun widthHelper(
    owner: String, name: String, args: List<String>, registers: Int, flags: Int, code: String
): MutableMethod {
    val clazz = mutableClassDefBy(owner)
    check(clazz.methods.none { it.name == name })
    return MutableMethod(ImmutableMethod(
        owner, name, args.map { ImmutableMethodParameter(it, emptySet(), null) },
        "V", flags, emptySet(), emptySet(),
        ImmutableMethodImplementation(registers,
            listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())
    )).apply { addInstructionsWithLabels(0, code) }
}
