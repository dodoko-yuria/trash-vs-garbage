package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.intOption
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31i
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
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

private const val MENU_OWNER = "Lspg;"
private const val MENU_ITEM = "Lby8;"
private const val MENU_LIST = "Lfn8;"
private const val VIEW = "Landroid/view/View;"
private const val TEXT_VIEW = "Landroid/widget/TextView;"
private const val PREFERENCE = "Landroidx/preference/Preference;"
private const val POPUP = "Lh80;"
private const val POPUP_LAYOUT = "Lp70;"
private const val DRAWABLE = "Landroid/graphics/drawable/Drawable;"
private const val GRADIENT = "Landroid/graphics/drawable/GradientDrawable;"

private fun MutableMethod.polishCalls(owner: String, name: String, result: String, args: List<String>) =
    checkNotNull(implementation).instructions.mapIndexedNotNull { i, op ->
        val r = (op as? ReferenceInstruction)?.reference as? MethodReference
        i.takeIf { op is FiveRegisterInstruction &&
            op.opcode == Opcode.INVOKE_VIRTUAL && r?.definingClass == owner &&
            r.name == name && r.returnType == result &&
            r.parameterTypes.map { it.toString() } == args }
    }

private fun MutableMethod.polishReplace(i: Int, ref: ImmutableMethodReference) {
    val body = checkNotNull(implementation)
    val old = body.instructions[i] as FiveRegisterInstruction
    check(old.registerCount == ref.parameterTypes.size)
    body.replaceInstruction(i, BuilderInstruction35c(Opcode.INVOKE_STATIC,
        old.registerCount, old.registerC, old.registerD, old.registerE, old.registerF, old.registerG, ref))
}

