package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import org.w3c.dom.Element

private const val SETTINGS = "Lorg/chromium/chrome/browser/settings/SettingsActivity;"
private const val MAIN_SETTINGS = "Lorg/chromium/chrome/browser/settings/MainSettings;"
private const val TRACKER = "Lorg/chromium/components/feature_engagement/internal/TrackerImpl;"
private const val MENU = "Landroid/view/Menu;"
private const val NS = "http://schemas.android.com/apk/res/android"

@Suppress("unused")
val titaniumHideDefaultBrowser = patch(
    name = "Titanium: Hide default browser setting",
    description = "Hides the default-browser preference in main settings without changing Android's browser role.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    execute {
        val v159 = isTitanium159()
        val target = Fingerprint(
            definingClass = MAIN_SETTINGS, name = if (v159) "g2" else "e2", returnType = "V",
            parameters = emptyList(), strings = listOf("default_browser")
        ).method
        val body = checkNotNull(target.implementation)
        check(body.registerCount == 7)
        val insns = body.instructions
        val sites = insns.indices.filter { i ->
            if (i < 1 || i + 3 >= insns.size) false else {
                val field = (insns[i - 1] as? ReferenceInstruction)?.reference as? FieldReference
                val call = (insns[i] as? ReferenceInstruction)?.reference as? MethodReference
                val key = (insns[i + 2] as? ReferenceInstruction)?.reference as? StringReference
                insns[i - 1].opcode == Opcode.SGET_OBJECT &&
                    field?.definingClass == (if (v159) titanium159Ref("Llk2;", "Lkk2;") else "Lsk2;") &&
                    field.name == (if (v159) "G0" else "D0") &&
                    field.type == (if (v159) titanium159Ref("Ls12;", "Lr12;") else "Lb22;") &&
                    insns[i].opcode == Opcode.INVOKE_VIRTUAL &&
                    call?.definingClass == (if (v159) titanium159Ref("Ls12;", "Lr12;") else "Lb22;") && call.name == "b" &&
                    call.returnType == "Z" && call.parameterTypes.isEmpty() &&
                    (insns[i] as FiveRegisterInstruction).registerCount == 1 &&
                    (insns[i] as FiveRegisterInstruction).registerC == 0 &&
                    insns[i + 1].opcode == Opcode.MOVE_RESULT &&
                    (insns[i + 1] as OneRegisterInstruction).registerA == 0 &&
                    key?.string == "default_browser" && insns[i + 3].opcode == Opcode.IF_EQZ &&
                    (insns[i + 3] as OneRegisterInstruction).registerA == 0
            }
        }
        check(sites.size == 1 && insns.any {
            val r = (it as? ReferenceInstruction)?.reference as? MethodReference
            r?.definingClass == MAIN_SETTINGS && r.name == (if (v159) "a2" else "Y1") &&
                r.returnType == "V" && r.parameterTypes.map { p -> p.toString() } == listOf("Ljava/lang/String;")
        }) { "Default browser preference consumer changed" }
        // The stock false branch removes just this preference by key.
        val i = sites.single()
        body.replaceInstruction(i, BuilderInstruction10x(Opcode.NOP))
        body.replaceInstruction(i + 1, BuilderInstruction11n(Opcode.CONST_4, 0, 0))
    }
}

@Suppress("unused")
val titaniumHideEducation = patch(
    name = "Titanium: Hide in-product tips",
    description = "Suppresses IPH-prefixed Chromium educational prompts, not permission or certificate dialogs.",
    default = false
) {
    category("Privacy and debloat")
    compatibleWith(titaniumCompatibility158And159)
    execute {
        val v159 = isTitanium159()
        val trigger = Fingerprint(
            definingClass = TRACKER, name = if (v159) "e" else "d", returnType = "Z",
            parameters = listOf("Ljava/lang/String;", if (v159) titanium159Ref("Lcr5;", "Ler5;") else "Lgr5;"),
            strings = listOf("InProductHelp.ShouldTriggerHelpUI.")
        ).method
        val would = Fingerprint(
            definingClass = TRACKER, name = "wouldTriggerHelpUi", returnType = "Z",
            parameters = listOf("Ljava/lang/String;")
        ).method
        check(checkNotNull(trigger.implementation).registerCount == 11 &&
            checkNotNull(would.implementation).registerCount == 4 &&
            listOf(trigger, would).all { (it.accessFlags and 8) == 0 })
        listOf(trigger, would).forEach { target ->
            target.addInstructionsWithLabels(0, """
                if-eqz p1, :original
                const-string v0, "IPH_"
                invoke-virtual {p1, v0}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z
                move-result v0
                if-eqz v0, :original
                const/4 v0, 0x0
                return v0
            """.trimIndent(), ExternalLabel("original", 0))
        }
    }
}

