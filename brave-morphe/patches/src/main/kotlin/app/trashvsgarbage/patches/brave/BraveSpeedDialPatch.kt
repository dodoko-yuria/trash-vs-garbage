package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference

/** Remove outer margins from the inflated top-sites scroll view.
 * Keep the original wrapping grid, pitch and tile behavior.
 * Scale only the Add tile ImageView, not its hit target or label. */
@Suppress("unused")
val improveSpeedDial = patch(
    name = "Improve Speed Dial",
    description = "Removes the new-tab shortcuts' horizontal outer margins and reduces only the Add tile icon to 60%. Keeps left alignment and tile behavior.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults)
    execute {
        val ntp = "Lorg/chromium/chrome/browser/ntp/BraveNewTabPageLayout;"
        val view = "Landroid/view/View;"
        val group = "Landroid/view/ViewGroup;"
        val params = "Landroid/view/ViewGroup\$LayoutParams;"
        val margin = "Landroid/view/ViewGroup\$MarginLayoutParams;"
        val target = method(ntp, "onFinishInflate", "V", emptyList())
        val impl = checkNotNull(target.implementation)
        check(impl.registerCount == 5 &&
            impl.instructions.any {
                it.opcode == Opcode.CONST &&
                    (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f010a80
            } && target.invokes("Landroid/view/ViewStub;", "inflate", view, emptyList()).size == 1 &&
            impl.instructions.any {
                val f = (it as? ReferenceInstruction)?.reference as? FieldReference
                it.opcode == Opcode.IPUT_OBJECT && f?.definingClass == ntp &&
                    f.name == "x" && f.type == group
            }) { "Brave top-sites stub changed" }
        // The original method overwrites p0/v4 with a String before
        // RETURN_VOID. At IPUT_OBJECT x, v1 is the checked ViewGroup;
        // pass it to an isolated helper without touching live registers.
        val insns = impl.instructions
        val stores = insns.mapIndexedNotNull { i, op ->
            val field = (op as? ReferenceInstruction)?.reference as? FieldReference
            val regs = op as? TwoRegisterInstruction
            i.takeIf { op.opcode == Opcode.IPUT_OBJECT && field?.definingClass == ntp &&
                field.name == "x" && field.type == group &&
                regs?.registerA == 1 && regs.registerB == 4 }
        }
        check(stores.size == 1)
        val store = stores.single()
        val inflate = target.invokes("Landroid/view/ViewStub;", "inflate", view, emptyList()).single()
        check(store == inflate + 3 && insns[inflate + 1].opcode == Opcode.MOVE_RESULT_OBJECT &&
            (insns[inflate + 1] as OneRegisterInstruction).registerA == 1 &&
            insns[inflate + 2].opcode == Opcode.CHECK_CAST &&
            (insns[inflate + 2] as OneRegisterInstruction).registerA == 1) {
            "Speed Dial inflated group register changed"
        }
        val clazz = mutableClassDefBy(ntp)
        val name = "tvgExpandSpeedDial"
        check(clazz.methods.none { it.name == name })
        val helper = MutableMethod(ImmutableMethod(
            ntp, name, listOf(ImmutableMethodParameter(group, emptySet(), null)),
            "V", 0x000a, emptySet(), emptySet(),
            ImmutableMethodImplementation(4, listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)),
                emptyList(), emptyList())
        ))
        helper.addInstructionsWithLabels(0, """
            instance-of v0, p0, Landroid/widget/HorizontalScrollView;
            if-eqz v0, :done
            invoke-virtual {p0}, $view->getLayoutParams()$params
            move-result-object v1
            instance-of v0, v1, $margin
            if-eqz v0, :done
            check-cast v1, $margin
            const/4 v2, 0x0
            iput v2, v1, $margin->leftMargin:I
            iput v2, v1, $margin->rightMargin:I
            invoke-virtual {v1, v2}, $margin->setMarginStart(I)V
            invoke-virtual {v1, v2}, $margin->setMarginEnd(I)V
            const/4 v2, -0x1
            iput v2, v1, $params->width:I
            invoke-virtual {p0, v1}, $view->setLayoutParams($params)V
            :done
            return-void
        """.trimIndent())
        check(clazz.methods.add(helper))
        target.addInstructions(store + 1, "invoke-static {v1}, $ntp->$name($group)V")

        val tile = "Lorg/chromium/chrome/browser/suggestions/tile/SuggestionsTileView;"
        val grid = "Lorg/chromium/chrome/browser/suggestions/tile/MostVisitedTilesLayout;"
        val image = "Landroid/widget/ImageView;"
        val add = method("Lifk;", "a", tile, listOf(grid, "Loek;"))
        val addImpl = checkNotNull(add.implementation)
        val instructions = addImpl.instructions
        val exits = instructions.mapIndexedNotNull { i, op ->
            i.takeIf { op.opcode == Opcode.RETURN_OBJECT }
        }
        check(addImpl.registerCount == 8 && exits.size == 1 &&
            (instructions[exits.single()] as OneRegisterInstruction).registerA == 5 &&
            instructions.any { it.opcode == Opcode.CONST &&
                (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f090888 } &&
            instructions.any {
                val f = (it as? ReferenceInstruction)?.reference as? FieldReference
                it.opcode == Opcode.IGET_OBJECT && f?.definingClass == tile &&
                    f.name == "z" && f.type == image
            } && add.invokes(image, "setImageTintList", "V",
                listOf("Landroid/content/res/ColorStateList;")).size == 1) {
            "Speed Dial Add tile fingerprint changed"
        }
        val i = exits.single()
        addImpl.replaceInstruction(i, BuilderInstruction10x(Opcode.NOP))
        add.addInstructions(i + 1, """
            iget-object v0, v5, $tile->z:$image
            const v1, 0x3f19999a
            invoke-virtual {v0, v1}, $view->setScaleX(F)V
            invoke-virtual {v0, v1}, $view->setScaleY(F)V
            return-object v5
        """.trimIndent())
        println("[Improve Speed Dial] Outer margins cleared; Add icon scaled to 60%")
    }
}
