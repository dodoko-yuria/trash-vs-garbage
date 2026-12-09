package app.trashvsgarbage.patches.bilibili

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.listDecodableFiles
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import org.w3c.dom.Element
import org.w3c.dom.Node

// Additional literal UI labels from 6.10.0's upper/livestream/facialrecognition
// resource packages. Translations are original TVG work. No dynamic content.
private val moduleLabels = mapOf(
    "添加进度条" to "Добавить шкалу прогресса",
    "请选择合适的标签" to "Выберите подходящие теги",
    "请选择合适的标签或话题" to "Выберите подходящие теги или тему",
    "添加水印请求失败, 请稍后重试" to "Не удалось добавить водяной знак. Повторите попытку позже",
    "请同意哔哩哔哩社区公约!" to "Примите правила сообщества Bilibili",
    "AI帮写结果" to "Результат генерации текста",
    "点击润色标题,灵感一键触发" to "Нажмите, чтобы улучшить заголовок",
    "请输入标题相关信息" to "Введите сведения для заголовка",
    "输入标题，AI小助手帮你智能改写" to "Введите заголовок, чтобы ИИ помог его переформулировать",
    "选择风格" to "Выбрать стиль",
    "没有满意的?换一批试试" to "Не понравилось? Попробуйте другие варианты",
    "确定" to "ОК",
    "返回编辑" to "Вернуться к редактированию",
    "返回首页" to "На главную",
    "必剪创作" to "Создано в Bcut",
    "手机游戏" to "Мобильные игры",
    "我已阅读并接受《哔哩哔哩社区公约》" to "Я прочитал и принимаю правила сообщества Bilibili",
    "拾色器" to "Выбор цвета",
    "请选择分区和标签" to "Выберите раздел и теги",
    "请选择类型" to "Выберите тип",
    "查看更多" to "Подробнее",
    "视频生成失败，请重新生成" to "Не удалось создать видео. Повторите попытку",
    "努力导出中" to "Экспорт…",
    "继续导出" to "Продолжить экспорт",
    "封面图片上传失败" to "Не удалось загрузить обложку",
    "不保留" to "Не сохранять",
    "下次发布时是否要保留当前已填写信息?" to "Сохранить заполненные сведения для следующей публикации?",
    "正在导出中，返回编辑器会导致导出中断" to "Идёт экспорт. Возврат в редактор прервёт экспорт",
    "尚未完成导出，请稍后重试" to "Экспорт ещё не завершён. Повторите попытку позже",
    "正在导出中，继续到首页会中断导出并保存草稿" to "Идёт экспорт. Возврат на главную прервёт его и сохранит черновик",
    "稿件发布失败～" to "Не удалось опубликовать материал",
    "拖动选择视频显示区域" to "Перетащите рамку, чтобы выбрать область видео",
    "清除退出" to "Очистить и выйти",
    "继续编辑" to "Продолжить редактирование",
    "标题智能帮写中..." to "Генерация заголовка…",
    "请输入标题，可以使用AI帮写协助完善" to "Введите заголовок. ИИ может помочь его улучшить",
    "编辑投稿的动态，把稿件推荐给粉丝" to "Отредактируйте запись о публикации, чтобы рекомендовать её подписчикам",
    "简介" to "Описание",
    "简介字数超出限制" to "Описание слишком длинное",
    "简介内将展示你使用的素材信息" to "В описании будут указаны использованные материалы",
    "左下" to "Слева внизу",
    "左上" to "Слева вверху",
    "重置" to "Сбросить",
    "转载类型，不支持活动参加哦" to "Перепубликация не поддерживает участие в акции",
    "无法获取列表，请检查网络后重试" to "Не удалось получить список. Проверьте сеть и повторите попытку",
    "已移除封面模版" to "Шаблон обложки удалён",
    "已更新推荐封面" to "Рекомендуемая обложка обновлена",
    "封面不能为空" to "Обложка обязательна",
    "标签不符合规范" to "Тег не соответствует правилам",
    "单个标签最多20个字符哦" to "Не более 20 символов в одном теге",
    "输入自定义标签，最多20个字符" to "Введите свой тег (до 20 символов)",
    "上传状态提示需要通知权限" to "Для уведомлений о загрузке требуется разрешение",
    "保存视频" to "Сохранить видео",
    "最大可以添加10个标签" to "Можно добавить не более 10 тегов",
    "可添加10个标签" to "Можно добавить 10 тегов",
    "添加到封面" to "Добавить на обложку",
    "添加中" to "Добавление…",
    "从封面移除" to "Убрать с обложки",
    "发布B站" to "Опубликовать в Bilibili",
    "转载限制" to "Ограничения перепубликации",
    "未经作者授权，禁止转载" to "Перепубликация без разрешения автора запрещена",
    "转载请注明来源" to "При перепубликации укажите источник",
    "我知道了" to "Понятно",
    "是否保存形象设置?" to "Сохранить настройки образа?",
    "开播即代表同意《哔哩哔哩直播协议》" to "Начало трансляции означает согласие с соглашением о трансляциях Bilibili",
    "此协议暂不支持，请尽快升级应用至最新版本" to "Соглашение не поддерживается. Обновите приложение",
    "AI优化标题" to "Улучшить заголовок с помощью ИИ",
    "保存标题" to "Сохранить заголовок",
    "标题设置" to "Настройки заголовка",
    "AI标题" to "Заголовок от ИИ",
    "AI优化" to "Улучшение с помощью ИИ",
    "AI优化中" to "Улучшение…",
    "请输入标题哦~" to "Введите заголовок",
    "AI 优化失败了，稍后再试试吧~" to "Не удалось улучшить заголовок. Попробуйте позже",
    "无汉字或英文字符，暂无法使用该功能" to "Для этой функции нужны китайские или английские символы",
    "已达当日优化次数上限" to "Достигнут дневной лимит улучшений",
    "不可对AI标题结果再次优化" to "Нельзя повторно улучшить сгенерированный заголовок",
    "本次表演已结束，感谢您的参与" to "Выступление завершено. Спасибо за участие",
    "点击查看你的主播任务" to "Нажмите, чтобы посмотреть задачи стримера",
    "暗光" to "Слабое освещение",
    "选择分区才能开播哦~" to "Выберите раздел, чтобы начать трансляцию",
    "麦克风" to "Микрофон",
    "开启之后才能录制画面、收录声音进行直播哦" to "Разрешите запись видео и звука для трансляции",
    "进入人脸核验" to "Перейти к проверке лица",
    "已认证通过" to "Проверка пройдена",
    "男" to "Мужской",
    "正在审核中" to "На проверке",
    "根据法律法规要求，开播前请先完成身份认证：" to "В соответствии с законодательством подтвердите личность перед началом трансляции:",
    "认证信息将用于开直播、收益提现等，与帐号唯一绑定，我们会对信息进行严格保密" to "Данные проверки используются для трансляций и вывода средств, привязаны к аккаунту и хранятся конфиденциально",
    "输入您的真实姓名" to "Введите настоящее имя",
    "曝光" to "Экспозиция",
    "滤镜" to "Фильтры",
    "妆容" to "Макияж",
    "新增音乐增强模式" to "Новый режим усиления музыки",
    "使用声卡时请保持关闭状态" to "Отключите при использовании звуковой карты",
    "你正在使用视频连线，不可操作" to "Во время видеосвязи действие недоступно",
    "你正在其他互动模式中，不可发起连线" to "Нельзя начать связь во время другого интерактивного режима",
    "相机、麦克风" to "Камера и микрофон",
    "确保已开启相机、麦克风权限，开启后才可进行直播" to "Для трансляции разрешите доступ к камере и микрофону",
    "开启之后才能使用摄像头进行直播哦" to "Разрешите доступ к камере для трансляции",
    "当前模式暂不支持闪光灯~" to "В этом режиме вспышка не поддерживается",
    "前置" to "Фронтальная",
    "后置" to "Основная",
    "即将重置所有相机参数，是否继续重置？" to "Сбросить все параметры камеры?",
    "是否重置所有参数" to "Сбросить все параметры?",
    "增强" to "Усилить",
    "正在使用blink" to "Используется Blink",
    "当前多人连麦人数已满，无法进行邀请" to "Достигнут предел участников голосовой связи",
    "确认拒绝该用户？" to "Отклонить запрос этого пользователя?",
    "网络异常，请稍后再试~" to "Ошибка сети. Повторите попытку позже",
    "聊天室设置" to "Настройки чата",
    "未填写任何内容，玩法公告将不做展示" to "Объявление не будет показано, поскольку оно пустое",
    "提交成功，已进入审核" to "Отправлено на проверку",
    "主播公告设置成功~" to "Объявление стримера сохранено",
    "请检查网络后重启语聊房试试" to "Проверьте сеть и перезапустите голосовую комнату",
    "网络出现异常" to "Ошибка сети",
    "双方主播语音连线已开启" to "Голосовая связь стримеров включена",
    "一大批用户正在路上~" to "Зрители скоро присоединятся",
    "立即调整" to "Настроить сейчас",
    "为提升观众体验，封面的默认比例由16:9调整为4:3。当前封面可能会被裁切，影响点击转化，请尽快调整。" to "Формат обложки изменён с 16:9 на 4:3. Текущая обложка может быть обрезана. Настройте её",
    "封面比例已优化成4:3，请尽快调整" to "Формат обложки изменён на 4:3. Настройте её",
    "封面审核中" to "Обложка на проверке",
    "封面审核中，不支持编辑操作" to "Редактирование недоступно до окончания проверки обложки",
    "系统错误，请重新进入页面" to "Системная ошибка. Откройте страницу заново",
    "证件信息输入错误" to "Неверно введены данные документа",
    "资源加载失败，请重启哔哩哔哩" to "Не удалось загрузить ресурсы. Перезапустите Bilibili",
)

