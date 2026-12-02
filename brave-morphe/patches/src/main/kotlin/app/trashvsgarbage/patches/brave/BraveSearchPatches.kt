package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22t
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction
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
private const val MARGINS = "Landroid/view/ViewGroup\$MarginLayoutParams;"

/** Hub search has a dedicated 40dp height and the cfX overview layout has an
 * additional 24dp Space. Keep the actual toolbar/content geometry and remove
 * only the search reservation and the audited standalone spacer. */
private fun compactTabOverview() {
    suppressPinnedSearchGap()
    suppressTabGridSearchPadding()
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
        invoke-virtual {p0}, $VIEW->getMinimumHeight()I
        move-result v1
        if-eqz v1, :params
        const/4 v1, 0x0
        invoke-virtual {p0, v1}, $VIEW->setMinimumHeight(I)V
        :params
        invoke-virtual {p0}, $VIEW->getLayoutParams()$PARAMS
        move-result-object v0
        if-eqz v0, :done
        const/4 v2, 0x0
        iget v1, v0, $PARAMS->height:I
        if-eqz v1, :margins
        const/4 v1, 0x0
        iput v1, v0, $PARAMS->height:I
        const/4 v2, 0x1
        :margins
        instance-of v1, v0, $MARGINS
        if-eqz v1, :apply
        check-cast v0, $MARGINS
        iget v1, v0, $MARGINS->topMargin:I
        if-eqz v1, :bottom
        const/4 v1, 0x0
        iput v1, v0, $MARGINS->topMargin:I
        const/4 v2, 0x1
        :bottom
        iget v1, v0, $MARGINS->bottomMargin:I
        if-eqz v1, :apply
        const/4 v1, 0x0
        iput v1, v0, $MARGINS->bottomMargin:I
        const/4 v2, 0x1
        :apply
        if-eqz v2, :done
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

    // B and K can restore vertical spacing after a successful lookup.
    // Forward their original call, then collapse only our three view IDs.
    val resize = method(SEARCH, "B", "V", listOf(VIEW, "Z"))
    val position = method(SEARCH, "K", "V", listOf(VIEW, "I", "I", "I"))
    val setterName = "tvgSetSearchLayout"
    val setterArgs = listOf(VIEW, PARAMS)
    val setter = MutableMethod(ImmutableMethod(
        SEARCH, setterName, setterArgs.map { ImmutableMethodParameter(it, emptySet(), null) },
        "V", 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(2, listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())
    ))
    setter.addInstructions(0, """
        invoke-virtual {p0, p1}, $VIEW->setLayoutParams($PARAMS)V
        invoke-static {p0}, $SEARCH->$name($VIEW)$VIEW
    """.trimIndent())
    check(clazz.methods.add(setter))
    val setterRef = ImmutableMethodReference(SEARCH, setterName, setterArgs, "V")
    for (m in listOf(resize, position)) {
        val sites = m.invokes(VIEW, "setLayoutParams", "V", listOf(PARAMS))
        check(sites.size == 1)
        m.replaceInvoke(sites.single(), setterRef)
    }
}

