package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.booleanOption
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

private val NTP_MANAGER get() = if (isTitanium159()) titanium159Ref("Ll6a;", "Ln6a;") else "Lj5a;"
private val NTP get() = if (isTitanium159()) titanium159Ref("Lo6a;", "Lq6a;") else "Lm5a;"
private val NTP_COORDINATOR get() = if (isTitanium159()) titanium159Ref("Ld7a;", "Lf7a;") else "Lb6a;"
private val DELEGATE get() = if (isTitanium159()) titanium159Ref("Lcfh;", "Lefh;") else "Lwdh;"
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
    description = "Uses the regular browser toolbar address bar on the new tab page instead of the large inline search box. Optionally makes the unfocused new-tab fill transparent and hides its search-engine logo. Restores search-engine icons in Settings independently of the address-bar logo option. Keeps shortcuts, address editing and search.",
    default = false
) {
    category("New tab and address bar")
    compatibleWith(titaniumCompatibility158And159)
    extendWith { createTitaniumSearchEngineIconCallbackDex() }
    val transparentBackground by booleanOption(key = "transparentBackground", default = true,
        title = "Transparent address bar", description = "Remove the background of the unfocused address bar on the new tab page.", required = true)
    val hideSearchLogo by booleanOption(key = "hideSearchLogo", default = true,
        title = "Hide search-engine logo", description = "Hide the logo and reclaim its reserved space on the new tab page. Website security indicators and search-engine icons in Settings are retained.", required = true)
    execute {
        println("[TVG/Titanium] NTP address bar: transparent=${transparentBackground != false}, hideLogo=${hideSearchLogo != false}; settings icons restored")
        restoreTitaniumSearchEngineIcons()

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
            Triple(NTP, if (isTitanium159()) "P" else "R", "Z"),
            Triple(NTP, "C", "Z"),
            Triple(NTP, if (isTitanium159()) "F" else "H", NTP_COORDINATOR),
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
            definingClass = TOOLBAR, name = if (isTitanium159()) "M0" else "J0",
            returnType = "Z", parameters = emptyList()
        ).method
        check(checkNotNull(toolbar.implementation).instructions.count {
            val r = (it as? ReferenceInstruction)?.reference as? MethodReference
            it.opcode == Opcode.INVOKE_INTERFACE && r?.definingClass == (if (isTitanium159()) titanium159Ref("Li7a;", "Lk7a;") else "Lg6a;") &&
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

        if (transparentBackground != false) {
            // B0 computes the location-bar fill color. Only override unfocused
            // new-tab pages (regular and incognito), not arbitrary URLs.
            val color = Fingerprint(definingClass = TOOLBAR, name = if (isTitanium159()) "D0" else "B0",
                returnType = "I", parameters = listOf("I")).method
            val colorBody = checkNotNull(color.implementation)
            check(colorBody.registerCount == 4 && (color.accessFlags and 8) == 0 &&
                colorBody.instructions.any {
                    val r = (it as? ReferenceInstruction)?.reference as? MethodReference
                    r?.definingClass == (if (isTitanium159()) titanium159Ref("Lo2h;", "Lq2h;") else "Lk1h;") && r.name == "b" && r.returnType == "I"
                } &&
                colorBody.instructions.any {
                    val f = (it as? ReferenceInstruction)?.reference as? FieldReference
                    f?.definingClass == TOOLBAR && f.name == (if (isTitanium159()) "X0" else "W0") && f.type == "I"
                }) { "Titanium toolbar fill calculation changed" }
            color.addInstructionsWithLabels(0, """
                iget-object v0, p0, ${if (isTitanium159()) titanium159Ref("Ljdh;->u:Lich;", "Lldh;->u:Lkch;") else "Lzbh;->u:Lyah;"}
                if-eqz v0, :original
                invoke-interface {v0}, ${if (isTitanium159()) titanium159Ref("Lich;->i", "Lkch;->i") else "Lyah;->k"}()Lorg/chromium/url/GURL;
                move-result-object v0
                if-eqz v0, :original
                invoke-static {v0}, ${if (isTitanium159()) titanium159Ref("Lj3i;", "Ll3i;") else "Lp1i;"}->l(Lorg/chromium/url/GURL;)Z
                move-result v0
                if-eqz v0, :original
                iget-object v0, p0, ${TOOLBAR}->${if (isTitanium159()) titanium159Ref("T:Lzr8;", "T:Lbs8;") else "S:Lbr8;"}
                if-eqz v0, :original
                iget-object v0, v0, ${if (isTitanium159()) titanium159Ref("Lzr8;", "Lbs8;") else "Lbr8;"}->u:Lorg/chromium/chrome/browser/omnibox/LocationBarLayout;
                if-eqz v0, :original
                invoke-virtual {v0}, Landroid/view/View;->hasFocus()Z
                move-result v0
                if-nez v0, :original
                const/4 v0, 0x0
                return v0
            """.trimIndent(), ExternalLabel("original", 0))
        }

        if (hideSearchLogo != false) {
            // Status mediator i() specifically selects the search-engine logo
            // path (both f() and l(int) call it). Leave the ordinary security
            // status branch and site-information action untouched.
            val logo = Fingerprint(definingClass = if (isTitanium159()) titanium159Ref("Ly7f;", "La8f;") else "Lb7f;", name = "i",
                returnType = "Z", parameters = emptyList()).method
            val logoBody = checkNotNull(logo.implementation)
            check(logoBody.registerCount == 4 && (logo.accessFlags and 8) == 0 &&
                logoBody.instructions.any {
                    val r = (it as? ReferenceInstruction)?.reference as? MethodReference
                    r?.definingClass == (if (isTitanium159()) titanium159Ref("Ljza;", "Llza;") else "Lgza;") && r.name == "a" && r.returnType == "Z"
                })
            val logoConsumer = Fingerprint(definingClass = if (isTitanium159()) titanium159Ref("Ly7f;", "La8f;") else "Lb7f;", name = "f",
                returnType = "V", parameters = emptyList()).method
            check(checkNotNull(logoConsumer.implementation).instructions.any {
                val r = (it as? ReferenceInstruction)?.reference as? MethodReference
                r?.definingClass == "Lorg/chromium/chrome/browser/omnibox/SearchEngineService;" ||
                    (r?.definingClass == (if (isTitanium159()) titanium159Ref("Lb8f;", "Ld8f;") else "Le7f;") && r.name == "<init>" &&
                        r.parameterTypes.map { p -> p.toString() } == listOf("Landroid/graphics/Bitmap;"))
            })
            logo.addInstructionsWithLabels(0, """
                iget-object v0, p0, ${if (isTitanium159()) titanium159Ref("Ly7f;->w:Lds8;", "La8f;->w:Lfs8;") else "Lb7f;->w:Lfr8;"}
                if-eqz v0, :original
                invoke-interface {v0}, ${if (isTitanium159()) titanium159Ref("Lds8;->i", "Lfs8;->i") else "Lfr8;->k"}()Lorg/chromium/url/GURL;
                move-result-object v0
                invoke-static {v0}, ${if (isTitanium159()) titanium159Ref("Lyoa;", "Lapa;") else "Lbpa;"}->a(Lorg/chromium/url/GURL;)Z
                move-result v0
                if-eqz v0, :original
                const/4 v0, 0x0
                return v0
            """.trimIndent(), ExternalLabel("original", 0))

            // Status mediator n() publishes f7f.f, the visibility of the
            // entire StatusView (n7f.d maps false to GONE, not INVISIBLE).
            // The separate q property can reserve 56dp even without a logo.
            // On NTP only, publish false so ConstraintLayout reclaims the
            // full width. On all other pages the original status logic runs.
            val status = Fingerprint(definingClass = if (isTitanium159()) titanium159Ref("Ly7f;", "La8f;") else "Lb7f;", name = "n",
                returnType = "V", parameters = emptyList()).method
            val statusBody = checkNotNull(status.implementation)
            check(statusBody.registerCount == 4 && (status.accessFlags and 8) == 0 &&
                statusBody.instructions.any {
                    val f = (it as? ReferenceInstruction)?.reference as? FieldReference
                    f?.definingClass == (if (isTitanium159()) titanium159Ref("Lc8f;", "Le8f;") else "Lf7f;") && f.name == "f" && f.type == (if (isTitanium159()) titanium159Ref("Lygc;", "Lahc;") else "Lwgc;")
                } && statusBody.instructions.count {
                    val r = (it as? ReferenceInstruction)?.reference as? MethodReference
                    r?.definingClass == "Lorg/chromium/ui/modelutil/PropertyModel;" &&
                        r.name == "o" && r.returnType == "V" &&
                        r.parameterTypes.map { p -> p.toString() } == listOf(if (isTitanium159()) titanium159Ref("Lygc;", "Lahc;") else "Lwgc;", "Z")
                } == 1) { "Titanium status visibility fingerprint changed" }
            status.addInstructionsWithLabels(0, """
                iget-object v0, p0, ${if (isTitanium159()) titanium159Ref("Ly7f;->w:Lds8;", "La8f;->w:Lfs8;") else "Lb7f;->w:Lfr8;"}
                if-eqz v0, :original
                invoke-interface {v0}, ${if (isTitanium159()) titanium159Ref("Lds8;->i", "Lfs8;->i") else "Lfr8;->k"}()Lorg/chromium/url/GURL;
                move-result-object v0
                invoke-static {v0}, ${if (isTitanium159()) titanium159Ref("Lyoa;", "Lapa;") else "Lbpa;"}->a(Lorg/chromium/url/GURL;)Z
                move-result v0
                if-eqz v0, :original
                iget-object v0, p0, ${if (isTitanium159()) titanium159Ref("Ly7f;", "La8f;") else "Lb7f;"}->r:Lorg/chromium/ui/modelutil/PropertyModel;
                sget-object v1, ${if (isTitanium159()) titanium159Ref("Lc8f;->f:Lygc;", "Le8f;->f:Lahc;") else "Lf7f;->f:Lwgc;"}
                const/4 v2, 0x0
                invoke-virtual {v0, v1, v2}, Lorg/chromium/ui/modelutil/PropertyModel;->o(${if (isTitanium159()) titanium159Ref("Lygc;", "Lahc;") else "Lwgc;"}Z)V
                return-void
            """.trimIndent(), ExternalLabel("original", 0))
        }

    }
}