// User-facing ad SDK controls only, not configuration values, identifiers,
// diagnostics or consent semantics. Never reuse arbitrary English SDK values.
private val adLabels = mapOf(
    "close_button" to ("Close button" to "Кнопка закрытия"),
    "mraid_alert_accept" to ("Accept" to "Принять"),
    "mraid_alert_decline" to ("Decline" to "Отклонить"),
    "mraid_allow_calendar_event" to ("Allow Ad to create a calendar event?" to "Разрешить рекламе создать событие в календаре?"),
    "mraid_allow_store_picture" to ("Allow Ad to store image in Picture gallery?" to "Разрешить рекламе сохранить изображение в галерею?"),
    "mraid_create_calendar_event" to ("Create calendar event" to "Создать событие в календаре"),
    "mraid_save_image" to ("Save image" to "Сохранить изображение"),
)

private data class BiliStrings(
    val pkg: String,
    val plain: Map<String, String>,
    val existing: Set<String>,
    val official: Map<String, String>,
    val hasRussianFile: Boolean
)

private const val BASE_STRINGS = "res/values/strings.xml"
private const val RU_STRINGS = "res/values-ru/strings.xml"
private val cyrillic = Regex("[А-Яа-яЁё]")
private val han = Regex("[\\u3400-\\u9fff]")
private fun plainString(value: String) = value.isNotBlank() &&
    value.none { it in "%{}\\\n\r<>" } && !value.startsWith("@") && !value.startsWith("?")

