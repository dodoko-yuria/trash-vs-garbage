package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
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
private const val HUB_TOOLBAR = "Lorg/chromium/chrome/browser/hub/HubToolbarView;"
private const val HUB_MANAGER = "Lorg/chromium/chrome/browser/hub/HubManagerImpl;"
private const val INFLATER = "Landroid/view/LayoutInflater;"
private const val GROUP = "Landroid/view/ViewGroup;"
private const val PARAMS = "Landroid/view/ViewGroup\$LayoutParams;"

/** Hub search has a dedicated 40dp height and the cfX overview layout has an
 * additional 24dp Space. Keep the actual toolbar/content geometry and remove
 * only the search reservation and the audited standalone spacer. */
private fun compactTabOverview() {
    val constructor = method(HUB_TOOLBAR, "<init>", "V",
        listOf("Landroid/content/Context;", "Landroid/util/AttributeSet;"))
    val code = checkNotNull(constructor.implementation).instructions
    check(checkNotNull(constructor.implementation).registerCount == 3)
    val writes = code.mapIndexedNotNull { i, insn ->
        val field = (insn as? ReferenceInstruction)?.reference as? FieldReference
        i.takeIf { insn.opcode == Opcode.IPUT && field?.definingClass == HUB_TOOLBAR &&
            field.name == "x" && field.type == "I" }
    }
    check(writes.size == 1)
    val index = writes.single()
    val write = code[index] as TwoRegisterInstruction
    check(index >= 3 && index + 1 == code.lastIndex &&
        code[index - 1].opcode == Opcode.MOVE_RESULT &&
        (code[index - 1] as OneRegisterInstruction).registerA == write.registerA &&
        write.registerA == 1 && write.registerB == 0 &&
        code[index + 1].opcode == Opcode.RETURN_VOID)
    // Original code: Resources.getDimensionPixelSize(0x7f0804b0), result v1,
    // iput v1, v0, HubToolbarView.x, return-void. v1 is dead after the store.
    check(code.take(index).any { (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f0804b0 })

    val init = method(HUB_MANAGER, "ensureHubCoordinatorIsInitialized", "V", emptyList())
    val impl = checkNotNull(init.implementation)
    check(impl.registerCount == 32)
    val sites = init.invokes(INFLATER, "inflate", VIEW, listOf("I", GROUP))
    check(sites.size == 1 &&
        impl.instructions.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f0e0284 } &&
        impl.instructions.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f0e0280 })
    val clazz = mutableClassDefBy(HUB_MANAGER)
    val name = "tvgInflateCompactHub"
    val args = listOf(INFLATER, "I", GROUP)
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(
        HUB_MANAGER, name, args.map { ImmutableMethodParameter(it, emptySet(), null) },
        VIEW, 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(7, listOf(
            com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
            com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0)
        ), emptyList(), emptyList())
    ))
    // cfX.xml: 0x7f0e0284. LinearLayout 0x7f010819 has a first child Space
    // of 24dp. mF_.xml (0x7f0e0280) has no such spacer; leave it alone.
    helper.addInstructionsWithLabels(0, """
        invoke-virtual {p0, p1, p2}, $INFLATER->inflate(I$GROUP)$VIEW
        move-result-object v0
        const v1, 0x7f0e0284
        if-ne p1, v1, :done
        if-eqz v0, :done
        const v1, 0x7f010819
        invoke-virtual {v0, v1}, $VIEW->findViewById(I)$VIEW
        move-result-object v1
        instance-of v2, v1, Landroid/widget/LinearLayout;
        if-eqz v2, :done
        check-cast v1, Landroid/widget/LinearLayout;
        invoke-virtual {v1}, $GROUP->getChildCount()I
        move-result v2
        if-eqz v2, :done
        const/4 v2, 0x0
        invoke-virtual {v1, v2}, $GROUP->getChildAt(I)$VIEW
        move-result-object v1
        instance-of v2, v1, Landroid/widget/Space;
        if-eqz v2, :done
        const/16 v2, 0x8
        invoke-virtual {v1, v2}, $VIEW->setVisibility(I)V
        :done
        return-object v0
    """.trimIndent())
    check(clazz.methods.add(helper))
    init.replaceInvoke(sites.single(), ImmutableMethodReference(HUB_MANAGER, name, args, VIEW))
    constructor.addInstructions(index, "const/4 v1, 0x0")
}

/** The settings coordinator looks up these three search-specific views by id.
 * Preserve the returned object and all callers' register lifetimes. Collapse
 * the layout itself, not just one transient visibility state. */
