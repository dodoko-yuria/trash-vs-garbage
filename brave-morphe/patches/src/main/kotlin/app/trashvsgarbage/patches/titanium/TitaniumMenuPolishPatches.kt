package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.intOption
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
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
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference

private val APP_MENU get() = if (isTitanium159()) "Lx70;" else "Lh80;"
private val MENU_FACTORY get() = if (isTitanium159()) "Lc80;" else "Lm80;"
private const val RES = "Landroid/content/res/Resources;"
private const val VIEW = "Landroid/view/View;"
private const val IMAGE = "Landroid/widget/ImageView;"
private const val HUB = "Lorg/chromium/chrome/browser/hub/HubToolbarView;"
private const val HAIRLINE = "Lorg/chromium/chrome/browser/toolbar/ToolbarHairlineView;"
private const val WEB_HAIRLINE = "Lorg/chromium/chrome/browser/ui/web_content_hairline/WebContentHairlineContainer;"

private fun MutableMethod.menuCalls(owner: String, name: String, result: String, args: List<String>): List<Int> =
    checkNotNull(implementation).instructions.mapIndexedNotNull { i, op ->
        val r = (op as? ReferenceInstruction)?.reference as? MethodReference
        i.takeIf { op is FiveRegisterInstruction &&
            (op.opcode == Opcode.INVOKE_VIRTUAL || op.opcode == Opcode.INVOKE_STATIC || op.opcode == Opcode.INVOKE_INTERFACE) &&
            r?.definingClass == owner && r.name == name && r.returnType == result &&
            r.parameterTypes.map { it.toString() } == args }
    }

private fun MutableMethod.replaceMenuCall(i: Int, ref: ImmutableMethodReference) {
    val body = checkNotNull(implementation)
    val old = body.instructions[i] as FiveRegisterInstruction
    check(old.registerCount == ref.parameterTypes.size)
    body.replaceInstruction(i, BuilderInstruction35c(Opcode.INVOKE_STATIC,
        old.registerCount, old.registerC, old.registerD, old.registerE, old.registerF, old.registerG, ref))
}

private fun MutableMethod.hasMenuLiteral(id: Int) =
    checkNotNull(implementation).instructions.any {
        (it as? NarrowLiteralInstruction)?.narrowLiteral == id
    }

/** The stock width calculation uses measured row width, 200dp minimum,
 * 800dp maximum and available window width. Cap the width and align the
 * actual popup to the physical right edge, keeping stock vertical placement. */
