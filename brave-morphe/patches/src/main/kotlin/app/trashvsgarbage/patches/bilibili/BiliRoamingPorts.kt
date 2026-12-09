/*
 * Adapted from BiliRoamingX (Kofua and contributors), GPL-3.0.
 * https://github.com/BiliRoamingX/BiliRoamingX
 * Upstream ae58109f3acdd53ec2d2b3fb439c2a2ef1886221.
 * TVG: port to Morphe, opt-in individual patches, remove integration
 * dependencies for fixed-value variants, Russian patch metadata.
 */
package app.trashvsgarbage.patches.bilibili

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.string
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.listDecodableFiles
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.returnEarly
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import org.w3c.dom.Element

internal val biliCompatibility = listOf(
    "tv.danmaku.bili" to "Bilibili",
    "com.bilibili.app.in" to "Bilibili (Google Play)",
    "tv.danmaku.bilibilihd" to "Bilibili HD",
).map { (id, name) ->
    Compatibility(
        name = name,
        packageName = id,
        apkFileType = if (id == "com.bilibili.app.in") ApkFileType.XAPK else ApkFileType.APK,
        targets = if (id == "com.bilibili.app.in") listOf(
            AppTarget(version = "6.10.0", isExperimental = true),
            AppTarget(version = "6.9.0", isExperimental = true),
        ) else listOf(AppTarget(version = null, isExperimental = true)),
    )
}.toTypedArray()

private const val REPLY = "Lcom/bapis/bilibili/main/community/reply/v1/ReplyControl;"
private const val AUTHOR = "Lcom/bapis/bilibili/app/dynamic/v2/ModuleAuthor;"
private const val FORWARD = "Lcom/bapis/bilibili/app/dynamic/v2/ModuleAuthorForward;"
private const val AD = "Lcom/bapis/bilibili/ad/v1/SourceContentDto;"
private const val ANDROID = "http://schemas.android.com/apk/res/android"

@Suppress("unused")
val biliHideFollow = patch(
    name = "Скрыть кнопки подписки",
    description = "Скрывает кнопки подписки в комментариях и ленте публикаций. Не отменяет уже существующие подписки.",
    default = false,
) {
    category("Интерфейс")
    compatibleWith(*biliCompatibility)
    execute {
        val targets = listOf(REPLY to "getShowFollowBtn", AUTHOR to "getShowFollow", FORWARD to "getShowFollow")
        val methods = targets.flatMap { (type, name) ->
            Fingerprint(definingClass = type, name = name, returnType = "Z", parameters = emptyList())
                .matchAll(0..1)
        }
        if (methods.isEmpty()) throw PatchException("Bilibili: не найдены методы показа кнопок подписки")
        methods.forEach { it.method.returnEarly(false) }
    }
}

@Suppress("unused")
val biliBlockRecommendedAds = patch(
    name = "Скрыть рекламные рекомендации авторов",
    description = "Убирает рекламное содержимое рекомендаций авторов; не затрагивает обычные видео.",
    default = false,
) {
    category("Реклама")
    compatibleWith(*biliCompatibility)
    execute {
        val method = Fingerprint(definingClass = AD, name = "getAdContent",
            returnType = "L", parameters = emptyList()).matchAll(1..1).single().method
        method.returnEarly(null)
    }
}

@Suppress("unused")
val biliUidCopy = patch(
    name = "Копировать UID без префикса",
    description = "При копировании идентификатора из профиля оставляет только его значение, без UID:.",
    default = false,
) {
    category("Интерфейс")
    compatibleWith(*biliCompatibility)
    execute {
        val match = Fingerprint(strings = listOf("main.space-total.uid.0.click"),
            filters = listOf(string("UID:%s"))).matchAll(1..1).single()
        val site = match.instructionMatches.single()
        val register = site.getInstruction<OneRegisterInstruction>().registerA
        match.method.replaceInstruction(site.index, "const-string v$register, \"%s\"")
    }
}

@Suppress("unused")
val biliCleanShare = patch(
    name = "Удалить отслеживание из ссылок",
    description = "Не добавляет параметры share_medium, share_source, bbid и ts при создании ссылки для отправки. Не меняет другие сетевые запросы.",
    default = false,
) {
    category("Конфиденциальность")
    compatibleWith(*biliCompatibility)
    execute {
        val method = Fingerprint(
            strings = listOf("share_medium", "share_source", "bbid", "ts"),
            returnType = "Ljava/lang/String;",
            parameters = listOf("Ljava/lang/String;", "Ljava/lang/String;")
        ).matchAll(1..1).single().method
        val body = method.implementation ?: throw PatchException("Bilibili: метод обработки ссылки без кода")
        // The upstream SharePatch returns the last argument unchanged.
        val last = body.registerCount - 1
        if (last !in 0..255) throw PatchException("Bilibili: неподдерживаемый регистр ссылки")
        method.addInstruction(0, "return-object v$last")
    }
}