@Suppress("unused")
val titaniumDisableWidgets = patch(
    name = "Titanium: Disable home screen widgets",
    description = "Disables the four original Android widget providers (search, quick search, Dino and bookmarks).",
    default = false
) {
    category("Privacy and debloat")
    compatibleWith(titaniumCompatibility158And159)
    execute {
        val providers = setOf(
            "org.chromium.chrome.browser.quickactionsearchwidget.QuickActionSearchWidgetProvider\$QuickActionSearchWidgetProviderSearch",
            "org.chromium.chrome.browser.quickactionsearchwidget.QuickActionSearchWidgetProvider\$QuickActionSearchWidgetProviderDino",
            "com.google.android.apps.chrome.appwidget.bookmarks.BookmarkThumbnailWidgetProvider",
            "org.chromium.chrome.browser.searchwidget.SearchWidgetProvider"
        )
        document("AndroidManifest.xml").use { doc ->
            val receivers = doc.getElementsByTagName("receiver")
            val matches = (0 until receivers.length).mapNotNull { receivers.item(it) as? Element }
                .filter { it.getAttributeNS(NS, "name") in providers }
            check(matches.size == providers.size &&
                matches.map { it.getAttributeNS(NS, "name") }.toSet() == providers) {
                "Titanium widget providers changed"
            }
            matches.forEach { it.setAttributeNS(NS, "android:enabled", "false") }
        }
    }
}

@Suppress("unused")
val titaniumDisableSettingsTransitions = patch(
    name = "Titanium: Disable settings fragment transitions",
    description = "Disables settings fragment and fade animations and shortens the settings sliding-pane motion to 1ms. Keeps navigation and callbacks intact.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    execute {
        val target = Fingerprint(
            definingClass = SETTINGS, name = if (isTitanium159()) "r1" else "q1", returnType = "V",
            parameters = listOf(if (isTitanium159()) titanium159Ref("Lc01;", "Lb01;") else "Lk01;", titanium159Ref("Lua6;", "Lwa6;"))
        ).method
        val body = checkNotNull(target.implementation)
        check(body.registerCount == 4 && (target.accessFlags and 8) != 0)
        val ids = setOf(0x7f030028, 0x7f030029, 0x7f03002a, 0x7f03002b,
            0x7f020051, 0x7f020052, 0x7f020053, 0x7f020054)
        val insns = body.instructions
        val sites = insns.mapIndexedNotNull { i, op ->
            if (op.opcode != Opcode.CONST || i + 1 >= insns.size ||
                (op as? NarrowLiteralInstruction)?.narrowLiteral !in ids) return@mapIndexedNotNull null
            val store = insns[i + 1] as? TwoRegisterInstruction ?: return@mapIndexedNotNull null
            val field = (store as? ReferenceInstruction)?.reference as? FieldReference
            if ((op as OneRegisterInstruction).registerA == 3 && store.opcode == Opcode.IPUT &&
                store.registerA == 3 && store.registerB == 2 && field?.definingClass == (if (isTitanium159()) titanium159Ref("Lc01;", "Lb01;") else "Lk01;") &&
                field.type == "I" && field.name in setOf("b", "c", "d", "e")) i to field.name else null
        }
        check(sites.size == 8 && sites.groupingBy { it.second }.eachCount() ==
            mapOf("b" to 2, "c" to 2, "d" to 2, "e" to 2)) {
            "Settings animation assignments changed"
        }
        sites.forEach { (i, _) ->
            body.replaceInstruction(i, BuilderInstruction11n(Opcode.CONST_4, 3, 0))
        }
        synchronizeTitaniumSettingsHeader()
        disableTitaniumSettingsPaneMotion()
    }
}

