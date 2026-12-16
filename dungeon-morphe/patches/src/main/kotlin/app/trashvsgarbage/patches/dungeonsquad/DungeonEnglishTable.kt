package app.trashvsgarbage.patches.dungeonsquad

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Replace only English fields in the pinned Strings object, and the EN button label. */
internal object DungeonEnglishTable {
    private const val DATA = 457728
    private const val RECORDS = 7544
    private const val COUNT = 18663
    private const val TABLE_ID = 14538L
    private const val LABEL_ID = 17130L
    private const val TABLE_OFFSET = 71833176
    private const val TABLE_SIZE = 1441364
    private const val LABEL_OFFSET = 74806456
    private const val LABEL_SIZE = 508
    private val tokens = Regex("\\{[^{}\\r\\n]+\\}|<[^<>\\r\\n]+>|%(?:\\d+\\$)?[sdif]|%%")
    internal data class Edit(val offset: Int, val size: Int, val bytes: ByteArray)
    private fun aligned(n: Int, a: Int) = (n + a - 1) and -a
    private fun ByteArrayOutputStream.intLE(n: Int) { repeat(4) { write(n ushr (8 * it) and 255) } }
    private fun ByteArrayOutputStream.string(s: String) {
        val b = s.toByteArray(Charsets.UTF_8)
        require(b.size <= 65536 && b.toString(Charsets.UTF_8) == s && '\u0000' !in s) { "Invalid UTF-8 string" }
        intLE(b.size); write(b); repeat(aligned(b.size, 4) - b.size) { write(0) }
    }
    private fun signature(s: String) = listOf(tokens.findAll(s).map { it.value }.sorted().toList(),
        Regex("\\\\n").findAll(s).count(), s.count { it == '\n' }, s.count { it == '\t' })
    private fun table(source: ByteArray, translations: Map<String, String>, russianOnly: Boolean): ByteArray {
        require(source.size == TABLE_SIZE && translations.size == 4064)
        val inbuf = ByteBuffer.wrap(source).order(ByteOrder.LITTLE_ENDIAN)
        val out = ByteArrayOutputStream(source.size + 1024 * 1024)
        fun readString(replacement: ((String) -> String)? = null): String {
            val start = inbuf.position(); val n = inbuf.int
            require(n in 0..65536 && aligned(n, 4) <= inbuf.remaining())
            val bytes = ByteArray(n); inbuf.get(bytes); inbuf.position(inbuf.position() + aligned(n, 4) - n)
            val text = bytes.toString(Charsets.UTF_8)
            if (replacement == null) out.write(source, start, inbuf.position() - start)
            else out.string(replacement(text))
            return text
        }
        fun number(expected: IntRange): Int { val n = inbuf.int; require(n in expected); out.intLE(n); return n }
        out.write(source, 0, 28); inbuf.position(28)
        require(readString() == "Strings")
        val seen = HashSet<String>()
        var empty = 0
        repeat(number(31..31)) {
            val sheet = readString()
            repeat(number(1..4065)) {
                val key = sheet + "/" + readString()
                require(seen.add(key)) { "Duplicate source key: $key" }
                val alias = if (russianOnly) translations[key] ?: "" else null
                readString(alias?.let { value -> { _: String -> value } }) // Korean
                readString { en ->
                    if (en.isEmpty()) { require(key == "UI/count" && key !in translations); empty++; en }
                    else {
                        val ru = requireNotNull(translations[key]) { "Missing translation: $key" }
                        require(ru.isNotBlank() && signature(en) == signature(ru)) { "Format mismatch: $key" }
                        ru
                    }
                }
                repeat(3) { readString(alias?.let { value -> { _: String -> value } }) } // Japanese and Chinese
            }
        }
        require(!inbuf.hasRemaining() && seen.size == 4065 && empty == 1 && translations.keys.all { it in seen })
        return out.toByteArray()
    }
    fun edits(read: (Int, Int) -> ByteArray, translations: Map<String, String>, extraTranslation: Boolean = true, russianOnly: Boolean = false): List<Edit> {
        val header = read(0, DATA)
        val le = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val be = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        require(be.getInt(8) == 22 && be.getLong(24) == 75078672L && be.getLong(32) == DATA.toLong())
        require(le.getInt(7538) == COUNT)
        val translated = table(read(TABLE_OFFSET, TABLE_SIZE), translations, russianOnly)
        val label = read(LABEL_OFFSET, LABEL_SIZE)
        require(ByteBuffer.wrap(label).order(ByteOrder.LITTLE_ENDIAN).getInt(88) == 7 && label.copyOfRange(92,99).toString(Charsets.UTF_8) == "ENGLISH")
        val newLabel = ByteArrayOutputStream().apply { write(label, 0, 88); string("РУССКИЙ"); write(label, 100, label.size - 100) }.toByteArray()
        val replacements = listOf(
            Replacement(TABLE_ID,TABLE_OFFSET,TABLE_SIZE,translated),
            Replacement(LABEL_ID,LABEL_OFFSET,LABEL_SIZE,newLabel)
        ) + (if (extraTranslation) uiReplacements(header,DATA,RECORDS,COUNT,76,read) else emptyList()) +
            (if (russianOnly) languageButtons(header,read) else emptyList())
        return rebuild(header,DATA,RECORDS,COUNT,replacements)
    }

