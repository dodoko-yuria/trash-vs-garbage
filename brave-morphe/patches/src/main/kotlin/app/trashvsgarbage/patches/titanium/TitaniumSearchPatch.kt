package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference

private const val MODEL = "Lorg/chromium/ui/modelutil/PropertyModel;"
private const val HUB = "Lorg/chromium/chrome/browser/hub/HubToolbarView;"
private val SEARCH get() = if (isTitanium159()) titanium159Ref("Lrae;", "Ltae;") else "Lw9e;"
private const val VIEW = "Landroid/view/View;"

@Suppress("unused")
val titaniumHideSearch = patch(
    name = "Titanium: Hide search",
    description = "Independently hides tab overview search and settings search. Does not affect the address bar or webpage search.",
    default = false
) {
    category("Tabs")
    compatibleWith(titaniumCompatibility158And159)
    val hideTabs by booleanOption(
        key = "hideTabSearch", default = true, title = "Hide tab search",
        description = "Hide the tab overview search box and button."
    )
    val hideSettings by booleanOption(
        key = "hideSettingsSearch", default = true, title = "Hide settings search",
        description = "Hide search controls in the browser settings."
    )
    execute {
        println("[TVG/Titanium] Hide search: tabs=${hideTabs == true}, settings=${hideSettings == true}")
        if (hideTabs == true) {
            val setter = Fingerprint(
                definingClass = MODEL, name = "o", returnType = "V",
                parameters = listOf(if (isTitanium159()) titanium159Ref("Lygc;", "Lahc;") else "Lwgc;", "Z")
            ).method
            val body = checkNotNull(setter.implementation)
            check(body.registerCount == 6 && (setter.accessFlags and 8) == 0)
            val properties = classDefBy(if (isTitanium159()) titanium159Ref("Ldb7;", "Lfb7;") else "Lw97;")
            check(listOf("d", "f").all { name ->
                properties.fields.any {
                    it.name == name && it.type == (if (isTitanium159()) titanium159Ref("Lygc;", "Lahc;") else "Lwgc;") && (it.accessFlags and 0x19) == 0x19
                }
            })
            // Exact Hub property objects, not arbitrary booleans in PropertyModel.
            setter.addInstructionsWithLabels(0, """
                sget-object v0, ${if (isTitanium159()) titanium159Ref("Ldb7;->d:Lygc;", "Lfb7;->d:Lahc;") else "Lw97;->d:Lwgc;"}
                if-eq p1, v0, :hide
                sget-object v0, ${if (isTitanium159()) titanium159Ref("Ldb7;->f:Lygc;", "Lfb7;->f:Lahc;") else "Lw97;->f:Lwgc;"}
                if-ne p1, v0, :original
                :hide
                const/4 p2, 0x0
            """.trimIndent(), ExternalLabel("original", 0))

            val constructor = Fingerprint(
                definingClass = HUB, name = "<init>", returnType = "V",
                parameters = listOf("Landroid/content/Context;", "Landroid/util/AttributeSet;")
            ).method
            val impl = checkNotNull(constructor.implementation)
            check(impl.registerCount == 3)
            val insns = impl.instructions
            val stores = insns.indices.filter { i ->
                val field = (insns[i] as? ReferenceInstruction)?.reference as? FieldReference
                insns[i].opcode == Opcode.IPUT && field?.definingClass == HUB &&
                    field.name == (if (isTitanium159()) "v" else "u") && field.type == "I"
            }
            check(stores.size == 1)
            val i = stores.single()
            val store = insns[i] as TwoRegisterInstruction
            val ref = (insns[i - 2] as? ReferenceInstruction)?.reference as? MethodReference
            check(i >= 3 && i + 1 == insns.lastIndex && store.registerA == 1 &&
                store.registerB == 0 && insns[i - 1].opcode == Opcode.MOVE_RESULT &&
                (insns[i - 1] as OneRegisterInstruction).registerA == 1 &&
                ref?.definingClass == "Landroid/content/res/Resources;" &&
                ref.name == "getDimensionPixelSize" && ref.returnType == "I" &&
                (insns[i - 3] as? NarrowLiteralInstruction)?.narrowLiteral == (if (isTitanium159()) 0x7f080485 else 0x7f080475))
            impl.replaceInstruction(i - 2, BuilderInstruction10x(Opcode.NOP))
            impl.replaceInstruction(i - 1, BuilderInstruction11n(Opcode.CONST_4, 1, 0))
            removeTitaniumTabSearchGap()
        }

        if (hideSettings == true) {
            val clazz = mutableClassDefBy(SEARCH)
            val name = "tvgSettingsSearchVisibility"
            val args = listOf(VIEW, "I")
            val methods = clazz.methods.toList()
            check(methods.none { it.name == name })
            val helper = MutableMethod(ImmutableMethod(
                SEARCH, name, args.map { ImmutableMethodParameter(it, emptySet(), null) },
                "V", 0x000a, emptySet(), emptySet(),
                ImmutableMethodImplementation(4,
                    listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())
            ))
            // These IDs were verified in RU.xml, hr.xml and the settings
            // coordinator. The same generic ID in NTP/bookmarks is not affected.
            helper.addInstructionsWithLabels(0, """
                invoke-virtual {p0}, ${VIEW}->getId()I
                move-result v0
                const v1, ${if (isTitanium159()) 0x7f010b48 else 0x7f010b2d}
                if-eq v0, v1, :hide
                const v1, ${if (isTitanium159()) 0x7f010b63 else 0x7f010b47}
                if-eq v0, v1, :hide
                const v1, ${if (isTitanium159()) 0x7f010b62 else 0x7f010b46}
                if-eq v0, v1, :hide
                const v1, ${if (isTitanium159()) 0x7f010b5b else 0x7f010b3f}
                if-ne v0, v1, :stock
                :hide
                const/16 p1, 0x8
                :stock
                invoke-virtual {p0, p1}, ${VIEW}->setVisibility(I)V
                return-void
            """.trimIndent())
            check(clazz.methods.add(helper))
            val ref = ImmutableMethodReference(SEARCH, name, args, "V")
            var count = 0
            methods.forEach { method ->
                val body = method.implementation ?: return@forEach
                val sites = body.instructions.mapIndexedNotNull { i, op ->
                    val call = (op as? ReferenceInstruction)?.reference as? MethodReference
                    i.takeIf { op.opcode == Opcode.INVOKE_VIRTUAL &&
                        op is FiveRegisterInstruction && op.registerCount == 2 &&
                        call?.definingClass == VIEW && call.name == "setVisibility" &&
                        call.returnType == "V" && call.parameterTypes.map { p -> p.toString() } == listOf("I") }
                }
                sites.forEach { i ->
                    val old = body.instructions[i] as FiveRegisterInstruction
                    body.replaceInstruction(i, BuilderInstruction35c(
                        Opcode.INVOKE_STATIC, 2, old.registerC, old.registerD, 0, 0, 0, ref))
                    count++
                }
            }
            check(count == (if (isTitanium159()) 11 else 10)) { "Settings search visibility call count changed: $count" }
            collapseTitaniumSettingsSearch()

            // Collapse the separately inflated search icon. Keep its original
            // reference for the click listener, not a null return or removed view.
            val init = Fingerprint(
                definingClass = SEARCH, name = if (isTitanium159()) "v" else "s", returnType = "V",
                parameters = listOf("Landroid/os/Bundle;")
            ).method
            val impl = checkNotNull(init.implementation)
            check(impl.registerCount == (if (isTitanium159()) 11 else 13))
            val sites = impl.instructions.indices.filter { i ->
                val insns = impl.instructions
                if (i == 0 || i + 1 >= insns.size) false else {
                    val call = (insns[i] as? ReferenceInstruction)?.reference as? MethodReference
                    val lit = insns[i - 1] as? NarrowLiteralInstruction
                    insns[i].opcode == Opcode.INVOKE_VIRTUAL &&
                        call?.definingClass == VIEW && call.name == "requireViewById" &&
                        call.returnType == VIEW && call.parameterTypes.map { p -> p.toString() } == listOf("I") &&
                        lit?.narrowLiteral == (if (isTitanium159()) 0x7f010b5b else 0x7f010b3f) &&
                        insns[i + 1].opcode == Opcode.MOVE_RESULT_OBJECT &&
                        (insns[i + 1] as OneRegisterInstruction).registerA == 0
                }
            }
            check(sites.size == 1)
            // v0 is the icon reference; invoke a one-argument wrapper so no
            // live register in the initializer is borrowed for a visibility flag.
            val collapse = "tvgHideSearchIcon"
            val iconArgs = listOf(VIEW)
            val iconHelper = MutableMethod(ImmutableMethod(
                SEARCH, collapse, iconArgs.map { ImmutableMethodParameter(it, emptySet(), null) },
                "V", 0x000a, emptySet(), emptySet(),
                ImmutableMethodImplementation(2,
                    listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())
            ))
            iconHelper.addInstructions(0, """
                const/16 v0, 0x8
                invoke-static {p0, v0}, ${SEARCH}->${name}(${VIEW}I)V
            """.trimIndent())
            check(clazz.methods.add(iconHelper))
            init.addInstructions(sites.single() + 2,
                "invoke-static {v0}, ${SEARCH}->${collapse}(${VIEW})V")
        }
    }
}