@Suppress("unused")
val titaniumHideSettingsHelp = patch(
    name = "Titanium: Hide settings help",
    description = "Hides settings help and feedback actions, including fragment-specific help. Preserves back navigation and other menu items.",
    default = false
) {
    category("Settings")
    compatibleWith(titaniumCompatibility158And159)
    execute {
        val create = Fingerprint(
            definingClass = if (isTitanium159()) titanium159Ref("Lb9e;", "Ld9e;") else "Lg8e;", name = "b", returnType = "V",
            parameters = listOf(MENU, if (isTitanium159()) titanium159Ref("Lli2;", "Lki2;") else "Lsi2;", if (isTitanium159()) titanium159Ref("La9e;", "Lc9e;") else "Lf8e;")
        ).method
        val prepare = Fingerprint(
            definingClass = if (isTitanium159()) titanium159Ref("Lb9e;", "Ld9e;") else "Lg8e;", name = "d", returnType = "V",
            parameters = listOf(MENU, if (isTitanium159()) titanium159Ref("La9e;", "Lc9e;") else "Lf8e;")
        ).method
        val createBody = checkNotNull(create.implementation)
        val prepareBody = checkNotNull(prepare.implementation)
        check(createBody.registerCount == 6 && prepareBody.registerCount == 4 &&
            listOf(create, prepare).all { (it.accessFlags and 8) != 0 })
        fun hasLiteral(value: Int, instructions: List<com.android.tools.smali.dexlib2.iface.instruction.Instruction>) =
            instructions.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == value }
        check(hasLiteral(if (isTitanium159()) 0x7f0107bd else 0x7f0107ab, createBody.instructions) &&
            createBody.instructions.count {
                val r = (it as? ReferenceInstruction)?.reference as? MethodReference
                r?.definingClass == MENU && r.name == "add" &&
                    r.parameterTypes.map { p -> p.toString() } == List(4) { "I" }
            } == 1)
        val ids = if (isTitanium159()) listOf(0x7f0107bd, 0x7f0107c0, 0x7f0107bf, 0x7f010653) else listOf(0x7f0107ab, 0x7f0107ae, 0x7f0107ad, 0x7f010642)
        check(ids.all { hasLiteral(it, prepareBody.instructions) })
        // The create helper only adds the default Help item and its icon.
        create.addInstructions(0, "return-void")
        // Prepare helper also updates presentation of other items. Remove
        // only help IDs at entry, then run all original logic.
        prepare.addInstructions(0, ids.joinToString("\n") { id ->
            "const v0, 0x" + id.toString(16) +
                "\ninvoke-interface {p0, v0}, ${MENU}->removeItem(I)V"
        })
    }
}


/** Keep the original OverScroller invocation and callbacks, changing only
 * its duration when its parent is the settings-specific sliding pane. */