@Suppress("unused")
val titaniumCompactAppMenu = patch(
    name = "Titanium: Compact browser menu",
    description = "Configurable maximum menu width, right alignment and right-edge inset. Preserves vertical placement, row heights, actions and scrolling.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    val maxWidthDp by intOption(key = "maxWidthDp", default = 280,
        values = mapOf("200 dp" to 200, "220 dp" to 220, "240 dp" to 240, "260 dp" to 260, "280 dp" to 280, "300 dp" to 300, "320 dp" to 320, "360 dp" to 360, "400 dp" to 400, "800 dp" to 800),
        title = "Maximum menu width", description = "Upper content-width limit. 800 dp is the original limit; narrow windows still clamp the menu.", required = true,
        validator = { it != null && it in 200..800 })
    val alignRight by booleanOption(key = "alignRight", default = true,
        title = "Align to right edge", description = "Pin the popup to the physical right edge. Turn off to keep original anchor positioning.", required = true)
    val rightInsetDp by intOption(key = "rightInsetDp", default = 0,
        values = mapOf("0 dp" to 0, "2 dp" to 2, "4 dp" to 4, "8 dp" to 8, "12 dp" to 12, "16 dp" to 16, "24 dp" to 24),
        title = "Right edge inset", description = "Space from the right edge, only used when right alignment is enabled.", required = true,
        validator = { it != null && it in 0..24 })
    execute {
        val width = maxWidthDp ?: 280
        val right = alignRight != false
        val inset = rightInsetDp ?: 0
        val v159 = isTitanium159()
        println("[TVG/Titanium] Compact menu: requested max=${width}dp, alignRight=$right, inset=${inset}dp, target=${titaniumTargetVersion()}")
        if (width == 800 && !right) return@execute
        val target = Fingerprint(definingClass = APP_MENU, name = "l",
            parameters = listOf("Landroid/view/ContextThemeWrapper;", VIEW, "Z",
                "Ljava/lang/Integer;", "Landroid/graphics/Rect;", "Z", "Z"),
            returnType = "V").method
        val body = checkNotNull(target.implementation)
        check(body.registerCount == if (v159) 33 else 30)
        if (width != 800) {
            // .159 moved the 200dp minimum into v1 and the 800dp maximum
            // into v3. Both normal and remeasurement calls consume v3.
            // .158 uses v1 for the maximum and v13 for the minimum.
            val maxId = if (v159) 0x7f080853 else 0x7f080843
            val maxRegister = if (v159) 3 else 1
            val calcOwner = if (v159) titanium159Ref("Ljwh;", "Llwh;") else "Lwuh;"
            val insns = body.instructions
            val sites = target.menuCalls(RES, "getDimensionPixelSize", "I", listOf("I")).filter { i ->
                i > 0 && i + 1 < insns.size &&
                    (insns[i - 1] as? NarrowLiteralInstruction)?.narrowLiteral == maxId &&
                    (insns[i - 1] as? OneRegisterInstruction)?.registerA ==
                        (insns[i] as FiveRegisterInstruction).registerD &&
                    insns[i + 1].opcode == Opcode.MOVE_RESULT &&
                    (insns[i + 1] as OneRegisterInstruction).registerA == maxRegister
            }
            val calculations = target.menuCalls(calcOwner, "b", "I", List(5) { "I" })
            val widthCalls = target.menuCalls("Landroid/widget/PopupWindow;", "setWidth", "V", listOf("I"))
            check(sites.size == 1 && widthCalls.size == 1 &&
                calculations.size == (if (v159) 2 else 1) &&
                calculations.all { i ->
                    val call = insns[i] as FiveRegisterInstruction
                    i > sites.single() && i < widthCalls.single() &&
                        call.opcode == Opcode.INVOKE_STATIC && call.registerCount == 5 &&
                        call.registerE == maxRegister &&
                        call.registerD == (if (v159) 1 else 13)
                }) {
                "Titanium menu maximum-width data flow changed: resource=0x${maxId.toString(16)}, lookups=${sites.size}, calculations=${calculations.size}"
            }
            // Validate the calculator's argument semantics, not just its name.
            val calculator = Fingerprint(definingClass = calcOwner, name = "b", returnType = "I",
                parameters = List(5) { "I" }).method
            val math = checkNotNull(calculator.implementation)
            val bounds = calculator.menuCalls("Ljava/lang/Math;", "min", "I", listOf("I", "I"))
            val minimum = calculator.menuCalls("Ljava/lang/Math;", "max", "I", listOf("I", "I"))
            check(math.registerCount == 5 && (calculator.accessFlags and 8) != 0 &&
                bounds.size == 2 && minimum.size == 1 &&
                (math.instructions[bounds.first()] as FiveRegisterInstruction).let {
                    it.registerCount == 2 && it.registerC == 2 && it.registerD == 4
                } &&
                (math.instructions[minimum.single()] as FiveRegisterInstruction).let {
                    it.registerCount == 2 && it.registerC == 0 && it.registerD == 1
                }) { "Titanium menu width calculator semantics changed" }
            val name = "tvgCompactMenuMaxWidth"
            val args = listOf(RES, "I")
            val clazz = mutableClassDefBy(APP_MENU)
            check(clazz.methods.none { it.name == name })
            val helper = MutableMethod(ImmutableMethod(APP_MENU, name,
                args.map { ImmutableMethodParameter(it, emptySet(), null) }, "I",
                0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(4,
                    listOf(ImmutableInstruction11x(Opcode.RETURN, 3)), emptyList(), emptyList())))
            helper.addInstructions(0, """
                invoke-virtual {p0, p1}, ${RES}->getDimensionPixelSize(I)I
                move-result v0
                invoke-virtual {p0}, ${RES}->getDisplayMetrics()Landroid/util/DisplayMetrics;
                move-result-object v1
                iget v1, v1, Landroid/util/DisplayMetrics;->density:F
                const p1, ${width.toFloat().toRawBits()}
                mul-float v1, v1, p1
                invoke-static {v1}, Ljava/lang/Math;->round(F)I
                move-result v1
                invoke-static {v0, v1}, Ljava/lang/Math;->min(II)I
                move-result v0
                return v0
            """.trimIndent())
            check(clazz.methods.add(helper))
            target.replaceMenuCall(sites.single(), ImmutableMethodReference(APP_MENU, name, args, "I"))
            println("[TVG/Titanium] Compact menu: capped max resource 0x${maxId.toString(16)} in v$maxRegister, ${calculations.size} verified width calculation(s)")
        }
        if (right) {
            alignTitaniumMenuRight(target, inset)
            println("[TVG/Titanium] Compact menu: right-edge placement hook installed")
        }
    }
}

