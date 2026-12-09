/*
 * Adapted from the BiliRoamingX SearchDefaultWords and DmView hooks.
 * Kofua and contributors, GPL-3.0.
 * https://github.com/BiliRoamingX/BiliRoamingX
 * TVG: local UI/model changes for the inspected Google Play APK 6.10.0,
 * without the ReVanced integrations module or network interception.
 */
package app.trashvsgarbage.patches.bilibili

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterImmediately
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.methodCall
import app.morphe.patcher.opcode
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.returnEarly
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

@Suppress("unused")
val biliHideDefaultSearchKeyword = patch(
    name = "Скрыть предложенный поисковый запрос",
    description = "Убирает навязанный сервером текст подсказки в строке поиска. История, введённые запросы и результаты поиска остаются доступны.",
    default = false,
) {
    category("Интерфейс")
    compatibleWith(biliPlayCompatibility)
    execute {
        val match = Fingerprint(
            definingClass = "Lcom/bilibili/search2/api/DefaultKeyword;",
            name = "<init>", returnType = "V",
            parameters = listOf("Lcom/bapis/bilibili/app/interfaces/v1/DefaultWordsReply;"),
            filters = listOf(
                methodCall(smali = "Lcom/bapis/bilibili/app/interfaces/v1/DefaultWordsReply;->getWord()Ljava/lang/String;"),
                opcode(Opcode.MOVE_RESULT_OBJECT, MatchAfterImmediately()),
            )
        ).matchAll(1..1).single()
        val site = match.instructionMatches[1]
        val register = site.getInstruction<OneRegisterInstruction>().registerA
        // Replace the returned hint in the UI model only, not the protobuf
        // getter or request. The constructor still initializes other fields.
        match.method.addInstruction(site.index + 1, "const-string v$register, \"\"")
    }
}

@Suppress("unused")
val biliHideInteractiveDanmaku = patch(
    name = "Скрыть интерактивные вставки в видео",
    description = "Убирает командные данмаку: всплывающие голосования, оценки и призывы к подписке, которые передаются через DmViewReply. Обычные данмаку, субтитры и управление плеером сохраняются.",
    default = false,
) {
    category("Видеоплеер")
    compatibleWith(biliPlayCompatibility)
    execute {
        val reply = "Lcom/bapis/bilibili/community/service/dm/v1/DmViewReply;"
        val command = "Lcom/bapis/bilibili/community/service/dm/v1/Command;"
        val getter = Fingerprint(definingClass = reply, name = "getCommand", returnType = command,
            parameters = emptyList(), isStatic = false,
            filters = listOf(methodCall(smali = "${command}->getDefaultInstance()${command}")))
            .matchAll(1..1).single().method
        val present = Fingerprint(definingClass = reply, name = "hasCommand", returnType = "Z",
            parameters = emptyList(), isStatic = false).matchAll(1..1).single().method
        val empty = Fingerprint(definingClass = command, name = "getDefaultInstance", returnType = command,
            parameters = emptyList(), isStatic = true).matchAll(1..1).single().method
        if ((getter.implementation?.registerCount ?: 0) < 2)
            throw PatchException("Bilibili: неожиданный регистровый формат getCommand")
        // The stock getter already returns the non-null default instance
        // when there is no command. Keep presence and getter consistent.
        getter.addInstructions(0, """
            invoke-static {}, $empty
            move-result-object v0
            return-object v0
        """)
        present.returnEarly(false)
    }
}
