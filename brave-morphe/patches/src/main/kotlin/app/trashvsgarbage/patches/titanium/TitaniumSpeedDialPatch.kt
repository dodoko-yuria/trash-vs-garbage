package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference

private const val NTP = "Lorg/chromium/chrome/browser/ntp/NewTabPageLayout;"
private const val VIEW = "Landroid/view/View;"
private const val PARAMS = "Landroid/view/ViewGroup\$LayoutParams;"
private const val MARGINS = "Landroid/view/ViewGroup\$MarginLayoutParams;"
private const val RES = "Landroid/content/res/Resources;"

/** Titanium 158.0.8127.107. Both inflated site-section variants share
 * the NTP measurement path and a separate mode-dependent margin writer.
 * Preserve shortcut pitch, labels, touch targets and horizontal scrolling. */
@Suppress("unused")
val titaniumImproveSpeedDial = patch(
    name = "Titanium: Improve Speed Dial",
    description = "Reduces the top margin of new-tab shortcuts by up to 20dp and removes their outer horizontal margins. Preserves tile sizes, labels and scrolling.",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    execute {
        val clazz = mutableClassDefBy(NTP)
        val inflate = Fingerprint(definingClass = NTP, name = "onFinishInflate",
            returnType = "V", parameters = emptyList(),
            strings = listOf("NewTabPageLayout.onFinishInflate before insertSiteSectionView")).method
        val body = checkNotNull(inflate.implementation)
        check(body.registerCount == 4 && (inflate.accessFlags and 8) == 0)
        val insns = body.instructions
        check(setOf(0x7f010863, 0x7f0102fb).all { id ->
            insns.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == id }
        })
        val sites = insns.indices.filter { i ->
            val r = (insns[i] as? ReferenceInstruction)?.reference as? MethodReference
            insns[i].opcode == Opcode.INVOKE_VIRTUAL &&
                r?.definingClass == "Landroid/view/ViewStub;" && r.name == "inflate" &&
                r.returnType == VIEW && r.parameterTypes.isEmpty()
        }
        check(sites.size == 1)
        val i = sites.single()
        check(insns[i + 1].opcode == Opcode.MOVE_RESULT_OBJECT &&
            (insns[i + 1] as OneRegisterInstruction).registerA == 2 &&
            insns[i + 2].opcode == Opcode.CHECK_CAST &&
            (insns[i + 2] as OneRegisterInstruction).registerA == 2 &&
            (insns[i + 2] as ReferenceInstruction).reference.toString() == "Landroid/view/ViewGroup;")
        val name = "tvgCompactSpeedDial"
        check(clazz.methods.none { it.name == name })
        val helper = MutableMethod(ImmutableMethod(NTP, name,
            listOf(ImmutableMethodParameter(VIEW, emptySet(), null)), "V",
            0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(6,
                listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))
        helper.addInstructionsWithLabels(0, """
            invoke-virtual {p0}, ${VIEW}->getLayoutParams()${PARAMS}
            move-result-object v0
            instance-of v1, v0, ${MARGINS}
            if-eqz v1, :done
            check-cast v0, ${MARGINS}
            invoke-virtual {p0}, ${VIEW}->getResources()${RES}
            move-result-object v1
            invoke-virtual {v1}, ${RES}->getDisplayMetrics()Landroid/util/DisplayMetrics;
            move-result-object v1
            iget v1, v1, Landroid/util/DisplayMetrics;->density:F
            const/high16 v2, 0x41a00000
            mul-float v1, v1, v2
            invoke-static {v1}, Ljava/lang/Math;->round(F)I
            move-result v1
            iget v2, v0, ${MARGINS}->topMargin:I
            sub-int/2addr v2, v1
            const/4 v1, 0x0
            invoke-static {v2, v1}, Ljava/lang/Math;->max(II)I
            move-result v2
            iget v3, v0, ${MARGINS}->bottomMargin:I
            invoke-virtual {v0, v1, v2, v1, v3}, ${MARGINS}->setMargins(IIII)V
            invoke-virtual {v0, v1}, ${MARGINS}->setMarginStart(I)V
            invoke-virtual {v0, v1}, ${MARGINS}->setMarginEnd(I)V
            const/4 v1, -0x1
            iput v1, v0, ${PARAMS}->width:I
            invoke-virtual {p0, v0}, ${VIEW}->setLayoutParams(${PARAMS})V
            :done
            return-void
        """.trimIndent())
        check(clazz.methods.add(helper))
        inflate.addInstructions(i + 3, "invoke-static {v2}, ${NTP}->${name}(${VIEW})V")

        // onMeasure independently writes the outer left/right margins from
        // (screenWidth - contentWidth) / 2. v0 is the integer quotient,
        // v4 is the exact MarginLayoutParams of Lqq9.c.
        val measure = Fingerprint(definingClass = NTP, name = "onMeasure",
            returnType = "V", parameters = listOf("I", "I")).method
        val m = checkNotNull(measure.implementation)
        check(m.registerCount == 11)
        val code = m.instructions
        val margins = code.indices.filter { j ->
            if (j == 0 || j + 1 >= code.size) false else {
                val a = code[j] as? TwoRegisterInstruction
                val b = code[j + 1] as? TwoRegisterInstruction
                val f = (a as? ReferenceInstruction)?.reference as? FieldReference
                val g = (b as? ReferenceInstruction)?.reference as? FieldReference
                code[j - 1].opcode == Opcode.DIV_INT_LIT8 &&
                    (code[j - 1] as? NarrowLiteralInstruction)?.narrowLiteral == 2 &&
                    a?.opcode == Opcode.IPUT && b?.opcode == Opcode.IPUT &&
                    a.registerA == 0 && a.registerB == 4 && b.registerA == 0 && b.registerB == 4 &&
                    f?.definingClass == MARGINS && f.name == "leftMargin" &&
                    g?.definingClass == MARGINS && g.name == "rightMargin"
            }
        }
        check(margins.size == 1 && code.any {
            val f = (it as? ReferenceInstruction)?.reference as? FieldReference
            f?.definingClass == "Lqq9;" && f.name == "c" && f.type == VIEW
        })
        m.replaceInstruction(margins.single() - 1, BuilderInstruction11n(Opcode.CONST_4, 0, 0))

        // Keep the measured width calculation and its existing wrap-content
        // fallback; zero just the first/last margin sources (not tile pitch).
        val spacing = Fingerprint(definingClass = "Lqq9;", name = "c",
            returnType = "V", parameters = emptyList()).method
        val sm = checkNotNull(spacing.implementation)
        check(sm.registerCount == 7)
        val fields = sm.instructions.mapIndexedNotNull { j, op ->
            val f = (op as? ReferenceInstruction)?.reference as? FieldReference
            val r = op as? TwoRegisterInstruction
            if (op.opcode == Opcode.IGET && f?.definingClass == "Lqq9;" &&
                f.type == "I" && f.name in setOf("g", "h", "q") &&
                r?.registerA == 0 && r.registerB == 6) j to f.name else null
        }
        check(fields.size == 3 && fields.map { it.second }.toSet() == setOf("g", "h", "q"))
        fields.forEach { (j, _) -> sm.replaceInstruction(j, BuilderInstruction11n(Opcode.CONST_4, 0, 0)) }

        // Lnq9.a resets the vertical margin to 24 or 32dp. Reduce that
        // particular dimension lookup, rather than editing shared resources.
        val owner = "Lnq9;"
        val top = Fingerprint(definingClass = owner, name = "a",
            returnType = "V", parameters = listOf("I")).method
        val t = checkNotNull(top.implementation)
        check(t.registerCount == 6)
        val tc = t.instructions
        check(setOf(0x7f080964, 0x7f080965).all { id ->
            tc.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == id }
        })
        val calls = tc.indices.filter { j ->
            if (j + 2 >= tc.size) false else {
                val r = (tc[j] as? ReferenceInstruction)?.reference as? MethodReference
                val c = tc[j] as? FiveRegisterInstruction
                val field = (tc[j + 2] as? ReferenceInstruction)?.reference as? FieldReference
                tc[j].opcode == Opcode.INVOKE_VIRTUAL &&
                    r?.definingClass == RES && r.name == "getDimensionPixelSize" &&
                    r.parameterTypes.map { it.toString() } == listOf("I") && r.returnType == "I" &&
                    c?.registerCount == 2 && c.registerC == 4 && c.registerD == 5 &&
                    tc[j + 1].opcode == Opcode.MOVE_RESULT &&
                    (tc[j + 1] as OneRegisterInstruction).registerA == 4 &&
                    tc[j + 2].opcode == Opcode.IPUT && field?.definingClass == MARGINS &&
                    field.name == "topMargin"
            }
        }
        check(calls.size == 1)
        val topName = "tvgCompactSpeedDialTop"
        val args = listOf(RES, "I")
        val topClass = mutableClassDefBy(owner)
        check(topClass.methods.none { it.name == topName })
        val topHelper = MutableMethod(ImmutableMethod(owner, topName,
            args.map { ImmutableMethodParameter(it, emptySet(), null) }, "I",
            0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(4,
                listOf(ImmutableInstruction11x(Opcode.RETURN, 3)), emptyList(), emptyList())))
        topHelper.addInstructions(0, """
            invoke-virtual {p0, p1}, ${RES}->getDimensionPixelSize(I)I
            move-result v0
            invoke-virtual {p0}, ${RES}->getDisplayMetrics()Landroid/util/DisplayMetrics;
            move-result-object v1
            iget v1, v1, Landroid/util/DisplayMetrics;->density:F
            const/high16 p1, 0x41a00000
            mul-float v1, v1, p1
            invoke-static {v1}, Ljava/lang/Math;->round(F)I
            move-result v1
            sub-int/2addr v0, v1
            const/4 v1, 0x0
            invoke-static {v0, v1}, Ljava/lang/Math;->max(II)I
            move-result v0
            return v0
        """.trimIndent())
        check(topClass.methods.add(topHelper))
        t.replaceInstruction(calls.single(), BuilderInstruction35c(Opcode.INVOKE_STATIC,
            2, 4, 5, 0, 0, 0, ImmutableMethodReference(owner, topName, args, "I")))
    }
}
