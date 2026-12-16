package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.intOption
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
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
    description = "Configurable shortcut top spacing, horizontal margins, strip background and icon backgrounds. Preserves tile sizes, labels and scrolling.",
    default = false
) {
    category("New tab and address bar")
    compatibleWith(titaniumCompatibility158And159)
    val topReductionDp by intOption(key = "topReductionDp", default = 20,
        values = mapOf("0 dp" to 0, "4 dp" to 4, "8 dp" to 8, "12 dp" to 12, "16 dp" to 16, "20 dp" to 20, "24 dp" to 24, "32 dp" to 32),
        title = "Top spacing reduction", description = "Reduce the original top margin by this amount, clamped to zero.", required = true,
        validator = { it != null && it in 0..32 })
    val compactHorizontal by booleanOption(key = "compactHorizontal", default = true,
        title = "Reduce horizontal margins", description = "Expand the shortcut area and remove the outer horizontal margins.", required = true)
    val flatStrip by booleanOption(key = "flatStrip", default = true,
        title = "Remove shortcut strip background", description = "Hide the permanent background behind the entire shortcut row.", required = true)
    val flatTiles by booleanOption(key = "flatTiles", default = true,
        title = "Remove shortcut icon backgrounds", description = "Hide decorative icon circles, including Add.", required = true)
    execute {
        val reduceDp = topReductionDp ?: 20
        val shrinkHorizontal = compactHorizontal != false
        val clearStrip = flatStrip != false
        val clearTiles = flatTiles != false
        println("[TVG/Titanium] Speed Dial: topReduction=${reduceDp}dp, compactHorizontal=$shrinkHorizontal, flatStrip=$clearStrip, flatTiles=$clearTiles")
        flattenTitaniumSpeedDial(clearStrip, clearTiles)
        if (reduceDp == 0 && !shrinkHorizontal && !clearStrip) return@execute
        val clazz = mutableClassDefBy(NTP)
        val inflate = Fingerprint(definingClass = NTP, name = "onFinishInflate",
            returnType = "V", parameters = emptyList(),
            strings = listOf("NewTabPageLayout.onFinishInflate before insertSiteSectionView")).method
        val body = checkNotNull(inflate.implementation)
        check(body.registerCount == 4 && (inflate.accessFlags and 8) == 0)
        val insns = body.instructions
        check((if (isTitanium159()) setOf(0x7f010875, 0x7f0102fd) else setOf(0x7f010863, 0x7f0102fb)).all { id ->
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
        val layoutCode = """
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
            const v2, ${reduceDp.toFloat().toRawBits()}
            mul-float v1, v1, v2
            invoke-static {v1}, Ljava/lang/Math;->round(F)I
            move-result v1
            iget v2, v0, ${MARGINS}->topMargin:I
            sub-int/2addr v2, v1
            const/4 v1, 0x0
            invoke-static {v2, v1}, Ljava/lang/Math;->max(II)I
            move-result v2
            ${if (shrinkHorizontal) """
            iget v3, v0, ${MARGINS}->bottomMargin:I
            invoke-virtual {v0, v1, v2, v1, v3}, ${MARGINS}->setMargins(IIII)V
            invoke-virtual {v0, v1}, ${MARGINS}->setMarginStart(I)V
            invoke-virtual {v0, v1}, ${MARGINS}->setMarginEnd(I)V
            const/4 v1, -0x1
            iput v1, v0, ${PARAMS}->width:I
            """.trimIndent() else "iput v2, v0, ${MARGINS}->topMargin:I"}
            invoke-virtual {p0, v0}, ${VIEW}->setLayoutParams(${PARAMS})V
        """.trimIndent()
        helper.addInstructionsWithLabels(0, """
            ${if (clearStrip) "invoke-static {p0}, ${NTP}->tvgFlatShortcutStrip(${VIEW})V" else ""}
            ${if (reduceDp != 0 || shrinkHorizontal) layoutCode else ""}
            :done
            return-void
        """.trimIndent())
        check(clazz.methods.add(helper))
        inflate.addInstructions(i + 3, "invoke-static {v2}, ${NTP}->${name}(${VIEW})V")

        if (shrinkHorizontal) {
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
                f?.definingClass == (if (isTitanium159()) titanium159Ref("Lor9;", "Lqr9;") else "Lqq9;") && f.name == "c" && f.type == VIEW
            })
            m.replaceInstruction(margins.single() - 1, BuilderInstruction11n(Opcode.CONST_4, 0, 0))

            // Keep the measured width calculation and its existing wrap-content
            // fallback; zero just the first/last margin sources (not tile pitch).
            val spacing = Fingerprint(definingClass = if (isTitanium159()) titanium159Ref("Lor9;", "Lqr9;") else "Lqq9;", name = "c",
                returnType = "V", parameters = emptyList()).method
            val sm = checkNotNull(spacing.implementation)
            check(sm.registerCount == 7)
            val fields = sm.instructions.mapIndexedNotNull { j, op ->
                val f = (op as? ReferenceInstruction)?.reference as? FieldReference
                val r = op as? TwoRegisterInstruction
                if (op.opcode == Opcode.IGET && f?.definingClass == (if (isTitanium159()) titanium159Ref("Lor9;", "Lqr9;") else "Lqq9;") &&
                    f.type == "I" && f.name in setOf("g", "h", "q") &&
                    r?.registerA == 0 && r.registerB == 6) j to f.name else null
            }
            check(fields.size == 3 && fields.map { it.second }.toSet() == setOf("g", "h", "q"))
            fields.forEach { (j, _) -> sm.replaceInstruction(j, BuilderInstruction11n(Opcode.CONST_4, 0, 0)) }
        }

        if (reduceDp == 0) return@execute

        // Lnq9.a resets the vertical margin to 24 or 32dp. Reduce that
        // particular dimension lookup, rather than editing shared resources.
        if (isTitanium159()) {
            reduceTitanium159ShortcutTop(reduceDp)
            return@execute
        }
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
            const p1, ${reduceDp.toFloat().toRawBits()}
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

/** Remove the audited static surfaces only. The site strip layout is a
 * HorizontalScrollView, optionally nested under the combined NTP container.
 * Tile icon circle is a separate View, not the favicon ImageView. */
private fun flattenTitaniumSpeedDial(clearStrip: Boolean, clearTiles: Boolean) {
    val drawable = "Landroid/graphics/drawable/Drawable;"
    val tile = "Lorg/chromium/chrome/browser/suggestions/tile/SuggestionsTileView;"
    if (clearStrip) {
        val stripClass = mutableClassDefBy(NTP)
        val stripName = "tvgFlatShortcutStrip"
        check(stripClass.methods.none { it.name == stripName })
        val strip = MutableMethod(ImmutableMethod(NTP, stripName,
            listOf(ImmutableMethodParameter(VIEW, emptySet(), null)), "V", 0x000a,
            emptySet(), emptySet(), ImmutableMethodImplementation(7,
                listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))
        strip.addInstructionsWithLabels(0, """
            instance-of v0, p0, Landroid/widget/HorizontalScrollView;
            if-nez v0, :clear
            const v0, ${if (isTitanium159()) 0x7f010873 else 0x7f010861}
            invoke-virtual {p0, v0}, $VIEW->findViewById(I)$VIEW
            move-result-object p0
            instance-of v0, p0, Landroid/widget/HorizontalScrollView;
            if-eqz v0, :done
            :clear
            invoke-virtual {p0}, $VIEW->getPaddingLeft()I
            move-result v1
            invoke-virtual {p0}, $VIEW->getPaddingTop()I
            move-result v2
            invoke-virtual {p0}, $VIEW->getPaddingRight()I
            move-result v3
            invoke-virtual {p0}, $VIEW->getPaddingBottom()I
            move-result v4
            const/4 v0, 0x0
            invoke-virtual {p0, v0}, $VIEW->setBackground($drawable)V
            invoke-virtual {p0, v1, v2, v3, v4}, $VIEW->setPadding(IIII)V
            :done
            return-void
        """.trimIndent())
        check(stripClass.methods.add(strip))
    }
    if (!clearTiles) return

    val init = Fingerprint(definingClass = tile, name = if (isTitanium159()) "b" else "onFinishInflate",
        returnType = "V", parameters = emptyList()).method
    val ib = checkNotNull(init.implementation)
    check(ib.registerCount == 3 && ib.instructions.any {
        (it as? NarrowLiteralInstruction)?.narrowLiteral == (if (isTitanium159()) 0x7f010d98 else 0x7f010d77)
    })
    val store = ib.instructions.indices.single { i ->
        val op = ib.instructions[i]
        val f = (op as? ReferenceInstruction)?.reference as? FieldReference
        op.opcode == Opcode.IPUT_OBJECT && f?.definingClass == tile &&
            f.name == "x" && f.type == VIEW
    }
    val iput = ib.instructions[store] as TwoRegisterInstruction
    check(iput.registerA == 0 && iput.registerB == 2 &&
        ib.instructions[store + 1].opcode == Opcode.NEW_INSTANCE)
    // v1 is overwritten by the stock Xad constructor argument before use.
    init.addInstructionsWithLabels(store + 1, """
        if-eqz v0, :done
        const/4 v1, 0x0
        invoke-virtual {v0, v1}, $VIEW->setBackground($drawable)V
        :done
        nop
    """.trimIndent())

    // The Add tile factory replaces that same decorative circle after inflation.
    val add = Fingerprint(definingClass = if (isTitanium159()) titanium159Ref("Lv21;", "Lu21;") else "Li31;", name = "a", returnType = VIEW,
        parameters = listOf("Landroid/view/ViewGroup;")).method
    val ab = checkNotNull(add.implementation)
    check(ab.registerCount == 4 && ab.instructions.any {
        (it as? NarrowLiteralInstruction)?.narrowLiteral == (if (isTitanium159()) 0x7f010d98 else 0x7f010d77)
    } && ab.instructions.any {
        (it as? NarrowLiteralInstruction)?.narrowLiteral == (if (isTitanium159()) 0x7f09074d else 0x7f090735)
    })
    val addSite = ab.instructions.indices.single { i ->
        val op = ab.instructions[i]
        val r = (op as? ReferenceInstruction)?.reference as? MethodReference
        op.opcode == Opcode.INVOKE_VIRTUAL && r?.definingClass == VIEW &&
            r.name == "setBackground" && r.parameterTypes.map { it.toString() } == listOf(drawable)
    }
    ab.replaceInstruction(addSite, BuilderInstruction10x(Opcode.NOP))

    // Tile binder installs a two-layer background: layer 0 is stock theme
    // feedback; layer 1 is the ColorDrawable state list with a resting fill.
    // Keep the first layer and discard only that second permanent fill.
    val owner = if (isTitanium159()) titanium159Ref("Lhr9;", "Ljr9;") else "Ljq9;"
    val binder = Fingerprint(definingClass = owner, name = "d", returnType = "V",
        parameters = List(3) { "Ljava/lang/Object;" }).method
    val bb = checkNotNull(binder.implementation)
    check(bb.registerCount == 9)
    val site = bb.instructions.indices.single { i ->
        val op = bb.instructions[i]
        val r = (op as? ReferenceInstruction)?.reference as? MethodReference
        op.opcode == Opcode.INVOKE_VIRTUAL && r?.definingClass == VIEW &&
            r.name == "setBackground" && r.parameterTypes.map { it.toString() } == listOf(drawable)
    }
    val prev = (bb.instructions[site - 2] as? ReferenceInstruction)?.reference as? MethodReference
    check(prev?.definingClass == (if (isTitanium159()) titanium159Ref("Lioa;", "Lkoa;") else "Lnoa;") && prev.name == (if (isTitanium159()) "g" else "e") &&
        prev.returnType == "Landroid/graphics/drawable/LayerDrawable;" &&
        bb.instructions[site - 1].opcode == Opcode.MOVE_RESULT_OBJECT)
    val clazz = mutableClassDefBy(owner)
    val name = "tvgFlatTileBackground"
    val args = listOf(VIEW, drawable)
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(owner, name,
        args.map { ImmutableMethodParameter(it, emptySet(), null) }, "V",
        0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(5,
            listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))
    helper.addInstructionsWithLabels(0, """
        instance-of v0, p1, Landroid/graphics/drawable/LayerDrawable;
        if-eqz v0, :stock
        check-cast p1, Landroid/graphics/drawable/LayerDrawable;
        invoke-virtual {p1}, Landroid/graphics/drawable/LayerDrawable;->getNumberOfLayers()I
        move-result v0
        const/4 v1, 0x2
        if-ne v0, v1, :stock
        const/4 v0, 0x1
        invoke-virtual {p1, v0}, Landroid/graphics/drawable/LayerDrawable;->getDrawable(I)$drawable
        move-result-object v1
        instance-of v2, v1, Landroid/graphics/drawable/StateListDrawable;
        if-eqz v2, :stock
        new-instance v1, Landroid/graphics/drawable/ColorDrawable;
        const/4 v2, 0x0
        invoke-direct {v1, v2}, Landroid/graphics/drawable/ColorDrawable;-><init>(I)V
        invoke-virtual {p1, v0, v1}, Landroid/graphics/drawable/LayerDrawable;->setDrawable(I$drawable)V
        :stock
        invoke-virtual {p0, p1}, $VIEW->setBackground($drawable)V
        return-void
    """.trimIndent())
    check(clazz.methods.add(helper))
    val old = bb.instructions[site] as FiveRegisterInstruction
    check(old.registerCount == 2 && old.registerC == 7 && old.registerD == 5)
    bb.replaceInstruction(site, BuilderInstruction35c(Opcode.INVOKE_STATIC, 2,
        old.registerC, old.registerD, 0, 0, 0, ImmutableMethodReference(owner, name, args, "V")))
}

/** 159 computes the final margin by combining two resource dimensions.
 * Reduce the final integer before the audited MarginLayoutParams write,
 * rather than changing either dimension globally or truncating the sum. */
private fun reduceTitanium159ShortcutTop(reduceDp: Int) {
    val owner = titanium159Ref("Llr9;", "Lnr9;")
    val target = Fingerprint(definingClass = owner, name = "a", returnType = "V",
        parameters = listOf("I")).method
    val body = checkNotNull(target.implementation)
    check(body.registerCount == 7)
    val insns = body.instructions
    check(setOf(0x7f080974, 0x7f080975, 0x7f0809aa, 0x7f0809ab).all { id ->
        insns.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == id }
    })
    val site = insns.indices.single { i ->
        val op = insns[i]
        val field = (op as? ReferenceInstruction)?.reference as? FieldReference
        op.opcode == Opcode.IPUT && field?.definingClass == MARGINS && field.name == "topMargin"
    }
    val store = insns[site] as TwoRegisterInstruction
    check(store.registerA == 6 && store.registerB == 2 &&
        insns[site - 1].opcode == Opcode.ADD_INT_2ADDR)
    val name = "tvgReduceShortcutTop"
    val args = listOf(VIEW, "I")
    val clazz = mutableClassDefBy(owner)
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(owner, name,
        args.map { ImmutableMethodParameter(it, emptySet(), null) }, "I",
        0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(4,
            listOf(ImmutableInstruction11x(Opcode.RETURN, 3)), emptyList(), emptyList())))
    helper.addInstructions(0, """
        invoke-virtual {p0}, $VIEW->getResources()$RES
        move-result-object v0
        invoke-virtual {v0}, $RES->getDisplayMetrics()Landroid/util/DisplayMetrics;
        move-result-object v0
        iget v0, v0, Landroid/util/DisplayMetrics;->density:F
        const v1, ${reduceDp.toFloat().toRawBits()}
        mul-float v0, v0, v1
        invoke-static {v0}, Ljava/lang/Math;->round(F)I
        move-result v0
        sub-int/2addr p1, v0
        const/4 v0, 0x0
        invoke-static {p1, v0}, Ljava/lang/Math;->max(II)I
        move-result p1
        return p1
    """.trimIndent())
    check(clazz.methods.add(helper))
    target.addInstructions(site, """
        invoke-static {v1, v6}, $owner->$name(${VIEW}I)I
        move-result v6
    """.trimIndent())
}
