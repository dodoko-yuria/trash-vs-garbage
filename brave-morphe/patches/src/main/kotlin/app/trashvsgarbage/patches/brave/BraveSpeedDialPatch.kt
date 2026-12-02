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
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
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
    description = "Removes the new-tab shortcuts' outer and leading tile margins at inflation and adapter binding, and reduces only the Add icon to 60%. Keeps tile spacing and behavior.",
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
            ImmutableMethodImplementation(6, listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)),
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
            iget v0, v1, $margin->leftMargin:I
            if-nez v0, :expand
            iget v0, v1, $margin->rightMargin:I
            if-nez v0, :expand
            invoke-virtual {v1}, $margin->getMarginStart()I
            move-result v0
            if-nez v0, :expand
            invoke-virtual {v1}, $margin->getMarginEnd()I
            move-result v0
            if-nez v0, :expand
            iget v0, v1, $params->width:I
            const/4 v2, -0x1
            if-eq v0, v2, :done
            :expand
            iget v3, v1, $margin->topMargin:I
            iget v4, v1, $margin->bottomMargin:I
            const/4 v2, 0x0
            invoke-virtual {v1, v2, v3, v2, v4}, $margin->setMargins(IIII)V
            invoke-virtual {v1, v2}, $margin->setMarginStart(I)V
            invoke-virtual {v1, v2}, $margin->setMarginEnd(I)V
            const/4 v2, -0x1
            iput v2, v1, $params->width:I
            invoke-virtual {p0, v1}, $view->setLayoutParams($params)V
            const-string v0, "TVG_SpeedDial"
            const-string v2, "Cleared outer horizontal margins"
            invoke-static {v0, v2}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I
            :done
            return-void
        """.trimIndent())
        check(clazz.methods.add(helper))
        target.addInstructions(store + 1, "invoke-static {v1}, $ntp->$name($group)V")

        // The news/NTP RecyclerView adapter reuses the actual top-sites
        // scroll view (field Lah2.z, populated from BraveNewTabPageLayout.x).
        // On every bind of its holder it creates fresh LinearLayout.LayoutParams
        // and calls setMargins(px16, px16, px16, 0), overwriting the inflated
        // margins. Fix that writer rather than requesting layout from onMeasure.
        val adapter = "Lah2;"
        val bind = method(adapter, "t", "V", listOf("Lwtf;", "I"))
        val bindImpl = checkNotNull(bind.implementation)
        val bindInsns = bindImpl.instructions
        check(bindImpl.registerCount == 20 &&
            (bind.accessFlags and 8) == 0 &&
            bindInsns.any {
                val field = (it as? ReferenceInstruction)?.reference as? FieldReference
                val regs = it as? TwoRegisterInstruction
                it.opcode == Opcode.IGET_OBJECT && field?.definingClass == adapter &&
                    field.name == "z" && field.type == view &&
                    regs?.registerA == 3 && regs.registerB == 0
            }) { "NTP top-sites adapter signature changed" }
        val marginCalls = bind.invokes(margin, "setMargins", "V", List(4) { "I" })
        val site = marginCalls.single { i ->
            val call = bindInsns[i] as FiveRegisterInstruction
            val next = bindInsns.getOrNull(i + 1) as? FiveRegisterInstruction
            val nextRef = (next as? ReferenceInstruction)?.reference as? MethodReference
            call.registerCount == 5 && call.registerC == 2 &&
                call.registerD == 4 && call.registerE == 4 &&
                call.registerF == 4 && call.registerG == 11 &&
                next?.opcode == Opcode.INVOKE_VIRTUAL && next.registerCount == 2 &&
                next.registerC == 3 && next.registerD == 2 &&
                nextRef?.definingClass == view && nextRef.name == "setLayoutParams" &&
                nextRef.parameterTypes.map { it.toString() } == listOf(params)
        }
        // v11 is the original zero (bottom margin); use it also for left/right.
        // Leave the original top margin (v4), width, height and receiver intact.
        check(bindInsns.take(12).any {
            it.opcode == Opcode.CONST_4 &&
                (it as? OneRegisterInstruction)?.registerA == 11 &&
                (it as? NarrowLiteralInstruction)?.narrowLiteral == 0
        }) { "NTP adapter zero register changed" }
        val original = bindInsns[site] as ReferenceInstruction
        bindImpl.replaceInstruction(site, BuilderInstruction35c(
            Opcode.INVOKE_VIRTUAL, 5, 2, 11, 4, 11, 11, original.reference
        ))
        println("[Improve Speed Dial] Top-sites adapter horizontal margin source removed")

        // The mediator publishes leading and trailing tile margins after
        // inflation. q5c.b applies the first child's start and last child's
        // end margins; q5c.c controls the gaps BETWEEN children. Zero only
        // the three first/last margin sources (g, h, q), not r or l.
        val mediator = "Lmc2;"
        val spacing = method(mediator, "c", "V", emptyList())
        val spacingImpl = checkNotNull(spacing.implementation)
        val spacingInsns = spacingImpl.instructions
        check(spacingImpl.registerCount == 7 &&
            spacing.invokes("Lorg/chromium/ui/modelutil/PropertyModel;", "s", "V",
                listOf("Libf;", "Ljava/lang/Object;")).size == 6)
        val leading = spacingInsns.mapIndexedNotNull { index, op ->
            val field = (op as? ReferenceInstruction)?.reference as? FieldReference
            val regs = op as? TwoRegisterInstruction
            if (op.opcode == Opcode.IGET && field?.definingClass == mediator &&
                field.type == "I" && field.name in setOf("g", "h", "q") &&
                regs?.registerA == 0 && regs.registerB == 6) index to field.name else null
        }
        check(leading.map { it.second }.toSet() == setOf("g", "h", "q") &&
            leading.size == 3) { "Speed Dial first/last tile margin fields changed" }
        leading.forEach { (index, _) ->
            spacingImpl.replaceInstruction(index, BuilderInstruction11n(Opcode.CONST_4, 0, 0))
        }
        println("[Improve Speed Dial] Outer margins and leading/trailing tile margins removed; inter-tile gaps preserved")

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
