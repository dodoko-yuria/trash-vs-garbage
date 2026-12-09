/*
 * Adapted from BiliRoamingX (Kofua and contributors), GPL-3.0.
 * https://github.com/BiliRoamingX/BiliRoamingX
 * Upstream ae58109f3acdd53ec2d2b3fb439c2a2ef1886221.
 * TVG: port to Morphe, opt-in individual patches, remove integration
 * dependencies for fixed-value variants, Russian patch metadata.
 */
package app.trashvsgarbage.patches.bilibili

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.InstructionLocation.MatchAfterImmediately
import app.morphe.patcher.methodCall
import app.morphe.patcher.string
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.listDecodableFiles
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.packageMetadata
import app.morphe.patcher.patch.resourceFile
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
            AppTarget(version = "6.10.0", versionCode = 9220200, isExperimental = true),
        ) else listOf(AppTarget(version = null, isExperimental = true)),
    )
}.toTypedArray()

internal const val BILI_PLAY = "com.bilibili.app.in"
internal val biliPlayCompatibility = biliCompatibility.single { it.packageName == BILI_PLAY }
private val legacyBiliCompatibility = biliCompatibility.filter { it.packageName != BILI_PLAY }.toTypedArray()
private fun isBiliPlay() = packageMetadata.packageName == BILI_PLAY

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
        if (methods.isEmpty() || (isBiliPlay() && methods.size != targets.size))
            throw PatchException("Bilibili: не найдены все методы показа кнопок подписки")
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
        if (isBiliPlay()) {
            // 6.10.0: the protobuf getter substitutes AdDto.getDefaultInstance()
            // for a null backing field. Preserve this non-null contract.
            val dto = "Lcom/bapis/bilibili/ad/v1/AdDto;"
            val getter = Fingerprint(definingClass = AD, name = "getAdContent",
                returnType = dto, parameters = emptyList()).matchAll(1..1).single().method
            val present = Fingerprint(definingClass = AD, name = "hasAdContent",
                returnType = "Z", parameters = emptyList()).matchAll(1..1).single().method
            val empty = Fingerprint(definingClass = dto, name = "getDefaultInstance",
                isStatic = true, returnType = dto, parameters = emptyList()).matchAll(1..1).single().method
            if ((getter.implementation?.registerCount ?: 0) < 2)
                throw PatchException("Bilibili: неожиданный регистровый формат getAdContent")
            getter.addInstructions(0, """
                invoke-static {}, $empty
                move-result-object v0
                return-object v0
            """)
            present.returnEarly(false)
        } else {
            Fingerprint(definingClass = AD, name = "getAdContent",
                returnType = "L", parameters = emptyList()).matchAll(1..1).single().method.returnEarly(null)
        }
    }
}

@Suppress("unused")
val biliUidCopy = patch(
    name = "Копировать UID без префикса",
    description = "При копировании идентификатора из настроек аккаунта оставляет только число, без UID:. В старых клиентах применяется к профилю.",
    default = false,
) {
    category("Интерфейс")
    compatibleWith(*biliCompatibility)
    execute {
        if (isBiliPlay()) {
            // 6.10.0, classes10.dex: account-information click handler.
            // R8 has merged many click handlers. Replace only the prefix
            // of the StringBuilder for this branch, not the whole onClick.
            val match = Fingerprint(
                name = "onClick", returnType = "V",
                parameters = listOf("Landroid/view/View;"),
                strings = listOf("main.account-information.uid-num.0.click"),
                filters = listOf(
                    methodCall(smali = "Lcom/bilibili/lib/accountinfo/model/AccountInfo;->getMid()J"),
                    string("UID:"),
                    methodCall(smali = "Ljava/lang/StringBuilder;-><init>(Ljava/lang/String;)V",
                        location = MatchAfterImmediately()),
                    methodCall(smali = "Ljava/lang/StringBuilder;->append(J)Ljava/lang/StringBuilder;",
                        location = MatchAfterImmediately()),
                    methodCall(smali = "Ljava/lang/StringBuilder;->toString()Ljava/lang/String;",
                        location = MatchAfterImmediately()),
                )
            ).matchAll(1..1).single()
            val site = match.instructionMatches[1]
            val register = site.getInstruction<OneRegisterInstruction>().registerA
            match.method.replaceInstruction(site.index, "const-string v$register, \"\"")
        } else {
            val match = Fingerprint(strings = listOf("main.space-total.uid.0.click"),
                filters = listOf(string("UID:%s"))).matchAll(1..1).single()
            val site = match.instructionMatches.single()
            val register = site.getInstruction<OneRegisterInstruction>().registerA
            match.method.replaceInstruction(site.index, "const-string v$register, \"%s\"")
        }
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
        if (last !in 0..255 || (isBiliPlay() && body.registerCount < 3))
            throw PatchException("Bilibili: неподдерживаемый регистр ссылки")
        method.addInstruction(0, "return-object v$last")
    }
}