    // Only the four confirmed GameObjects under PopupLanguage/LanguageBlock.
    // Keep EN visible so the initial language dialog can still be completed.
    private fun languageButtons(header: ByteArray, read: (Int, Int) -> ByteArray): List<Replacement> {
        val targets = mapOf(4628L to "KR", 3918L to "SC", 3019L to "JA", 4318L to "TC")
        val le = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val edits = mutableListOf<Replacement>()
        for (i in 0 until COUNT) {
            val rec = RECORDS + i * 24
            val id = le.getLong(rec)
            val name = targets[id] ?: continue
            val offset = Math.toIntExact(le.getLong(rec + 8) + DATA)
            val size = le.getInt(rec + 16)
            require(size == 67)
            val source = read(offset, size)
            val objectData = ByteBuffer.wrap(source).order(ByteOrder.LITTLE_ENDIAN)
            require(objectData.getInt(0) == 4 && objectData.getInt(56) == 2 &&
                source.copyOfRange(60,62).toString(Charsets.UTF_8) == name && source[66] == 1.toByte())
            source[66] = 0
            edits.add(Replacement(id, offset, size, source))
        }
        require(edits.size == targets.size)
        return edits
    }

    private val ui = mapOf(
        "FLOATING TEXT" to "ВСПЛЫВАЮЩИЙ ТЕКСТ",
        "TypeName" to "Тип",
        "InApp NAME" to "НАЗВАНИЕ ПОКУПКИ",
        "DESCRIPTION ABOUT CURRENT MODE ." to "ОПИСАНИЕ ТЕКУЩЕГО РЕЖИМА.",
        "Build 00056" to "Сборка 00056",
        "BN 56" to "СБ 56",
        "TEXT_ERROR" to "ОШИБКА ТЕКСТА",
        "LONGEST RELIC'S NAME IS HERE!!!" to "НАЗВАНИЕ РЕЛИКВИИ",
        "<color=yellow>[TITLE]\nTHIS IS TEMPERAMENT DESC</color>" to "<color=yellow>[НАЗВАНИЕ]\nОПИСАНИЕ ТЕМПЕРАМЕНТА</color>",
        "STAGE 01" to "ЭТАП 01",
        "DAY 01" to "ДЕНЬ 01",
        "DAY 1" to "ДЕНЬ 1",
        "VICTORY" to "ПОБЕДА",
        "LOADING..." to "ЗАГРУЗКА...",
        "WAVE CLEAR REWARD" to "НАГРАДА ЗА ВОЛНУ",
        "EQUIPMENT SLOTS" to "ЯЧЕЙКИ СНАРЯЖЕНИЯ",
        "PLEASE BUY BATTLE PASS" to "ПРИОБРЕТИТЕ БОЕВОЙ ПРОПУСК",
        "LAST SAVED DATE" to "ПОСЛЕДНЕЕ СОХРАНЕНИЕ",
        "CHANGE FORMATION" to "СМЕНИТЬ ПОСТРОЕНИЕ",
        "SELECT HERO" to "ВЫБРАТЬ ГЕРОИНЮ",
        "SCREENSHAKE" to "ТРЯСКА ЭКРАНА",
        "AUTO SAVE CLOUD" to "АВТОСОХРАНЕНИЕ В ОБЛАКО",
        "BATTLE FX LIMIT" to "ЛИМИТ БОЕВЫХ ЭФФЕКТОВ",
        "MINIMIZE EFFECT" to "УПРОСТИТЬ ЭФФЕКТЫ",
        "DMGTEXT" to "ЧИСЛА УРОНА",
        "Purchase" to "Купить",
        "Acquired!" to "Получено!",
        "SKILL" to "НАВЫК",
        "STAT" to "ХАРАКТЕРИСТИКИ",
        "MAX" to "МАКС.",
        "EXIT" to "ВЫХОД",
        "YES" to "ДА",
        "NO" to "НЕТ",
        "NAME" to "ИМЯ",
        "ITEM NAME" to "НАЗВАНИЕ ПРЕДМЕТА",
        "MONSTER NAME" to "ИМЯ МОНСТРА",
        "MONSTER_NAME" to "ИМЯ МОНСТРА",
        "FORMATION NAME" to "НАЗВАНИЕ ПОСТРОЕНИЯ",
        "TITLE" to "НАЗВАНИЕ",
        "~ TITLE ~" to "~ НАЗВАНИЕ ~",
        "TIP" to "СОВЕТ",
        "RELIC" to "РЕЛИКВИЯ",
        "~ RELIC ~" to "~ РЕЛИКВИЯ ~",
        "Soul of Hero" to "Душа героини",
        "FORMATION" to "ПОСТРОЕНИЕ",
        "Formation" to "Построение",
        "COMMON" to "ОБЫЧНЫЙ",
        "Deploy" to "Разместить",
        "Character Stat" to "Характеристики персонажа",
        "Character Name!" to "Имя персонажа!",
        "Detail Item Name" to "Название предмета",
        "ASK REMAIN REWARD" to "ОСТАВШАЯСЯ НАГРАДА",
        "PANTIES" to "ТРУСИКИ",
        "TORTUREING" to "ПЫТКИ",
        "INFIELD GRID" to "СЕТКА ПОЛЯ",
        "STONEPLATES" to "КАМЕННЫЕ ПЛИТЫ",
        "SFX" to "ЗВУКИ",
        "BGM" to "МУЗЫКА",
        "CORRUPT HEROS" to "ОСКВЕРНЁННЫЕ ГЕРОИНИ",
        "FORMATION WEAK EFFECT" to "ОСЛАБЛЕНИЕ ПОСТРОЕНИЯ",
        "MASIN" to "ТЁМНАЯ БОГИНЯ",
        "MASIN NAME" to "ИМЯ ТЁМНОЙ БОГИНИ",
        "~ Season 0 ~" to "~ Сезон 0 ~",
        "SEASON 1 ~ FALLEN" to "СЕЗОН 1 ~ ПАДШИЕ",
        "DIFFICULT [00] 0-00" to "СЛОЖНОСТЬ [00] 0-00",
        "<sprite=0>Stat" to "<sprite=0>Характеристики",
        "Setting" to "Настройки",
        "Monster" to "Монстр",
        "Materials" to "Материалы",
        "Corrupt" to "Осквернить",
        "DarkGod" to "Тёмная богиня",
        "CHANGED MODE" to "РЕЖИМ ИЗМЕНЁН",
        "BringStone" to "Путеводный камень",
        "EXPANSION" to "РАСШИРЕНИЕ",
        "LEVEL.09" to "УР.09",
        "DMG RANGE (0)" to "РАДИУС УРОНА (0)",
        "POWER (0)" to "МОЩНОСТЬ (0)",
        "LASTING (0)" to "ДЛИТЕЛЬНОСТЬ (0)",
        "SKILL SPD (0)" to "СКОРОСТЬ НАВЫКА (0)",
        "HP (0)" to "ЗДОРОВЬЕ (0)",
        "BATCH CHARACTER" to "РАЗМЕСТИТЬ ПЕРСОНАЖА",
        "REMOVE CHARACTER" to "УБРАТЬ ПЕРСОНАЖА",
        "RESET" to "СБРОС",
        "MONSTER STONE" to "КАМЕНЬ МОНСТРА",
        "SKILL DESC" to "ОПИСАНИЕ НАВЫКА",
        "NAME Lv.00" to "ИМЯ Ур.00",
        "Lv.0" to "Ур.0",
        "Lv.0 (0000 / 0000)" to "Ур.0 (0000 / 0000)",
        "Lv.11 (000/000)" to "Ур.11 (000/000)",
        "(EXP 100/100)" to "(ОПЫТ 100/100)",
        "[Grade] " to "[Ранг] ",
        "[ELITE SAND ASSASIN]" to "[ЭЛИТНАЯ ПЕСЧАНАЯ УБИЙЦА]",
        "[ ELITE SAND ASSASIN ]" to "[ ЭЛИТНАЯ ПЕСЧАНАЯ УБИЙЦА ]",
        "Black And White Formation Lv.00" to "Чёрно-белое построение Ур.00",
        "Equipment Test Report\n" to "Отчёт об испытании снаряжения\n"
    )
    private data class Replacement(val id: Long, val offset: Int, val size: Int, val bytes: ByteArray)

