package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31i
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11n
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference

/** The stock phone/tablet settings transition assigns enter, exit, pop-enter
 * and pop-exit resource IDs in both branches of this static method.
 * Clear those four transaction fields in both paths. No global animation
 * duration changes, no fragment lifecycle changes, no receiver-register hooks. */
internal val disableSettingsTransitions = patch {
    compatibleWith(braveCompatibility)
    execute {
        val owner = "Lorg/chromium/chrome/browser/settings/SettingsActivity;"
        val tx = "Lt61;"
        val target = method(owner, "U2", "V", listOf(tx, "Lzv7;"))
        val impl = checkNotNull(target.implementation)
        check(impl.registerCount == 3 && (target.accessFlags and 8) != 0) {
            "Settings transition signature changed"
        }
        val ids = setOf(0x7f03002a, 0x7f03002b, 0x7f03002c, 0x7f03002d,
            0x7f020052, 0x7f020053, 0x7f020054, 0x7f020055)
        val insns = impl.instructions
        val sites = insns.mapIndexedNotNull { index, insn ->
            if (insn.opcode != Opcode.CONST || index + 1 >= insns.size ||
                (insn as? NarrowLiteralInstruction)?.narrowLiteral !in ids) return@mapIndexedNotNull null
            val reg = (insn as OneRegisterInstruction).registerA
            val store = insns[index + 1] as? TwoRegisterInstruction ?: return@mapIndexedNotNull null
            val field = (store as? ReferenceInstruction)?.reference as? FieldReference
            if (store.opcode == Opcode.IPUT && field?.definingClass == tx &&
                field.type == "I" && store.registerA == reg && reg == 2 &&
                store.registerB == 1) index to field.name else null
        }
        check(sites.size == 8 && sites.groupingBy { it.second }.eachCount().values.sorted() ==
            listOf(2, 2, 2, 2)) { "Expected four settings animation fields in both branches, got " + sites }
        sites.forEach { (i, _) ->
            impl.replaceInstruction(i, BuilderInstruction11n(Opcode.CONST_4, 2, 0))
        }
        synchronizeSettingsDetailTransaction()
        disableSettingsPaneMotion()
        println("[Settings transitions] Fragment animation resources cleared; safe detail transactions flushed before zero-duration pane opening")
    }
}

/** Filter the known Chromium in-product education gates; leave security,
 * permission, password and certificate dialogs untouched. */
internal val hideEducationTips = patch {
    compatibleWith(braveCompatibility)
    execute {
        val tracker = "Lorg/chromium/components/feature_engagement/internal/TrackerImpl;"
        val gates = listOf(
            method(tracker, "d", "Z", listOf("Ljava/lang/String;", "Lp97;"),
                "InProductHelp.ShouldTriggerHelpUI."),
            method(tracker, "wouldTriggerHelpUi", "Z", listOf("Ljava/lang/String;"))
        )
        check(gates.all { (it.accessFlags and 8) == 0 } &&
            checkNotNull(gates[0].implementation).registerCount == 11 &&
            checkNotNull(gates[1].implementation).registerCount == 4) {
            "In-product education gate signature changed"
        }
        gates.forEach { gate ->
            gate.addInstructionsWithLabels(0, """
                if-eqz p1, :original
                const-string v0, "IPH_"
                invoke-virtual {p1, v0}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z
                move-result v0
                if-eqz v0, :original
                const/4 v0, 0x0
                return v0
            """.trimIndent(), ExternalLabel("original", 0))
        }
        println("[Education tips] IPH feature eligibility disabled")
    }
}

/** res/Cke.xml has the claws button at 0x7f010ef6, with icon 0x7f09069b.
 * Reuse the stock monochrome trash drawable 0x7f0904cd (Delete menu).
 * Wrap the existing lookup and keep its receiver, arguments and result.
 * Leave click listener, tint, enabled state and accessibility text intact. */