@Suppress("unused")
val biliDisableModulePreload = patch(
    name = "Отключить предварительную загрузку модулей",
    description = "Отключает предварительную загрузку модулей видеоредактора. В старых клиентах также отключает предзагрузку движка мини-приложений.",
    default = false,
) {
    category("Производительность")
    compatibleWith(*biliCompatibility.filter { it.packageName != "tv.danmaku.bilibilihd" }.toTypedArray())
    execute {
        if (isBiliPlay()) {
            // classes15.dex ConfigV3.o()V is static in 6.10.0.
            // force_webview is absent from all 36 DEX files.
            Fingerprint(definingClass = "Lcom/bilibili/studio/videoeditor/mediav3/base/ConfigV3;",
                strings = listOf("modDownloadingStartTime"), isStatic = true,
                parameters = emptyList(), returnType = "V").matchAll(1..1).single().method.returnEarly()
        } else {
            val preload = Fingerprint(strings = listOf("modDownloadingStartTime"),
                parameters = emptyList(), returnType = "V").matchAll(1..1).single().method
            val web = Fingerprint(strings = listOf("force_webview"),
                parameters = emptyList(), returnType = "Z").matchAll(1..1).single().method
            preload.returnEarly()
            web.returnEarly(true)
        }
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
    description = "Удаляет ссылку на встроенный экран управления хранилищем из AndroidManifest. В 6.10.0 такой экран не объявлен.",
    default = false,
) {
    category("Система")
    compatibleWith(*legacyBiliCompatibility)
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
            "theseus_ogv_detail_layout_expandable_text" to setOf("tv_content"),
        )
        val available = listDecodableFiles("res/layout*/**",
            packageName = if (isBiliPlay()) BILI_PLAY else null).toSet()
        var changed = 0
        for ((layout, ids) in targets) {
            val files = available.filter { it.startsWith("res/layout") && it.endsWith("/$layout.xml") }
            for (file in files) (if (isBiliPlay()) document(file, BILI_PLAY) else document(file)).use { xml ->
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

// Partial port of BiliRoamingX TextFoldPatch. The dynamic feed variant
// is not claimed to be supported. ReplyControl.getMaxLine()J was checked
// in classes3.dex of version 9220200.
@Suppress("unused")
val biliExpandComments = patch(
    name = "Расширить длинные комментарии",
    description = "Увеличивает ограничение количества строк комментария до 100. Не меняет сворачивание публикаций в ленте.",
    default = false,
) {
    category("Интерфейс")
    compatibleWith(biliPlayCompatibility)
    execute {
        val method = Fingerprint(definingClass = REPLY, name = "getMaxLine",
            returnType = "J", parameters = emptyList(), isStatic = false).matchAll(1..1).single().method
        if ((method.implementation?.registerCount ?: 0) < 3)
            throw PatchException("Bilibili: неожиданный регистровый формат getMaxLine")
        method.addInstructions(0, """
            const-wide/16 v0, 0x64
            return-wide v0
        """)
    }
}

// BiliRoamingX PerAppLanguagePatch, adapted to the inspected Play APK.
// Android 13+: list only actual primary-package UI locales.
@Suppress("unused")
val biliAppLanguage = patch(
    name = "Язык приложения в настройках Android",
    description = "Добавляет системный выбор языка для Bilibili на Android 13 и новее, включая русский. Не меняет язык автоматически.",
    default = false,
) {
    category("Локализация")
    compatibleWith(biliPlayCompatibility)
    execute {
        document("AndroidManifest.xml").use { xml ->
            val app = xml.getElementsByTagName("application").item(0) as? Element
                ?: throw PatchException("Bilibili: отсутствует application в манифесте")
            if (app.hasAttributeNS(ANDROID, "localeConfig") || app.hasAttribute("android:localeConfig"))
                throw PatchException("Bilibili: localeConfig уже объявлен")
            val locales = listOf("zh-CN", "zh-HK", "en", "ja", "th", "vi", "id", "ar", "tr", "es", "ms", "pt", "ru")
            val file = resourceFile("res/xml/tvg_bilibili_locales.xml", false)
            if (file.exists()) throw PatchException("Bilibili: файл языков TVG уже существует")
            file.parentFile.mkdirs()
            file.writeText(buildString {
                append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
                append("<locale-config xmlns:android=\"http://schemas.android.com/apk/res/android\">\n")
                locales.forEach { append("    <locale android:name=\"").append(it).append("\"/>\n") }
                append("</locale-config>\n")
            }, Charsets.UTF_8)
            app.setAttributeNS(ANDROID, "android:localeConfig", "@xml/tvg_bilibili_locales")
        }
    }
}