/** The audited .107 app menu calls showAtLocation(root, NO_GRAVITY, x, y).
 * Use absolute RIGHT|TOP (not END, which mirrors in RTL) with a configurable inset. Android
 * still applies its available window bounds and display-cutout clipping.
 * Remove the decorative right padding of the inflated menu root, after
 * the optional custom-corners patch and the stock width calculation.
 */
private fun alignTitaniumMenuRight(target: MutableMethod, insetDp: Int) {
    require(insetDp in 0..24)
    val popup = "Landroid/widget/PopupWindow;"
    val args = listOf(popup, VIEW, "I", "I", "I")
    val body = checkNotNull(target.implementation)
    val sites = target.menuCalls(popup, "showAtLocation", "V", listOf(VIEW, "I", "I", "I"))
    check(sites.size == 1 && target.hasMenuLiteral(0x7f01011c)) {
        "Titanium app menu placement fingerprint changed"
    }
    val index = sites.single()
    val call = body.instructions[index] as FiveRegisterInstruction
    check(call.registerCount == 5 && index >= 3 &&
        body.instructions[index - 3].opcode == Opcode.CONST_4 &&
        (body.instructions[index - 3] as? NarrowLiteralInstruction)?.narrowLiteral == 0 &&
        (body.instructions[index - 3] as? OneRegisterInstruction)?.registerA == call.registerE &&
        body.instructions[index - 2].opcode == Opcode.AGET &&
        body.instructions[index - 1].opcode == Opcode.AGET) {
        "Titanium app menu gravity or position arguments changed"
    }
    val clazz = mutableClassDefBy(APP_MENU)
    val name = "tvgShowMenuAtRightEdge"
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(APP_MENU, name,
        args.map { ImmutableMethodParameter(it, emptySet(), null) }, "V",
        0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(10,
            listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))
    helper.addInstructionsWithLabels(0, """
        invoke-virtual {p0}, $popup->getContentView()$VIEW
        move-result-object v0
        instance-of v1, v0, Landroid/widget/FrameLayout;
        if-eqz v1, :stock
        const v1, 0x7f01011c
        invoke-virtual {v0, v1}, $VIEW->findViewById(I)$VIEW
        move-result-object v1
        instance-of v1, v1, Landroid/widget/LinearLayout;
        if-eqz v1, :stock

        invoke-virtual {v0}, $VIEW->getPaddingRight()I
        move-result v4
        if-lez v4, :align
        # Preserve the measured content width: the stock popup width
        # includes outer drawable padding on both sides.
        invoke-virtual {p0}, $popup->getWidth()I
        move-result v1
        if-le v1, v4, :align
        sub-int/2addr v1, v4
        invoke-virtual {p0, v1}, $popup->setWidth(I)V
        invoke-virtual {v0}, $VIEW->getPaddingLeft()I
        move-result v1
        invoke-virtual {v0}, $VIEW->getPaddingTop()I
        move-result v2
        invoke-virtual {v0}, $VIEW->getPaddingBottom()I
        move-result v3
        const/4 v4, 0x0
        invoke-virtual {v0, v1, v2, v4, v3}, $VIEW->setPadding(IIII)V
        :align
        const/16 p2, 0x35
        invoke-virtual {p1}, $VIEW->getResources()$RES
        move-result-object v1
        invoke-virtual {v1}, $RES->getDisplayMetrics()Landroid/util/DisplayMetrics;
        move-result-object v1
        iget v1, v1, Landroid/util/DisplayMetrics;->density:F
        const/16 v2, $insetDp
        int-to-float v2, v2
        mul-float v1, v1, v2
        invoke-static {v1}, Ljava/lang/Math;->round(F)I
        move-result p3
        :stock
        invoke-virtual {p0, p1, p2, p3, p4}, $popup->showAtLocation(${VIEW}III)V
        return-void
    """.trimIndent())
    check(clazz.methods.add(helper))
    target.replaceMenuCall(index, ImmutableMethodReference(APP_MENU, name, args, "V"))
}

