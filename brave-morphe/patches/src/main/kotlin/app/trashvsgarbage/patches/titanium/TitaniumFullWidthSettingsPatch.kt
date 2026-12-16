package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.booleanOption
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
private val MAIN get() = if (isTitanium159()) titanium159Ref("Lazd;", "Lczd;") else "Ljyd;"
private val DETAIL get() = if (isTitanium159()) titanium159Ref("Lwc3;", "Lvc3;") else "Led3;"
private val STYLE get() = if (isTitanium159()) titanium159Ref("Ltc3;", "Lsc3;") else "Lbd3;"
private val offsetArgs get() = listOf("Landroid/graphics/Rect;", VIEW, RECYCLER, if (isTitanium159()) titanium159Ref("Ldxc;", "Lfxc;") else "Lwwc;")
private val detailArgs get() = listOf(VIEW, STYLE)

/** Titanium's settings-specific decorators are instantiated by Ly6e.h.
 * Keep stock row contents, grouping, vertical spacing and backgrounds.
 * Do not change global dimensions or shared dialog styling. */
@Suppress("unused")
val titaniumFullWidthSettings = patch(
    name = "Titanium: Full-width settings",
    description = "Independently removes horizontal row margins and permanent card backgrounds, preserving vertical spacing and ripple feedback.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    val fullWidth by booleanOption(key = "fullWidth", default = true,
        title = "Full-width rows", description = "Remove external horizontal margins from settings rows.", required = true)
    val flatBackground by booleanOption(key = "flatBackground", default = true,
        title = "Flat settings rows", description = "Remove permanent card fills while retaining ripple feedback.", required = true)
    execute {
        println("[TVG/Titanium] Settings layout: fullWidth=${fullWidth != false}, flatBackground=${flatBackground != false}")
        if (flatBackground != false) flattenTitaniumSettingsRows()
        if (fullWidth == false) return@execute
        val main = Fingerprint(
            definingClass = MAIN, name = "g", returnType = "V", parameters = offsetArgs
        ).method
        val body = checkNotNull(main.implementation)
        check(body.registerCount == (if (isTitanium159()) 10 else 5) && (main.accessFlags and 8) == 0)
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
        if (isTitanium159()) {
            val l = insns[i - 2] as TwoRegisterInstruction
            val lf = (l as ReferenceInstruction).reference as FieldReference
            check(call.registerCount == 5 && call.registerC == 9 &&
                call.registerD == 5 && call.registerE == 3 && call.registerF == 6 && call.registerG == 0 &&
                l.opcode == Opcode.IGET && l.registerA == 5 && l.registerB == 5 &&
                lf.definingClass == MAIN && lf.name == "b" && lf.type == "I" &&
                right?.opcode == Opcode.IGET && right.registerA == 6 && right.registerB == 9 &&
                rightField?.definingClass == MARGINS && rightField.name == "rightMargin" &&
                apply?.opcode == Opcode.INVOKE_VIRTUAL && apply.registerC == 7 && apply.registerD == 9 &&
                applyRef?.definingClass == VIEW && applyRef.name == "setLayoutParams")
            body.replaceInstruction(i - 2, BuilderInstruction11n(Opcode.CONST_4, 5, 0))
            body.replaceInstruction(i - 1, BuilderInstruction11n(Opcode.CONST_4, 6, 0))
        } else {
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
        }

        // The shared hd3.b routine is also used outside Settings. Replace
        // only its two callers within the settings-specific detail decorator.
        val clazz = mutableClassDefBy(DETAIL)
        val style = classDefBy(STYLE)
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
            invoke-static {p0, p1}, ${if (isTitanium159()) titanium159Ref("Lzc3;", "Lyc3;") else "Lhd3;"}->b(${VIEW}${STYLE})V
            return-void
        """.trimIndent())
        check(clazz.methods.add(helper))
        val ref = ImmutableMethodReference(DETAIL, helperName, detailArgs, "V")
        val offsets = Fingerprint(
            definingClass = DETAIL, name = "g", returnType = "V", parameters = offsetArgs
        ).method
        val draw = Fingerprint(
            definingClass = DETAIL, name = "h", returnType = "V",
            parameters = listOf("Landroid/graphics/Canvas;", RECYCLER, if (isTitanium159()) titanium159Ref("Ldxc;", "Lfxc;") else "Lwwc;")
        ).method
        listOf(Triple(offsets, 5, 2 to 0), Triple(draw, 10, 4 to 5)).forEach { (target, registers, expected) ->
            val impl = checkNotNull(target.implementation)
            check(impl.registerCount == registers && (target.accessFlags and 8) == 0)
            val calls = impl.instructions.mapIndexedNotNull { index, instruction ->
                val method = (instruction as? ReferenceInstruction)?.reference as? MethodReference
                index.takeIf {
                    instruction.opcode == Opcode.INVOKE_STATIC &&
                        instruction is FiveRegisterInstruction && instruction.registerCount == 2 &&
                        method?.definingClass == (if (isTitanium159()) titanium159Ref("Lzc3;", "Lyc3;") else "Lhd3;") && method.name == "b" &&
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

/** Restrict changes to Ljyd/Ed3 settings decorators. The stock hd3.d
 * factory builds RippleDrawable(content GradientDrawable, mask GradientDrawable).
 * Clear only the content layer, leaving its mask and ripple color intact.
 * Do not change the shared factory or global theme. */
private fun flattenTitaniumSettingsRows() {
    val drawable = "Landroid/graphics/drawable/Drawable;"
    val ripple = "Landroid/graphics/drawable/RippleDrawable;"
    val gradient = "Landroid/graphics/drawable/GradientDrawable;"
    val mainClass = mutableClassDefBy(MAIN)
    val name = "tvgFlatSettingsBackground"
    val args = listOf(VIEW, drawable)
    check(mainClass.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(MAIN, name,
        args.map { ImmutableMethodParameter(it, emptySet(), null) }, "V",
        0x0009, emptySet(), emptySet(), ImmutableMethodImplementation(5,
            listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))
    helper.addInstructionsWithLabels(0, """
        instance-of v0, p1, $ripple
        if-eqz v0, :stock
        invoke-virtual {p1}, $drawable->mutate()$drawable
        move-result-object p1
        check-cast p1, $ripple
        invoke-virtual {p1}, $ripple->getNumberOfLayers()I
        move-result v0
        const/4 v1, 0x2
        if-ne v0, v1, :stock
        const/4 v0, 0x0
        invoke-virtual {p1, v0}, $ripple->getDrawable(I)$drawable
        move-result-object v1
        instance-of v2, v1, $gradient
        if-eqz v2, :stock
        check-cast v1, $gradient
        invoke-virtual {v1, v0}, $gradient->setColor(I)V
        :stock
        invoke-virtual {p0, p1}, $VIEW->setBackground($drawable)V
        return-void
    """.trimIndent())
    check(mainClass.methods.add(helper))
    val ref = ImmutableMethodReference(MAIN, name, args, "V")
    val drawArgs = listOf("Landroid/graphics/Canvas;", RECYCLER, if (isTitanium159()) titanium159Ref("Ldxc;", "Lfxc;") else "Lwwc;")
    val main = Fingerprint(definingClass = MAIN, name = "h", returnType = "V",
        parameters = drawArgs).method
    val mb = checkNotNull(main.implementation)
    check(mb.registerCount == 12)
    val sites = mb.instructions.mapIndexedNotNull { i, op ->
        val r = (op as? ReferenceInstruction)?.reference as? MethodReference
        i.takeIf { op.opcode == Opcode.INVOKE_VIRTUAL && op is FiveRegisterInstruction &&
            r?.definingClass == VIEW && r.name == "setBackground" && r.returnType == "V" &&
            r.parameterTypes.map { it.toString() } == listOf(drawable) }
    }
    check(sites.size == 5) { "Titanium main settings background sites changed" }
    sites.forEach { index ->
        val old = mb.instructions[index] as FiveRegisterInstruction
        check(old.registerCount == 2 && old.registerC == 3)
        mb.replaceInstruction(index, BuilderInstruction35c(Opcode.INVOKE_STATIC, 2,
            old.registerC, old.registerD, 0, 0, 0, ref))
    }
    val detailClass = mutableClassDefBy(DETAIL)
    val detailName = "tvgFlatDetailBackground"
    check(detailClass.methods.none { it.name == detailName })
    val detailHelper = MutableMethod(ImmutableMethod(DETAIL, detailName,
        detailArgs.map { ImmutableMethodParameter(it, emptySet(), null) }, "V",
        0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(3,
            listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))
    detailHelper.addInstructionsWithLabels(0, """
        invoke-static {p0, p1}, ${if (isTitanium159()) titanium159Ref("Lzc3;", "Lyc3;") else "Lhd3;"}->a($VIEW$STYLE)V
        invoke-virtual {p0}, $VIEW->getBackground()$drawable
        move-result-object v0
        invoke-static {p0, v0}, $MAIN->$name($VIEW$drawable)V
        return-void
    """.trimIndent())
    check(detailClass.methods.add(detailHelper))
    val detail = Fingerprint(definingClass = DETAIL, name = "h", returnType = "V",
        parameters = drawArgs).method
    val db = checkNotNull(detail.implementation)
    check(db.registerCount == 10)
    val detailSites = db.instructions.mapIndexedNotNull { i, op ->
        val r = (op as? ReferenceInstruction)?.reference as? MethodReference
        i.takeIf { op.opcode == Opcode.INVOKE_STATIC && op is FiveRegisterInstruction &&
            r?.definingClass == (if (isTitanium159()) titanium159Ref("Lzc3;", "Lyc3;") else "Lhd3;") && r.name == "a" && r.returnType == "V" &&
            r.parameterTypes.map { it.toString() } == detailArgs }
    }
    check(detailSites.size == 2) { "Titanium detail settings background sites changed" }
    val detailRef = ImmutableMethodReference(DETAIL, detailName, detailArgs, "V")
    detailSites.forEach { index ->
        val old = db.instructions[index] as FiveRegisterInstruction
        check(old.registerCount == 2)
        db.replaceInstruction(index, BuilderInstruction35c(Opcode.INVOKE_STATIC, 2,
            old.registerC, old.registerD, 0, 0, 0, detailRef))
    }
}