private fun plainNode(node: Element): String? {
    if (node.getAttribute("translatable") == "false" || node.childNodes.length != 1 ||
        node.firstChild.nodeType != Node.TEXT_NODE) return null
    return node.textContent.takeIf(::plainString)
}

private fun readBiliStrings(pkg: String): BiliStrings {
    val files = listDecodableFiles("res/values*/strings.xml", packageName = pkg).toSet()
    if (BASE_STRINGS !in files) throw PatchException("Bilibili: отсутствует таблица строк $pkg")
    val plain = linkedMapOf<String, String>()
    val official = linkedMapOf<String, String>()
    val existing = mutableSetOf<String>()
    document(BASE_STRINGS, pkg).use { xml ->
        val list = xml.getElementsByTagName("string")
        for (i in 0 until list.length) {
            val node = list.item(i) as Element
            plainNode(node)?.let { plain[node.getAttribute("name")] = it }
        }
    }
    files.filter {
        val folder = it.substringBeforeLast('/').substringAfterLast('/')
        folder == "values-ru" || folder.startsWith("values-ru-") ||
            folder == "values-b+ru" || folder.startsWith("values-b+ru+")
    }.forEach { path ->
        document(path, pkg).use { xml ->
            val list = xml.getElementsByTagName("string")
            for (i in 0 until list.length) {
                val node = list.item(i) as Element
                val name = node.getAttribute("name")
                existing += name
                if (path == RU_STRINGS) plainNode(node)?.let { official[name] = it }
            }
        }
    }
    return BiliStrings(pkg, plain, existing, official, RU_STRINGS in files)
}