@Suppress("unused")
val hideSearch = patch(
    name = "Hide search",
    description = "Independently hides tab search and settings search, including their reserved space.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults)
    val hideTabs by booleanOption(
        key = "hideTabSearch", default = true, title = "Hide tab search",
        description = "Hide search in the tab overview and remove its reserved space."
    )
    val hideSettings by booleanOption(
        key = "hideSettingsSearch", default = true, title = "Hide settings search",
        description = "Hide the search panel and its spacing in browser settings."
    )
    execute {
        if (hideTabs == true) {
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
        if (hideSettings == true) {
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
}


@Suppress("unused")
val hideSettingsButtons = patch(
    name = "Hide settings button",
    description = "Independently hides the close (X) and help (?) buttons in settings and the Customize menu shortcut in the browser menu. Keeps back navigation and menu customization in Appearance.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(braveDefaults)
    val hideClose by booleanOption(
        key = "hideSettingsButton", default = true, title = "Hide settings button",
        description = "Hide the X close action in browser settings."
    )
    val hideHelp by booleanOption(
        key = "hideHelpButton", default = true, title = "Hide help button",
        description = "Hide help and feedback actions in browser settings."
    )
    val hideCustomize by booleanOption(
        key = "hideCustomizeMenu", default = true, title = "Hide customize menu",
        description = "Hide the Customize menu shortcut in the browser overflow menu only; keep it in Appearance."
    )
    execute {
        if (hideCustomize == true) hideCustomizeMenuShortcut()
        val owner = "Lorg/chromium/chrome/browser/settings/BraveSettingsActivity;"
        val parent = "Lorg/chromium/chrome/browser/settings/SettingsActivity;"
        val menu = "Landroid/view/Menu;"
        val inflater = "Landroid/view/MenuInflater;"
        val ids = buildList {
            if (hideClose == true) add("0x7f0103dd")
            if (hideHelp == true) addAll(listOf("0x7f0107d9", "0x7f0107d7", "0x7f0109bf"))
        }
        if (ids.isEmpty()) return@execute
        val code = ids.joinToString("\n") { id ->
            "const v0, $id\ninvoke-interface {p1, v0}, $menu->removeItem(I)V"
        }
        val create = method(owner, "onCreateOptionsMenu", "Z", listOf(menu))
        val prepare = method(owner, "onPrepareOptionsMenu", "Z", listOf(menu))
        // In both callbacks, the return value overwrites p0; p1 remains the
        // live menu reference. Remove actions after superclass population.
        for (m in listOf(create, prepare)) {
            val impl = checkNotNull(m.implementation)
            val insns = impl.instructions
            val regs = if (m.name == "onCreateOptionsMenu") 4 else 3
            check(impl.registerCount == regs && insns.size >= 3)
            val call = insns[insns.lastIndex - 2] as? FiveRegisterInstruction
            val ref = (call as? ReferenceInstruction)?.reference as? MethodReference
            check(call?.opcode == Opcode.INVOKE_SUPER && call.registerD == regs - 1 &&
                ref?.definingClass == parent && ref.name == m.name &&
                insns[insns.lastIndex - 1].opcode == Opcode.MOVE_RESULT &&
                (insns[insns.lastIndex - 1] as OneRegisterInstruction).registerA == regs - 2 &&
                insns.last().opcode == Opcode.RETURN &&
                (insns.last() as OneRegisterInstruction).registerA == regs - 2)
            m.addInstructions(insns.lastIndex, code)
        }

        // Settings fragments can independently inflate the Brave menu.
        // Wrap that exact inflate call, preserving the original parameters.
        val clazz = mutableClassDefBy(owner)
        val name = "tvgInflateSettingsMenu"
        val args = listOf(inflater, "I", menu)
        val helper = MutableMethod(ImmutableMethod(
            owner, name, args.map { ImmutableMethodParameter(it, emptySet(), null) },
            "V", 0x0009, emptySet(), emptySet(),
            ImmutableMethodImplementation(4, listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())
        ))
        val removals = ids.joinToString("\n") { id ->
            "const v0, $id\ninvoke-interface {p2, v0}, $menu->removeItem(I)V"
        }
        helper.addInstructionsWithLabels(0, """
            invoke-virtual {p0, p1, p2}, $inflater->inflate(I$menu)V
            const v0, 0x7f100007
            if-ne p1, v0, :done
            $removals
            :done
            return-void
        """.trimIndent())
        check(clazz.methods.add(helper))
        val reference = ImmutableMethodReference(owner, name, args, "V")
        val fragment = method("Lorg/chromium/chrome/browser/settings/BravePreferenceFragment;",
            "W3", "V", listOf(menu, inflater))
        val privacy = method("Lorg/chromium/chrome/browser/privacy/settings/PrivacySettings;",
            "W3", "V", listOf(menu, inflater))
        for (m in listOf(create, fragment, privacy)) {
            val sites = m.invokes(inflater, "inflate", "V", listOf("I", menu))
            check(sites.size == 1 && checkNotNull(m.implementation).instructions.any {
                (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f100007
            })
            m.replaceInvoke(sites.single(), reference)
        }
        if (hideHelp == true) hideDynamicPrivacyHelp(privacy)
        println("[Hide settings close and help buttons] Post-super, fragment and dynamic privacy menu filters installed")
    }
}

/** The supplementary tab strip has a separate search-gap animation.
 * Suppress its input flag rather than changing general RecyclerView padding. */
private fun suppressPinnedSearchGap() {
    val producer = method("Llwj;", "c", "V", listOf("Z", "Z"))
    val impl = checkNotNull(producer.implementation)
    check(impl.registerCount == 4 && (producer.accessFlags and 8) == 0)
    check(impl.instructions.any {
        val f = (it as? ReferenceInstruction)?.reference as? FieldReference
        it.opcode == Opcode.IPUT_BOOLEAN && f?.definingClass == "Lobj;" &&
            f.name == "a" && f.type == "Z"
    } && impl.instructions.any {
        val f = (it as? ReferenceInstruction)?.reference as? FieldReference
        it.opcode == Opcode.SGET_OBJECT && f?.definingClass == "Lpbj;" &&
            f.name == "t" && f.type == "Libf;"
    }) { "Tab search gap producer changed" }
    // p1 controls whether the search gap is reserved; p2 remains intact.
    producer.addInstructions(0, "const/4 p1, 0x0")
}


/** TabListContainerViewBinder independently reserves 56dp (0x7f0804af)
 * in the grid top padding branch. This is separate from the 40dp toolbar
 * height and 24dp Space. Do not edit the shared resource or all padding. */
private fun suppressTabGridSearchPadding() {
    val binder = method("Ldvj;", "d", "V",
        listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"))
    val impl = checkNotNull(binder.implementation)
    check(impl.registerCount == 15)
    val insns = impl.instructions
    val sites = binder.invokes("Landroid/content/res/Resources;",
        "getDimensionPixelSize", "I", listOf("I")).filter { i ->
        i > 0 && i + 1 < insns.size &&
            (insns[i - 1] as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f0804af &&
            (insns[i] as FiveRegisterInstruction).registerCount == 2 &&
            (insns[i - 1] as? OneRegisterInstruction)?.registerA ==
                (insns[i] as FiveRegisterInstruction).registerD &&
            insns[i + 1].opcode == Opcode.MOVE_RESULT &&
            (insns[i + 1] as OneRegisterInstruction).registerA == 4
    }
    check(sites.size == 1) { "Grid search padding fingerprint changed" }
    val i = sites.single()
    // Replace both instructions; no dangling move-result, no change to
    // other layout properties or the actual top/bottom toolbar geometry.
    impl.replaceInstruction(i, com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x(Opcode.NOP))
    impl.replaceInstruction(i + 1, com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n(Opcode.CONST_4, 4, 0))
}

/** PrivacySettings.W3 dynamically adds 0x7f0109bf after inflating its menu.
 * Keep the original MenuItem for the subsequent setIcon call, but make it
 * invisible before returning to the fragment. */
private fun hideDynamicPrivacyHelp(target: MutableMethod) {
    val owner = target.definingClass
    val menu = "Landroid/view/Menu;"
    val item = "Landroid/view/MenuItem;"
    val args = listOf("I", "I", "I", "I")
    val sites = target.invokes(menu, "add", item, args)
    check(sites.size == 1 && checkNotNull(target.implementation).instructions.any {
        (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f0109bf
    }) { "Privacy help menu fingerprint changed" }
    val clazz = mutableClassDefBy(owner)
    val name = "tvgAddPrivacyMenuItem"
    val allArgs = listOf(menu) + args
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(
        owner, name, allArgs.map { ImmutableMethodParameter(it, emptySet(), null) },
        item, 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(7, listOf(
            com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
            com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0)
        ), emptyList(), emptyList())
    ))
    helper.addInstructionsWithLabels(0, """
        invoke-interface {p0, p1, p2, p3, p4}, $menu->add(IIII)$item
        move-result-object v0
        const v1, 0x7f0109bf
        if-ne p2, v1, :done
        if-eqz v0, :done
        const/4 v1, 0x0
        invoke-interface {v0, v1}, $item->setVisible(Z)$item
        :done
        return-object v0
    """.trimIndent())
    check(clazz.methods.add(helper))
    target.replaceInvoke(sites.single(), ImmutableMethodReference(owner, name, allArgs, item))
}


/** jp2.f builds the visible browser overflow menu. The final customization
 * filter exempts the Customize menu action (0x7f010288) from filtering.
 * Redirect that single exemption to the existing Iterator.remove branch.
 * No preference key, customize activity, or saved menu order is edited. */
private fun hideCustomizeMenuShortcut() {
    val target = method("Ljp2;", "f", "Luya;", emptyList(),
        "customizable_brave_menu_item_id_")
    val impl = checkNotNull(target.implementation)
    val insns = impl.instructions
    check(impl.registerCount == 41) { "Browser menu register layout changed" }
    val sites = insns.mapIndexedNotNull { i, op ->
        if (op.opcode != Opcode.CONST || i + 1 >= insns.size ||
            (op as? NarrowLiteralInstruction)?.narrowLiteral != 0x7f010288) {
            return@mapIndexedNotNull null
        }
        val branch = insns[i + 1] as? TwoRegisterInstruction
        i.takeIf { (op as OneRegisterInstruction).registerA == 6 &&
            insns[i + 1].opcode == Opcode.IF_EQ &&
            branch?.registerA == 6 && branch.registerB == 4 }
    }
    check(sites.size == 1) { "Customize menu exemption changed" }
    val i = sites.single() + 1
    val removes = target.invokes("Ljava/util/Iterator;", "remove", "V", emptyList())
        .filter { it > i && it - i <= 30 }
    check(removes.size == 1) { "Browser menu removal branch changed" }
    val remove = removes.single()
    val call = insns[remove] as FiveRegisterInstruction
    check(insns[remove].opcode == Opcode.INVOKE_INTERFACE &&
        call.registerCount == 1 && call.registerC == 2 &&
        remove > 0 && remove + 1 < insns.size &&
        insns[remove - 1].opcode == Opcode.IF_NEZ &&
        (insns[remove - 1] as OneRegisterInstruction).registerA == 15 &&
        insns[remove + 1].opcode == Opcode.GOTO) {
        "Browser menu iterator removal registers changed"
    }
    // Both branches previously skipped to the same loop continuation.
    val addresses = IntArray(insns.size + 1)
    for (j in insns.indices) addresses[j + 1] = addresses[j] + insns[j].codeUnits
    check(addresses[i] + (insns[i] as OffsetInstruction).codeOffset ==
        addresses[remove + 1] &&
        addresses[remove - 1] + (insns[remove - 1] as OffsetInstruction).codeOffset ==
        addresses[remove + 1]) { "Browser menu loop continuation changed" }
    impl.replaceInstruction(i, BuilderInstruction22t(
        Opcode.IF_EQ, 6, 4, impl.newLabelForIndex(remove)))
    println("[Hide customize menu] Overflow shortcut removed; Appearance entry preserved")
}