internal val useTrashTabIcon = patch {
    compatibleWith(braveCompatibility)
    execute {
        val owner = "Lorg/chromium/chrome/browser/hub/BraveHubToolbarView;"
        val view = "Landroid/view/View;"
        val button = "Lcom/google/android/material/button/MaterialButton;"
        val drawable = "Landroid/graphics/drawable/Drawable;"
        val target = method(owner, "onFinishInflate", "V", emptyList())
        val iconSetter = method(button, "x", "V", listOf(drawable))
        check((iconSetter.accessFlags and 1) != 0 && (iconSetter.accessFlags and 8) == 0)
        val insns = checkNotNull(target.implementation).instructions
        val sites = target.invokes(view, "findViewById", view, listOf("I")).filter { i ->
            i > 0 && i + 2 < insns.size &&
                (insns[i - 1] as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f010ef6 &&
                (insns[i - 1] as? OneRegisterInstruction)?.registerA ==
                    (insns[i] as FiveRegisterInstruction).registerD &&
                insns[i + 1].opcode == Opcode.MOVE_RESULT_OBJECT &&
                insns[i + 2].opcode == Opcode.CHECK_CAST
        }
        check(sites.size == 1) { "Claw button lookup changed" }
        val clazz = mutableClassDefBy(owner)
        val name = "tvgFindTrashButton"
        val args = listOf(view, "I")
        check(clazz.methods.none { it.name == name })
        val helper = MutableMethod(ImmutableMethod(
            owner, name, args.map { ImmutableMethodParameter(it, emptySet(), null) },
            view, 0x000a, emptySet(), emptySet(),
            ImmutableMethodImplementation(5, listOf(
                ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
                ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0)
            ), emptyList(), emptyList())
        ))
        helper.addInstructionsWithLabels(0, """
            invoke-virtual {p0, p1}, $view->findViewById(I)$view
            move-result-object v0
            instance-of v1, v0, $button
            if-eqz v1, :done
            check-cast v0, $button
            invoke-virtual {v0}, $view->getContext()Landroid/content/Context;
            move-result-object v1
            const v2, 0x7f0904cd
            invoke-virtual {v1, v2}, Landroid/content/Context;->getDrawable(I)$drawable
            move-result-object v1
            if-eqz v1, :done
            invoke-virtual {v0, v1}, $button->x($drawable)V
            :done
            return-object v0
        """.trimIndent())
        check(clazz.methods.add(helper))
        target.replaceInvoke(sites.single(), ImmutableMethodReference(owner, name, args, view))
        replaceSiteDataMenuIcon()
        println("[Replace Claw button] Stock delete drawable substituted in tab overview and browser menu")
    }
}


/** Settings uses a SlidingPaneLayout in MultiColumnSettings in addition to
 * fragment transitions. Its ViewDragHelper starts an OverScroller with an
 * independently calculated duration. Keep the original settle operation,
 * callbacks and final coordinates. Only change the duration when the parent
 * is the settings sliding pane containing preferences_detail_pane. */
private fun disableSettingsPaneMotion() {
    val owner = "Lltl;"
    val pane = "Luwh;"
    val group = "Landroid/view/ViewGroup;"
    val view = "Landroid/view/View;"
    val target = method(owner, "k", "Z", listOf("I", "I", "I", "I"))
    val impl = checkNotNull(target.implementation)
    check(impl.registerCount == 16 && (target.accessFlags and 8) == 0)
    val insns = impl.instructions
    val sites = insns.mapIndexedNotNull { i, insn ->
        val ref = (insn as? ReferenceInstruction)?.reference as? MethodReference
        val range = insn as? RegisterRangeInstruction
        i.takeIf { insn.opcode == Opcode.INVOKE_VIRTUAL_RANGE &&
            ref?.definingClass == "Landroid/widget/OverScroller;" &&
            ref.name == "startScroll" && ref.returnType == "V" &&
            ref.parameterTypes.map { it.toString() } == listOf("I", "I", "I", "I", "I") &&
            range?.startRegister == 0 && range.registerCount == 6 }
    }
    check(sites.size == 1) { "Settings pane settle fingerprint changed" }
    val i = sites.single()
    // Original code keeps this in v11 (p0); the next call after startScroll
    // uses that same register for Lltl.r(int). Duration is v5, the final
    // argument of the range invoke; no coordinate or receiver is changed.
    check(i + 2 < insns.size && insns[i + 1].opcode == Opcode.CONST_4 &&
        (insns[i + 2] as? FiveRegisterInstruction)?.registerC == 11 &&
        ((insns[i + 2] as? ReferenceInstruction)?.reference as? MethodReference)?.let {
            it.definingClass == owner && it.name == "r" && it.returnType == "V"
        } == true)
    val clazz = mutableClassDefBy(owner)
    check(clazz.fields.any { it.name == "v" && it.type == group }) {
        "ViewDragHelper parent field changed"
    }
    val name = "tvgSettingsSettleDuration"
    check(clazz.methods.none { it.name == name })
    val args = listOf(owner, "I")
    val helper = MutableMethod(ImmutableMethod(
        owner, name, args.map { ImmutableMethodParameter(it, emptySet(), null) },
        "I", 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(4, listOf(ImmutableInstruction11x(Opcode.RETURN, 3)),
            emptyList(), emptyList())
    ))
    helper.addInstructionsWithLabels(0, """
        iget-object v0, p0, $owner->v:$group
        instance-of v1, v0, $pane
        if-eqz v1, :original
        const v1, 0x7f010c71
        invoke-virtual {v0, v1}, $view->findViewById(I)$view
        move-result-object v0
        if-eqz v0, :original
        const/4 p1, 0x0
        :original
        return p1
    """.trimIndent())
    check(clazz.methods.add(helper))
    target.addInstructions(i, """
        invoke-static {v11, v5}, $owner->$name(${owner}I)I
        move-result v5
    """.trimIndent())
}