    private fun uiReplacements(header: ByteArray, data: Int, records: Int, count: Int, type: Int,
        read: (Int, Int) -> ByteArray): List<Replacement> {
        val le = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val result = mutableListOf<Replacement>()
        for (i in 0 until count) {
            val rec = records + i * 24
            if (le.getInt(rec + 20) != type) continue
            val offset = Math.toIntExact(le.getLong(rec + 8) + data)
            val size = le.getInt(rec + 16)
            require(size >= 96)
            val source = read(offset, size)
            val field = ByteBuffer.wrap(source).order(ByteOrder.LITTLE_ENDIAN)
            require(field.getInt(16) == 1 && field.getLong(20) == 2153L)
            val n = field.getInt(88)
            require(n >= 0 && n <= size - 92 && aligned(n, 4) <= size - 92)
            val old = source.copyOfRange(92, 92 + n).toString(Charsets.UTF_8)
            val translated = ui[old] ?: continue
            require(signature(old) == signature(translated)) { "UI format mismatch: $old" }
            val end = 92 + aligned(n, 4)
            val bytes = ByteArrayOutputStream().apply {
                write(source, 0, 88); string(translated); write(source, end, size - end)
            }.toByteArray()
            result.add(Replacement(le.getLong(rec), offset, size, bytes))
        }
        return result
    }