private fun disableTitaniumSettingsPaneMotion() {
    val owner = if (isTitanium159()) titanium159Ref("Lzci;", "Lbdi;") else "Lfbi;"
    val target = Fingerprint(definingClass = owner, name = "k",
        returnType = "Z", parameters = List(4) { "I" }).method
    val body = checkNotNull(target.implementation)
    check(body.registerCount == 21 && (target.accessFlags and 8) == 0)
    val insns = body.instructions
    val sites = insns.indices.filter { i ->
        val r = (insns[i] as? ReferenceInstruction)?.reference as? MethodReference
        val call = insns[i] as? RegisterRangeInstruction
        insns[i].opcode == Opcode.INVOKE_VIRTUAL_RANGE &&
            r?.definingClass == "Landroid/widget/OverScroller;" && r.name == "startScroll" &&
            r.returnType == "V" && r.parameterTypes.map { it.toString() } == List(5) { "I" } &&
            call?.startRegister == 1 && call.registerCount == 6
    }
    check(sites.size == 1)
    val i = sites.single()
    val next = insns[i + 2] as? FiveRegisterInstruction
    val ref = (next as? ReferenceInstruction)?.reference as? MethodReference
    check(insns[i + 1].opcode == Opcode.CONST_4 &&
        next?.registerCount == 2 && next.registerC == 0 &&
        ref?.definingClass == owner && ref.name == "r" && ref.returnType == "V")
    val clazz = mutableClassDefBy(owner)
    check(clazz.fields.any { it.name == "v" && it.type == "Landroid/view/ViewGroup;" })
    val name = "tvgSettingsSettleDuration"
    val args = listOf(owner, "I")
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(owner, name,
        args.map { ImmutableMethodParameter(it, emptySet(), null) }, "I",
        0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(4,
            listOf(ImmutableInstruction11x(Opcode.RETURN, 3)), emptyList(), emptyList())))
    helper.addInstructionsWithLabels(0, """
        iget-object v0, p0, ${owner}->v:Landroid/view/ViewGroup;
        instance-of v1, v0, ${if (isTitanium159()) titanium159Ref("Lbue;", "Ldue;") else "Lgte;"}
        if-eqz v1, :original
        const v1, ${if (isTitanium159()) 0x7f010a03 else 0x7f0109f1}
        invoke-virtual {v0, v1}, Landroid/view/View;->findViewById(I)Landroid/view/View;
        move-result-object v0
        if-eqz v0, :original
        const/4 p1, 0x1
        :original
        return p1
    """.trimIndent())
    check(clazz.methods.add(helper))
    // v0 remains the original receiver and v6 the fifth integer argument.
    target.addInstructions(i, """
        invoke-static {v0, v6}, ${owner}->tvgSettingsSettleDuration(${owner}I)I
        move-result v6
    """.trimIndent())
}

/** Header navigation separately assigns TRANSIT_FRAGMENT_FADE. Ensure the
 * new fragment is committed before the settings detail pane is revealed.
 * Do not reorder transactions in other uses of the generic header class. */