/** The audited 1.100.59 Q4() commits the detail replacement, then
 * calls child FragmentManager.F() only if the host fragment is resumed,
 * then opens the pane. With zero-duration scrolling this can reveal the
 * previous detail. Allow that existing flush when its manager can execute
 * safely, including a not-yet-resumed host with a live child manager.
 * Preserve the original transaction, back stack and normal frame scheduling.
 */
private fun synchronizeSettingsDetailTransaction() {
    val owner = "Lorg/chromium/chrome/browser/settings/MultiColumnSettings;"
    val fragment = "Lzv7;"
    val manager = "Lix7;"
    val host = "Ldw7;"
    val tx = "Lt61;"
    val pane = "Luwh;"
    val target = method(owner, "Q4", "V", listOf(fragment, "Z", "Ljava/lang/String;"))
    val impl = checkNotNull(target.implementation)
    val insns = impl.instructions
    val gate = target.invokes(fragment, "P3", "Z", emptyList())
    val commit = target.invokes(tx, "f", "V", emptyList())
    val flush = target.invokes(manager, "F", "V", emptyList())
    val open = target.invokes(pane, "n", "V", emptyList())
    val child = target.invokes(fragment, "y3", manager, emptyList())
    check(impl.registerCount == 8 && gate.size == 1 && commit.size == 1 &&
        flush.size == 1 && open.size == 1 && child.size == 2) {
        "Settings detail transaction fingerprint changed"
    }
    val i = gate.single()
    val f = flush.single()
    check(child.last() < commit.single() && commit.single() + 1 == i &&
        i + 3 == f && f < open.single() &&
        insns[i].opcode == Opcode.INVOKE_VIRTUAL &&
        (insns[i] as? FiveRegisterInstruction)?.registerC == 4 &&
        insns[i + 1].opcode == Opcode.MOVE_RESULT &&
        (insns[i + 1] as? OneRegisterInstruction)?.registerA == 6 &&
        insns[i + 2].opcode == Opcode.IF_EQZ &&
        (insns[i + 2] as? OneRegisterInstruction)?.registerA == 6 &&
        insns[f].opcode == Opcode.INVOKE_VIRTUAL &&
        (insns[f] as? FiveRegisterInstruction)?.registerC == 0 &&
        insns[child.last() + 1].opcode == Opcode.MOVE_RESULT_OBJECT &&
        (insns[child.last() + 1] as? OneRegisterInstruction)?.registerA == 0) {
        "Settings commit/flush/open registers changed"
    }
    val managerClass = mutableClassDefBy(manager)
    val hostClass = mutableClassDefBy(host)
    val requiredFields = mapOf("b" to "Z", "x" to host, "K" to "Z", "h" to tx)
    check(requiredFields.all { (name, type) ->
        managerClass.fields.any { it.name == name && it.type == type && (it.accessFlags and 1) != 0 }
    } && hostClass.fields.any {
        it.name == "w" && it.type == "Landroid/os/Handler;" && (it.accessFlags and 1) != 0
    }) { "Fragment manager safety fields changed" }
    val flushMethod = method(manager, "F", "V", emptyList())
    check(flushMethod.invokes(manager, "C", "Z", listOf("Z")).size == 1 &&
        flushMethod.invokes(manager, "I", "V", emptyList()).size == 1)
    val guardMethod = method(manager, "B", "V", listOf("Z"))
    check(guardMethod.invokes(manager, "U", "Z", emptyList()).size == 1)
    val savedMethod = method(manager, "U", "Z", emptyList())
    check((savedMethod.accessFlags and 1) != 0)
    val clazz = mutableClassDefBy(owner)
    val name = "tvgCanFlushDetail"
    val args = listOf(manager)
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(
        owner, name, args.map { ImmutableMethodParameter(it, emptySet(), null) },
        "Z", 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(4, listOf(
            ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
            ImmutableInstruction11x(Opcode.RETURN, 0)
        ), emptyList(), emptyList())
    ))
    helper.addInstructionsWithLabels(0, """
        if-eqz p0, :defer
        iget-boolean v0, p0, $manager->b:Z
        if-nez v0, :defer
        iget-object v0, p0, $manager->x:$host
        if-eqz v0, :defer
        iget-boolean v1, p0, $manager->K:Z
        if-nez v1, :defer
        iget-object v1, p0, $manager->h:$tx
        if-nez v1, :defer
        invoke-virtual {p0}, $manager->U()Z
        move-result v1
        if-nez v1, :defer
        iget-object v0, v0, $host->w:Landroid/os/Handler;
        if-eqz v0, :defer
        invoke-virtual {v0}, Landroid/os/Handler;->getLooper()Landroid/os/Looper;
        move-result-object v0
        invoke-static {}, Landroid/os/Looper;->myLooper()Landroid/os/Looper;
        move-result-object v1
        if-ne v0, v1, :defer
        const-string v0, "TVG_Settings"
        const-string v1, "Flush detail before pane open"
        invoke-static {v0, v1}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I
        const/4 v0, 0x1
        return v0
        :defer
        const-string v0, "TVG_Settings"
        const-string v1, "Keep queued detail transaction"
        invoke-static {v0, v1}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I
        const/4 v0, 0x0
        return v0
    """.trimIndent())
    check(clazz.methods.add(helper))
    // v0 is the already-resolved child manager; v6 remains the boolean
    // consumed by the existing branch. Do not change any back stack operation.
    impl.replaceInstruction(i, BuilderInstruction35c(
        Opcode.INVOKE_STATIC, 1, 0, 0, 0, 0, 0,
        ImmutableMethodReference(owner, name, args, "Z")
    ))
}