/** No shared color resource edits: remove only the menu separator producer
 * and the two horizontal browser hairlines, retaining view references. */
@Suppress("unused")
val titaniumRemoveMenuAndToolbarLines = patch(
    name = "Titanium: Remove menu and toolbar separators",
    description = "Removes app menu separator rows and the horizontal hairline below browser controls. Keeps page loading progress and site security indicators.",
    default = false
) {
    category("Appearance")
    compatibleWith(titaniumCompatibility158And159)
    val removeMenuDividers by booleanOption(key = "removeMenuDividers", default = true,
        title = "Remove menu dividers", description = "Hide the separator rows in the browser menu.", required = true)
    val removeToolbarHairline by booleanOption(key = "removeToolbarHairline", default = true,
        title = "Remove toolbar hairline", description = "Hide the horizontal divider drawn by the browser toolbar.", required = true)
    val removeWebHairline by booleanOption(key = "removeWebHairline", default = true,
        title = "Remove web-content hairline", description = "Hide the additional divider above webpage content.", required = true)
    execute {
        println("[TVG/Titanium] Separators: menu=${removeMenuDividers != false}, toolbar=${removeToolbarHairline != false}, web=${removeWebHairline != false}")
        if (removeMenuDividers != false) {
            val append = Fingerprint(definingClass = MENU_FACTORY, name = if (isTitanium159()) "p" else "o",
                parameters = listOf(if (isTitanium159()) titanium159Ref("Laz8;", "Lcz8;") else "Lcy8;", "I"), returnType = "V").method
            val appendArray = Fingerprint(definingClass = MENU_FACTORY, name = if (isTitanium159()) "q" else "p",
                parameters = listOf("Ljava/util/ArrayList;"), returnType = "V").method
            check(listOf(append, appendArray).all {
                checkNotNull(it.implementation).registerCount == 4 && (it.accessFlags and 8) != 0 &&
                    it.menuCalls(MENU_FACTORY, "d", "Lorg/chromium/ui/modelutil/PropertyModel;", listOf("I")).size == 1
            } && appendArray.hasMenuLiteral(if (isTitanium159()) 0x7f01043d else 0x7f010439))
            check(append.menuCalls(if (isTitanium159()) titanium159Ref("Leo8;", "Lgo8;") else "Lfn8;", if (isTitanium159()) "G" else "E", "V", listOf("Ljava/lang/Object;")).size == 1 &&
                appendArray.menuCalls("Ljava/util/ArrayList;", "add", "Z", listOf("Ljava/lang/Object;")).size == 1)
            append.addInstructions(0, "return-void")
            appendArray.addInstructions(0, "return-void")
        }

        if (removeToolbarHairline != false) {
            val hairline = mutableClassDefBy(HAIRLINE)
            check(hairline.superclass == "Landroidx/appcompat/widget/AppCompatImageView;" &&
                hairline.methods.none { it.name == "onDraw" })
            val ctor = Fingerprint(definingClass = HAIRLINE, name = "<init>",
                parameters = listOf("Landroid/content/Context;", "Landroid/util/AttributeSet;"),
                returnType = "V").method
            check(ctor.hasMenuLiteral(if (isTitanium159()) 0x7f090757 else 0x7f09073f))
            val noDraw = MutableMethod(ImmutableMethod(HAIRLINE, "onDraw",
                listOf(ImmutableMethodParameter("Landroid/graphics/Canvas;", emptySet(), null)),
                "V", 0x0004, emptySet(), emptySet(),
                ImmutableMethodImplementation(2, listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)),
                    emptyList(), emptyList())))
            check(hairline.methods.add(noDraw))
        }

        if (removeWebHairline != false) {
            val web = Fingerprint(definingClass = WEB_HAIRLINE, name = "onFinishInflate",
                parameters = emptyList(), returnType = "V").method
            val body = checkNotNull(web.implementation)
            check(body.registerCount == 2 && web.hasMenuLiteral(if (isTitanium159()) 0x7f010deb else 0x7f010dc8))
            val sites = body.instructions.mapIndexedNotNull { i, op ->
                val field = (op as? ReferenceInstruction)?.reference as? FieldReference
                i.takeIf { op.opcode == Opcode.IPUT_OBJECT && field?.definingClass == WEB_HAIRLINE &&
                    field.name == "r" && field.type == IMAGE }
            }
            check(sites.size == 1)
            val i = sites.single()
            val store = body.instructions[i] as TwoRegisterInstruction
            check(store.registerA == 0 && store.registerB == 1)
            val name = "tvgHideTopHairline"
            val clazz = mutableClassDefBy(WEB_HAIRLINE)
            check(clazz.methods.none { it.name == name })
            val helper = MutableMethod(ImmutableMethod(WEB_HAIRLINE, name,
                listOf(ImmutableMethodParameter(IMAGE, emptySet(), null)), "V",
                0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(2,
                    listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))
            helper.addInstructions(0, """
                const/4 v0, 0x0
                invoke-virtual {p0, v0}, ${IMAGE}->setImageAlpha(I)V
            """.trimIndent())
            check(clazz.methods.add(helper))
            web.addInstructions(i + 1, "invoke-static {v0}, ${WEB_HAIRLINE}->${name}(${IMAGE})V")
        }

    }
}

