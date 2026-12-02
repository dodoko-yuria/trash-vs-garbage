package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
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
        synchronizeSettingsHeaderTransaction()
        disableSettingsPaneMotion()
        finishSettingsNavigationBeforeDraw()
        println("[Settings transitions] Header commit-first, local fade disabled, programmatic pane settle completed before draw")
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
        const/4 p1, 0x1
        :original
        return p1
    """.trimIndent())
    check(clazz.methods.add(helper))
    target.addInstructions(i, """
        invoke-static {v11, v5}, $owner->$name(${owner}I)I
        move-result v5
    """.trimIndent())
}


/** The preference header callback (Lu0f.t0) opens its detail pane BEFORE
 * queuing the replacement transaction. With the near-instant settings scroller
 * this reveals the old detail under the main Settings title. Q4 is not
 * the ordinary header click path. Keep the two original operations, but
 * commit and safely flush before opening this particular settings pane.
 * Other users of PreferenceHeaderFragmentCompat keep their original order.
 */
private fun synchronizeSettingsHeaderTransaction() {
    val owner = "Lu0f;"
    val fragment = "Lzv7;"
    val manager = "Lix7;"
    val host = "Ldw7;"
    val tx = "Lt61;"
    val pane = "Luwh;"
    val view = "Landroid/view/View;"
    val target = method(owner, "t0", "Z",
        listOf("Lj0f;", PREF))
    val impl = checkNotNull(target.implementation)
    val insns = impl.instructions
    val opens = target.invokes(pane, "n", "V", emptyList())
    val commits = target.invokes(tx, "f", "V", emptyList())
    val replacements = target.invokes(tx, "k", "V", listOf("I", fragment, "Ljava/lang/String;"))
    val headerId = insns.any { it.opcode == Opcode.CONST &&
        (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f010c72 }
    val detailId = insns.any { it.opcode == Opcode.CONST &&
        (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f010c70 }
    check(impl.registerCount == 10 && opens.size == 1 && commits.size == 2 &&
        replacements.size == 2 && headerId && detailId) {
        "Settings header navigation fingerprint changed"
    }
    val i = opens.single()
    val commit = commits.first()
    val openCall = insns[i] as FiveRegisterInstruction
    val commitCall = insns[commit] as FiveRegisterInstruction
    check(commit == i + 1 && replacements.first() < i &&
        commits.last() > replacements.last() && replacements.last() > commit &&
        insns[i].opcode == Opcode.INVOKE_VIRTUAL &&
        openCall.registerCount == 1 && openCall.registerC == 7 &&
        insns[commit].opcode == Opcode.INVOKE_VIRTUAL &&
        commitCall.registerCount == 1 && commitCall.registerC == 0 &&
        insns[i - 1].opcode == Opcode.CHECK_CAST &&
        (insns[i - 1] as OneRegisterInstruction).registerA == 7) {
        "Settings header open/commit registers changed"
    }
    val fade = insns.mapIndexedNotNull { index, op ->
        index.takeIf { op.opcode == Opcode.CONST_16 &&
            (op as? NarrowLiteralInstruction)?.narrowLiteral == 0x1003 &&
            (op as? OneRegisterInstruction)?.registerA == 1 }
    }
    val transitStores = insns.filter { op ->
        val field = (op as? ReferenceInstruction)?.reference as? FieldReference
        val regs = op as? TwoRegisterInstruction
        op.opcode == Opcode.IPUT && field?.definingClass == tx &&
            field.name == "f" && field.type == "I" && regs?.registerA == 1
    }
    check(fade.size == 1 && transitStores.size == 2 && fade.single() < i) {
        "Settings fragment fade assignment changed"
    }
    // Clear the local TRANSIT_FRAGMENT_FADE value, not a global animation.
    impl.replaceInstruction(fade.single(), BuilderInstruction11n(Opcode.CONST_4, 1, 0))
    val managerClass = mutableClassDefBy(manager)
    val hostClass = mutableClassDefBy(host)
    val requiredFields = mapOf("b" to "Z", "x" to host, "K" to "Z", "h" to tx)
    check(requiredFields.all { (name, type) ->
        managerClass.fields.any { it.name == name && it.type == type && (it.accessFlags and 1) != 0 }
    } && hostClass.fields.any {
        it.name == "w" && it.type == "Landroid/os/Handler;" && (it.accessFlags and 1) != 0
    } && mutableClassDefBy(tx).fields.any {
        it.name == "r" && it.type == manager && (it.accessFlags and 1) != 0
    }) { "Settings fragment manager safety fields changed" }
    val flushMethod = method(manager, "F", "V", emptyList())
    check((flushMethod.accessFlags and 1) != 0 &&
        flushMethod.invokes(manager, "C", "Z", listOf("Z")).size == 1 &&
        flushMethod.invokes(manager, "I", "V", emptyList()).size == 1)
    val guardMethod = method(manager, "B", "V", listOf("Z"))
    check(guardMethod.invokes(manager, "U", "Z", emptyList()).size == 1)
    check((method(manager, "U", "Z", emptyList()).accessFlags and 1) != 0)
    val clazz = mutableClassDefBy(owner)
    val name = "tvgCommitHeaderBeforeOpen"
    val args = listOf(tx, pane)
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(
        owner, name, args.map { ImmutableMethodParameter(it, emptySet(), null) },
        "V", 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(6, listOf(
            com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x(Opcode.RETURN_VOID)
        ), emptyList(), emptyList())
    ))
    helper.addInstructionsWithLabels(0, """
        const v0, 0x7f010c71
        invoke-virtual {p1, v0}, $view->findViewById(I)$view
        move-result-object v0
        if-eqz v0, :stock
        invoke-virtual {p0}, $tx->f()V
        iget-object v0, p0, $tx->r:$manager
        if-eqz v0, :defer
        iget-boolean v1, v0, $manager->b:Z
        if-nez v1, :defer
        iget-object v1, v0, $manager->x:$host
        if-eqz v1, :defer
        iget-boolean v2, v0, $manager->K:Z
        if-nez v2, :defer
        iget-object v2, v0, $manager->h:$tx
        if-nez v2, :defer
        invoke-virtual {v0}, $manager->U()Z
        move-result v2
        if-nez v2, :defer
        iget-object v1, v1, $host->w:Landroid/os/Handler;
        if-eqz v1, :defer
        invoke-virtual {v1}, Landroid/os/Handler;->getLooper()Landroid/os/Looper;
        move-result-object v1
        invoke-static {}, Landroid/os/Looper;->myLooper()Landroid/os/Looper;
        move-result-object v2
        if-ne v1, v2, :defer
        invoke-virtual {v0}, $manager->F()V
        const-string v1, "TVG_Settings"
        const-string v2, "Header transaction executed before pane open"
        invoke-static {v1, v2}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I
        goto :open
        :defer
        const-string v1, "TVG_Settings"
        const-string v2, "Header transaction queued; unsafe to flush"
        invoke-static {v1, v2}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I
        :open
        invoke-virtual {p1}, $pane->n()V
        return-void
        :stock
        invoke-virtual {p1}, $pane->n()V
        invoke-virtual {p0}, $tx->f()V
        return-void
    """.trimIndent())
    check(clazz.methods.add(helper))
    // The audited header branch holds the transaction in v0 and the pane
    // in v7. Replace both calls with one wrapper, preserving all other
    // navigation branches and the original transaction/back-stack contents.
    impl.replaceInstruction(i, BuilderInstruction10x(Opcode.NOP))
    impl.replaceInstruction(commit, BuilderInstruction35c(
        Opcode.INVOKE_STATIC, 2, 0, 7, 0, 0, 0,
        ImmutableMethodReference(owner, name, args, "V")
    ))
}


/** Complete only programmatic settings navigation after c()/n() have
 * restored child visibility and written the requested D state. Do not
 * call computeScroll or flush transactions from onLayout. The stock
 * ViewDragHelper applies the final position and dispatches its normal
 * position and idle callbacks; the existing invalidate remains queued.
 * Gesture release and non-settings panes retain their previous path. */
private fun finishSettingsNavigationBeforeDraw() {
    val pane = "Luwh;"
    val drag = "Lltl;"
    val controller = "Lkwh;"
    val view = "Landroid/view/View;"
    val scroller = "Landroid/widget/OverScroller;"
    val paneClass = mutableClassDefBy(pane)
    val dragClass = mutableClassDefBy(drag)
    val controllerClass = mutableClassDefBy(controller)
    fun hasPublicField(fields: Iterable<com.android.tools.smali.dexlib2.iface.Field>,
        name: String, type: String) = fields.any {
        it.name == name && it.type == type && (it.accessFlags and 1) != 0
    }
    check(mapOf("u" to "Z", "E" to "Z", "D" to "Z", "z" to controller).all { (n, t) ->
        hasPublicField(paneClass.fields, n, t)
    } && hasPublicField(controllerClass.fields, "f", drag) &&
        mapOf("a" to "B", "t" to view, "r" to scroller).all { (n, t) ->
            hasPublicField(dragClass.fields, n, t)
        }) { "Settings pane completion fields changed" }
    val advance = method(drag, "h", "Z", emptyList())
    val idle = method(drag, "r", "V", listOf("I"))
    check((advance.accessFlags and 1) != 0 && (idle.accessFlags and 1) != 0 &&
        advance.invokes(scroller, "computeScrollOffset", "Z", emptyList()).size == 1 &&
        advance.invokes(scroller, "getCurrX", "I", emptyList()).size == 1 &&
        advance.invokes(view, "offsetLeftAndRight", "V", listOf("I")).size == 1 &&
        advance.invokes(view, "offsetTopAndBottom", "V", listOf("I")).size == 1 &&
        advance.invokes(view, "post", "Z", listOf("Ljava/lang/Runnable;")).size == 1 &&
        idle.invokes(view, "removeCallbacks", "Z", listOf("Ljava/lang/Runnable;")).size == 1 &&
        idle.invokes("Ljtl;", "j", "V", listOf("I")).size == 1) {
        "ViewDragHelper completion path changed"
    }

    val name = "tvgFinishSettingsNavigation"
    val args = listOf(pane)
    check(paneClass.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(
        pane, name, args.map { ImmutableMethodParameter(it, emptySet(), null) },
        "V", 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(6, listOf(
            com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x(Opcode.RETURN_VOID)
        ), emptyList(), emptyList())
    ))
    helper.addInstructionsWithLabels(0, """
        iget-boolean v0, p0, $pane->u:Z
        if-eqz v0, :done
        iget-boolean v0, p0, $pane->E:Z
        if-nez v0, :done
        invoke-virtual {p0}, $view->isInLayout()Z
        move-result v0
        if-nez v0, :done
        const v0, 0x7f010c71
        invoke-virtual {p0, v0}, $view->findViewById(I)$view
        move-result-object v0
        if-eqz v0, :done
        iget-object v0, p0, $pane->z:$controller
        if-eqz v0, :done
        iget-object v0, v0, $controller->f:$drag
        if-eqz v0, :done
        iget-byte v1, v0, $drag->a:B
        const/4 v2, 0x2
        if-ne v1, v2, :done
        iget-object v3, v0, $drag->t:$view
        if-eqz v3, :done
        iget-object v4, v0, $drag->r:$scroller
        if-eqz v4, :done

        invoke-virtual {v4}, $scroller->abortAnimation()V
        invoke-virtual {v0}, $drag->h()Z
        move-result v1

        # Do not terminate a new settle started by a position callback.
        iget-byte v1, v0, $drag->a:B
        if-ne v1, v2, :done
        iget-object v1, v0, $drag->t:$view
        if-ne v1, v3, :done
        invoke-virtual {v4}, $scroller->isFinished()Z
        move-result v1
        if-eqz v1, :done
        const/4 v1, 0x0
        invoke-virtual {v0, v1}, $drag->r(I)V
        const-string v0, "TVG_Settings"
        const-string v1, "Programmatic pane settled before draw"
        invoke-static {v0, v1}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I
        :done
        return-void
    """.trimIndent())
    check(paneClass.methods.add(helper))

    listOf("n" to "V", "c" to "Z").forEach { (methodName, returnType) ->
        val navigation = method(pane, methodName, returnType, emptyList())
        val impl = checkNotNull(navigation.implementation)
        val insns = impl.instructions
        val slide = navigation.invokes(pane, "s", "Z", listOf("F"))
        val writes = insns.mapIndexedNotNull { i, op ->
            val field = (op as? ReferenceInstruction)?.reference as? FieldReference
            val regs = op as? TwoRegisterInstruction
            i.takeIf { op.opcode == Opcode.IPUT_BOOLEAN &&
                field?.definingClass == pane && field.name == "D" && field.type == "Z" &&
                regs?.registerB == 2 }
        }
        check(impl.registerCount == 3 && (navigation.accessFlags and 8) == 0 &&
            slide.size == 1 && writes.size == 2 &&
            writes.first() < slide.single() && slide.single() < writes.last() &&
            (insns[slide.single()] as FiveRegisterInstruction).registerC == 2) {
            "Settings open/close state assignment changed: " + methodName
        }
        // Only the successful path writes D after s(). Keep return registers
        // intact and do not touch the early non-slideable/first-layout path.
        navigation.addInstructions(writes.last() + 1,
            "invoke-static {p0}, $pane->$name($pane)V")
    }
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
