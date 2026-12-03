package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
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
private const val SEARCH = "Ls9e;"
private const val VIEW = "Landroid/view/View;"

@Suppress("unused")
val titaniumHideSearch = patch(
    name = "Titanium: Hide search",
    description = "Independently hides tab overview search and settings search. Does not affect the address bar or webpage search.",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    val hideTabs by booleanOption(
        key = "hideTabSearch", default = true, title = "Hide tab search",
        description = "Hide the tab overview search box and button."
    )
    val hideSettings by booleanOption(
        key = "hideSettingsSearch", default = true, title = "Hide settings search",
        description = "Hide search controls in the browser settings."
    )
    execute {
        if (hideTabs == true) {
            val setter = Fingerprint(
                definingClass = MODEL, name = "o", returnType = "V",
                parameters = listOf("Lsgc;", "Z")
            ).method
            val body = checkNotNull(setter.implementation)
            check(body.registerCount == 6 && (setter.accessFlags and 8) == 0)
            val properties = mutableClassDefBy("Ls97;")
            check(listOf("d", "f").all { name ->
                properties.fields.any {
                    it.name == name && it.type == "Lsgc;" && (it.accessFlags and 0x19) == 0x19
                }
            })
            // Exact Hub property objects, not arbitrary booleans in PropertyModel.
            setter.addInstructionsWithLabels(0, """
                sget-object v0, Ls97;->d:Lsgc;
                if-eq p1, v0, :hide
                sget-object v0, Ls97;->f:Lsgc;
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
                    field.name == "u" && field.type == "I"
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
                (insns[i - 3] as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f080475)
            impl.replaceInstruction(i - 2, BuilderInstruction10x(Opcode.NOP))
            impl.replaceInstruction(i - 1, BuilderInstruction11n(Opcode.CONST_4, 1, 0))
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
                const v1, 0x7f010b2d
                if-eq v0, v1, :hide
                const v1, 0x7f010b47
                if-eq v0, v1, :hide
                const v1, 0x7f010b46
                if-eq v0, v1, :hide
                const v1, 0x7f010b3f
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
            check(count == 10) { "Settings search visibility call count changed: $count" }

            // Collapse the separately inflated search icon. Keep its original
            // reference for the click listener, not a null return or removed view.
            val init = Fingerprint(
                definingClass = SEARCH, name = "s", returnType = "V",
                parameters = listOf("Landroid/os/Bundle;")
            ).method
            val impl = checkNotNull(init.implementation)
            check(impl.registerCount == 13)
            val sites = impl.instructions.indices.filter { i ->
                val insns = impl.instructions
                if (i == 0 || i + 1 >= insns.size) false else {
                    val call = (insns[i] as? ReferenceInstruction)?.reference as? MethodReference
                    val lit = insns[i - 1] as? NarrowLiteralInstruction
                    insns[i].opcode == Opcode.INVOKE_VIRTUAL &&
                        call?.definingClass == VIEW && call.name == "requireViewById" &&
                        call.returnType == VIEW && call.parameterTypes.map { p -> p.toString() } == listOf("I") &&
                        lit?.narrowLiteral == 0x7f010b3f &&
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
