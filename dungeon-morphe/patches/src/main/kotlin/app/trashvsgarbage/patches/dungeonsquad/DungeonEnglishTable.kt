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
    private fun table(source: ByteArray, translations: Map<String, String>): ByteArray {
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
                readString() // Korean
                readString { en ->
                    if (en.isEmpty()) { require(key == "UI/count" && key !in translations); empty++; en }
                    else {
                        val ru = requireNotNull(translations[key]) { "Missing translation: $key" }
                        require(ru.isNotBlank() && signature(en) == signature(ru)) { "Format mismatch: $key" }
                        ru
                    }
                }
                repeat(3) { readString() } // Japanese, Simplified Chinese, Traditional Chinese
            }
        }
        require(!inbuf.hasRemaining() && seen.size == 4065 && empty == 1 && translations.keys.all { it in seen })
        return out.toByteArray()
    }
    fun edits(read: (Int, Int) -> ByteArray, translations: Map<String, String>): List<Edit> {
        val header = read(0, DATA)
        val le = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val be = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        require(be.getInt(8) == 22 && be.getLong(24) == 75078672L && be.getLong(32) == DATA.toLong())
        require(le.getInt(7538) == COUNT)
        val translated = table(read(TABLE_OFFSET, TABLE_SIZE), translations)
        val label = read(LABEL_OFFSET, LABEL_SIZE)
        require(ByteBuffer.wrap(label).order(ByteOrder.LITTLE_ENDIAN).getInt(88) == 7 && label.copyOfRange(92,99).toString(Charsets.UTF_8) == "ENGLISH")
        val newLabel = ByteArrayOutputStream().apply { write(label, 0, 88); string("РУССКИЙ"); write(label, 100, label.size - 100) }.toByteArray()
        val replacements = listOf(Triple(TABLE_ID, TABLE_OFFSET, translated), Triple(LABEL_ID, LABEL_OFFSET, newLabel))
        val sizes = listOf(TABLE_SIZE, LABEL_SIZE)
        val growth = replacements.mapIndexed { i, t -> aligned(t.third.size, 8) - aligned(sizes[i], 8) }
        for (i in 0 until COUNT) {
            val rec = RECORDS + i * 24
            val pid = le.getLong(rec); val rel = le.getLong(rec + 8); val size = le.getInt(rec + 16)
            var shift = 0
            replacements.forEachIndexed { index, (id, offset, bytes) ->
                if (pid == id) { require(rel + DATA == offset.toLong() && size == sizes[index]); le.putInt(rec + 16, bytes.size) }
                if (rel + DATA > offset) { require(rel + DATA >= offset + aligned(sizes[index], 8)); shift += growth[index] }
            }
            le.putLong(rec + 8, rel + shift)
        }
        be.putLong(24, be.getLong(24) + growth.sum())
        return listOf(Edit(0, DATA, header)) + replacements.mapIndexed { i, t -> Edit(t.second, aligned(sizes[i],8), t.third.copyOf(aligned(t.third.size,8))) }
    }
}
