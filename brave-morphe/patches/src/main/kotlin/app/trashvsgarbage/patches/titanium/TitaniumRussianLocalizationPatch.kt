package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.w3c.dom.Element

/**
 * Localize Titanium's own Android and Chromium UI, not arbitrary TextViews.
 * Resource IDs are from the stock .107 ARM64 APK. Do not edit the default
 * locale, signed CRX, native libraries, existing Russian strings or other apps.
 */
@Suppress("unused")
val titaniumRussianSettings = patch(
    name = "Titanium: Russian settings translations",
    description = "Adds missing Russian translations for the Android UI and Chromium internal pages. Keeps the existing Russian and other languages intact.",
    default = false
) {
    category("Localization")
    compatibleWith(titaniumCompatibility)
    execute {
        val names = mutableMapOf<Int, String>()
        val stringNames = mutableSetOf<String>()
        val duplicates = mutableSetOf<String>()
        document("res/values/public.xml").use { xml ->
            val list = xml.getElementsByTagName("public")
            for (i in 0 until list.length) {
                val e = list.item(i) as Element
                if (e.getAttribute("type") != "string") continue
                val id = e.getAttribute("id").removePrefix("0x").toLong(16).toInt()
                val name = e.getAttribute("name")
                if (!stringNames.add(name)) duplicates.add(name)
                check(names.put(id, name) == null) { "Duplicate Titanium string resource ID" }
            }
        }
        check(androidRussian.keys.all { id ->
            val name = names[id]
            name != null && name !in duplicates
        }) { "Titanium resource names could not be resolved uniquely; refusing to overwrite unrelated strings" }

        // Append to the decoded Russian strings file, preserving the original
        // translated entries. The decoder resolves obfuscated names from
        // public.xml. Never change names, IDs, default locale or unrelated types.
        val expectedNames = androidRussian.keys.associateWith { names.getValue(it) }
        val formatPattern = Regex("%(?:\\d+\\$)?[a-zA-Z]")
        val formats = mutableMapOf<String, List<String>>()
        document("res/values/strings.xml").use { xml ->
            val list = xml.getElementsByTagName("string")
            val wanted = expectedNames.values.toSet()
            for (i in 0 until list.length) {
                val e = list.item(i) as Element
                val name = e.getAttribute("name")
                if (name in wanted) formats[name] =
                    formatPattern.findAll(e.textContent).map { it.value }.toList().sorted()
            }
        }
        check(formats.keys.containsAll(expectedNames.values)) { "Missing decoded Titanium string entries" }
        document("res/values-ru/strings.xml").use { xml ->
            val root = xml.documentElement
            val list = xml.getElementsByTagName("string")
            val existing = (0 until list.length).map {
                (list.item(it) as Element).getAttribute("name")
            }.toSet()
            for ((id, translation) in androidRussian) {
                val name = expectedNames.getValue(id)
                if (name in existing) continue
                check(formats.getValue(name) ==
                    formatPattern.findAll(translation).map { it.value }.toList().sorted()) {
                    "Mismatched Android format placeholders for 0x${id.toString(16)}"
                }
                val node = xml.createElement("string")
                node.setAttribute("name", name)
                node.textContent = translation.replace("\\", "\\\\").replace("\n", "\\n")
                root.appendChild(node)
            }
        }

        val english = readPak(resourceFile("assets/locales/en-US.pak").readBytes())
        val russianFile = resourceFile("assets/locales/ru.pak")
        val russian = readPak(russianFile.readBytes())
        check(english.encoding == russian.encoding && russian.encoding == 1 &&
            english.entries.size == 4448 && russian.entries.keys == english.entries.keys) {
            "Titanium locale PAK fingerprint changed"
        }
        val placeholders = Regex("""\$\d+""")
        for ((id, translation) in chromiumRussian) {
            val original = english.entries[id] ?: error("Missing Chromium string ID $id")
            val previous = russian.entries.getValue(id)
            check(original.contentEquals(previous)) { "Chromium string $id is already localized or changed" }
            check(placeholders.findAll(original.toString(Charsets.UTF_8)).map { it.value }.toList().sorted() ==
                placeholders.findAll(translation).map { it.value }.toList().sorted()) {
                "Chromium string $id has mismatched format placeholders"
            }
            russian.entries[id] = translation.toByteArray(Charsets.UTF_8)
        }
        // Expand aliases into their resolved values; IDs and bytes of all
        // untouched entries are preserved. GRIT DataPack v5 allows no aliases.
        val packed = writePak(russian)
        val checked = readPak(packed)
        check(checked.encoding == russian.encoding &&
            checked.entries.keys == russian.entries.keys &&
            checked.entries.all { (id, bytes) -> bytes.contentEquals(russian.entries.getValue(id)) })
        russianFile.writeBytes(packed)
        localizeTitaniumPreferenceBinding()
    }
}

private data class Pak(val encoding: Int, val entries: MutableMap<Int, ByteArray>)

private fun readPak(data: ByteArray): Pak {
    val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
    check(data.size >= 18 && b.int == 5) { "Unsupported GRIT DataPack" }
    val encoding = b.get().toInt() and 255
    b.position(8)
    val count = b.short.toInt() and 65535
    val aliases = b.short.toInt() and 65535
    val header = 12 + (count + 1) * 6 + aliases * 4
    check(header <= data.size)
    val ids = IntArray(count + 1)
    val offsets = IntArray(count + 1)
    for (i in 0..count) {
        ids[i] = b.short.toInt() and 65535
        offsets[i] = b.int
    }
    check(offsets.first() >= header && offsets.last() == data.size)
    val entries = sortedMapOf<Int, ByteArray>()
    for (i in 0 until count) {
        check(offsets[i] <= offsets[i + 1] && offsets[i + 1] <= data.size)
        check(entries.put(ids[i], data.copyOfRange(offsets[i], offsets[i + 1])) == null)
    }
    repeat(aliases) {
        val id = b.short.toInt() and 65535
        val index = b.short.toInt() and 65535
        check(index in 0 until count)
        check(entries.put(id, entries.getValue(ids[index])) == null)
    }
    return Pak(encoding, entries)
}

private fun writePak(pak: Pak): ByteArray {
    val entries = pak.entries.toSortedMap()
    check(entries.size <= 65535)
    val headerSize = 12 + (entries.size + 1) * 6
    val size = Math.addExact(headerSize, entries.values.fold(0) { total, bytes -> Math.addExact(total, bytes.size) })
    val output = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
    output.putInt(5).put(pak.encoding.toByte()).put(byteArrayOf(0, 0, 0))
    output.putShort(entries.size.toShort()).putShort(0.toShort())
    var offset = headerSize
    for ((id, bytes) in entries) {
        check(id in 1..65535)
        output.putShort(id.toShort()).putInt(offset)
        offset += bytes.size
    }
    output.putShort(0.toShort()).putInt(offset)
    check(output.position() == headerSize && offset == size)
    entries.values.forEach { output.put(it) }
    return output.array()
}