private fun polishHelper(owner: String, name: String, args: List<String>, registers: Int): MutableMethod =
    MutableMethod(ImmutableMethod(owner, name,
        args.map { ImmutableMethodParameter(it, emptySet(), null) }, "V",
        0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(registers,
            listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))

/** Remove just the visible rows at their original append sites. Keep
 * settings-side data clearing, Android Autofill, and underlying translation
 * handlers. Use the existing monochrome incognito vector (res/lT.xml). */
@Suppress("unused")
val titaniumCleanBrowserMenu = patch(
    name = "Titanium: Clean browser menu",
    description = "Independently hides Delete browsing data, Passwords and autofill and Translate. Optionally replaces the Incognito tab icon.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility)
    val hideBrowsingData by booleanOption(key = "hideBrowsingData", default = true,
        title = "Hide Delete browsing data", description = "Remove the menu shortcut; clearing data in Settings remains available.", required = true)
    val hidePasswords by booleanOption(key = "hidePasswords", default = true,
        title = "Hide Passwords and autofill", description = "Remove the browser menu entry without disabling Android Autofill.", required = true)
    val hideTranslate by booleanOption(key = "hideTranslate", default = true,
        title = "Hide Translate", description = "Remove the Translate menu action without changing translation preferences.", required = true)
    val incognitoIcon by booleanOption(key = "incognitoIcon", default = true,
        title = "Use incognito icon", description = "Use the original hat-and-glasses icon instead of the generic new-tab icon.", required = true)
    execute {
        val menu = Fingerprint(definingClass = MENU_OWNER, name = "g",
            returnType = "Lcy8;", parameters = emptyList()).method
        val body = checkNotNull(menu.implementation)
        check(body.registerCount == 35)
        val insns = body.instructions
        val remove = mutableListOf<Int>()
        val producers = buildList {
            if (hideBrowsingData != false) add(MenuProducer(MENU_OWNER, "U", emptyList(), 4))
            if (hideTranslate != false) add(MenuProducer("La90;", "o", listOf("Z"), 2))
        }
        for ((owner, name, args, expected) in producers) {
            val producer = Fingerprint(definingClass = owner, name = name,
                returnType = MENU_ITEM, parameters = args).method
            val id = if (name == "U") 0x7f010a5f else 0x7f010df9
            check(checkNotNull(producer.implementation).instructions.any {
                (it as? NarrowLiteralInstruction)?.narrowLiteral == id
            })
            val calls = menu.polishCalls(owner, name, MENU_ITEM, args)
            check(calls.size == expected) { "Menu producer changed: $owner/$name" }
            calls.forEach { i ->
                check(i + 2 < insns.size && insns[i + 1].opcode == Opcode.MOVE_RESULT_OBJECT)
                val add = insns[i + 2] as? FiveRegisterInstruction
                val r = (add as? ReferenceInstruction)?.reference as? MethodReference
                check(add?.opcode == Opcode.INVOKE_VIRTUAL && add.registerCount == 2 &&
                    add.registerD == (insns[i + 1] as OneRegisterInstruction).registerA &&
                    r?.definingClass == MENU_LIST && r.name == "E" &&
                    r.returnType == "V" && r.parameterTypes.map { it.toString() } == listOf("Ljava/lang/Object;"))
                remove.add(i + 2)
            }
        }
        if (hidePasswords != false) {
            val parent = insns.indices.single { (insns[it] as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f010986 }
            val parentAdd = parent + 6
            val add = insns[parentAdd] as? FiveRegisterInstruction
            val ref = (add as? ReferenceInstruction)?.reference as? MethodReference
            val factory = (insns[parent + 3] as? ReferenceInstruction)?.reference as? MethodReference
            val ctor = (insns[parent + 5] as? ReferenceInstruction)?.reference as? MethodReference
            check(factory?.definingClass == "Lm80;" && factory.name == "i" &&
                insns[parent + 4].opcode == Opcode.MOVE_RESULT_OBJECT &&
                ctor?.definingClass == MENU_ITEM && ctor.name == "<init>" &&
                add?.opcode == Opcode.INVOKE_VIRTUAL && add.registerCount == 2 &&
                ref?.definingClass == MENU_LIST && ref.name == "E" && ref.returnType == "V")
            remove.add(parentAdd)
        }

        check(remove.distinct().size == producers.sumOf { it.expected } + (if (hidePasswords != false) 1 else 0))
        remove.forEach { body.replaceInstruction(it, BuilderInstruction10x(Opcode.NOP)) }

        if (incognitoIcon != false) {
            val incognito = Fingerprint(definingClass = MENU_OWNER, name = "Q",
                returnType = MENU_ITEM, parameters = emptyList()).method
            val ib = checkNotNull(incognito.implementation)
            check(ib.registerCount == 7 && ib.instructions.any {
                (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f01088a
            })
            val icon = ib.instructions.indices.single {
                (ib.instructions[it] as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f0902df
            }
            val reg = (ib.instructions[icon] as OneRegisterInstruction).registerA
            check(reg == 4 && ib.instructions[icon].opcode == Opcode.CONST)
            ib.replaceInstruction(icon, BuilderInstruction31i(Opcode.CONST, reg, 0x7f09037a))
        }

    }
}
private data class MenuProducer(val owner: String, val name: String, val args: List<String>, val expected: Int)

/** The inflated root is a FrameLayout (res/_q1.xml); the actual visible
 * surface is its child app_menu_content_container (0x7f01011c). Apply the
 * shape immediately before PopupWindow.setContentView, after the optional
 * low-end root nine-patch and all stock geometry calculations. */
@Suppress("unused")
val titaniumCustomMenuCorners = patch(
    name = "Titanium: Custom menu corners",
    description = "Changes the visible browser menu corner radius in dp, preserving theme colors and stock padding. Removes the old fixed-radius outer background.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility)
    val radius by intOption(key = "radiusDp", default = 8,
        values = mapOf("Square (0 dp)" to 0, "4 dp" to 4, "8 dp" to 8, "12 dp" to 12, "16 dp" to 16, "24 dp" to 24),
        title = "Menu corner radius", description = "Corner radius of the browser menu.", required = true)
    execute {
        val radiusDp = radius ?: 8
        check(radiusDp in 0..24)
        val popupWindow = "Landroid/widget/PopupWindow;"
        val target = Fingerprint(definingClass = POPUP, name = "l",
            parameters = listOf("Landroid/view/ContextThemeWrapper;", VIEW, "Z",
                "Ljava/lang/Integer;", "Landroid/graphics/Rect;", "Z", "Z"),
            returnType = "V").method
        val body = checkNotNull(target.implementation)
        check(body.registerCount == 30 &&
            body.instructions.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f01011e } &&
            body.instructions.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f090613 } &&
            body.instructions.any {
                val r = (it as? ReferenceInstruction)?.reference as? MethodReference
                it.opcode == Opcode.INVOKE_STATIC && r?.definingClass == POPUP_LAYOUT &&
                    r.name == "b" && r.returnType == "Landroid/view/ViewGroup;" &&
                    r.parameterTypes.map { p -> p.toString() } == listOf("Landroid/view/ContextThemeWrapper;", "Z")
            }) { "Titanium app menu layout fingerprint changed" }
        val sites = target.polishCalls(popupWindow, "setContentView", "V", listOf(VIEW))
        check(sites.size == 1) { "Expected one app menu setContentView, found ${sites.size}" }
        val call = body.instructions[sites.single()] as FiveRegisterInstruction
        check(call.registerCount == 2 && call.registerC == 7 && call.registerD == 5) {
            "Titanium app menu content registers changed"
        }
        val clazz = mutableClassDefBy(POPUP)
        val name = "tvgSetRoundedMenuContent"
        val args = listOf(popupWindow, VIEW)
        check(clazz.methods.none { it.name == name })
        val helper = polishHelper(POPUP, name, args, 10)
        helper.addInstructionsWithLabels(0, """
            if-eqz p1, :stock
            const v0, 0x7f01011c
            invoke-virtual {p1, v0}, ${VIEW}->findViewById(I)${VIEW}
            move-result-object v0
            instance-of v1, v0, Landroid/widget/LinearLayout;
            if-eqz v1, :stock

            # v0 is the visible menu surface, not the outer FrameLayout.
            invoke-virtual {v0}, ${VIEW}->getBackground()${DRAWABLE}
            move-result-object v1
            instance-of v2, v1, ${GRADIENT}
            if-eqz v2, :make_shape
            invoke-virtual {v1}, ${DRAWABLE}->mutate()${DRAWABLE}
            move-result-object v1
            check-cast v1, ${GRADIENT}
            goto :radius
            :make_shape
            instance-of v2, v1, Landroid/graphics/drawable/ColorDrawable;
            if-eqz v2, :theme_color
            check-cast v1, Landroid/graphics/drawable/ColorDrawable;
            invoke-virtual {v1}, Landroid/graphics/drawable/ColorDrawable;->getColor()I
            move-result v2
            goto :new_shape
            :theme_color
            # The stock low-end menu uses this semantic theme color.
            invoke-virtual {v0}, ${VIEW}->getContext()Landroid/content/Context;
            move-result-object v1
            const v2, 0x7f050185
            const-string v3, "SemanticColorUtils"
            invoke-static {v1, v2, v3}, Ll39;->c(Landroid/content/Context;ILjava/lang/String;)I
            move-result v2
            :new_shape
            new-instance v1, ${GRADIENT}
            invoke-direct {v1}, ${GRADIENT}-><init>()V
            invoke-virtual {v1, v2}, ${GRADIENT}->setColor(I)V
            :radius
            invoke-virtual {v0}, ${VIEW}->getResources()Landroid/content/res/Resources;
            move-result-object v2
            invoke-virtual {v2}, Landroid/content/res/Resources;->getDisplayMetrics()Landroid/util/DisplayMetrics;
            move-result-object v2
            iget v2, v2, Landroid/util/DisplayMetrics;->density:F
            const/16 v3, $radiusDp
            int-to-float v3, v3
            mul-float v2, v2, v3
            invoke-virtual {v1, v2}, ${GRADIENT}->setCornerRadius(F)V

            # Replacing a background can change padding. Keep all four
            # original content insets and then clip children to the shape.
            invoke-virtual {v0}, ${VIEW}->getPaddingLeft()I
            move-result v2
            invoke-virtual {v0}, ${VIEW}->getPaddingTop()I
            move-result v3
            invoke-virtual {v0}, ${VIEW}->getPaddingRight()I
            move-result v4
            invoke-virtual {v0}, ${VIEW}->getPaddingBottom()I
            move-result v5
            invoke-virtual {v0, v1}, ${VIEW}->setBackground(${DRAWABLE})V
            invoke-virtual {v0, v2, v3, v4, v5}, ${VIEW}->setPadding(IIII)V
            const/4 v1, 0x1
            invoke-virtual {v0, v1}, ${VIEW}->setClipToOutline(Z)V
            invoke-virtual {v0}, ${VIEW}->invalidateOutline()V

            # Remove the old fixed-corner outer background, including the
            # low-end nine-patch, after the width/position calculation.
            invoke-virtual {p1}, ${VIEW}->getPaddingLeft()I
            move-result v2
            invoke-virtual {p1}, ${VIEW}->getPaddingTop()I
            move-result v3
            invoke-virtual {p1}, ${VIEW}->getPaddingRight()I
            move-result v4
            invoke-virtual {p1}, ${VIEW}->getPaddingBottom()I
            move-result v5
            const/4 v1, 0x0
            invoke-virtual {p1, v1}, ${VIEW}->setClipToOutline(Z)V
            invoke-virtual {p1, v1}, ${VIEW}->setBackgroundColor(I)V
            invoke-virtual {p1, v2, v3, v4, v5}, ${VIEW}->setPadding(IIII)V

            :stock
            invoke-virtual {p0, p1}, ${popupWindow}->setContentView(${VIEW})V
            return-void
        """.trimIndent())
        check(clazz.methods.add(helper))
        target.polishReplace(sites.single(), ImmutableMethodReference(POPUP, name, args, "V"))
    }
}