private fun synchronizeTitaniumSettingsHeader() {
    val v159 = isTitanium159()
    val owner = if (v159) titanium159Ref("Lp7c;", "Lr7c;") else "Ln7c;"
    val tx = if (v159) titanium159Ref("Lc01;", "Lb01;") else "Lk01;"
    val pane = if (v159) titanium159Ref("Lbue;", "Ldue;") else "Lgte;"
    val manager = titanium159Ref("Lec6;", "Lgc6;")
    val host = titanium159Ref("Lya6;", "Lab6;")
    val target = Fingerprint(definingClass = owner, name = if (v159) "w" else "x", returnType = "Z",
        parameters = listOf(if (v159) titanium159Ref("Le7c;", "Lg7c;") else "Lc7c;", "Landroidx/preference/Preference;")).method
    val body = checkNotNull(target.implementation)
    check(body.registerCount == 10)
    val insns = body.instructions
    fun calls(type: String, name: String, args: List<String>) = insns.indices.filter { i ->
        val r = (insns[i] as? ReferenceInstruction)?.reference as? MethodReference
        insns[i].opcode == Opcode.INVOKE_VIRTUAL &&
            r?.definingClass == type && r.name == name && r.returnType == "V" &&
            r.parameterTypes.map { it.toString() } == args
    }
    val opens = calls(pane, "n", emptyList())
    val commits = calls(tx, "f", emptyList())
    val replacements = calls(tx, "k", listOf("I", titanium159Ref("Lua6;", "Lwa6;"), "Ljava/lang/String;"))
    check(opens.size == 1 && commits.size == 2 && replacements.size == 2)
    val i = opens.single()
    val j = commits.first()
    val open = insns[i] as FiveRegisterInstruction
    val commit = insns[j] as FiveRegisterInstruction
    check(j == i + 1 && open.registerCount == 1 && open.registerC == 7 &&
        commit.registerCount == 1 && commit.registerC == (if (v159) 9 else 0) &&
        replacements.first() < i && replacements.last() > j &&
        insns.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == (if (v159) 0x7f010a05 else 0x7f0109f3) } &&
        insns.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == (if (v159) 0x7f010a03 else 0x7f0109f1) })
    val fade = insns.indices.filter { k ->
        val op = insns[k]
        op.opcode == Opcode.CONST_16 &&
            (op as? NarrowLiteralInstruction)?.narrowLiteral == 0x1003 &&
            (op as? OneRegisterInstruction)?.registerA == 1
    }
    val stores = insns.filter { op ->
        val f = (op as? ReferenceInstruction)?.reference as? FieldReference
        op.opcode == Opcode.IPUT && f?.definingClass == tx && f.name == "f" &&
            f.type == "I" && (op as? TwoRegisterInstruction)?.registerA == 1
    }
    check(fade.size == 1 && stores.size == 2 && fade.single() < i)
    val managerClass = mutableClassDefBy(manager)
    check(mapOf("b" to "Z", "x" to host, "K" to "Z", "h" to tx).all { (name, type) ->
        managerClass.fields.any { it.name == name && it.type == type && (it.accessFlags and 1) != 0 }
    } && classDefBy(host).fields.any {
        it.name == "t" && it.type == "Landroid/os/Handler;" && (it.accessFlags and 1) != 0
    } && classDefBy(tx).fields.any {
        it.name == "r" && it.type == manager && (it.accessFlags and 1) != 0
    })
    val flush = Fingerprint(definingClass = manager, name = "F", returnType = "V",
        parameters = emptyList()).method
    val state = Fingerprint(definingClass = manager, name = "T", returnType = "Z",
        parameters = emptyList()).method
    check((flush.accessFlags and 1) != 0 && (state.accessFlags and 1) != 0)
    val clazz = mutableClassDefBy(owner)
    val name = "tvgCommitHeaderBeforeOpen"
    val args = listOf(tx, pane)
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(owner, name,
        args.map { ImmutableMethodParameter(it, emptySet(), null) }, "V",
        0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(6,
            listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))
    helper.addInstructionsWithLabels(0, """
        const v0, ${if (v159) 0x7f010a03 else 0x7f0109f1}
        invoke-virtual {p1, v0}, Landroid/view/View;->findViewById(I)Landroid/view/View;
        move-result-object v0
        if-eqz v0, :stock
        invoke-virtual {p0}, ${tx}->f()V
        iget-object v0, p0, ${tx}->r:${manager}
        if-eqz v0, :open
        iget-boolean v1, v0, ${manager}->b:Z
        if-nez v1, :open
        iget-object v1, v0, ${manager}->x:${host}
        if-eqz v1, :open
        iget-boolean v2, v0, ${manager}->K:Z
        if-nez v2, :open
        iget-object v2, v0, ${manager}->h:${tx}
        if-nez v2, :open
        invoke-virtual {v0}, ${manager}->T()Z
        move-result v2
        if-nez v2, :open
        iget-object v1, v1, ${host}->t:Landroid/os/Handler;
        if-eqz v1, :open
        invoke-virtual {v1}, Landroid/os/Handler;->getLooper()Landroid/os/Looper;
        move-result-object v1
        invoke-static {}, Landroid/os/Looper;->myLooper()Landroid/os/Looper;
        move-result-object v2
        if-ne v1, v2, :open
        invoke-virtual {v0}, ${manager}->F()V
        :open
        invoke-virtual {p1}, ${pane}->n()V
        return-void
        :stock
        invoke-virtual {p1}, ${pane}->n()V
        invoke-virtual {p0}, ${tx}->f()V
        return-void
    """.trimIndent())
    check(clazz.methods.add(helper))
    body.replaceInstruction(fade.single(), BuilderInstruction11n(Opcode.CONST_4, 1, 0))
    body.replaceInstruction(i, BuilderInstruction10x(Opcode.NOP))
    body.replaceInstruction(j, BuilderInstruction35c(Opcode.INVOKE_STATIC,
        2, commit.registerC, 7, 0, 0, 0, ImmutableMethodReference(owner, name, args, "V")))
}
