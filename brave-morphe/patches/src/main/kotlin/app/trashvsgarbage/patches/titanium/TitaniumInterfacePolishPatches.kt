package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.intOption
import app.morphe.patcher.patch.mutableClassDefBy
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
    description = "Removes Delete browsing data, Passwords and autofill and Translate from the browser menu. Uses the stock hat-and-glasses icon for New Incognito tab.",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    execute {
        val menu = Fingerprint(definingClass = MENU_OWNER, name = "g",
            returnType = "Lcy8;", parameters = emptyList()).method
        val body = checkNotNull(menu.implementation)
        check(body.registerCount == 35)
        val insns = body.instructions
        val remove = mutableListOf<Int>()
        for ((owner, name, args, expected) in listOf(
            MenuProducer(MENU_OWNER, "U", emptyList(), 4),
            MenuProducer("La90;", "o", listOf("Z"), 2)
        )) {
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
        check(remove.distinct().size == 7)
        remove.forEach { body.replaceInstruction(it, BuilderInstruction10x(Opcode.NOP)) }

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
private data class MenuProducer(val owner: String, val name: String, val args: List<String>, val expected: Int)

/** The APK has obfuscated resource names, so localize the actual AndroidX
 * preference title/summary bind calls, not every string or all TextViews.
 * Match exact English originals only when Android resolves Russian locale. */
@Suppress("unused")
val titaniumRussianSettings = patch(
    name = "Titanium: Russian settings translations",
    description = "Completes the Russian translation of the audited privacy settings titles and summaries. Other languages and webpages are unaffected.",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    execute {
        val target = Fingerprint(definingClass = PREFERENCE, name = "x",
            returnType = "V", parameters = listOf("Lw7c;")).method
        val body = checkNotNull(target.implementation)
        check(body.registerCount == 10 && (target.accessFlags and 8) == 0)
        val sites = target.polishCalls(TEXT_VIEW, "setText", "V", listOf("Ljava/lang/CharSequence;"))
        check(sites.size == 2)
        val args = listOf(TEXT_VIEW, "Ljava/lang/CharSequence;")
        val name = "tvgRussianPreferenceText"
        val clazz = mutableClassDefBy(PREFERENCE)
        check(clazz.methods.none { it.name == name })
        val helper = polishHelper(PREFERENCE, name, args, 5)
        val dictionary = listOf(
            "Close tabs on exit" to "Закрывать вкладки при выходе",
            "Don't persist tabs between browsing sessions" to "Не сохранять вкладки между сеансами работы браузера",
            "Cross-origin referrer policy" to "Политика передачи источника перехода между сайтами",
            "Disable cross-origin referrer" to "Не передавать источник перехода между сайтами",
            "Reduce cross-origin referrer" to "Ограничивать передачу источника перехода между сайтами",
            "Open external links in incognito" to "Открывать внешние ссылки в режиме инкогнито",
            "Open links navigated by external apps in incognito tabs" to "Открывать ссылки из других приложений во вкладках инкогнито",
            "WebRTC IP handling policy" to "Политика обработки IP-адресов WebRTC",
            "Disable non-proxied UDP" to "Отключить UDP в обход прокси",
            "Default public and private interfaces" to "Общедоступные и частные интерфейсы по умолчанию",
            "Default public interface only" to "Только общедоступный интерфейс по умолчанию",
            "Default" to "По умолчанию",
            "When you type in the address bar or search box, Titanium sends what you type to your default search engine to get better suggestions. This is off in Incognito." to "При вводе текста в адресной или поисковой строке Titanium отправляет его в поисковую систему по умолчанию для улучшения подсказок. В режиме инкогнито функция отключена.",
            "Lock Incognito windows when you leave Titanium" to "Блокировать окна инкогнито при выходе из Titanium"
        )
        fun quote(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        val tests = dictionary.mapIndexed { i, (from, to) ->
            """
                const-string v1, ${quote(from)}
                invoke-virtual {v1, v0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
                move-result v2
                if-eqz v2, :next_$i
                const-string p1, ${quote(to)}
                goto :stock
                :next_$i
                nop
            """.trimIndent()
        }.joinToString("\n")
        helper.addInstructionsWithLabels(0, """
            if-eqz p1, :stock
            invoke-virtual {p0}, ${VIEW}->getResources()Landroid/content/res/Resources;
            move-result-object v0
            invoke-virtual {v0}, Landroid/content/res/Resources;->getConfiguration()Landroid/content/res/Configuration;
            move-result-object v0
            invoke-virtual {v0}, Landroid/content/res/Configuration;->getLocales()Landroid/os/LocaleList;
            move-result-object v0
            const/4 v1, 0x0
            invoke-virtual {v0, v1}, Landroid/os/LocaleList;->get(I)Ljava/util/Locale;
            move-result-object v0
            if-eqz v0, :stock
            invoke-virtual {v0}, Ljava/util/Locale;->getLanguage()Ljava/lang/String;
            move-result-object v0
            const-string v1, "ru"
            invoke-virtual {v1, v0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
            move-result v0
            if-eqz v0, :stock
            invoke-interface {p1}, Ljava/lang/CharSequence;->toString()Ljava/lang/String;
            move-result-object v0
            $tests
            :stock
            invoke-virtual {p0, p1}, ${TEXT_VIEW}->setText(Ljava/lang/CharSequence;)V
            return-void
        """.trimIndent())
        check(clazz.methods.add(helper))
        val ref = ImmutableMethodReference(PREFERENCE, name, args, "V")
        sites.forEach { target.polishReplace(it, ref) }
    }
}

/** The popup uses a GradientDrawable for the clipped inner LinearLayout
 * and a nine-patch on its outer FrameLayout. Round the inner shape and
 * remove only the old outer nine-patch (preserving its layout padding).
 * The low-end path otherwise overwrites the inner shape with a nine-patch. */
@Suppress("unused")
val titaniumCustomMenuCorners = patch(
    name = "Titanium: Custom menu corners",
    description = "Adjusts the main browser menu corner radius in dp; keeps current theme colors. Removes the old fixed-radius outer shadow.",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    val radius by intOption(key = "radiusDp", default = 8,
        values = mapOf("Square (0 dp)" to 0, "4 dp" to 4, "8 dp" to 8, "12 dp" to 12, "16 dp" to 16, "24 dp" to 24),
        title = "Menu corner radius", description = "Corner radius of the browser menu.", required = true)
    execute {
        val radiusDp = radius ?: 8
        check(radiusDp in 0..24) { "Invalid Titanium menu corner radius: $radiusDp dp" }
        val target = Fingerprint(definingClass = POPUP_LAYOUT, name = "b",
            returnType = "Landroid/view/ViewGroup;",
            parameters = listOf("Landroid/view/ContextThemeWrapper;", "Z")).method
        val body = checkNotNull(target.implementation)
        check(body.registerCount == 5 && (target.accessFlags and 8) != 0 &&
            body.instructions.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f0e0064 } &&
            body.instructions.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f01011c }) {
            "Titanium menu layout fingerprint changed (Lp70.b)"
        }
        val returns = body.instructions.indices.filter { body.instructions[it].opcode == Opcode.RETURN_OBJECT }
        check(returns.size == 1) { "Expected one Titanium menu layout return, found ${returns.size}" }
        val index = returns.single()
        // The returned ViewGroup is verifier-proven to be a reference at this
        // instruction. Use its actual register instead of assuming v1.
        val resultRegister = (body.instructions[index] as OneRegisterInstruction).registerA
        check(resultRegister in 0 until body.registerCount && resultRegister <= 15) {
            "Unsupported Titanium menu return register v$resultRegister"
        }
        val name = "tvgRoundMenu"
        val clazz = mutableClassDefBy(POPUP_LAYOUT)
        check(clazz.methods.none { it.name == name })
        val helper = polishHelper(POPUP_LAYOUT, name, listOf(VIEW), 8)
        helper.addInstructionsWithLabels(0, """
            invoke-virtual {p0}, ${VIEW}->getBackground()${DRAWABLE}
            move-result-object v0
            instance-of v1, v0, ${GRADIENT}
            if-eqz v1, :done
            invoke-virtual {v0}, ${DRAWABLE}->mutate()${DRAWABLE}
            move-result-object v0
            check-cast v0, ${GRADIENT}
            invoke-virtual {p0}, ${VIEW}->getResources()Landroid/content/res/Resources;
            move-result-object v1
            invoke-virtual {v1}, Landroid/content/res/Resources;->getDisplayMetrics()Landroid/util/DisplayMetrics;
            move-result-object v1
            iget v1, v1, Landroid/util/DisplayMetrics;->density:F
            const/16 v2, $radiusDp
            int-to-float v2, v2
            mul-float v1, v1, v2
            invoke-virtual {v0, v1}, ${GRADIENT}->setCornerRadius(F)V
            invoke-virtual {p0}, ${VIEW}->invalidateOutline()V
            invoke-virtual {p0}, ${VIEW}->getParent()Landroid/view/ViewParent;
            move-result-object v0
            instance-of v1, v0, Landroid/widget/FrameLayout;
            if-eqz v1, :done
            check-cast v0, Landroid/widget/FrameLayout;
            invoke-virtual {v0}, ${VIEW}->getBackground()${DRAWABLE}
            move-result-object v1
            instance-of v2, v1, Landroid/graphics/drawable/NinePatchDrawable;
            if-eqz v2, :done
            invoke-virtual {v0}, ${VIEW}->getPaddingLeft()I
            move-result v1
            invoke-virtual {v0}, ${VIEW}->getPaddingTop()I
            move-result v2
            invoke-virtual {v0}, ${VIEW}->getPaddingRight()I
            move-result v3
            invoke-virtual {v0}, ${VIEW}->getPaddingBottom()I
            move-result v4
            const/4 v5, 0x0
            invoke-virtual {v0, v5}, ${VIEW}->setBackground(${DRAWABLE})V
            invoke-virtual {v0, v1, v2, v3, v4}, ${VIEW}->setPadding(IIII)V
            :done
            return-void
        """.trimIndent())
        check(clazz.methods.add(helper))
        body.replaceInstruction(index, BuilderInstruction35c(Opcode.INVOKE_STATIC,
            1, resultRegister, 0, 0, 0, 0,
            ImmutableMethodReference(POPUP_LAYOUT, name, listOf(VIEW), "V")))
        target.addInstructions(index + 1, "return-object v$resultRegister")

        val popup = Fingerprint(definingClass = POPUP, name = "l",
            parameters = listOf("Landroid/view/ContextThemeWrapper;", VIEW, "Z",
                "Ljava/lang/Integer;", "Landroid/graphics/Rect;", "Z", "Z"),
            returnType = "V").method
        val pb = checkNotNull(popup.implementation)
        check(pb.registerCount == 30 && pb.instructions.any {
            (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f090613
        }) { "Titanium low-end menu background fingerprint changed (Lh80.l)" }
        val sites = popup.polishCalls(VIEW, "setBackground", "V", listOf(DRAWABLE))
        check(sites.size == 1) { "Expected one menu background call, found ${sites.size}" }
        val call = pb.instructions[sites.single()] as FiveRegisterInstruction
        check(call.registerCount == 2 && call.registerC == 5 && call.registerD == 12) {
            "Titanium menu background invoke registers changed: v${call.registerC}, v${call.registerD}"
        }
        val keep = "tvgKeepMenuShape"
        val args = listOf(VIEW, DRAWABLE)
        val pc = mutableClassDefBy(POPUP)
        check(pc.methods.none { it.name == keep })
        val wrapper = polishHelper(POPUP, keep, args, 8)
        wrapper.addInstructionsWithLabels(0, """
            invoke-virtual {p0}, ${VIEW}->getBackground()${DRAWABLE}
            move-result-object v0
            instance-of v1, v0, ${GRADIENT}
            if-eqz v1, :stock
            if-eqz p1, :done
            check-cast v0, ${GRADIENT}
            new-instance v1, Landroid/graphics/Rect;
            invoke-direct {v1}, Landroid/graphics/Rect;-><init>()V
            invoke-virtual {p1, v1}, ${DRAWABLE}->getPadding(Landroid/graphics/Rect;)Z
            move-result v2
            if-eqz v2, :done
            iget v2, v1, Landroid/graphics/Rect;->left:I
            iget v3, v1, Landroid/graphics/Rect;->top:I
            iget v4, v1, Landroid/graphics/Rect;->right:I
            iget v5, v1, Landroid/graphics/Rect;->bottom:I
            invoke-virtual {v0, v2, v3, v4, v5}, ${GRADIENT}->setPadding(IIII)V
            goto :done
            :stock
            invoke-virtual {p0, p1}, ${VIEW}->setBackground(${DRAWABLE})V
            :done
            return-void
        """.trimIndent())
        check(pc.methods.add(wrapper))
        popup.polishReplace(sites.single(), ImmutableMethodReference(POPUP, keep, args, "V"))
    }
}
