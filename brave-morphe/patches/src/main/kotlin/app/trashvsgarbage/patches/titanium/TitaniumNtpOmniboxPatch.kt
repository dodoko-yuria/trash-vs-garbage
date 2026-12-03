package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x

private const val NTP_MANAGER = "Lj5a;"
private const val NTP = "Lm5a;"
private const val NTP_COORDINATOR = "Lb6a;"
private const val DELEGATE = "Lwdh;"
private const val TOOLBAR = "Lorg/chromium/chrome/browser/toolbar/top/ToolbarPhone;"
private const val FAKEBOX = "Lorg/chromium/chrome/browser/ntp/search/SearchBoxContainerView;"
private const val LINEAR_LAYOUT = "Landroid/widget/LinearLayout;"

/** Titanium 158.0.8127.107 ARM64. Chromium normally treats the unfocused
 * omnibox on NTP as a page-inline search surface. Use its existing ordinary
 * toolbar branch instead of manually changing ToolbarPhone visibility.
 * Leave the actual fakebox object and listeners intact, but exclude the
 * view from layout. No URL or search provider modification.
 */
@Suppress("unused")
val titaniumStandardNtpOmnibox = patch(
    name = "Titanium: Standard address bar on new tab",
    description = "Uses the regular browser toolbar address bar on the new tab page instead of the large inline search box. Keeps shortcuts, address editing and search.",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    execute {
        val mode = Fingerprint(
            definingClass = NTP_MANAGER, name = "c",
            returnType = "Z", parameters = emptyList()
        ).method
        val modeBody = checkNotNull(mode.implementation)
        check(modeBody.registerCount == 3 && (mode.accessFlags and 8) == 0)
        val fields = modeBody.instructions.mapNotNull {
            (it as? ReferenceInstruction)?.reference as? FieldReference
        }.map { Triple(it.definingClass, it.name, it.type) }
        check(fields == listOf(
            Triple(NTP_MANAGER, "f", NTP),
            Triple(NTP, "R", "Z"),
            Triple(NTP, "C", "Z"),
            Triple(NTP, "H", NTP_COORDINATOR),
            Triple(NTP_COORDINATOR, "Y", "Z")
        )) { "Titanium inline NTP mode changed" }

        // Verify the live toolbar consumer and its forwarding delegate,
        // rather than assuming a same-named method is the NTP mode gate.
        val delegate = Fingerprint(
            definingClass = DELEGATE, name = "l",
            returnType = "Z", parameters = emptyList()
        ).method
        check(checkNotNull(delegate.implementation).instructions.count {
            val r = (it as? ReferenceInstruction)?.reference as? MethodReference
            it.opcode == Opcode.INVOKE_VIRTUAL && r?.definingClass == NTP_MANAGER &&
                r.name == "c" && r.returnType == "Z" && r.parameterTypes.isEmpty()
        } == 1) { "Titanium NTP delegate changed" }
        val toolbar = Fingerprint(
            definingClass = TOOLBAR, name = "J0",
            returnType = "Z", parameters = emptyList()
        ).method
        check(checkNotNull(toolbar.implementation).instructions.count {
            val r = (it as? ReferenceInstruction)?.reference as? MethodReference
            it.opcode == Opcode.INVOKE_INTERFACE && r?.definingClass == "Lg6a;" &&
                r.name == "l" && r.returnType == "Z" && r.parameterTypes.isEmpty()
        } == 1) { "Titanium toolbar NTP consumer changed" }

        val boxClass = mutableClassDefBy(FAKEBOX)
        check(boxClass.superclass == LINEAR_LAYOUT &&
            boxClass.methods.none {
                it.name == "setVisibility" && it.parameterTypes.map { p -> p.toString() } == listOf("I")
            }) { "Titanium fakebox class changed" }
        val inflate = Fingerprint(
            definingClass = FAKEBOX, name = "onFinishInflate",
            returnType = "V", parameters = emptyList()
        ).method
        val body = checkNotNull(inflate.implementation)
        val instructions = body.instructions
        check(body.registerCount == 9 && (inflate.accessFlags and 8) == 0 &&
            instructions.size > 2)
        val superCall = instructions[0] as? FiveRegisterInstruction
        val superRef = (superCall as? ReferenceInstruction)?.reference as? MethodReference
        check(superCall?.opcode == Opcode.INVOKE_SUPER &&
            superCall.registerCount == 1 && superCall.registerC == 8 &&
            superRef?.definingClass == "Landroid/view/View;" &&
            superRef.name == "onFinishInflate" && superRef.returnType == "V" &&
            superRef.parameterTypes.isEmpty() && instructions[1].opcode == Opcode.CONST
        ) { "Titanium fakebox initialization changed" }

        // An ordinary View.GONE collapses the entire search row including
        // its own margins in LinearLayout. Override only this NTP subclass
        // so later visibility updates cannot resurrect its reserved space.
        val visibility = MutableMethod(ImmutableMethod(
            FAKEBOX, "setVisibility",
            listOf(ImmutableMethodParameter("I", emptySet(), null)),
            "V", 0x0001, emptySet(), emptySet(),
            ImmutableMethodImplementation(2,
                listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())
        ))
        visibility.addInstructions(0, """
            const/16 p1, 0x8
            invoke-super {p0, p1}, ${LINEAR_LAYOUT}->setVisibility(I)V
        """.trimIndent())
        check(boxClass.methods.add(visibility))

        // At entry immediately after the super call, p0 is still the
        // original receiver and v0 is overwritten by the next stock CONST.
        // Do not touch the reused receiver register at the method exit.
        inflate.addInstructions(1, """
            const/16 v0, 0x8
            invoke-virtual {p0, v0}, ${FAKEBOX}->setVisibility(I)V
        """.trimIndent())
        mode.addInstructions(0, "const/4 v0, 0x0\nreturn v0")
    }
}
