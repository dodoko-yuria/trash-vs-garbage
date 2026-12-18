package app.trashvsgarbage.patches.obtainium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterImmediately
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.methodCall
import app.morphe.patcher.opcode
import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.string
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction

// Flutter PlatformChannel.decodeSystemChromeStyle:
// if (!style.isNull(KEY)) contrast = style.getBoolean(KEY);
// Force both answers to false so the native PlatformPlugin always receives
// Boolean.FALSE, even when Dart sends null or does not include this key.
private const val KEY = "systemNavigationBarContrastEnforced"

private object NavigationContrastFingerprint : Fingerprint(
    filters = listOf(
        string(KEY),
        methodCall(smali = "Lorg/json/JSONObject;->isNull(Ljava/lang/String;)Z"),
        opcode(Opcode.MOVE_RESULT, MatchAfterImmediately()),
        methodCall(smali = "Lorg/json/JSONObject;->getBoolean(Ljava/lang/String;)Z"),
        opcode(Opcode.MOVE_RESULT, MatchAfterImmediately()),
    ),
)

private fun argumentRegisters(instruction: Instruction): Pair<Int, Int> =
    when (instruction) {
        is FiveRegisterInstruction -> {
            if (instruction.registerCount != 2) throw PatchException("Expected JSONObject receiver and key")
            instruction.registerC to instruction.registerD
        }
        is RegisterRangeInstruction -> {
            if (instruction.registerCount != 2) throw PatchException("Expected JSONObject receiver and key")
            instruction.startRegister to instruction.startRegister + 1
        }
        else -> throw PatchException("Unsupported JSONObject invoke instruction")
    }

@Suppress("unused")
val fixWhiteNavigationBar = patch(
    name = "Fix white navigation bar",
    description = "Disable the Android navigation bar contrast scrim in Obtainium's Flutter platform bridge. Experimental HyperOS fix.",
    default = true,
) {
    compatibleWith(
        Compatibility(
            name = "Obtainium",
            packageName = "dev.imranr.obtainium",
            apkFileType = ApkFileType.APK,
            targets = listOf(
                AppTarget(version = "1.7.5", isExperimental = true),
                AppTarget(version = "1.7.6", isExperimental = true),
            ),
        ),
    )
    execute {
        val match = NavigationContrastFingerprint.matchAll(1..1).single()
        val matches = match.instructionMatches
        val keyRegister = matches[0].getInstruction<OneRegisterInstruction>().registerA
        val nullArgs = argumentRegisters(matches[1].instruction)
        val booleanArgs = argumentRegisters(matches[3].instruction)

        // Fail closed on an unexpected bytecode layout rather than modifying
        // another JSONObject field or leaving a malformed move-result.
        if (nullArgs.second != keyRegister || nullArgs != booleanArgs) {
            throw PatchException("Unexpected Flutter navigation contrast register layout")
        }

        val method = match.method
        // Each invoke/move-result pair is replaced without changing indices.
        for ((call, result) in listOf(3 to 4, 1 to 2)) {
            val register = matches[result].getInstruction<OneRegisterInstruction>().registerA
            method.replaceInstruction(matches[result].index, "const/16 v$register, 0x0")
            method.replaceInstruction(matches[call].index, "nop")
        }
    }
}