private fun collapseSettingsSearchViews() {
    val lookup = method(SEARCH, "k", VIEW, listOf("I"))
    val impl = checkNotNull(lookup.implementation)
    check(impl.registerCount == 6)
    val returns = impl.instructions.mapIndexedNotNull { i, insn ->
        i.takeIf { insn.opcode == Opcode.RETURN_OBJECT }
    }
    check(returns.size == 1)
    val index = returns.single()
    val register = (impl.instructions[index] as OneRegisterInstruction).registerA
    check(register == 0)
    val clazz = mutableClassDefBy(SEARCH)
    val name = "tvgCollapseSettingsSearch"
    check(clazz.methods.none { it.name == name })
    val args = listOf(VIEW)
    val helper = MutableMethod(ImmutableMethod(
        SEARCH, name, listOf(ImmutableMethodParameter(VIEW, emptySet(), null)),
        VIEW, 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(4, listOf(
            com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x(Opcode.RETURN_OBJECT, 3)
        ), emptyList(), emptyList())
    ))
    helper.addInstructionsWithLabels(0, """
        if-eqz p0, :done
        invoke-virtual {p0}, $VIEW->getId()I
        move-result v0
        const v1, 0x7f010e13
        if-eq v0, v1, :hide
        const v1, 0x7f010e2a
        if-eq v0, v1, :hide
        const v1, 0x7f010e33
        if-ne v0, v1, :done
        :hide
        invoke-virtual {p0}, $VIEW->getVisibility()I
        move-result v0
        const/16 v1, 0x8
        if-eq v0, v1, :layout
        invoke-virtual {p0, v1}, $VIEW->setVisibility(I)V
        :layout
        invoke-virtual {p0}, $VIEW->getLayoutParams()$PARAMS
        move-result-object v0
        if-eqz v0, :done
        iget v1, v0, $PARAMS->height:I
        if-eqz v1, :done
        const/4 v1, 0x0
        iput v1, v0, $PARAMS->height:I
        invoke-virtual {p0, v0}, $VIEW->setLayoutParams($PARAMS)V
        :done
        return-object p0
    """.trimIndent())
    check(clazz.methods.add(helper))
    // At an existing return-object, v0 is verifier-proven to hold a reference.
    // Replace the instruction in place so its incoming branch labels execute
    // the wrapper as well. Unlike the failed H() hook, no receiver is assumed.
    impl.replaceInstruction(index, BuilderInstruction35c(
        Opcode.INVOKE_STATIC, 1, register, 0, 0, 0, 0,
        ImmutableMethodReference(SEARCH, name, args, VIEW)
    ))
    lookup.addInstructions(index + 1, "move-result-object v0\nreturn-object v0")
}

@Suppress("unused")
val hideTabSearch = patch(
    name = "Hide tab search",
    description = "Hides Hub search and removes its dedicated height and overview spacer. Preserves toolbar, tab controls and stock layout transitions.",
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
        compactTabOverview()
        println("[Hide tab search] Model guard, search height and overview spacer patched")
    }
}

@Suppress("unused")
val hideSettingsSearch = patch(
    name = "Hide settings search",
    description = "Hides the settings search menu and collapses all three search layouts in the settings coordinator.",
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
        collapseSettingsSearchViews()
        println("[Hide settings search] Original visibility calls and three search layouts patched")
    }
}


@Suppress("unused")
val hideSettingsActions = patch(
    name = "Hide settings close and help buttons",
    description = "Removes the X and Help actions from Brave Settings only. Keeps the back arrow, Android back navigation and tab-card close buttons.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val owner = "Lorg/chromium/chrome/browser/settings/BraveSettingsActivity;"
        val prepare = method(owner, "onPrepareOptionsMenu", "Z", listOf("Landroid/view/Menu;"))
        check(checkNotNull(prepare.implementation).registerCount == 3 &&
            (prepare.accessFlags and 8) == 0)
        // The original override already removes item 0x7f0109bc before
        // delegating to SettingsActivity. Only remove verified menu IDs.
        // fKF.xml: 0x7f0103dd (Close), Lh9.xml: 0x7f0107d9 (Help),
        // _lJ.xml: 0x7f0107d7 (Help & feedback).
        check(prepare.invokes("Landroid/view/Menu;", "removeItem", "V", listOf("I")).size == 1 &&
            checkNotNull(prepare.implementation).instructions.any {
                (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f0109bc
            })
        val ids = listOf("0x7f0103dd", "0x7f0107d9", "0x7f0107d7")
        val code = ids.joinToString("\n") { id ->
            """
            const v0, "$id"
            invoke-interface {p1, v0}, Landroid/view/Menu;->removeItem(I)V
            """.trimIndent().replace("\"", "")
        }
        prepare.addInstructions(0, code)
        println("[Hide settings close and help buttons] Settings-only menu items removed")
    }
}