private val androidRussian by lazy { mapOf(
    0x7f141004 to "Выберите, включать ли историю Titanium для персонализации сервисов Google",
    0x7f141022 to "Ярлыки открываются в Titanium",
    0x7f141039 to "Быстрый поиск Titanium",
    0x7f141054 to "Titanium будет запрашивать мобильную версию сайта на узком экране",
    0x7f141079 to "Чтобы видеть вкладки Titanium на всех устройствах, войдите в аккаунт на каждом из них",
    0x7f141112 to "Titanium может проверять пароли при их сохранении",
    0x7f141120 to "%1\$s • Titanium отозвал разрешения, так как вы давно не посещали сайт",
    0x7f141121 to "%1\$s, %2\$s, %3\$s • Titanium отозвал разрешения, так как вы давно не посещали сайт",
    0x7f141122 to "%1\$s, %2\$s • Titanium отозвал разрешения, так как вы давно не посещали сайт",
    0x7f141128 to "У вас включена максимальная защита Titanium",
    0x7f141132 to "Titanium — инкогнито",
    0x7f141133 to "Titanium предупреждает о небезопасных сайтах и загрузках",
    0x7f141135 to "С инструментами Titanium вы можете безопасно просматривать сайты и контролировать свои данные",
    0x7f141136 to "Инструменты безопасности Titanium",
    0x7f141137 to "Как Titanium обеспечивает вашу безопасность",
    0x7f141139 to "Уведомления • Titanium отозвал разрешения из-за спама или обманного содержимого",
    0x7f141141 to "Не удалось проверить версию Titanium",
    0x7f141142 to "Доступна новая версия Titanium",
    0x7f141149 to "Здесь появятся сохранённые пароли.",
    0x7f141171 to "Не сохранялись",
    0x7f141188 to "Чтобы отправить вкладку на другое устройство, войдите в Titanium на этом устройстве",
    0x7f141201 to "Блокировать вкладки инкогнито при выходе из Titanium",
    0x7f141203 to "Блокировать окна инкогнито при выходе из Titanium",
    0x7f141204 to "При покупках в Titanium доступны электронные кошельки и Pix",
    0x7f141206 to "При покупках в Titanium доступны электронные кошельки",
    0x7f141210 to "Подготовка паролей…",
    0x7f141226 to "Теперь вы можете использовать все возможности Titanium на устройстве.",
    0x7f141258 to "Войти в Titanium",
    0x7f141261 to "Выйти из Titanium?",
    0x7f141262 to "Некоторые данные Titanium ещё не сохранены в аккаунте Google. Подождите несколько минут перед выходом. Если выйти сейчас, несохранённые данные будут удалены.",
    0x7f141273 to "Чтобы использовать это расширение, войдите в Titanium. Вы также сможете использовать и сохранять пароли и другие данные аккаунта Google.",
    0x7f141274 to "Чтобы отправить эту вкладку на другое устройство, войдите в Titanium на обоих устройствах",
    0x7f141275 to "Войдите на сайт и в Titanium, чтобы получить доступ к закладкам и другим данным на всех устройствах",
    0x7f141276 to "Войдите на сайт и в Titanium, чтобы получить закладки и другие данные из %1\$s",
    0x7f141277 to "Войдите на сайт и в Titanium, чтобы получить пароли и другие данные из %1\$s",
    0x7f141278 to "Войдите на сайт и в Titanium, чтобы получить сохранённые сведения и другие данные из %1\$s",
    0x7f141279 to "Войдите на сайт и в Titanium, чтобы получить доступ к закладкам и другим данным на всех устройствах",
    0x7f141281 to "Расширение «%1\$s» запрашивает вход в Titanium",
    0x7f141282 to "Войти в Titanium",
    0x7f141321 to "Все данные приложения Titanium будут безвозвратно удалены, включая файлы, настройки, аккаунты и базы данных.",
    0x7f141326 to "Сохранённые данные, которые Titanium считает неважными (например, сайтов без сохранённых настроек или редко посещаемых сайтов)",
    0x7f141338 to "Ваши данные зашифрованы кодовой фразой. Введите её, чтобы использовать и сохранять данные Titanium в аккаунте Google.",
    0x7f141342 to "Использовать собственную кодовую фразу для шифрования всех данных Titanium в аккаунте Google",
    0x7f141425 to "Вы предоставили доступ к этой вкладке режиму ИИ",
    0x7f141460 to "Включить TTC?",
    0x7f141462 to "Подключение…",
    0x7f141463 to "Завершить сеанс TTC",
    0x7f141464 to "Произошла ошибка. Повторите попытку позже",
    0x7f141465 to "Прослушивание",
    0x7f141468 to "Вы можете удалить данные в настройках Titanium",
    0x7f141469 to "У %1\$s также есть данные в Titanium",
    0x7f141470 to "В Titanium отображаются состояние входа в %1\$s, история просмотра и данные сайтов",
    0x7f141490 to "Помогите улучшить функции и производительность Titanium",
    0x7f141493 to "Посещённые в Titanium сайты не будут отображаться. Все таймеры сайтов будут удалены.",
    0x7f141494 to "Удалить активность Titanium из цифрового благополучия?",
    0x7f141495 to "Удалить активность Titanium из цифрового благополучия",
    0x7f141516 to "По возможности применять тёмную тему сайтов, когда в Titanium включена тёмная тема",
    0x7f141528 to "Разрешить сторонние файлы cookie:",
    0x7f141540 to "Запретить сайтам использовать JIT-компиляцию: повысить безопасность за счёт снижения производительности, используя интерпретацию JavaScript вместо компиляции в машинный код.",
    0x7f141541 to "При включении Titanium работает быстрее, а функции JavaScript работают штатно. При отключении производительность снижается, но V8 становится устойчивее к атакам.",
    0x7f141544 to "V8 — движок JavaScript и WebAssembly в Titanium, повышающий производительность сайтов",
    0x7f141545 to "Ускорять сайты с помощью V8, немного снижая устойчивость Titanium к атакам",
    0x7f141598 to "Сайтам разрешено использовать JIT-компиляцию JavaScript",
    0x7f141599 to "Запретить сайтам использовать JIT-компиляцию JavaScript",
    0x7f140559 to "Заполнять сведения о покупках",
    0x7f14055a to "Включает сведения о заказах и доставке",
    0x7f14055b to "Покупки",
    0x7f14055d to "Использовать Менеджер паролей Google и автозаполнение Titanium для сохранения и заполнения паролей, платёжных данных и адресов",
    0x7f140560 to "Чтобы использовать другой сервис автозаполнения в Titanium, включите его в настройках Android и здесь",
    0x7f140561 to "Чтобы использовать другой сервис автозаполнения в Titanium, выберите его в настройках Android",
    0x7f140562 to "Чтобы использовать другой сервис автозаполнения в Titanium, включите его в настройках Android и здесь",
    0x7f14057c to "Настройки Google Кошелька применяются к сведениям, сохранённым из Titanium",
    0x7f1405b9 to "Titanium не удалось включить адаптер Bluetooth",
    0x7f1405e6 to "Закладки Titanium",
    0x7f1405f3 to "Оцените новый удобный интерфейс Titanium",
    0x7f140612 to "Динамическая загрузка кода через память ограничена",
    0x7f140655 to "Открывать веб-страницы в браузере Titanium вместо пользовательских вкладок",
    0x7f140656 to "Всегда открывать пользовательские вкладки в Titanium",
    0x7f140662 to "Предложение функции поиска Titanium закрыто",
    0x7f140664 to "Получайте уведомления, когда Titanium находит лучшие результаты поиска в ваше отсутствие",
    0x7f140665 to "Предложение функции поиска Titanium раскрыто полностью",
    0x7f140666 to "Предложение функции поиска Titanium раскрыто наполовину",
    0x7f140669 to "Продолжить поиск в Titanium?",
    0x7f14066b to "Уведомления о результатах поиска Titanium включены",
    0x7f14066c to "История Titanium",
    0x7f14066e to "Статьи по вашим интересам в Titanium",
    0x7f140670 to "Использовать упрощённый режим Titanium",
    0x7f140673 to "Google рекомендует Titanium",
    0x7f140674 to "Достигнут лимит закладок Titanium (%1\$s), поэтому некоторые закладки ещё не сохранены в аккаунте Google.\n\nНовые закладки нельзя сохранить в аккаунте, пока вы не удалите некоторые старые. Если выйти сейчас, несохранённые закладки будут удалены.",
    0x7f140676 to "Получать подсказки Titanium в других приложениях",
    0x7f140678 to "Помочь улучшить Titanium?",
    0x7f14067b to "Данные Titanium удалены",
    0x7f1406ad to "Не сохранять вкладки между сеансами работы браузера",
    0x7f1406ae to "Закрывать вкладки при выходе",
    0x7f1406b5 to "Обновите Titanium, чтобы продолжить пользоваться общими группами вкладок",
    0x7f1406b6 to "Версия Titanium устарела",
    0x7f1406b8 to "Обновить Titanium",
    0x7f1406ea to "Обновите Titanium, чтобы продолжить пользоваться общими группами вкладок",
    0x7f1406eb to "Чтобы делиться группами вкладок, присоединяться к ним и совместно работать, откройте настройки и разрешите вход в Titanium",
    0x7f1406ef to "Войти в Titanium",
    0x7f1406f0 to "Войдите в Titanium, чтобы делиться группами вкладок, присоединяться к ним и совместно работать",
    0x7f140758 to "Открыть в окне Titanium",
    0x7f14075c to "Открыть в новой вкладке Titanium",
    0x7f14079f to "Titanium завершил работу некорректно и может попытаться восстановить утраченные окна и вкладки. Некоторые окна после восстановления могут быть свёрнуты.",
    0x7f1407a6 to "По умолчанию",
    0x7f1407a7 to "Не передавать источник перехода между сайтами",
    0x7f1407a8 to "Ограничивать передачу источника перехода между сайтами",
    0x7f1407a9 to "Политика передачи источника перехода между сайтами",
    0x7f1407ab to "Экспортированный файл может быть доступен другим пользователям и приложениям. После экспорта пароли удаляются из Titanium.",
    0x7f1407b1 to "Здесь отображается история Titanium",
    0x7f1407d7 to "Используйте Titanium при открытии ссылок в сообщениях, документах и других приложениях",
    0x7f1407d8 to "Сделать Titanium браузером по умолчанию",
    0x7f1407db to "Использовать Titanium по умолчанию",
    0x7f1407f3 to "Обновления Titanium больше не поддерживаются в этой версии Android",
    0x7f14081a to "%1\$s отменил запрос сведений о личности.",
    0x7f140824 to "Копировать код",
    0x7f140825 to "Скидки",
    0x7f140826 to "Действует до %1\$s",
    0x7f140886 to "Подробнее о том, почему Titanium блокирует некоторые файлы",
    0x7f1408a9 to "Теперь вы можете пользоваться Titanium при просмотре сайтов и открытии ссылок в сообщениях, документах и других приложениях.",
    0x7f1408ad to "Нажмите «Браузер», затем Titanium",
    0x7f1408ae to "Нажмите «Браузер», затем Titanium",
    0x7f1408af to "Используйте Titanium при открытии ссылок в сообщениях, документах и других приложениях",
    0x7f1408b0 to "Максимальная защита Titanium от интернет-угроз",
    0x7f1408ba to "Скрыть карточку советов Titanium",
    0x7f1408bb to "Советы Titanium",
    0x7f1408bc to "Настройте Titanium под себя, выбрав цвета и изображения главной страницы",
    0x7f1408c5 to "Выполните предложенные действия, чтобы использовать все возможности Titanium",
    0x7f1408c7 to "Настройте Titanium под себя",
    0x7f1408f9 to "Экспортировать закладки",
    0x7f1408fd to "Управляйте расширениями в главном меню Titanium",
    0x7f14090b to "Расширения позволяют настроить Titanium под себя: от организации работы до упрощения повседневных задач.",
    0x7f140919 to "У Titanium нет доступа к запрошенному ресурсу.",
    0x7f14096c to "Первый запуск Titanium",
    0x7f140970 to "Добро пожаловать в Titanium",
    0x7f14097f to "Используйте все возможности Titanium",
    0x7f1409ac to "Gemini в Titanium",
    0x7f1409ad to "Открыть Gemini в Titanium",
    0x7f1409ae to "Закрыть Gemini в Titanium",
    0x7f1409f5 to "Здесь появятся страницы, которые вы открывали в Titanium при использовании %1\$s.",
    0x7f1409fa to "Попробуйте другой запрос или откройте полную историю Titanium, чтобы увидеть больше результатов.",
    0x7f1409ff to "Открыть в новой вкладке Titanium",
    0x7f140a00 to "Открыть во вкладке инкогнито Titanium",
    0x7f140a19 to "Подтвердите личность, чтобы использовать и сохранять данные Titanium в аккаунте Google",
    0x7f140a1e to "Обновите Titanium, чтобы использовать и сохранять его данные в аккаунте Google",
    0x7f140a1f to "Введите кодовую фразу, чтобы использовать и сохранять данные Titanium в аккаунте Google",
    0x7f140a20 to "Подтвердите личность, чтобы использовать и сохранять данные Titanium в аккаунте Google",
    0x7f140a22 to "Подтвердите личность, чтобы использовать и сохранять данные Titanium в аккаунте Google",
    0x7f140a24 to "Продолжайте пользоваться данными Titanium в аккаунте Google",
    0x7f140a25 to "Убедитесь, что данные Titanium в аккаунте Google всегда доступны",
    0x7f140a2a to "Обновить Titanium",
    0x7f140a4d to "Импортировать закладки",
    0x7f140a4e to "Импорт или экспорт закладок",
    0x7f140a51 to "При вводе текста в адресной или поисковой строке Titanium отправляет его поисковой системе по умолчанию для улучшения подсказок. В режиме инкогнито функция отключена.",
    0x7f140a54 to "Доступна новая версия Titanium",
    0x7f140a66 to "Вкладки инкогнито будут блокироваться при выходе из Titanium",
    0x7f140a69 to "Блокировать окна инкогнито при выходе из Titanium",
    0x7f140a85 to "Знакомьтесь: Gemini в Titanium",
    0x7f140a98 to "Подсказки по жестовой навигации",
    0x7f140aa2 to "Управляйте окнами в диспетчере окон Titanium",
    0x7f140ab5 to "Попробуйте Gemini в Titanium, чтобы получать ответы, краткие выводы и многое другое",
    0x7f140ad8 to "Быстрые действия Titanium",
    0x7f140ae9 to "Открыть меню Titanium",
    0x7f140aee to "Выйти из Titanium",
    0x7f140b20 to "Перезапустить Titanium",
    0x7f140b26 to "Выберите язык Titanium",
    0x7f140b42 to "Разблокируйте устройство, чтобы скопировать пароль",
    0x7f140b43 to "Разблокируйте устройство, чтобы изменить пароль",
    0x7f140b44 to "Разблокируйте устройство, чтобы экспортировать пароли",
    0x7f140b45 to "Разблокируйте устройство, чтобы просмотреть пароль",
    0x7f140ba8 to "Сделать Titanium браузером по умолчанию",
    0x7f140bb2 to "Выйти из Titanium",
    0x7f140c0d to "Настроить Titanium",
    0x7f140c39 to "Открыть в браузере Titanium",
    0x7f140c3a to "Открыть в режиме инкогнито Titanium",
    0x7f140c41 to "Показать предварительный просмотр отрисовки",
    0x7f140c63 to "Обновить Titanium",
    0x7f140c65 to "Не удалось обновить Titanium",
    0x7f140c87 to "Для загрузки файлов Titanium требуется доступ к хранилищу.",
    0x7f140d34 to "Gemini в Titanium",
    0x7f140d3c to "Результаты поиска Titanium",
    0x7f140d49 to "Советы Titanium",
    0x7f140d56 to "Уведомления Titanium упрощают работу",
    0x7f140d63 to "Titanium обнаружил возможный спам от %1\$s.",
    0x7f140d76 to "Панель цветов Titanium раскрыта полностью",
    0x7f140d77 to "Панель цветов Titanium раскрыта наполовину",
    0x7f140d8e to "Цвета Titanium",
    0x7f140d8f to "Стандартная тема Titanium",
    0x7f140d9d to "Настройте Titanium под себя, выбрав собственную тему",
    0x7f140dd6 to "Открыть полную историю Titanium",
    0x7f140dda to "Открывать ссылки из других приложений во вкладках инкогнито",
    0x7f140ddb to "Открывать внешние ссылки в режиме инкогнито",
    0x7f140de5 to "Главная страница Titanium",
    0x7f140e01 to "Titanium снова заблокирует файлы cookie сегодня",
    0x7f140e3b to "Если функция включена, Titanium изменяет размер веб-контента в соответствии с настройками Android",
    0x7f140e3c to "Использовать размер шрифта Android",
    0x7f140e4a to "Не удалось сохранить предварительный просмотр отрисовки.",
    0x7f140e4b to "Предварительный просмотр отрисовки сохранён.",
    0x7f140e4c to "Предварительный просмотр отрисовки не поддерживает специальные возможности.",
    0x7f140e4d to "Не удалось воспроизвести предварительный просмотр отрисовки.",
    0x7f140e4e to "Показ предварительного просмотра отрисовки.",
    0x7f140e5d to "Удаление этого пароля не приведёт к удалению аккаунта на сайте %1\$s. Чтобы защитить аккаунт, измените пароль или удалите аккаунт на сайте %1\$s.",
    0x7f140e61 to "Убедитесь, что сохраняемый пароль совпадает с паролем для %1\$s",
    0x7f140e62 to "Чтобы копировать пароли, сначала настройте блокировку экрана",
    0x7f140e63 to "Удалить пароль",
    0x7f140e64 to "Удалить пароль?",
    0x7f140e65 to "Удаление пароля не приведёт к удалению аккаунта на сайте %1\$s",
    0x7f140e66 to "Вы уже сохранили это имя пользователя для данного сайта",
    0x7f140e68 to "Чтобы просматривать пароли, сначала настройте блокировку экрана",
    0x7f140e69 to "Копировать пароль",
    0x7f140e6a to "Копировать имя пользователя",
    0x7f140e6b to "Удалить сохранённый пароль",
    0x7f140e6c to "Удалить пароль",
    0x7f140e6d to "Изменить пароль",
    0x7f140e6e to "Скрыть пароль",
    0x7f140e6f to "Пароль",
    0x7f140e70 to "Пароль скопирован",
    0x7f140e71 to "Показать пароль",
    0x7f140e72 to "Сайт",
    0x7f140e73 to "Сохранённый пароль",
    0x7f140e74 to "Имя пользователя скопировано",
    0x7f140e75 to "Имя пользователя",
    0x7f140e84 to "Пароли Titanium",
    0x7f140e8b to "Менеджер паролей",
    0x7f140e8e to "Не удалось найти пароль. Проверьте написание и повторите попытку.",
    0x7f140e92 to "Экспортировать пароли, сохранённые в Chrome",
    0x7f140e93 to "Экспортировать пароли…",
    0x7f140e94 to "Подробности: %1\$s",
    0x7f140e96 to "Как пользоваться Google Диском",
    0x7f140e97 to "На устройстве нет приложения для сохранения файла с паролями.",
    0x7f140e99 to "Сохранять пароли",
    0x7f140e9e to "с %1\$s",
    0x7f140e9f to "Автоматически входить на сайты с помощью сохранённых учётных данных. Если функция отключена, каждый вход потребует подтверждения.",
    0x7f140ea0 to "Автоматический вход",
    0x7f140ea4 to "При использовании пароля Titanium предупреждает, если он опубликован в интернете. При проверке пароли и имена пользователей шифруются, поэтому их не может прочитать никто, включая Google.",
    0x7f140ea7 to "Для защиты конфиденциальности Titanium не заполнит пароль в этом поле.",
    0x7f140f65 to "Связать Titanium и другие сервисы Google для персонализации и других целей",
    0x7f140f67 to "Для персонализации включите Titanium в историю приложений и веб-поиска и связанные сервисы Google",
    0x7f140f7b to "В следующий раз платите через Pix прямо в Titanium",
    0x7f140f7d to "Платите в Titanium без приложения банка",
    0x7f140f81 to "Платите через Pix без переключения приложений в Titanium",
    0x7f140f92 to "О Titanium",
    0x7f140fa3 to "Чаще предварительно загружает страницы, которые вы, вероятно, посетите. Может увеличить расход трафика.",
    0x7f140fa4 to "Когда сайт или приложение запрашивает конфиденциальную предварительную загрузку ссылок, Titanium шифрует и загружает страницы через серверы Google без файлов cookie. Это скрывает вашу личность от загружаемого сайта.",
    0x7f140fa5 to "Если вы разрешите файлы cookie, Titanium может использовать их при предварительной загрузке.",
    0x7f140fac to "Предварительно загружает страницы, которые вы, вероятно, посетите.",
    0x7f140fad to "Когда сайт или приложение Google запрашивает конфиденциальную предварительную загрузку ссылок, Titanium шифрует и загружает страницы через серверы Google без файлов cookie. Это скрывает вашу личность от загружаемого сайта.",
    0x7f140fae to "Если вы разрешите файлы cookie, Titanium может использовать их при предварительной загрузке.",
    0x7f140fb2 to "Просматривайте сайты и ищите быстрее, если Titanium предварительно загружает страницы, которые вы можете посетить",
    0x7f140fc4 to "График цен для %s. Проведите двумя пальцами влево или вправо, чтобы просмотреть изменение цен.",
    0x7f140ff9 to "Если вы также отправляете отчёты об использовании Titanium, они включают адреса посещённых сайтов",
    0x7f14100c to "Логотип Titanium Enterprise",
    0x7f14100d to "Ваш аккаунт в Titanium",
    0x7f1410b2 to "Перезапустить Titanium",
    0x7f1410bc to "Предупреждает об опасных сайтах, в том числе ранее неизвестных Google, анализируя больше данных, чем стандартная защита. Предупреждения Titanium можно пропустить.",
    0x7f1410ce to "Защищает от известных опасных сайтов, загрузок и расширений. При посещении сайта Titanium отправляет часть URL в скрытом виде на сервер Google через сервер конфиденциальности, скрывающий ваш IP-адрес. При подозрительной активности также отправляются полные URL и фрагменты содержимого страницы.",
    0x7f1410d1 to "Titanium помогает защититься от утечек данных, небезопасных сайтов и других угроз",
    0x7f1410d4 to "Titanium не может проверить ваши пароли",
    0x7f1410e1 to "Titanium не может проверить наличие обновлений",
    0x7f1410e2 to "Нет сети. Titanium не может проверить наличие обновлений.",
    0x7f1410e3 to "Версия Titanium устарела",
    0x7f1410e5 to "Установлена актуальная версия Titanium",
    0x7f1410e6 to "Защита Titanium на основе ИИ помогает защититься от интернет-угроз",
    0x7f1410fa to "Уведомления • Titanium отозвал эти разрешения, так как сайт опасен",
    0x7f1410fc to "Для защиты данных разрешите Titanium отзывать разрешения у недавно не посещавшихся сайтов",
    0x7f1410ff to "Titanium регулярно проверяет безопасность настроек браузера и сообщает, если требуется ваше внимание.",
    0x7f14111b to "Titanium автоматически отзывает разрешения у сайтов, злоупотребляющих уведомлениями или давно не посещавшихся",
    0x7f14111f to "%1\$s, %2\$s и другие • Titanium отозвал разрешения, так как вы давно не посещали сайт",
    0x7f14113d to "Titanium запретил отправку уведомлений недобросовестным и неиспользуемым сайтам",
    0x7f14116a to "Быстрый поиск в Titanium",
    0x7f14116b to "Поиск Titanium",
    0x7f1411a7 to "Сделать Titanium браузером по умолчанию",
    0x7f1411ac to "Новые возможности Titanium с искусственным интеллектом",
    0x7f1411b5 to "Titanium лучше распознаёт формы и быстрее заполняет их",
    0x7f1411b6 to "Помогите Titanium лучше распознавать и заполнять сложные формы благодаря безопасной обработке данных на серверах Google. Ваши сведения остаются конфиденциальными и не просматриваются людьми.",
    0x7f1411b8 to "Titanium может заполнить сложные поля, которые пропускает обычное автозаполнение",
    0x7f1411bf to "В режиме инкогнито Titanium блокирует сторонние файлы cookie",
    0x7f1411ca to "Быстро открывайте Gemini в Titanium в любой момент",
    0x7f1411cc to "Любой, у кого есть доступ к вашим приложениям Gemini, может управлять браузером Titanium.",
    0x7f1411d0 to "Gemini может автоматически работать в браузере на этом устройстве только при активном устройстве и запущенном Titanium.",
    0x7f1411d5 to "Открывайте Gemini в Titanium сочетанием клавиш.",
    0x7f1411dc to "Переключайтесь между Gemini в Titanium и открытой вкладкой с клавиатуры.",
    0x7f1411dd to "Используйте Gemini в Titanium даже при свёрнутом браузере.",
    0x7f1411e0 to "Разрешить Titanium просматривать сайты за вас",
    0x7f14120a to "При покупках в Titanium доступны способы оплаты без банковской карты",
    0x7f14120c to "Электронный кошелёк",
    0x7f14120e to "При покупках в Titanium доступен Pix",
    0x7f14125c to "Пароли и другие данные Titanium, сохранённые в аккаунте Google, будут удалены с этого устройства. Чтобы снова использовать их в Titanium, войдите в аккаунт.",
    0x7f14127a to "Войдите на сайт и в Titanium, чтобы получить доступ к паролям и другим данным на всех устройствах",
    0x7f14127b to "Войдите на сайт и в Titanium, чтобы получить доступ к сохранённым сведениям и другим данным на всех устройствах",
    0x7f14127f to "Войти в Titanium",
    0x7f14128f to "Вы отсканировали QR-код для входа в Titanium. Вам будут доступны пароли, закладки и другие данные этого аккаунта.",
    0x7f1412a5 to "Ваша организация требует входа в аккаунт для использования Titanium",
    0x7f1412a6 to "Войдите, чтобы использовать все возможности Titanium",
    0x7f1412a7 to "Настройте Titanium под себя",
    0x7f1412a8 to "Войти в Titanium",
    0x7f1412a9 to "Помогите улучшить Titanium для пользователей с похожими сценариями использования",
    0x7f1412ab to "В Google отправляются сведения об использовании Titanium, не связанные с вашей личностью.\n\nПри сбое Titanium отчёт может содержать некоторые личные сведения.\n\nЕсли история синхронизируется с аккаунтом Google, статистика также может включать адреса посещённых сайтов.",
    0x7f1412ad to "Помогите улучшить Titanium",
    0x7f1412da to "Некоторые расширения могут добавлять поисковые системы в Titanium.",
    0x7f1412e2 to "Вкладка",
    0x7f1412ea to "Чтобы искать на определённом сайте или в разделе Titanium, введите его сокращение в адресной строке, а затем используйте выбранное сочетание клавиш.",
    0x7f14131a to "Хранилище %1\$s",
    0x7f14131b to "Общий объём данных Titanium, включая аккаунты, закладки и сохранённые настройки",
    0x7f14131d to "Будут удалены файлы cookie, кеш и другие данные сайтов, которые Titanium считает неважными.",
    0x7f1413c4 to "Настроить контраст между крупным и мелким текстом",
    0x7f1413c5 to "Контраст размеров текста",
    0x7f1413d7 to "Включите уведомления с полезными советами по использованию Titanium",
    0x7f1413dc to "Используйте все возможности Titanium",
    0x7f1413e8 to "Вы можете повторно открывать недавно закрытые вкладки на любом устройстве с Titanium",
    0x7f1413e9 to "Откройте меню Titanium > Настройки",
    0x7f1413ec to "Откройте меню Titanium > Настройки",
    0x7f1413ef to "Откройте меню Titanium",
    0x7f1413f0 to "Открыть меню Titanium",
    0x7f1413ff to "Titanium предложит сохранить пароль",
    0x7f14140f to "Включите максимальную защиту Titanium",
    0x7f14143d to "Условия использования Titanium изменятся 31 марта",
    0x7f14144f to "%1\$s (не защищено)",
    0x7f14145f to "Разрешить",
    0x7f14146b to "Нажмите, чтобы удалить данные о работе браузера Titanium",
    0x7f14146e to "Работает в Titanium",
    0x7f14148a to "Неподдерживаемое количество экземпляров Titanium.",
    0x7f14148c to "Не удалось открыть Titanium на устройстве. Для устранения ошибки скачайте последнее обновление Titanium из магазина приложений.",
    0x7f1414a0 to "Использовать Titanium по умолчанию",
    0x7f1414d2 to "По умолчанию",
    0x7f1414d3 to "Общедоступные и частные интерфейсы по умолчанию",
    0x7f1414d4 to "Только общедоступный интерфейс по умолчанию",
    0x7f1414d5 to "Отключить UDP в обход прокси",
    0x7f1414d6 to "Политика обработки IP-адресов WebRTC",
    0x7f1414e8 to "Разрешить JIT-компиляцию для выбранного сайта.",
    0x7f1414e9 to "Запретить JIT-компиляцию для выбранного сайта.",
    0x7f1414ec to "Разрешить датчики движения для выбранного сайта.",
    0x7f1414ed to "Запретить датчики движения для выбранного сайта.",
    0x7f14153f to "Разрешить сайтам использовать JIT-компиляцию: повысить производительность за счёт снижения безопасности при компиляции JavaScript в машинный код.",
    0x7f14159a to "Ускорять сайты с помощью V8, немного снижая устойчивость Titanium к атакам",
    0x7f14159b to "Не ускорять сайты с помощью V8, немного повышая устойчивость Titanium к атакам",
    0x7f1415d6 to "Ускорять сайты с помощью V8, немного снижая устойчивость Titanium к атакам",
    0x7f141213 to "Управление в <link_android_advanced_protection>настройках Android</link_android_advanced_protection>\n\nРасширенная защита управляет следующими настройками Titanium:",
    0x7f141335 to "Способы оплаты и адреса не будут зашифрованы. История просмотра Titanium не будет синхронизироваться.\nПрочитать зашифрованные данные может только тот, кто знает вашу кодовую фразу. Google не получает и не хранит её. Если вы забудете фразу или захотите изменить настройку, BEGIN_LINKудалите данные Titanium из аккаунтаEND_LINK.",
    0x7f141341 to "Если вы забыли кодовую фразу или хотите изменить настройку, BEGIN_LINKудалите данные Titanium из аккаунтаEND_LINK.",
    0x7f140587 to "Теперь Titanium передаёт недавние вкладки на устройство. Они отображаются в списке приложений устройства и результатах поиска.",
    0x7f140588 to "Разрешите Titanium передавать недавние вкладки на устройство, чтобы видеть их в списке приложений и результатах поиска.",
    0x7f1405ec to "В Titanium появилась новая удобная панель инструментов. Вернуться к прежней можно в разделе <link>настроек</link>.",
    0x7f1408b3 to "Используйте возможности ИИ Google. Закрепите Gemini на панели инструментов для быстрого доступа или открывайте его в любое время из меню Titanium.",
    0x7f1408b5 to "Знакомьтесь: Gemini в Titanium",
    0x7f140a9d to "Используйте возможности Gemini на панели инструментов Titanium. Нажмите и удерживайте для настройки.",
    0x7f140c84 to "Если открыть Titanium без блокировки профиля, сохранённые пароли и способы оплаты будут удалены из автомобиля. Блокировка профиля защищает эти данные.",
    0x7f140d17 to "Titanium <em>не сохраняет</em>:\n          <ul>\n            <li>Историю просмотра\n            <li>Файлы cookie и данные сайтов\n            <li>Сведения, введённые в формы\n          </ul>",
    0x7f140eac to "Чтобы отключить платёжное приложение в Titanium, откройте <link1>настройки оплаты</link1>",
    0x7f140ec2 to "Карты и адреса получены из Titanium и аккаунта Google (%1\$s). Управлять ими можно в разделе BEGIN_LINKнастроекEND_LINK.",
    0x7f140ec3 to "Карты и адреса получены из Titanium. Управлять ими можно в разделе BEGIN_LINKнастроекEND_LINK.",
    0x7f140f79 to "Аккаунт Pix будет привязан к %1\$s. Чтобы отключить распознавание кодов Pix, откройте <link1>настройки Titanium</link1>.",
    0x7f140f85 to "Чтобы отключить Pix в Titanium, откройте <link1>настройки оплаты</link1>",
    0x7f140fda to "Уведомления Titanium должны быть включены. Включить их можно в разделе <link>%1\$s</link>.",
    0x7f140fe6 to "Вы можете <link1>управлять данными Titanium, сохраняемыми</link1> в аккаунте Google.\n\nДополнительные настройки использования данных для улучшения работы Titanium доступны в разделе <link2>Сервисы Google</link2>.",
    0x7f140fe7 to "Дополнительные настройки использования данных для улучшения работы Titanium доступны в разделе <link>Сервисы Google</link>.",
    0x7f1410c1 to "Подробнее о том, <link>как Titanium защищает конфиденциальность данных</link>",
    0x7f1411ce to "Когда вы запускаете задачу из других приложений Gemini, включая gemini.google.com и мобильные приложения Gemini, Gemini может использовать автоматический просмотр Titanium на этом устройстве, чтобы взаимодействовать с сайтами и выполнять задачи от вашего имени. <a href=\"#\">Подробнее</a>",
    0x7f1411e1 to "Gemini в Titanium использует автоматический просмотр, чтобы работать с вкладками и выполнять ваши задачи. <a href=\"#\">Подробнее</a>",
    0x7f14125d to "Удаление данных о работе браузера не приводит к выходу из аккаунта Google. Для этого <link1>выйдите из Titanium</link1>.",
    0x7f1412a0 to "Для улучшения приложения Titanium отправляет в Google данные об использовании и сбоях. <UMA_LINK>Управление</UMA_LINK>",
    0x7f14133f to "Шифрование кодовой фразой не распространяется на способы оплаты и адреса Google Pay.\n\nЧтобы изменить эту настройку, BEGIN_LINKудалите данные Titanium из аккаунтаEND_LINK.",
    0x7f140309 to "Настройка и управление Titanium",
    0x7f14030a to "Не удалось обновить Titanium. Дополнительные параметры",
    0x7f140324 to "Данные Titanium в вашем аккаунте",
    0x7f140328 to "Выйти из Titanium",
    0x7f14032a to "Titanium управляется организацией",
    0x7f14032c to "Вход в Titanium, окно закрыто.",
    0x7f14032d to "Вход в Titanium, окно открыто.",
    0x7f1403b5 to "Ярлык адресной строки",
    0x7f1403b6 to "Реклама",
    0x7f1403b7 to "Некоторые настройки Titanium изменились",
    0x7f1403c3 to "Показывать предложения войти в Titanium",
    0x7f1403c4 to "Разрешить вход в Titanium",
    0x7f1403c7 to "Некоторые записи истории могут здесь не отображаться. Чтобы увидеть всю историю Titanium, откройте полную историю.",
    0x7f1403c8 to "Некоторые записи истории могут здесь не отображаться. Чтобы увидеть всю историю Titanium, откройте полную историю. В аккаунте Google также могут храниться другие данные об истории просмотра на странице <link>myactivity.google.com</link>.",
    0x7f1403cd to "Здесь может отображаться история других приложений, открывающих ссылки в Titanium.",
    0x7f1403ce to "Здесь может отображаться история других приложений, открывающих ссылки в Titanium. В аккаунте Google также могут храниться другие данные об истории просмотра на странице <link>myactivity.google.com</link>.",
    0x7f1403ed to "Посещаемый сайт может сохранить небольшое количество сведений в Titanium, главным образом чтобы подтвердить, что вы не робот",
    0x7f1403ef to "При дальнейшем просмотре сайты могут проверять с помощью Titanium и ранее посещённого сайта, что вы, скорее всего, реальный человек",
    0x7f140415 to "Gemini использует ИИ и может ошибаться. <link>Подробнее о передаваемых в Google данных</link>",
    0x7f140416 to "Использовать расширенное автозаполнение",
    0x7f140418 to "ОК, закрыть уведомление",
    0x7f14041c to "Показать больше для %1\$s %2\$s",
    0x7f14041d to "Найти и заполнить",
    0x7f14042b to "В Titanium включена тёмная тема сайтов",
    0x7f140437 to "Сведения из аккаунта Google \$1 могут ускорить заполнение форм в Titanium",
    0x7f14044a to "Titanium теперь может распознавать и заполнять больше форм благодаря улучшенному анализу. Для этого содержимое страниц и URL могут обрабатываться в защищённом пространстве в облаке. Управлять функцией можно в настройках.",
    0x7f14044f to "При следующем использовании Titanium предложит сохранить это в \$1",
    0x7f140459 to "Из Gemini и подключённых приложений. Управлять расширенным автозаполнением можно в настройках.",
    0x7f140462 to "Заказы · Отправления",
    0x7f140464 to "Из Gemini и подключённых приложений",
    0x7f140465 to "Введите, что нужно найти и заполнить из подключённых приложений",
    0x7f140466 to "Например: «код подтверждения рейса в Лос-Анджелес»",
    0x7f140467 to "Например: «адрес моего отеля в Токио»",
    0x7f140468 to "Например: «номер заказа кроссовок»",
    0x7f140469 to "Например: «номер отслеживания кроссовок»",
    0x7f14046a to "Здесь появятся подсказки автозаполнения",
    0x7f1404b3 to "Сохраните способ оплаты в аккаунте Google для автозаполнения при покупках в Titanium",
    0x7f140509 to "Перезапустить Titanium",
    0x7f14050d to "После перезапуска Titanium сохранённые новым поставщиком сведения будут использоваться для автозаполнения паролей, ключей доступа, адресов, способов оплаты и других данных.",
    0x7f14050e to "Перезапустите Titanium, чтобы завершить изменение. При перезапуске вкладки автоматически откроются снова.",
    0x7f14050f to "Чтобы завершить настройку автозаполнения, перезапустите Titanium. Вкладки автоматически откроются снова.",
    0x7f140510 to "Перезапустить Titanium?",
    0x7f140526 to "На основе Gemini с персональным интеллектом. Управлять выбранными параметрами можно в настройках.",
    0x7f140531 to "Удалить эти сведения из автозаполнения Titanium?",
    0x7f140533 to "Удалить домашний адрес из автозаполнения Titanium?",
    0x7f140536 to "Удалить рабочий адрес из автозаполнения Titanium?",
    0x7f1405aa to "Для поиска устройств Titanium необходим доступ к местоположению. <permission_link>Обновить разрешения</permission_link>",
    0x7f1405ab to "Для поиска устройств Titanium необходим доступ к местоположению. <permission_link>Обновить разрешения</permission_link>. Доступ к местоположению также <services_link>отключён на этом устройстве</services_link>.",
    0x7f1405ad to "Для поиска устройств Titanium необходим доступ к местоположению. Доступ к местоположению <services_link>отключён на этом устройстве</services_link>.",
    0x7f1405ae to "Titanium требуется разрешение для поиска устройств поблизости. <permission_link>Обновить разрешения</permission_link>.",
    0x7f140609 to "Описание, отображаемое в Compose View",
    0x7f14060a to "Привет со страницы Bricks на Java",
    0x7f14060b to "2. Раздел вариантов Compose (ComposeView)",
    0x7f14060c to "1. Раздел нативных Java View (MaterialSwitch)",
    0x7f14060d to "Недоступно, выключено",
    0x7f14060e to "Недоступно, включено",
    0x7f14060f to "Доступно, выключено",
    0x7f140610 to "Доступно, включено",
    0x7f140611 to "Описание, отображаемое в нативной разметке Java View",
    0x7f140613 to "Динамическая загрузка кода через память для %1\$s сейчас ограничена. Разрешить её можно в <link>настройках Android</link>.",
    0x7f14067a to "Выбранные данные удалены из Titanium и с синхронизированных устройств.\n\nВ аккаунте Google могут оставаться другие сведения об истории просмотра, например поисковые запросы и действия в других сервисах Google, на странице <link>myactivity.google.com</link>.",
    0x7f14081c to "Динозаврик Titanium",
    0x7f1408d7 to "Для защиты вашей работы в Titanium организация сможет просматривать или управлять некоторыми сведениями, когда вы вошли в Titanium. <LINK>Подробнее</LINK>",
    0x7f1408dc to "Для защиты вашей работы в Titanium организация сможет просматривать или управлять некоторыми сведениями, когда вы вошли в Titanium",
    0x7f1408e3 to "Ваша работа в Titanium защищена",
    0x7f1408f4 to "Для этого платежа может использоваться сохранённый способ автоматической оплаты. Чтобы отключить электронные кошельки или платёжное приложение в Titanium, откройте <link1>настройки оплаты</link1>",
    0x7f1408f6 to "Для этого платежа может использоваться сохранённый способ автоматической оплаты. Чтобы отключить электронные кошельки в Titanium, откройте <link1>настройки оплаты</link1>",
    0x7f140b33 to "%1\$s откроется в Titanium. Продолжая, вы принимаете <LINK1>Условия использования Google</LINK1> и <LINK2>Дополнительные условия использования Titanium и ChromeOS</LINK2>.",
    0x7f140b34 to "%1\$s откроется в Titanium. Продолжая, вы принимаете <LINK1>Условия использования Google</LINK1> и <LINK2>Дополнительные условия использования Titanium и ChromeOS</LINK2>. Также действует <LINK3>Политика конфиденциальности</LINK3>.",
    0x7f140bb9 to "Ваша организация, %1\$s, управляет аккаунтом, в который вы входите, и правилами использования Titanium. Администратор может настроить или ограничить некоторые функции.",
    0x7f140bbb to "Администратор может удалённо изменять профиль и браузер, анализировать сведения о браузере с помощью отчётов и выполнять другие необходимые задачи. Активность на устройстве также может управляться вне Titanium.",
    0x7f140bc1 to "Когда Titanium обнаруживает события безопасности, сведения о них передаются администратору. Это может включать URL и заголовки посещённых страниц, URL страниц, с которых вы копировали данные, имена файлов или метаданные, IP-адреса, сбои браузера или вкладок, а также имя пользователя для входа в веб-приложения, на устройство и в Titanium.",
    0x7f140bc2 to "Ваше имя пользователя на устройстве и в Titanium",
    0x7f1411c7 to "Электронный кошелёк  •  %1\$s"
) }