/** jp2.f creates the Shred site data menu row with the claw drawable.
 * Only replace its icon literal, retaining the action ID, title, tint,
 * feature gating and position. The customization preference is untouched. */
private fun replaceSiteDataMenuIcon() {
    val target = method("Ljp2;", "f", "Luya;", emptyList(),
        "customizable_brave_menu_item_id_")
    val impl = checkNotNull(target.implementation)
    val insns = impl.instructions
    check(impl.registerCount == 41) { "Browser menu register layout changed" }
    val sites = insns.mapIndexedNotNull { i, op ->
        if (op.opcode != Opcode.CONST ||
            (op as? NarrowLiteralInstruction)?.narrowLiteral != 0x7f09069b ||
            i + 6 >= insns.size) return@mapIndexedNotNull null
        val id = insns[i + 4]
        val title = insns[i + 5]
        val create = insns[i + 6]
        val ref = (create as? ReferenceInstruction)?.reference as? MethodReference
        val range = create as? RegisterRangeInstruction
        i.takeIf {
            (op as OneRegisterInstruction).registerA == 16 &&
                id.opcode == Opcode.CONST &&
                (id as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f01029b &&
                (id as OneRegisterInstruction).registerA == 14 &&
                title.opcode == Opcode.CONST &&
                (title as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f1406c5 &&
                create.opcode == Opcode.INVOKE_STATIC_RANGE &&
                ref?.definingClass == "Lva0;" && ref.name == "l" &&
                ref.returnType == "Lorg/chromium/ui/modelutil/PropertyModel;" &&
                ref.parameterTypes.map { it.toString() } ==
                    listOf("Landroid/content/Context;", "Lsa0;", "I", "I", "I", "Z") &&
                range?.startRegister == 12 && range.registerCount == 6
        }
    }
    check(sites.size == 1) { "Site data menu icon fingerprint changed" }
    impl.replaceInstruction(sites.single(), BuilderInstruction31i(
        Opcode.CONST, 16, 0x7f0904cd))
}