    private fun rebuild(header: ByteArray, data: Int, records: Int, count: Int,
        replacements: List<Replacement>): List<Edit> {
        if (replacements.isEmpty()) return emptyList()
        val le = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val be = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        val sorted = replacements.sortedBy { it.offset }
        require(sorted.zipWithNext().all { (a,b) -> a.offset + aligned(a.size,8) <= b.offset })
        val byId = sorted.associateBy { it.id }
        require(byId.size == sorted.size)
        val growth = sorted.map { aligned(it.bytes.size,8) - aligned(it.size,8) }
        val seen = HashSet<Long>()
        for (i in 0 until count) {
            val rec = records + i * 24
            val id = le.getLong(rec); val rel = le.getLong(rec + 8)
            val offset = rel + data
            byId[id]?.let {
                require(offset == it.offset.toLong() && le.getInt(rec + 16) == it.size)
                le.putInt(rec + 16, it.bytes.size); seen.add(id)
            }
            var shift = 0
            for ((j, edit) in sorted.withIndex()) {
                if (offset > edit.offset) {
                    require(offset >= edit.offset + aligned(edit.size,8))
                    shift += growth[j]
                }
            }
            le.putLong(rec + 8, rel + shift)
        }
        require(seen.size == sorted.size)
        be.putLong(24, be.getLong(24) + growth.sum())
        return listOf(Edit(0,data,header)) + sorted.map {
            Edit(it.offset, aligned(it.size,8), it.bytes.copyOf(aligned(it.bytes.size,8)))
        }
    }