private val chromiumRussian by lazy { mapOf(
    989 to "Titanium не может читать данные из своего каталога данных или записывать их в него:\n\n\$1",
    991 to "Ваш профиль создан в более новой версии Titanium.\n\nНекоторые функции могут быть недоступны. Укажите другой каталог профиля или используйте более новую версию Titanium.",
    993 to "Файл настроек повреждён или недействителен.\n\nTitanium не может восстановить настройки.",
    1066 to "Файл \$1 может быть опасен, поэтому Titanium заблокировал его.",
    1067 to "Этот файл опасен, поэтому Titanium заблокировал его.",
    1068 to "Файл \$1 опасен, поэтому Titanium заблокировал его.",
    1083 to "\$1 добавлено в Titanium",
    1084 to "Для управления расширениями выберите «Расширения» в главном меню Titanium.",
    1088 to "Titanium рекомендует удалить это расширение. <a href=\"\$1\" aria-description=\"\$2\" target=\"_blank\">Подробнее о поддерживаемых расширениях</a>",
    1090 to "Удалить \$1 из Titanium",
    1093 to "Это расширение содержит вредоносный код и небезопасно. Удалите его из Titanium, чтобы оно больше не могло просматривать и изменять ваши данные на посещаемых сайтах, включая личные сведения.",
    1094 to "Это расширение нарушает правила Интернет-магазина Chrome и может быть небезопасным. Удалите его из Titanium, чтобы оно больше не могло просматривать и изменять ваши данные на посещаемых сайтах, включая личные сведения.",
    1095 to "Разработчик снял это расширение с публикации, и оно может быть небезопасным. Удалите его из Titanium, чтобы оно больше не могло просматривать и изменять ваши данные на посещаемых сайтах, включая личные сведения.",
    1096 to "Titanium рекомендует проверить это расширение",
    1097 to "Titanium не может проверить происхождение расширения, поэтому оно может быть небезопасным. Удалите его, чтобы оно больше не могло просматривать и изменять ваши данные на посещаемых сайтах, включая личные сведения.",
    1098 to "Включено • Titanium не может проверить происхождение расширения",
    1099 to "Выключено • Titanium не может проверить происхождение расширения",
    1100 to "Разработчик расширения не опубликовал сведения о конфиденциальности, включая сбор и использование данных. Titanium рекомендует удалить расширение.",
    1102 to "Разрешить расширению отображать запросы доступа на панели Titanium",
    1103 to "Внимание! Titanium не может запретить расширениям сохранять историю просмотра. Чтобы отключить расширение в режиме инкогнито, снимите этот флажок.",
    1106 to "Изменения вступят в силу после перезапуска Titanium.",
    1132 to "Ваша организация требует входа в Titanium",
    1140 to "Ваша организация управляет Titanium",
    1142 to "Titanium управляется несколькими организациями",
    1143 to "Чтобы продолжить, войдите в Titanium как \$1. Это обеспечит применение политик вашей организации.",
    1152 to "Восстановить настройки Titanium по умолчанию",
    1256 to " Также управляет страницей, открываемой при запуске Titanium. ",
    1257 to " Также управляет страницей при запуске Titanium и поиском из адресной строки. ",
    1260 to "Откройте для себя приложения, игры, расширения и темы для Titanium.",
    1288 to "Не удалось обновить Titanium",
    1289 to "Titanium не удалось обновить до последней версии, поэтому новые функции и исправления безопасности недоступны.",
    1312 to "Titanium требуется доступ к камере для создания трёхмерной карты окружающего пространства",
    1313 to "Titanium требуется доступ к камере для этого сайта",
    1314 to "Titanium требуется разрешение на отслеживание рук",
    1315 to "Titanium требуется доступ к микрофону для этого сайта",
    1316 to "Titanium требуется доступ к камере и микрофону для этого сайта",
    1317 to "Titanium требуется доступ к местоположению для этого сайта",
    1318 to "Titanium требуется доступ к локальной сети для поиска и использования ближайших устройств",
    1320 to "Titanium требуется разрешение на картографирование окружающего пространства и отслеживание рук",
    1484 to "Ваш родитель отключил разрешения для сайтов, приложений и расширений Titanium",
    1523 to "Включите максимальную защиту Titanium",
    1630 to "Чтобы использовать Gemini в Titanium, войдите в другой аккаунт Google",
    2097 to "В вашем аккаунте нет доступа к Gemini в Titanium",
    2166 to "Сначала включите автоматический просмотр Titanium на этом устройстве",
    2250 to "Gemini в Titanium недоступен",
    2251 to "Gemini в Titanium становится доступен в новых регионах, но пока работает не везде",
    9665 to "Файл \$1 может быть опасен. Введите пароль, чтобы Titanium проверил его, или скачайте файл напрямую.",
    10111 to "Файловые инструменты Titanium",
    10630 to "Titanium загружает флаги из файла командной строки. Это может повлиять на стабильность и безопасность.",
    10840 to "Восстановлена стандартная тема Titanium",
    11117 to "Нажмите Tab, чтобы принять предложение",
    11212 to "Не показывать календарь Outlook",
    11271 to "Установите Titanium на мобильное устройство",
    11272 to "Скачайте Titanium для iOS, чтобы получить доступ к вкладкам, закладкам и паролям на телефоне.",
    11908 to "Для экономии памяти Titanium удалил часть содержимого",
    11909 to "Также включить улучшенную безопасную навигацию для этого профиля Titanium?",
    12435 to "Отключено Titanium. Расширение может быть небезопасным.",
    13251 to "Вы предоставили доступ к этой вкладке режиму ИИ",
    13268 to "\$1 — вы предоставили доступ к этой вкладке режиму ИИ",
    13759 to "У вас включена максимальная защита Titanium от вредоносных сайтов",
    14041 to "Titanium перестанет помечать уведомления этого сайта как спам",
    14085 to "Настройте Titanium под себя",
    14092 to "Недавно закрытые вкладки можно снова открывать на любом устройстве с Titanium",
    1065 to "Добавление в Titanium…",
    1089 to "{NUM_EXTENSIONS, plural,\n            =1 {Titanium рекомендует удалить это расширение. <a href=\"\$1\" aria-description=\"\$2\" target=\"_blank\">Подробнее о поддерживаемых расширениях</a>}\n            other {Titanium рекомендует удалить эти расширения. <a href=\"\$1\" aria-description=\"\$2\" target=\"_blank\">Подробнее о поддерживаемых расширениях</a>}\n          }",
    1101 to "{NUM_EXTENSIONS, plural,\n     =1 {Titanium рекомендует удалить это расширение}\n     other {Titanium рекомендует удалить эти расширения}}",
    1104 to "Удалить из Titanium",
    1105 to "В Titanium",
    1141 to "Организация \$1 управляет Titanium",
    1150 to "Настроить Titanium",
    1151 to "Настройте Titanium под себя",
    1222 to "Ваш Titanium",
    1232 to "Приложения Titanium",
    1233 to "Приложения Titanium",
    1286 to "Переустановить Titanium",
    1323 to "Настроить Titanium",
    1324 to "История Titanium",
    7528 to "{NUM_SITES, plural,\n          =1 {Titanium отозвал разрешения у 1 сайта}\n          other {Titanium отозвал разрешения у сайтов: {NUM_SITES}}}",
    9224 to "Найти и заполнить",
    10833 to "Стандартная тема Titanium",
    10905 to "Светлая",
    10906 to "Тёмная",
    11118 to "Вкладка",
    11119 to "Глубокий поиск",
    11121 to "Холст",
    11148 to "Холст",
    11164 to "Здесь предлагаются способы персонализировать Titanium и сделать его удобнее для повседневных задач.\n        <br>\n        <br>\n        Управляйте настройками через меню карточки или откройте дополнительные параметры в разделе «Настроить Titanium».",
    11189 to "этот модуль",
    11191 to "Здесь предлагаются файлы, чтобы вы могли быстро вернуться к недавней работе в Google Диске.\n        <br>\n        <br>\n        Управляйте настройками через меню карточки или откройте дополнительные параметры в разделе «Настроить Titanium».",
    11195 to "Здесь предлагаются файлы, чтобы вы могли быстро вернуться к недавней работе в Microsoft SharePoint и OneDrive.\n        <br>\n        <br>\n        Управляйте настройками через меню карточки или откройте дополнительные параметры в разделе «Настроить Titanium».",
    11206 to "Здесь отображается календарь, чтобы вы могли быстро перейти к следующему событию Google Календаря.\n        <br>\n        <br>\n        Управляйте настройками через меню карточки или откройте дополнительные параметры в разделе «Настроить Titanium».",
    11214 to "Здесь отображается календарь, чтобы вы могли быстро перейти к следующему событию календаря Outlook.\n       <br>\n       <br>\n       Управляйте настройками через меню карточки или откройте дополнительные параметры в разделе «Настроить Titanium».",
    11235 to "Здесь отображаются посещённые страницы и поисковые подсказки, чтобы вы могли быстро вернуться к недавней работе.\n        <br>\n        <br>\n        Управляйте настройками через меню карточки или откройте дополнительные параметры в разделе «Настроить Titanium».",
    11236 to "Здесь отображаются поисковые подсказки и скидки, которые могут вас заинтересовать с учётом недавней активности.\n        <br>\n        <br>\n        Управляйте настройками через меню карточки или откройте дополнительные параметры в разделе «Настроить Titanium».",
    11247 to "Здесь отображаются вкладки с других устройств, чтобы вы могли быстро вернуться к недавней работе.\n        <br>\n        <br>\n        Управляйте настройками через меню карточки или откройте дополнительные параметры в разделе «Настроить Titanium».",
    11259 to "Здесь отображаются недавно использованные группы вкладок, чтобы вы могли продолжить работу с того же места.\n        <br>\n        <br>\n        Управляйте настройками через меню карточки или откройте дополнительные параметры в разделе «Настроить Titanium».",
    14074 to "Открыть Titanium",
    14075 to "Включите максимальную защиту Titanium",
    14211 to "Открыть в Titanium",
    35392 to "Эта страница заблокирована Titanium",
    35396 to "Изменения вступят в силу при следующем запуске Titanium.",
    35397 to "Отправка отчётов о сбоях недоступна в Titanium.",
    35398 to "Логотип Titanium",
    35402 to "Вы просматриваете защищённую страницу Titanium",
    35405 to "Эти страницы предназначены для разработчиков Titanium и могут не поддерживаться и не тестироваться регулярно. Чтобы включить их, перейдите на <a href=\"\$1\">chrome://chrome-urls</a>, нажмите кнопку включения страниц отладки, а затем снова откройте эту страницу.",
    35638 to "Теперь Titanium будет проверять вашу личность перед заполнением платёжных данных. Эту настройку можно изменить в любой момент в разделе \$1.",
    35846 to "Теперь вы можете сохранять способы оплаты для автозаполнения при оформлении покупок в Titanium. \$1",
    35919 to "Не удалось сохранить карту в аккаунте Google. Она сохранена в Titanium на этом устройстве.",
    35920 to "Не удалось сохранить карту в Google Кошельке. Она сохранена в Titanium на этом устройстве.",
    35923 to "Не удалось сохранить IBAN в аккаунте Google. Он сохранён в Titanium на этом устройстве. При следующем использовании IBAN Titanium снова предложит сохранить его.",
    35924 to "Не удалось сохранить IBAN в Google Кошельке. Он сохранён в Titanium на этом устройстве. При следующем использовании IBAN Titanium снова предложит сохранить его.",
    35925 to "Не удалось сохранить IBAN в аккаунте Google. Он сохранён в Titanium на этом устройстве.",
    35926 to "Не удалось сохранить IBAN в Google Кошельке. Он сохранён в Titanium на этом устройстве.",
    35941 to "Поиск сведений с Gemini",
    35945 to "Удалить подсказку формы из Titanium?",
    35946 to "Удалить банковскую карту из Titanium?",
    35947 to "Удалить адрес из Titanium?",
    35948 to "Удалить домашний адрес из автозаполнения Titanium?",
    35950 to "Удалить рабочий адрес из автозаполнения Titanium?",
    35952 to "Удалить эти сведения из автозаполнения Titanium?",
    35981 to "Выбран тестовый адрес из \$1.",
    35994 to "Войти через \$1",
    35995 to "Управление адресами…",
    35996 to "Управление способами оплаты…",
    35997 to "Управление картами лояльности…",
    36186 to "Не удалось найти эти сведения",
    36191 to "Не удалось подключиться",
    36192 to "Произошла ошибка",
    36195 to "Попробуйте поискать в памяти Titanium",
    36197 to "Результаты поиска доступны. Для навигации используйте стрелки вверх и вниз.",
    36199 to "Поиск сведений с Gemini…",
    36200 to "Проверка сведений из подключённых приложений…",
    36201 to "Объединение сведений…",
    36202 to "Загрузка",
    36204 to "Спросить Gemini в Titanium",
    36205 to "Ранее заполненные сведения",
    36206 to "Ваши сохранённые сведения",
    36225 to "Управление контактными данными",
    36499 to "При следующем использовании Titanium предложит сохранить это в \$1",
    36506 to "Из Gemini и подключённых приложений · <src_link>Посмотреть источники</src_link>\nЭту подсказку можно удалить из Titanium. Исходные данные не будут удалены. <manage_link>Настройки расширенного автозаполнения</manage_link>",
    36508 to "Удалить из Titanium",
    36513 to "Подсказка удалена из Titanium",
    36581 to "Подтвердите действие",
    36582 to "Будут заполнены данные банковской карты. Подтвердите действие. Дополнительное подтверждение необходимо, поскольку окно Titanium сейчас перекрыто другим приложением.",
    36583 to "Подтвердить",
    36584 to "Отмена",
    36939 to "Titanium сообщит, когда страница будет готова. <a>Отмена</a>",
    37057 to "Поиск флагов",
    37058 to "Поиск флагов",
    37059 to "Эксперименты",
    37061 to "Внимание! Экспериментальные функции",
    37062 to "Включение этих функций может привести к потере данных браузера или\n    нарушению безопасности и конфиденциальности. Включённые функции применяются ко всем\n    пользователям этого браузера. Администраторам организаций не следует использовать\n    эти флаги в рабочей среде.",
    37068 to "Подходящих экспериментов нет",
    37078 to "Неподдерживаемые функции",
    37109 to "Эта реклама потребляла слишком много ресурсов устройства, поэтому Titanium удалил её.",
    37177 to "точное совпадение",
    37178 to "точных совпадений",
    37179 to "лучшее совпадение",
    37180 to "лучших совпадений",
    37181 to "За всё время",
    37182 to "Вчера",
    37183 to "Ранее на этой неделе",
    37184 to "На прошлой неделе",
    37185 to "2 недели назад",
    37205 to "Предложение",
    37206 to "Закрыть предложение",
    37208 to "Кратко опишите, что ищете, например «удобная обувь для прогулок» или «рецепты вегетарианской пасты». По мере посещения сайтов на этом устройстве будет доступно больше результатов на основе ИИ.",
    37209 to "Получайте ответы из истории с помощью ИИ",
    37210 to "Можно задавать вопросы, например «Какие ингредиенты были в том рецепте пасты?». Вопросительные слова вроде «что» и «где» помогают Titanium давать более точные ответы. Можно также кратко описать нужное. По мере посещения сайтов будет доступно больше результатов на основе ИИ.",
    37211 to "Настройки поиска по истории",
    37212 to "Фильтр",
    37223 to "Лучшие совпадения из истории",
    37228 to "Кратко опишите, что вы ищете",
    37229 to "Например: «Как называлась пиццерия с квадратной пиццей в Чикаго?»",
    37230 to "Например: «Какие ингредиенты были в том рецепте пасты?»",
    37231 to "Например: «Во сколько было комедийное шоу?»",
    37232 to "Например: «Сколько стоил грузовой велосипед?»",
    37233 to "Краткий обзор",
    37234 to "Поиск краткого обзора…",
    37235 to "Посещено \$1",
    37237 to "Подготовка обзора с помощью ИИ… Загляните через несколько минут.",
    37238 to "Произошла ошибка. Повторите попытку позже.",
    37241 to "Вкладки, удалённые из истории Titanium, по-прежнему будут отображаться в таблицах сравнения",
    37263 to "Код подтверждения заполнен",
    37264 to "Перейти к кодам подтверждения",
    37265 to "Использован инструмент сайта",
    37266 to "Использован инструмент сайта: \$1",
    37267 to "Посмотреть действия на сайте",
    37322 to "Администратор может удалённо изменять профиль и браузер, анализировать сведения о браузере с помощью отчётов и выполнять другие необходимые задачи. Активность на устройстве также может управляться вне Titanium. <a target=\"_blank\" href=\"\$1\" aria-label=\"\$2\">Подробнее</a>",
    37323 to "Этот браузер не управляется компанией или другой организацией. Активность на устройстве может управляться вне Titanium. <a target=\"_blank\" href=\"\$1\" aria-label=\"\$2\">Подробнее</a>",
    37397 to "Ваше имя пользователя на устройстве и в Titanium",
    37414 to "При добавлении расширений в Titanium сведения о них передаются третьим лицам для анализа и могут быть доступны администратору. К ним относятся название, время и источник установки, а также действия расширений, например изменение вкладок, обращение к сайтам или доступ к файлам cookie. Эти данные собираются как для расширений из Интернет-магазина Chrome, так и для расширений из других источников.",
    37452 to "Когда Titanium обнаруживает события безопасности, сведения о них отправляются администратору. Это может включать URL и заголовки посещённых страниц, URL страниц, с которых вы копировали данные, имена файлов или метаданные, IP-адреса, сбои браузера или вкладок, а также имя пользователя, используемое для входа в веб-приложения, на устройство и в Titanium.",
    37532 to "Удалите историю просмотра, файлы cookie, кеш и другие данные в настройках Titanium",
    37533 to "\$1, нажмите Tab, затем Enter, чтобы удалить историю просмотра, файлы cookie, кеш и другие данные в настройках Titanium",
    37534 to "Кнопка удаления данных: активируйте, чтобы удалить историю просмотра, файлы cookie, кеш и другие данные в настройках Titanium",
    37536 to "Просматривайте пароли и управляйте ими в настройках Titanium",
    37537 to "\$1, нажмите Tab, затем Enter, чтобы просмотреть пароли и управлять ими в настройках Titanium",
    37538 to "Кнопка управления паролями: активируйте, чтобы просмотреть пароли и управлять ими в настройках Titanium",
    37540 to "Управляйте способами оплаты и банковскими картами в настройках Titanium",
    37541 to "\$1, нажмите Tab, затем Enter, чтобы управлять способами оплаты и банковскими картами в настройках Titanium",
    37542 to "Кнопка управления способами оплаты: активируйте, чтобы управлять платёжными данными в настройках Titanium",
    37562 to "Перейти к проверке безопасности Titanium",
    37563 to "Перейти к проверке безопасности в настройках Titanium",
    37564 to "\$1, нажмите Tab, затем Enter, чтобы перейти к проверке безопасности в настройках Titanium",
    37565 to "Кнопка проверки безопасности: активируйте, чтобы перейти к проверке безопасности в настройках Titanium",
    37587 to "Управляйте разрешениями и данными сайтов в настройках Titanium",
    37588 to "\$1, нажмите Tab, затем Enter, чтобы управлять разрешениями и данными сайтов в настройках Titanium",
    37589 to "Кнопка настроек сайтов: активируйте, чтобы управлять разрешениями и данными сайтов в Titanium",
    37638 to "Играть в динозаврика Titanium",
    37639 to "Играть в Dino Run в Titanium",
    37640 to "\$1, нажмите Tab, затем Enter, чтобы играть в Dino Run в Titanium",
    37641 to "Кнопка игры в динозаврика Titanium: активируйте, чтобы играть в Dino Run",
    37651 to "Управляйте настройками Titanium",
    37652 to "\$1, нажмите Tab, затем Enter, чтобы управлять настройками Titanium",
    37653 to "Кнопка настроек Titanium: активируйте, чтобы открыть настройки",
    37658 to "Просмотреть историю Titanium",
    37659 to "Просматривайте историю и управляйте ей в настройках Titanium",
    37660 to "\$1, нажмите Tab, затем Enter, чтобы просмотреть историю Titanium",
    37661 to "Кнопка истории Titanium: активируйте, чтобы просмотреть историю и управлять ей",
    37667 to "Персонализируйте специальные возможности в настройках Titanium",
    37668 to "\$1, нажмите Tab, затем Enter, чтобы настроить специальные возможности Titanium",
    37669 to "Кнопка специальных возможностей: активируйте, чтобы настроить их в Titanium",
    37809 to "Продолжите просмотр, чтобы увидеть связанные действия в истории Titanium",
    37810 to "\$1, нажмите Tab, затем Enter, чтобы продолжить просмотр и увидеть связанные действия в истории Titanium",
    37811 to "Кнопка продолжения просмотра: нажмите Enter, чтобы увидеть связанные действия в истории Titanium",
    37867 to "Роль: совет Titanium. Метка доступности: \$1",
    37868 to "\$1, нажмите Tab, затем Enter, чтобы закрыть совет Titanium.",
    37869 to "Кнопка закрытия совета Titanium: нажмите Enter, чтобы закрыть, \$1",
    37879 to "Страница",
    37880 to "Страница",
    37883 to "Спросить об этой странице",
    37884 to "<Введите вопрос>",
    37892 to "Ссылка в совете Titanium: нажмите Enter, чтобы открыть \$1",
    37901 to "Введите вопрос",
    37994 to "Titanium обнаружил признаки, характерные для сайтов, связанных с фишингом, вредоносным ПО или мошенничеством. <link>Подробнее</link>",
    38016 to "Вы только что ввели пароль на мошенническом сайте. Для защиты аккаунтов Titanium рекомендует проверить сохранённые пароли.",
    38129 to "Titanium поможет защитить аккаунт Google и изменить пароль.",
    38130 to "Вы только что ввели пароль на мошенническом сайте. Titanium может помочь. Чтобы изменить пароль и сообщить Google о возможном риске для аккаунта, нажмите «Защитить аккаунт».",
    38131 to "Вы можете потерять доступ к аккаунту организации или стать жертвой кражи личных данных. Titanium рекомендует изменить пароль прямо сейчас.",
    38132 to "Вы можете потерять доступ к аккаунту \$1 или стать жертвой кражи личных данных. Titanium рекомендует изменить пароль прямо сейчас.",
    38284 to "При использовании пароля Titanium предупреждает, если он опубликован в интернете. При проверке пароли и имена пользователей шифруются, поэтому их не может прочитать никто, включая Google.",
    38296 to "Ключ доступа • ваш профиль Titanium",
    38342 to "Предлагаемые",
    38343 to "Все пароли",
    38344 to "Заполнить пароль",
    38345 to "Посмотреть сведения",
    38642 to "Titanium считает, что вы не хотите получать уведомления от этого сайта. Запросы скрыты, чтобы меньше отвлекать вас.",
    38644 to "Titanium считает, что вы не хотите предоставлять местоположение этому сайту. Запросы скрыты, чтобы меньше отвлекать вас.",
    38663 to "Хотите использовать свои аккаунты \$1 для входа на сайты?",
    39100 to "Эту политику нельзя задать на уровне профиля Titanium, поэтому она будет проигнорирована.",
    39101 to "Политика игнорируется, поскольку пользователь не связан с организацией. Чтобы применить политику, браузер и профиль Titanium должны управляться одной организацией через консоль администратора.",
    40062 to "Другое приложение мешает Titanium безопасно подключиться к этому сайту",
    40094 to "Для установления защищённого соединения необходимо правильно настроить часы. Сертификаты, которыми сайты подтверждают подлинность, действительны только в определённые периоды времени. Из-за неверного времени на устройстве Titanium не может проверить сертификаты.",
    40105 to "Сайт \$1 обычно использует шифрование для защиты ваших данных. При попытке подключения к \$1 на этот раз Titanium получил необычные и неверные учётные данные. Это может происходить, когда злоумышленник пытается выдать себя за \$1 или страница входа в сеть Wi-Fi прервала подключение. Ваши сведения остаются защищёнными, поскольку Titanium остановил соединение до обмена данными.",
    40106 to "Сейчас вы не можете посетить \$1, поскольку сайт отправил некорректные данные проверки подлинности, которые Titanium не может обработать. Сетевые ошибки и атаки обычно временные, поэтому страница, скорее всего, заработает позже.",
    40112 to "Злоумышленники на сайте, который вы пытались открыть, могут установить вредоносное ПО, способное украсть или удалить пароли, фотографии, сообщения и номера банковских карт. Titanium настоятельно рекомендует вернуться в безопасное место. <a href=\"#\" id=\"learn-more-link\">Подробнее об этом предупреждении</a>",
    40113 to "В Titanium встроены функции защиты при просмотре сайтов, например Безопасный просмотр Google, который <a href=\"#\" id=\"diagnostic-link\">недавно обнаружил вредоносное ПО</a> на сайте, который вы пытались открыть.",
    40116 to "<a href=\"#\" id=\"enhanced-protection-link\">Включите улучшенную защиту</a>, чтобы получить максимальный уровень безопасности Titanium",
    40117 to "Злоумышленники на сайте, который вы пытались открыть, могут обманом заставить вас установить вредоносное ПО, влияющее на просмотр сайтов, например изменяющее главную страницу или показывающее дополнительную рекламу. Titanium настоятельно рекомендует вернуться в безопасное место. <a href=\"#\" id=\"learn-more-link\">Подробнее об этом предупреждении</a>",
    40118 to "В Titanium встроены функции защиты при просмотре сайтов, например Безопасный просмотр Google, который недавно <a href=\"#\" id=\"diagnostic-link\">обнаружил вредоносное ПО</a> на сайте, который вы пытались открыть.",
    40120 to "Злоумышленники на сайте, который вы пытались открыть, могут обманом заставить вас установить ПО или раскрыть пароли, номер телефона и номера банковских карт. Titanium настоятельно рекомендует вернуться в безопасное место. <a href=\"#\" id=\"learn-more-link\">Подробнее об этом предупреждении</a>",
    40121 to "В Titanium встроены функции защиты при просмотре сайтов, например Безопасный просмотр Google, который <a href=\"#\" id=\"diagnostic-link\">недавно обнаружил фишинг</a> на сайте, который вы пытались открыть. Фишинговые сайты выдают себя за другие сайты, чтобы обмануть вас.<br/><br/>Даже обычно безопасные сайты иногда взламывают. <a href=\"#\" id=\"report-error-link\">Сообщите нам</a>, если считаете, что произошла ошибка и этот сайт не представляет опасности.",
    40156 to "Проблема вызвана сертификатом, установленным на устройстве вами или другим пользователем. Этот сертификат известен тем, что используется для мониторинга и перехвата сетевого трафика, и Titanium ему не доверяет. Хотя мониторинг иногда используется законно, например в школьной или корпоративной сети, Titanium хочет предупредить вас о нём, даже если его невозможно остановить. Мониторинг может происходить в любом браузере или приложении, которое обращается к интернету.",
    40174 to "Обычно подключение к этому сайту защищено, но на этот раз Titanium не смог установить защищённое соединение. Злоумышленник может пытаться прослушивать или изменять сетевой трафик. <a href=\"#\" id=\"learn-more-link\">Подробнее об этом предупреждении</a>",
    40175 to "Обычно подключения к сайтам защищены, но на этот раз Titanium не смог установить защищённое соединение. Злоумышленник может пытаться прослушивать или изменять сетевой трафик. <a href=\"#\" id=\"learn-more-link\">Подробнее об этом предупреждении</a>",
    40185 to "Обычно подключение к этому сайту защищено, но на этот раз Titanium не смог установить защищённое соединение. Злоумышленник может пытаться прослушивать или изменять сетевой трафик. \$1",
    40186 to "Обычно подключение к сайтам защищено, но на этот раз Titanium не смог установить защищённое соединение. Злоумышленник может пытаться прослушивать или изменять сетевой трафик. \$1",
    40198 to "Titanium только что отметил сайт, который вы пытались посетить. Помогите улучшить предупреждения, приняв участие в минутном опросе.",
    40218 to "Реклама",
    40219 to "реклама",
    40396 to "Сервер не смог доказать, что он является <strong>\$1</strong>, поскольку использует сертификат безопасности, которому Titanium или системные настройки шифрования веб-трафика не доверяют. Причиной может быть неправильная настройка или перехват подключения злоумышленником.",
    40615 to "Версия Titanium устарела",
    40616 to "Обновите Titanium, чтобы делиться группами вкладок",
    40617 to "Обновите Titanium, чтобы присоединиться к этой группе вкладок",
    40628 to "Чтобы делиться группами вкладок или присоединяться к ним, необходимо иметь возможность войти в Titanium",
    47029 to "Параметры: \$1",
    10089 to "Выделенный воркер: \$1",
    10090 to "Общий воркер: \$1",
    15101 to "Моноширинный",
    39074 to "Локальный сервер",
    40142 to "<h4>Шаг 1. Войдите в сеть</h4>\n    <p>В сетях Wi-Fi, например в кафе или аэропортах, может требоваться вход. Чтобы открыть страницу входа, перейдите на страницу с <code>http://</code>.</p>\n    <ol>\n    <li>Откройте любой сайт с <code>http://</code>, например <a href=\"http://example.com\" target=\"_blank\">http://example.com</a>.</li>\n    <li>На открывшейся странице войдите в сеть для доступа к интернету.</li>\n    </ol>\n    <h4>Шаг 2. Откройте страницу в режиме инкогнито (только на компьютере)</h4>\n    <p>Откройте посещённую страницу в окне инкогнито.</p>\n    <p>Если она открылась, возможно, одно из расширений Titanium работает неправильно. Чтобы исправить ошибку, отключите расширение.</p>\n    <h4>Шаг 3. Обновите операционную систему</h4>\n    <p>Убедитесь, что на устройстве установлены последние обновления.</p>\n    <h4>Шаг 4. Временно отключите антивирус</h4>\n    <p>Ошибка может возникать, если антивирус обеспечивает защиту или проверку HTTPS и мешает Titanium обеспечить безопасность.</p>\n    <p>Чтобы выявить причину, временно отключите антивирус. Если страница заработает, настройте исключение проверки HTTPS для защищённых сайтов в соответствии с рекомендациями разработчика антивируса.</p>\n    <p>Не забудьте снова включить антивирус после проверки.</p>\n    <h4>Шаг 5. Получите дополнительную помощь</h4>\n    <p>Если ошибка сохраняется, обратитесь к владельцу сайта.</p>",
    40550 to "Пользовательский агент",
    51218 to "посещено"
) }

