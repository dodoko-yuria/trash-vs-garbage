package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11n
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference

/** The three audited methods have live input parameters at entry. Do not inject
 * into constructors or method exits where R8 has reused receiver registers.
 * Keep actual preference objects in their hierarchy for non-null lookups. */
internal fun hidePreferenceKeys(keys: List<String>) {
    check(keys.isNotEmpty() && keys.all(bravePreferenceKeyPattern::matches))
    braveHiddenPreferenceKeys.addAll(keys)
}

private fun applyHiddenPreferenceKeys(keys: List<String>) {
    check(keys.isNotEmpty() && keys.all(bravePreferenceKeyPattern::matches))
    val clazz = mutableClassDefBy(PREF)
    check(clazz.fields.any { it.name == "G" && it.type == "Ljava/lang/String;" && (it.accessFlags and 1) != 0 })
    val visibility = method(PREF, "J0", "V", listOf("Z"))
    val assign = method(PREF, "t0", "V", listOf("Ljava/lang/String;"))
    val group = method("Lm0f;", "R0", "V", listOf(PREF))
    check(listOf(visibility, assign, group).all { (it.accessFlags and 8) == 0 })
    check(checkNotNull(visibility.implementation).registerCount == 3 &&
        checkNotNull(assign.implementation).registerCount == 3 &&
        checkNotNull(group.implementation).registerCount == 9)
    val name = "tvgHidden_selected"
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(
        PREF, name, listOf(ImmutableMethodParameter("Ljava/lang/String;", emptySet(), null)),
        "Z", 0x0009, emptySet(), emptySet(),
        ImmutableMethodImplementation(2, listOf(
            ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
            ImmutableInstruction11x(Opcode.RETURN, 0)
        ), emptyList(), emptyList())
    ))
    val tests = keys.distinct().joinToString("\n") { key ->
        """
        const-string v0, "$key"
        invoke-virtual {v0, p0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
        move-result v0
        if-nez v0, :hidden
        """.trimIndent()
    }
    helper.addInstructionsWithLabels(0, "$tests\nconst/4 v0, 0x0\nreturn v0\n:hidden\nconst/4 v0, 0x1\nreturn v0")
    check(clazz.methods.add(helper))
    addAdapterVisibilityFilter(name)
    visibility.addInstructionsWithLabels(0, """
        if-eqz p1, :original
        iget-object v0, p0, $PREF->G:Ljava/lang/String;
        invoke-static {v0}, $PREF->$name(Ljava/lang/String;)Z
        move-result v0
        if-eqz v0, :original
        const/4 p1, 0x0
    """.trimIndent(), ExternalLabel("original", 0))
    group.addInstructionsWithLabels(0, """
        if-eqz p1, :original
        iget-object v0, p1, $PREF->G:Ljava/lang/String;
        invoke-static {v0}, $PREF->$name(Ljava/lang/String;)Z
        move-result v0
        if-eqz v0, :original
        const/4 v0, 0x0
        invoke-virtual {p1, v0}, $PREF->J0(Z)V
    """.trimIndent(), ExternalLabel("original", 0))
    assign.addInstructionsWithLabels(0, """
        invoke-static {p1}, $PREF->$name(Ljava/lang/String;)Z
        move-result v0
        if-eqz v0, :original
        const/4 v0, 0x0
        invoke-virtual {p0, v0}, $PREF->J0(Z)V
    """.trimIndent(), ExternalLabel("original", 0))
}

/** Change only explicitly named boolean writes. */
internal fun preventPrefEnable(keys: List<String>) {
    braveBlockedPreferenceKeys.addAll(keys)
}

private fun applyBlockedPreferenceKeys(keys: List<String>) {
    val setter = method(PREFS, "f", "V", listOf("Ljava/lang/String;", "Z"))
    check(checkNotNull(setter.implementation).registerCount == 5 && (setter.accessFlags and 8) == 0)
    val tests = keys.distinct().joinToString("\n") { key ->
        """
        const-string v0, "$key"
        invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
        move-result v0
        if-nez v0, :off
        """.trimIndent()
    }
    setter.addInstructionsWithLabels(0, """
        if-eqz p2, :original
        $tests
        goto :original
        :off
        const/4 p2, 0x0
    """.trimIndent(), ExternalLabel("original", 0))
}

/** Replace an existing 35c invoke with a static call whose parameter types
 * exactly reproduce the original receiver and arguments. Keep all registers,
 * branch labels and instruction width; never borrow caller scratch registers. */
internal fun MutableMethod.replaceInvoke(index: Int, ref: ImmutableMethodReference) {
    val impl = checkNotNull(implementation)
    val insn = impl.instructions[index] as FiveRegisterInstruction
    check(insn.registerCount == ref.parameterTypes.size)
    impl.replaceInstruction(index, BuilderInstruction35c(
        Opcode.INVOKE_STATIC, insn.registerCount, insn.registerC, insn.registerD,
        insn.registerE, insn.registerF, insn.registerG, ref
    ))
}

internal fun MutableMethod.invokes(owner: String, name: String, result: String, args: List<String>): List<Int> =
    checkNotNull(implementation).instructions.mapIndexedNotNull { i, insn ->
        val ref = (insn as? ReferenceInstruction)?.reference as? MethodReference
        i.takeIf { insn is FiveRegisterInstruction &&
            (insn.opcode == Opcode.INVOKE_VIRTUAL || insn.opcode == Opcode.INVOKE_INTERFACE) &&
            ref?.definingClass == owner && ref.name == name && ref.returnType == result &&
            ref.parameterTypes.map { it.toString() } == args }
    }