    fun sceneEdits(name: String, extraTranslation: Boolean, russianOnly: Boolean, read: (Int, Int) -> ByteArray): List<Edit> {
        val layout = when (name) {
            "level0" -> intArrayOf(25160,4096,1276,84,16,4)
            "level1" -> intArrayOf(1037612,112576,2768,4537,18,7)
            "level2" -> intArrayOf(452324,48528,2624,1876,24,5)
            else -> error("Unsupported scene: $name")
        }
        val size = layout[0]; val data = layout[1]; val records = layout[2]
        val count = layout[3]; val type = layout[4]
        val header = read(0,data)
        val be = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        val le = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        require(be.getInt(8) == 22 && be.getLong(24) == size.toLong() && be.getLong(32) == data.toLong())
        require(le.getInt(records - layout[5]) == count)
        val changes = if (extraTranslation) uiReplacements(header,data,records,count,type,read).toMutableList()
            else mutableListOf<Replacement>()
        if (extraTranslation) require(changes.isNotEmpty())
        if (russianOnly && name == "level1") {
            val rec = (0 until count).map { records + it * 24 }.single { le.getLong(it) == 100L }
            val offset = Math.toIntExact(le.getLong(rec + 8) + data)
            val size = le.getInt(rec + 16)
            require(size == 79)
            val source = read(offset, size)
            val objectData = ByteBuffer.wrap(source).order(ByteOrder.LITTLE_ENDIAN)
            require(objectData.getInt(0) == 4 && objectData.getInt(56) == 13 &&
                source.copyOfRange(60,73).toString(Charsets.UTF_8) == "Menu_Language" && source[78] == 1.toByte())
            source[78] = 0
            changes.add(Replacement(100L, offset, size, source))
        }
        return rebuild(header,data,records,count,changes)
    }

    /** IL2CPP v31 literal pool: relocate the pool, preserving all other metadata sections. */
    fun patchMetadata(source: ByteArray): ByteArray {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(source)
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        require(source.size == 15737212 && digest == "1205518cd3c780c15425d38265eff926b6c52b600c0f3537540f4f2b88d7ee2d") {
            "Unsupported original IL2CPP metadata"
        }
        val input = ByteBuffer.wrap(source).order(ByteOrder.LITTLE_ENDIAN)
        require(input.getInt(0) == 0xFAB11BAF.toInt() && input.getInt(4) == 31)
        val table = input.getInt(8); val tableSize = input.getInt(12)
        val pool = input.getInt(16); val poolSize = input.getInt(20)
        require(table == 256 && tableSize == 110512 && pool == 110768 && poolSize == 387272)
        val literals = mapOf(
            1355 to ("<color=red>GAME OVER</color>" to "<color=red>ПОРАЖЕНИЕ</color>"),
            3034 to ("DAY " to "ДЕНЬ "),
            3098 to ("Data Loading..." to "Загрузка данных..."),
            4019 to ("GameServices Loading..." to "Загрузка игровых служб..."),
            4260 to ("IAP Loading..." to "Загрузка покупок..."),
            5139 to ("Loading..." to "Загрузка..."),
            6497 to ("Resource Loading..." to "Загрузка ресурсов..."),
            6609 to ("STAGE " to "ЭТАП "),
            8800 to ("VICTORY" to "ПОБЕДА")
        )
        val bytes = ByteArrayOutputStream(poolSize + 512)
        bytes.write(source,pool,poolSize)
        val records = mutableListOf<Triple<Int,Int,Int>>()
        for ((index,pair) in literals) {
            val rec = table + index * 8
            val n = input.getInt(rec); val at = input.getInt(rec + 4)
            require(at >= 0 && n >= 0 && at <= poolSize - n)
            require(source.copyOfRange(pool+at,pool+at+n).toString(Charsets.UTF_8) == pair.first)
            val translated = pair.second.toByteArray(Charsets.UTF_8)
            records.add(Triple(rec,translated.size,bytes.size()))
            bytes.write(translated)
        }
        val output = source + bytes.toByteArray()
        val result = ByteBuffer.wrap(output).order(ByteOrder.LITTLE_ENDIAN)
        result.putInt(16,source.size); result.putInt(20,bytes.size())
        for ((rec,n,at) in records) { result.putInt(rec,n); result.putInt(rec+4,at) }
        return output
    }
}