@Suppress("unused")
val biliRussianModules = patch(
    name = "Русский язык дополнительных модулей",
    description = "Дополняет русский язык редактора публикаций, студии трансляций, сообщений проверки личности и отдельных подписей рекламного SDK. Не переводит серверный контент.",
    default = false,
) {
    category("Локализация")
    compatibleWith(biliPlayCompatibility)
    execute {
        val packages = listOf(BILI_PLAY, "$BILI_PLAY.upper", "$BILI_PLAY.livestream",
            "$BILI_PLAY.facialrecognition", "$BILI_PLAY.adoverseas").map(::readBiliStrings)
        // Reuse only exact source text with one Russian rendering across
        // the stock packages. Package-local names are never interchanged.
        val translations = mutableMapOf<String, MutableSet<String>>()
        packages.filter { !it.pkg.endsWith(".adoverseas") }.forEach { data ->
            data.official.forEach { (name, value) ->
                val source = data.plain[name] ?: return@forEach
                if (cyrillic.containsMatchIn(value))
                    translations.getOrPut(source) { mutableSetOf() }.add(value)
            }
        }
        // Resolve every package before making changes.
        val edits = packages.drop(1).map { data ->
            val additions = linkedMapOf<String, String>()
            for ((name, source) in data.plain) {
                if (name in data.existing) continue
                val value = if (data.pkg.endsWith(".adoverseas")) {
                    adLabels[name]?.takeIf { it.first == source }?.second
                } else {
                    if (!han.containsMatchIn(source)) continue
                    moduleLabels[source] ?: translations[source]?.singleOrNull() ?: russianLabels[source]
                }
                if (value != null && plainString(value)) additions[name] = value
            }
            data to additions
        }
        if (edits.all { it.second.isEmpty() })
            throw PatchException("Bilibili: не найдено непереведённых строк дополнительных модулей")
        for ((data, additions) in edits) {
            if (additions.isEmpty()) continue
            // The same values-ru path can be absent in secondary packages.
            // Morphe's package-scoped values API creates it without
            // replacing resources in the other packages.
            resourceXml(RU_STRINGS, copy = data.hasRussianFile, packageName = data.pkg).use { xml ->
                additions.forEach { (name, value) ->
                    if (xml.resourceOrNull(name) == null) {
                        xml.root.appendChild("string") {
                            setAttribute("name", name)
                            text = value
                        }
                    }
                }
            }
            println("Bilibili Russian modules: ${data.pkg}: ${additions.size} missing labels filled")
        }
    }
}