/** Add a private static boolean wrapper in the caller's own class. Only
 * the designated preference key is overridden; other keys call the real API. */
internal fun forceSharedPreferenceReadFalse(target: MutableMethod, key: String, expectedCalls: Int) {
    val owner = target.definingClass
    val shared = "Landroid/content/SharedPreferences;"
    val args = listOf("Ljava/lang/String;", "Z")
    val sites = target.invokes(shared, "getBoolean", "Z", args)
    check(sites.size == expectedCalls) { "SharedPreferences fingerprint changed: $owner" }
    val clazz = mutableClassDefBy(owner)
    val name = "tvgReadBoolean"
    check(clazz.methods.none { it.name == name })
    val allArgs = listOf(shared) + args
    val wrapper = MutableMethod(ImmutableMethod(
        owner, name, allArgs.map { ImmutableMethodParameter(it, emptySet(), null) },
        "Z", 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(4, listOf(
            ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
            ImmutableInstruction11x(Opcode.RETURN, 0)
        ), emptyList(), emptyList())
    ))
    wrapper.addInstructionsWithLabels(0, """
        const-string v0, "$key"
        invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
        move-result v0
        if-nez v0, :off
        invoke-interface {p0, p1, p2}, $shared->getBoolean(Ljava/lang/String;Z)Z
        move-result v0
        return v0
        :off
        const/4 v0, 0x0
        return v0
    """.trimIndent())
    check(clazz.methods.add(wrapper))
    val ref = ImmutableMethodReference(owner, name, allArgs, "Z")
    sites.forEach { target.replaceInvoke(it, ref) }
}


/** Filter the visible-list snapshot, including preferences whose backing
 * visibility was set directly by Brave. Chain guards from selected patches
 * so the outcome does not depend on patch execution order. */
private fun addAdapterVisibilityFilter(hiddenName: String) {
    val owner = "Lq0f;"
    val target = method(owner, "D", "Ljava/util/ArrayList;", listOf("Lm0f;"))
    val impl = checkNotNull(target.implementation)
    check(impl.registerCount == 15)
    val sites = impl.instructions.mapIndexedNotNull { i, insn ->
        val ref = (insn as? ReferenceInstruction)?.reference
        val field = ref as? FieldReference
        val call = ref as? MethodReference
        i.takeIf {
            (insn.opcode == Opcode.IGET_BOOLEAN && field?.definingClass == PREF &&
                field.name == "S" && field.type == "Z") ||
            (insn.opcode == Opcode.INVOKE_STATIC && call?.definingClass == owner &&
                call.name.startsWith("tvgVisible_") && call.returnType == "Z" &&
                call.parameterTypes.map { it.toString() } == listOf(PREF))
        }
    }
    check(sites.size == 1) { "Settings adapter visibility fingerprint changed" }
    val index = sites.single()
    val old = impl.instructions[index]
    val previous = ((old as? ReferenceInstruction)?.reference as? MethodReference)?.name
    val fallback = if (previous == null) {
        val read = old as TwoRegisterInstruction
        check(read.registerA == 9 && read.registerB == 8)
        "iget-boolean v0, p0, $PREF->S:Z"
    } else {
        check((old as FiveRegisterInstruction).registerCount == 1 && old.registerC == 8)
        check(impl.instructions[index + 1].opcode == Opcode.MOVE_RESULT &&
            (impl.instructions[index + 1] as OneRegisterInstruction).registerA == 9)
        "invoke-static {p0}, $owner->$previous($PREF)Z\nmove-result v0"
    }
    val name = "tvgVisible_" + hiddenName.removePrefix("tvgHidden_")
    val clazz = mutableClassDefBy(owner)
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(
        owner, name, listOf(ImmutableMethodParameter(PREF, emptySet(), null)),
        "Z", 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(3, listOf(
            ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
            ImmutableInstruction11x(Opcode.RETURN, 0)
        ), emptyList(), emptyList())
    ))
    helper.addInstructionsWithLabels(0, """
        iget-object v0, p0, $PREF->G:Ljava/lang/String;
        invoke-static {v0}, $PREF->$hiddenName(Ljava/lang/String;)Z
        move-result v0
        if-nez v0, :hidden
        $fallback
        return v0
        :hidden
        const/4 v0, 0x0
        return v0
    """.trimIndent())
    check(clazz.methods.add(helper))
    val ref = ImmutableMethodReference(owner, name, listOf(PREF), "Z")
    if (previous == null) {
        impl.replaceInstruction(index, BuilderInstruction35c(Opcode.INVOKE_STATIC, 1, 8, 0, 0, 0, 0, ref))
        target.addInstructions(index + 1, "move-result v9")
    } else {
        target.replaceInvoke(index, ref)
    }
}

// These sets are scoped to one Patcher invocation by nativeExtraction's
// dependency. Finalization runs after all selected contributors.
private val bravePreferenceKeyPattern = Regex("[a-z0-9_]+")
private val braveHiddenPreferenceKeys = linkedSetOf<String>()
private val braveBlockedPreferenceKeys = linkedSetOf<String>()
internal fun resetBravePreferenceFilters() {
    braveHiddenPreferenceKeys.clear()
    braveBlockedPreferenceKeys.clear()
}
internal fun applyBravePreferenceFilters() {
    if (braveHiddenPreferenceKeys.isNotEmpty()) applyHiddenPreferenceKeys(braveHiddenPreferenceKeys.toList())
    if (braveBlockedPreferenceKeys.isNotEmpty()) applyBlockedPreferenceKeys(braveBlockedPreferenceKeys.toList())
}