/** A small fallback for titles/summaries materialized as CharSequence by
 * stock preferences. Developer options is a literal in the target DEX.
 * All other text, including styled spans and user-provided strings, passes
 * through unchanged unless it exactly matches an audited English label. */
private fun localizeTitaniumPreferenceBinding() {
    val owner = "Landroidx/preference/Preference;"
    val textView = "Landroid/widget/TextView;"
    val args = listOf(textView, "Ljava/lang/CharSequence;")
    val target = Fingerprint(definingClass = owner, name = "x", returnType = "V",
        parameters = listOf("Lw7c;")).method
    val body = checkNotNull(target.implementation)
    check(body.registerCount == 10 && (target.accessFlags and 8) == 0)
    val sites = body.instructions.mapIndexedNotNull { i, op ->
        val call = op as? FiveRegisterInstruction
        val r = (op as? ReferenceInstruction)?.reference as? MethodReference
        i.takeIf { op.opcode == Opcode.INVOKE_VIRTUAL && call?.registerCount == 2 &&
            r?.definingClass == textView && r.name == "setText" && r.returnType == "V" &&
            r.parameterTypes.map { it.toString() } == listOf("Ljava/lang/CharSequence;") }
    }
    check(sites.size == 2) { "Titanium preference text binding changed" }
    val clazz = mutableClassDefBy(owner)
    val name = "tvgRussianPreferenceText"
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(owner, name,
        args.map { ImmutableMethodParameter(it, emptySet(), null) }, "V", 0x000a,
        emptySet(), emptySet(), ImmutableMethodImplementation(5,
            listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))
    val dictionary = listOf(
        "Developer options" to "Для разработчиков",
        "About Titanium" to "О Titanium",
        "Don't persist tabs between browsing sessions" to "Не сохранять вкладки между сеансами работы браузера",
        "Open links navigated by external apps in incognito tabs" to "Открывать ссылки из других приложений во вкладках инкогнито",
        "When you type in the address bar or search box, Titanium sends what you type to your default search engine to get better suggestions. This is off in Incognito." to "При вводе текста в адресной или поисковой строке Titanium отправляет его поисковой системе по умолчанию для улучшения подсказок. В режиме инкогнито функция отключена.",
        "Close tabs on exit" to "Закрывать вкладки при выходе",
        "Cross-origin referrer policy" to "Политика передачи источника перехода между сайтами",
        "Disable cross-origin referrer" to "Не передавать источник перехода между сайтами",
        "Reduce cross-origin referrer" to "Ограничивать передачу источника перехода между сайтами",
        "Open external links in incognito" to "Открывать внешние ссылки в режиме инкогнито",
        "WebRTC IP handling policy" to "Политика обработки IP-адресов WebRTC",
        "Disable non-proxied UDP" to "Отключить UDP в обход прокси",
        "Default public and private interfaces" to "Общедоступные и частные интерфейсы по умолчанию",
        "Default public interface only" to "Только общедоступный интерфейс по умолчанию",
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
        invoke-virtual {p0}, Landroid/view/View;->getResources()Landroid/content/res/Resources;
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
        invoke-virtual {p0, p1}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V
        return-void
    """.trimIndent())
    check(clazz.methods.add(helper))
    val ref = ImmutableMethodReference(owner, name, args, "V")
    sites.forEach { index ->
        val old = body.instructions[index] as FiveRegisterInstruction
        body.replaceInstruction(index, BuilderInstruction35c(Opcode.INVOKE_STATIC,
            2, old.registerC, old.registerD, 0, 0, 0, ref))
    }
}