/** Hide the Hub pane selector (not the toolbar button that opens the
 * actual tab overview) and suppress audited group action menu entries.
 * Preserve TabModel, existing groups and tabs, and regular tab creation.
 * This intentionally does not delete the underlying native group service. */
@Suppress("unused")
val titaniumHideTabGroups = patch(
    name = "Titanium: Hide tab groups and pane switcher",
    description = "Hides the central tabs/groups selector, the Tabs and tab groups settings entry and audited group creation/menu actions. Does not delete existing groups or disable normal tabs. The hidden pane selector also removes its incognito switching shortcut.",
    default = false
) {
    category("Tabs")
    compatibleWith(titaniumCompatibility158And159)
    val hidePaneSwitcher by booleanOption(key = "hidePaneSwitcher", default = true,
        title = "Hide pane switcher", description = "Remove the central selector in the tab overview and its reserved container space. The regular tab-overview button remains; the selector’s private-tab switching shortcut is also removed.", required = true)
    val hideGroupActions by booleanOption(key = "hideGroupActions", default = true,
        title = "Hide group actions", description = "Hide Tab groups and New tab group in the browser menu plus audited tab-group context actions. Existing groups are not deleted; the underlying group service is retained.", required = true)
    val hideTabSettings by booleanOption(key = "hideTabSettings", default = true,
        title = "Hide Tabs and tab groups entry", description = "Hide the Tabs and tab groups entry on the main Settings screen only. Turn off to keep access to all its original controls.", required = true)
    execute {
        println("[TVG/Titanium] Tab groups: pane=${hidePaneSwitcher != false}, actions=${hideGroupActions != false}, settings=${hideTabSettings != false}")
        if (hidePaneSwitcher != false) {
            val binderOwner = if (isTitanium159()) titanium159Ref("Lra7;", "Lta7;") else "Lk97;"
            val binder = Fingerprint(definingClass = binderOwner, name = "d",
                parameters = List(3) { "Ljava/lang/Object;" }, returnType = "V").method
            val body = checkNotNull(binder.implementation)
            check(body.registerCount == 16)
            val insns = body.instructions
            val sites = binder.menuCalls(VIEW, "setVisibility", "V", listOf("I")).filter { i ->
                if (i == 0) false else {
                    val load = insns[i - 1]
                    val f = (load as? ReferenceInstruction)?.reference as? FieldReference
                    load.opcode == Opcode.IGET_OBJECT && f?.definingClass == HUB &&
                        f.name == (if (isTitanium159()) "w" else "v") && f.type == "Lcom/google/android/material/tabs/TabLayout;" &&
                        (load as TwoRegisterInstruction).registerA == (insns[i] as FiveRegisterInstruction).registerC
                }
            }
            check(sites.size == 2)
            val name = "tvgHidePaneSwitcher"
            val args = listOf(VIEW, "I")
            val clazz = mutableClassDefBy(binderOwner)
            check(clazz.methods.none { it.name == name })
            val helper = MutableMethod(ImmutableMethod(binderOwner, name,
                args.map { ImmutableMethodParameter(it, emptySet(), null) }, "V",
                0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(4,
                    listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))
            helper.addInstructionsWithLabels(0, """
                const/16 p1, 0x8
                invoke-virtual {p0, p1}, ${VIEW}->setVisibility(I)V
                invoke-virtual {p0}, ${VIEW}->getParent()Landroid/view/ViewParent;
                move-result-object v0
                instance-of v1, v0, Landroid/view/View;
                if-eqz v1, :done
                check-cast v0, Landroid/view/View;
                invoke-virtual {v0}, ${VIEW}->getId()I
                move-result v1
                const v0, ${if (isTitanium159()) 0x7f010980 else 0x7f01096e}
                if-ne v1, v0, :done
                invoke-virtual {p0}, ${VIEW}->getParent()Landroid/view/ViewParent;
                move-result-object v0
                check-cast v0, Landroid/view/View;
                invoke-virtual {v0, p1}, ${VIEW}->setVisibility(I)V
                :done
                return-void
            """.trimIndent())
            check(clazz.methods.add(helper))
            val ref = ImmutableMethodReference(binderOwner, name, args, "V")
            sites.forEach { binder.replaceMenuCall(it, ref) }
        }

        if (hideGroupActions != false) {
            val main = Fingerprint(definingClass = if (isTitanium159()) titanium159Ref("Larg;", "Lcrg;") else "Lspg;", name = if (isTitanium159()) "f" else "g",
                parameters = emptyList(), returnType = if (isTitanium159()) titanium159Ref("Laz8;", "Lcz8;") else "Lcy8;").method
            check(checkNotNull(main.implementation).registerCount == 35)
            suppressGroupRows(main, if (isTitanium159()) listOf(0x7f010cf2, 0x7f0108a0) else listOf(0x7f010cd2, 0x7f01088e))
            // MainSettings.e2 looks up the exact "tabs" preference. Keep its
            // object for stock callbacks but omit it from the visible list.
            for (owner in if (isTitanium159()) listOf(titanium159Ref("Ljsf;", "Llsf;"), titanium159Ref("Lzyb;", "Lbzb;")) else listOf("Lfrf;", "Lwyb;")) {
                val context = Fingerprint(definingClass = owner, name = "h",
                    parameters = listOf(if (isTitanium159()) titanium159Ref("Laz8;", "Lcz8;") else "Lcy8;", "Ljava/lang/Object;"), returnType = "V").method
                suppressGroupRows(context, listOf(0x7f0100c4, 0x7f0100c6), sharedAppend = owner == "Lwyb;" || owner == titanium159Ref("Lzyb;", "Lbzb;"))
            }
        }
        if (hideTabSettings != false) hideTitaniumPreferences("tabGroups", listOf("tabs"), mainSettingsOnly = true)
    }
}

/** Each audited literal is followed by construction of its own item and
 * the void append to the menu model. Leave all construction and branch
 * targets intact, removing just the insertion of that item. */
private fun suppressGroupRows(target: MutableMethod, ids: List<Int>, sharedAppend: Boolean = false) {
    val body = checkNotNull(target.implementation)
    val insns = body.instructions
    val adds = target.menuCalls(if (isTitanium159()) titanium159Ref("Leo8;", "Lgo8;") else "Lfn8;", if (isTitanium159()) "G" else "E", "V", listOf("Ljava/lang/Object;"))
    val sites = ids.map { id ->
        val matches = insns.indices.filter { (insns[it] as? NarrowLiteralInstruction)?.narrowLiteral == id }
        check(matches.size == 1) { "Group item ID changed: ${target.definingClass} / $id" }
        val start = matches.single()
        val add = adds.firstOrNull { it > start && it - start <= (if (sharedAppend) 24 else 20) }
            ?: error("Group item append changed: ${target.definingClass} / $id")
        check(insns.subList(start + 1, add).any {
            val r = (it as? ReferenceInstruction)?.reference as? MethodReference
            r?.definingClass == (if (isTitanium159()) titanium159Ref("Lzy8;", "Lbz8;") else "Lby8;") && r.name == "<init>" ||
                r?.definingClass == (if (isTitanium159()) titanium159Ref("Lbn8;", "Ldn8;") else "Lbm8;") && r.name == "a" && r.returnType == (if (isTitanium159()) titanium159Ref("Lzy8;", "Lbz8;") else "Lby8;")
        }) { "Group row construction changed" }
        add
    }
    // Lwyb.h joins its two mutually exclusive group rows at one append.
    // Other menus use a separate append for each branch.
    check(sites.distinct().size == if (sharedAppend) 1 else ids.size)
    sites.distinct().forEach { body.replaceInstruction(it, BuilderInstruction10x(Opcode.NOP)) }
}