/** Audited additional consumers of the 56dp search reservation. */
private fun removeTitaniumTabSearchGap() {
    val producer = Fingerprint(definingClass = if (isTitanium159()) titanium159Ref("Lpog;", "Lrog;") else "Lgng;", name = if (isTitanium159()) "i" else "d",
        parameters = listOf("Z", "Z"), returnType = "V").method
    val code = checkNotNull(producer.implementation)
    check(code.registerCount == 4 && (producer.accessFlags and 8) == 0 &&
        code.instructions.any {
            val f = (it as? ReferenceInstruction)?.reference as? FieldReference
            it.opcode == Opcode.IPUT_BOOLEAN && f?.definingClass == (if (isTitanium159()) titanium159Ref("Lw3g;", "Ly3g;") else "Lr2g;") && f.name == "a"
        })
    producer.addInstructions(0, "const/4 p1, 0x0")
    // Both list modes and the pinned-tab binder's cached dimension.
    for ((owner, name, args, registers, result) in listOf(
        GapSite(if (isTitanium159()) titanium159Ref("Lxwf;", "Lzwf;") else "Ltvf;", "d", List(3) { "Ljava/lang/Object;" }, 6, 2),
        GapSite(if (isTitanium159()) titanium159Ref("Ljng;", "Llng;") else "Lamg;", "d", List(3) { "Ljava/lang/Object;" }, 15, 4),
        GapSite(if (isTitanium159()) titanium159Ref("Lang;", "Lcng;") else "Lslg;", "q", emptyList(), 56, 0)
    )) {
        val target = Fingerprint(definingClass = owner, name = name,
            parameters = args, returnType = "V").method
        val impl = checkNotNull(target.implementation)
        check(impl.registerCount == registers)
        val insns = impl.instructions
        val sites = insns.indices.filter { i ->
            if (i == 0 || i + 1 >= insns.size) false else {
                val r = (insns[i] as? ReferenceInstruction)?.reference as? MethodReference
                val call = insns[i] as? FiveRegisterInstruction
                (insns[i - 1] as? NarrowLiteralInstruction)?.narrowLiteral == (if (isTitanium159()) 0x7f080484 else 0x7f080474) &&
                    (insns[i - 1] as? OneRegisterInstruction)?.registerA == call?.registerD &&
                    insns[i].opcode == Opcode.INVOKE_VIRTUAL &&
                    call?.registerCount == 2 &&
                    r?.definingClass == "Landroid/content/res/Resources;" &&
                    r.name == "getDimensionPixelSize" && r.returnType == "I" &&
                    r.parameterTypes.map { it.toString() } == listOf("I") &&
                    insns[i + 1].opcode == Opcode.MOVE_RESULT &&
                    (insns[i + 1] as OneRegisterInstruction).registerA == result
            }
        }
        check(sites.size == 1) { "Titanium search gap fingerprint changed: $owner" }
        val i = sites.single()
        impl.replaceInstruction(i, BuilderInstruction10x(Opcode.NOP))
        impl.replaceInstruction(i + 1, BuilderInstruction11n(Opcode.CONST_4, result, 0))
    }
    // res/cf.xml: Hub content group 0x7f010675 starts with an anonymous
    // Space (height 0x7f08047c). The alternate layout may omit it.
    val owner = if (isTitanium159()) titanium159Ref("Ll97;", "Ln97;") else "Lg87;"
    val inflater = "Landroid/view/LayoutInflater;"
    val group = "Landroid/view/ViewGroup;"
    val target = Fingerprint(definingClass = owner, name = "d",
        parameters = emptyList(), returnType = "V").method
    val impl = checkNotNull(target.implementation)
    check(impl.registerCount == (if (isTitanium159()) 34 else 33))
    val insns = impl.instructions
    val calls = insns.indices.filter { i ->
        val r = (insns[i] as? ReferenceInstruction)?.reference as? MethodReference
        insns[i].opcode == Opcode.INVOKE_VIRTUAL &&
            r?.definingClass == inflater && r.name == "inflate" &&
            r.returnType == VIEW && r.parameterTypes.map { it.toString() } == listOf("I", group)
    }
    check(calls.size == 1 && insns.any {
        (it as? NarrowLiteralInstruction)?.narrowLiteral == (if (isTitanium159()) 0x7f010686 else 0x7f010675)
    })
    val i = calls.single()
    val old = insns[i] as FiveRegisterInstruction
    check(old.registerCount == 3 && old.registerC == 13 && old.registerD == (if (isTitanium159()) 1 else 7) && old.registerE == (if (isTitanium159()) 0 else 1))
    val name = "tvgInflateCompactHub"
    val args = listOf(inflater, "I", group)
    val clazz = mutableClassDefBy(owner)
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(owner, name,
        args.map { ImmutableMethodParameter(it, emptySet(), null) }, VIEW,
        0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(7,
            listOf(ImmutableInstruction11x(Opcode.RETURN_OBJECT, 4)), emptyList(), emptyList())))
    helper.addInstructionsWithLabels(0, """
        invoke-virtual {p0, p1, p2}, ${inflater}->inflate(I${group})${VIEW}
        move-result-object v0
        if-eqz v0, :done
        const v1, ${if (isTitanium159()) 0x7f010686 else 0x7f010675}
        invoke-virtual {v0, v1}, ${VIEW}->findViewById(I)${VIEW}
        move-result-object v1
        instance-of v2, v1, Landroid/widget/LinearLayout;
        if-eqz v2, :done
        check-cast v1, Landroid/widget/LinearLayout;
        invoke-virtual {v1}, ${group}->getChildCount()I
        move-result v2
        if-eqz v2, :done
        const/4 v2, 0x0
        invoke-virtual {v1, v2}, ${group}->getChildAt(I)${VIEW}
        move-result-object v1
        instance-of v2, v1, Landroid/widget/Space;
        if-eqz v2, :done
        const/16 v2, 0x8
        invoke-virtual {v1, v2}, ${VIEW}->setVisibility(I)V
        :done
        return-object v0
    """.trimIndent())
    check(clazz.methods.add(helper))
    impl.replaceInstruction(i, BuilderInstruction35c(Opcode.INVOKE_STATIC,
        3, old.registerC, old.registerD, old.registerE, 0, 0,
        ImmutableMethodReference(owner, name, args, VIEW)))
}