@Suppress("unused")
val biliDisableModulePreload = patch(
    name = "Отключить предварительную загрузку модулей",
    description = "Отключает фоновую предзагрузку дополнительных модулей и движка мини-приложений.",
    default = false,
) {
    category("Производительность")
    compatibleWith(*biliCompatibility.filter { it.packageName != "tv.danmaku.bilibilihd" }.toTypedArray())
    execute {
        val preload = Fingerprint(strings = listOf("modDownloadingStartTime"),
            parameters = emptyList(), returnType = "V").matchAll(1..1).single().method
        val web = Fingerprint(strings = listOf("force_webview"),
            parameters = emptyList(), returnType = "Z").matchAll(1..1).single().method
        preload.returnEarly()
        web.returnEarly(true)
    }
}

@Suppress("unused")
val biliKeepData = patch(
    name = "Предложить сохранение данных при удалении",
    description = "Позволяет Android показать предложение сохранить данные при удалении приложения. Не заменяет резервное копирование.",
    default = false,
) {
    category("Система")
    compatibleWith(*biliCompatibility)
    execute {
        document("AndroidManifest.xml").use { xml ->
            val app = xml.getElementsByTagName("application").item(0) as? Element
                ?: throw PatchException("Bilibili: отсутствует application в манифесте")
            app.setAttributeNS(ANDROID, "android:hasFragileUserData", "true")
        }
    }
}

@Suppress("unused")
val biliRemoveManageSpace = patch(
    name = "Убрать собственный экран управления хранилищем",
    description = "Удаляет ссылку на встроенный экран управления хранилищем из AndroidManifest; системное управление данными остаётся доступным.",
    default = false,
) {
    category("Система")
    compatibleWith(*biliCompatibility)
    execute {
        document("AndroidManifest.xml").use { xml ->
            val app = xml.getElementsByTagName("application").item(0) as? Element
                ?: throw PatchException("Bilibili: отсутствует application в манифесте")
            if (!app.hasAttributeNS(ANDROID, "manageSpaceActivity") && !app.hasAttribute("android:manageSpaceActivity"))
                throw PatchException("Bilibili: приложение уже не объявляет manageSpaceActivity")
            app.removeAttributeNS(ANDROID, "manageSpaceActivity")
            app.removeAttribute("android:manageSpaceActivity")
        }
    }
}

@Suppress("unused")
val biliSelectableText = patch(
    name = "Разрешить выделение текста",
    description = "Позволяет выделять и копировать названия, описания и имена персонажей в карточках видео и сериалов.",
    default = false,
) {
    category("Интерфейс")
    compatibleWith(*biliCompatibility)
    execute {
        val targets = mapOf(
            "bangumi_include_info_detail" to setOf("season_title"),
            "theseus_ogv_intro_info_headline" to setOf("season_title"),
            "theseus_detail_intro_info_headline" to setOf("season_title"),
            "bangumi_databinding_info_name_layout" to setOf("tv_origin_name"),
            "theseus_ogv_intro_info_name" to setOf("tv_origin_name"),
            "theseus_detail_intro_info_name" to setOf("tv_origin_name"),
            "bangumi_databind_fragment_intro_info_layout" to setOf("tv_intro"),
            "theseus_ogv_fragment_intro_info" to setOf("tv_intro"),
            "theseus_detail_fragment_intro_info_layout" to setOf("tv_intro"),
            "bangumi_item_character_avatar_holder" to setOf("tv_actor_name", "tv_actor_name_eng"),
            "theseus_character_avatar_holder" to setOf("tv_actor_name", "tv_actor_name_eng"),
            "bangumi_layout_expandable_text" to emptySet(),
            "theseus_detail_layout_expandable_text" to emptySet(),
        )
        val available = listDecodableFiles("res/layout*/**").toSet()
        var changed = 0
        for ((layout, ids) in targets) {
            val files = available.filter { it.startsWith("res/layout") && it.endsWith("/$layout.xml") }
            for (file in files) document(file).use { xml ->
                val elements = xml.getElementsByTagName("*")
                for (i in 0 until elements.length) {
                    val node = elements.item(i) as? Element ?: continue
                    val id = node.getAttribute("android:id").substringAfterLast('/')
                    val target = if (ids.isEmpty()) node.tagName == "TextView" else id in ids
                    if (!target) continue
                    node.setAttributeNS(ANDROID, "android:textIsSelectable", "true")
                    changed++
                }
            }
        }
        if (changed == 0) throw PatchException("Bilibili: не найдены подходящие текстовые элементы")
    }
}
