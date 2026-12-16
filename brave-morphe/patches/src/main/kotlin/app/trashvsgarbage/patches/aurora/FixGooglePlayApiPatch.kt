package app.trashvsgarbage.patches.aurora

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x

private const val ITEM = "Lcom/aurora/gplayapi/model/ItemFields;"
private const val FIELD = "Lcom/aurora/gplayapi/model/AppField;"
private const val FIELDS = "[Lcom/aurora/gplayapi/model/AppField;"
private const val COMPANION = "Lcom/aurora/gplayapi/model/ItemFields\$Companion;"
private const val HELPER = "tvgMappedFullFields"

private object ItemFieldsInitializer : Fingerprint(
    definingClass = ITEM,
    name = "<clinit>",
    returnType = "V",
    parameters = emptyList(),
)

@Suppress("unused")
val fixGooglePlayApi = patch(
    name = "Fix Google Play API",
    description = "Request all explicitly mapped GPlayApi fields instead of reserved/internal bits in the full Google Play item mask. Experimental fix for empty app details and update results.",
    default = true,
) {
    compatibleWith(
        Compatibility(
            name = "Aurora Store",
            packageName = "com.aurora.store",
            apkFileType = ApkFileType.APK,
            targets = listOf(AppTarget(version = "4.8.5", isExperimental = true)),
        ),
    )
    execute {
        val fieldsClass = classDefBy(FIELD)
        val companionClass = classDefBy(COMPANION)
        val itemClass = mutableClassDefBy(ITEM)
        if (fieldsClass.methods.count {
                it.name == "values" && it.parameterTypes.isEmpty() &&
                    it.returnType == FIELDS && (it.accessFlags and 0x9) == 0x9
            } != 1 || companionClass.methods.count {
                it.name == "of" && it.parameterTypes.map { p -> p.toString() } == listOf(FIELDS) &&
                    it.returnType == ITEM && (it.accessFlags and 0x9) == 0x1
            } != 1) {
            throw PatchException("GPlayApi AppField.values / ItemFields.Companion.of signature changed")
        }
        if (itemClass.fields.count { it.name == "FULL" && it.type == ITEM &&
                    (it.accessFlags and 0x18) == 0x18 } != 1 ||
            itemClass.fields.count { it.name == "Companion" && it.type == COMPANION &&
                    (it.accessFlags and 0x18) == 0x18 } != 1 ||
            itemClass.methods.any { it.name == HELPER }) {
            throw PatchException("Unexpected GPlayApi ItemFields layout")
        }

        val initializer = ItemFieldsInitializer.method
        val instructions = initializer.implementation?.instructions
            ?: throw PatchException("ItemFields static initializer is missing")

        fun stores(name: String, type: String): List<Int> =
            instructions.indices.filter { index ->
                val instruction = instructions[index]
                val field = (instruction as? ReferenceInstruction)?.reference as? FieldReference
                instruction.opcode == Opcode.SPUT_OBJECT &&
                    field?.definingClass == ITEM && field.name == name && field.type == type
            }

        val fullStores = stores("FULL", ITEM)
        val companionStores = stores("Companion", COMPANION)
        if (fullStores.size != 1 || companionStores.size != 1 ||
            companionStores.single() >= fullStores.single()) {
            throw PatchException("Cannot safely locate FULL after Companion initialization")
        }
        val index = fullStores.single()
        val register = (instructions[index] as OneRegisterInstruction).registerA

        // Reuse the library's mapping rather than hardcoding protocol bits. AppFieldBits
        // defines the wire mask for each public field (31 in the inspected APK).
        // Keep UPDATE / SUMMARY and other explicitly selected masks unchanged.
        // Source: GPlayApi 4.0.0, model/ItemFields.kt, mapping/v2/AppFieldBits.
        val helper = MutableMethod(
            ImmutableMethod(
                ITEM, HELPER, emptyList(), ITEM, 0x000a, emptySet(), emptySet(),
                ImmutableMethodImplementation(
                    2,
                    listOf(ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0)),
                    emptyList(), emptyList(),
                ),
            ),
        )
        helper.addInstructions(
            0,
            """
                invoke-static {}, $FIELD->values()$FIELDS
                move-result-object v1
                sget-object v0, $ITEM->Companion:$COMPANION
                invoke-virtual {v0, v1}, $COMPANION->of($FIELDS)$ITEM
                move-result-object v0
            """.trimIndent(),
        )
        if (!itemClass.methods.add(helper)) {
            throw PatchException("Could not add mapped FULL helper")
        }

        // Replace the single final-field store within its declaring <clinit>.
        // No register growth, no constructor signature changes and no edits to
        // authentication, response parsing, restriction or delivery checks.
        initializer.replaceInstruction(index, "invoke-static {}, $ITEM->$HELPER()$ITEM")
        initializer.addInstructions(
            index + 1,
            """
                move-result-object v$register
                sput-object v$register, $ITEM->FULL:$ITEM
            """.trimIndent(),
        )
        println("[TVG/Aurora] Replaced ItemFields.FULL with all mapped AppField values")
    }
}