private data class GapSite(val owner: String, val name: String, val args: List<String>,
    val registers: Int, val result: Int)

/** Keep the actual view objects, including listeners. Collapse both search
 * rows at lookup and after the coordinator restores their layout params. */
private fun collapseTitaniumSettingsSearch() {
    val clazz = mutableClassDefBy(SEARCH)
    val name = "tvgCollapseSearchRow"
    val params = "Landroid/view/ViewGroup\$LayoutParams;"
    val margins = "Landroid/view/ViewGroup\$MarginLayoutParams;"
    val helper = MutableMethod(ImmutableMethod(SEARCH, name,
        listOf(ImmutableMethodParameter(VIEW, emptySet(), null)), VIEW,
        0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(4,
            listOf(ImmutableInstruction11x(Opcode.RETURN_OBJECT, 3)), emptyList(), emptyList())))
    helper.addInstructionsWithLabels(0, """
        if-eqz p0, :done
        invoke-virtual {p0}, ${VIEW}->getId()I
        move-result v0
        const v1, ${if (isTitanium159()) 0x7f010b48 else 0x7f010b2d}
        if-eq v0, v1, :hide
        const v1, ${if (isTitanium159()) 0x7f010b63 else 0x7f010b47}
        if-eq v0, v1, :hide
        const v1, ${if (isTitanium159()) 0x7f010b5b else 0x7f010b3f}
        if-ne v0, v1, :done
        :hide
        const/16 v0, 0x8
        invoke-virtual {p0, v0}, ${VIEW}->setVisibility(I)V
        invoke-virtual {p0}, ${VIEW}->getMinimumHeight()I
        move-result v0
        if-eqz v0, :layout
        const/4 v0, 0x0
        invoke-virtual {p0, v0}, ${VIEW}->setMinimumHeight(I)V
        :layout
        invoke-virtual {p0}, ${VIEW}->getLayoutParams()${params}
        move-result-object v0
        if-eqz v0, :done
        const/4 v2, 0x0
        iget v1, v0, ${params}->height:I
        if-eqz v1, :margins
        const/4 v1, 0x0
        iput v1, v0, ${params}->height:I
        const/4 v2, 0x1
        :margins
        instance-of v1, v0, ${margins}
        if-eqz v1, :apply
        check-cast v0, ${margins}
        iget v1, v0, ${margins}->topMargin:I
        if-eqz v1, :bottom
        const/4 v1, 0x0
        iput v1, v0, ${margins}->topMargin:I
        const/4 v2, 0x1
        :bottom
        iget v1, v0, ${margins}->bottomMargin:I
        if-eqz v1, :apply
        const/4 v1, 0x0
        iput v1, v0, ${margins}->bottomMargin:I
        const/4 v2, 0x1
        :apply
        if-eqz v2, :done
        invoke-virtual {p0, v0}, ${VIEW}->setLayoutParams($params)V
        :done
        return-object p0
    """.trimIndent())
    check(clazz.methods.add(helper))
    val lookup = Fingerprint(definingClass = SEARCH, name = if (isTitanium159()) "n" else "k",
        parameters = listOf("I"), returnType = VIEW).method
    val impl = checkNotNull(lookup.implementation)
    val returns = impl.instructions.indices.filter { impl.instructions[it].opcode == Opcode.RETURN_OBJECT }
    check(impl.registerCount == 6 && returns.size == 1 &&
        (impl.instructions[returns.single()] as OneRegisterInstruction).registerA == 0)
    val i = returns.single()
    impl.replaceInstruction(i, BuilderInstruction35c(Opcode.INVOKE_STATIC, 1, 0, 0, 0, 0, 0,
        ImmutableMethodReference(SEARCH, name, listOf(VIEW), VIEW)))
    lookup.addInstructions(i + 1, "move-result-object v0\nreturn-object v0")

    val setterName = "tvgSetSearchRowLayout"
    val args = listOf(VIEW, params)
    val setter = MutableMethod(ImmutableMethod(SEARCH, setterName,
        args.map { ImmutableMethodParameter(it, emptySet(), null) }, "V",
        0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(2,
            listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))
    setter.addInstructions(0, """
        invoke-virtual {p0, p1}, ${VIEW}->setLayoutParams($params)V
        invoke-static {p0}, ${SEARCH}->$name($VIEW)$VIEW
    """.trimIndent())
    check(clazz.methods.add(setter))
    for ((method, signature) in listOf((if (isTitanium159()) "J" else "D") to listOf(VIEW, "Z"),
        (if (isTitanium159()) "T" else "L") to listOf(VIEW, "I", "I", "I"))) {
        val target = Fingerprint(definingClass = SEARCH, name = method,
            parameters = signature, returnType = "V").method
        val body = checkNotNull(target.implementation)
        val calls = body.instructions.indices.filter { i ->
            val r = (body.instructions[i] as? ReferenceInstruction)?.reference as? MethodReference
            body.instructions[i].opcode == Opcode.INVOKE_VIRTUAL &&
                r?.definingClass == VIEW && r.name == "setLayoutParams" &&
                r.returnType == "V" && r.parameterTypes.map { it.toString() } == listOf(params)
        }
        check(calls.size == 1)
        val index = calls.single()
        val old = body.instructions[index] as FiveRegisterInstruction
        check(old.registerCount == 2)
        body.replaceInstruction(index, BuilderInstruction35c(Opcode.INVOKE_STATIC, 2,
            old.registerC, old.registerD, 0, 0, 0,
            ImmutableMethodReference(SEARCH, setterName, args, "V")))
    }
}
