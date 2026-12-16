package app.trashvsgarbage.patches.dungeonsquad

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/** Version-pinned UnityFS edit; retains the original compressed blocks outside changed ranges. */
internal object DungeonFontBundle {
    private const val ORIGINAL_SIZE = 33095523
    private const val ORIGINAL_SHA = "46ae7cfb7320e333ca2ec117cf7c95dc38be821a6c3878ed08c2582a4cbab3cd"
    private const val RES_SHA = "9fbecd17b60b936ec84972b0afd3d975463012aecb1dd0cce77584616cd1f8a2"
    private const val BEST_TEN_OFFSET = 73786176
    private const val MULTI_ATLAS = 0x87b4
    private const val FACE_SCALE = 0xa8
    private const val SETTINGS_OFFSET = 316024
    private const val SETTINGS_SIZE = 272
    private const val FALLBACK_COUNT = 0x98
    private const val OBJECT_TABLE = 2184
    private const val OBJECT_COUNT = 1318
    private const val SETTINGS_RECORD = 24168
    private const val DATA_OFFSET = 34544
    private const val GROWTH = 16 // PPtr: 12 bytes, plus 4 bytes for 8-byte object alignment.
    private const val BLOCK_SIZE = 131072
    private data class Block(val offset: Int, val packed: Int, val size: Int, val flags: Int, var input: Int = 0)
    private data class Node(val offset: Int, val size: Int, val flags: Int, val name: String)
    private data class Piece(val bytes: ByteArray, val from: Int, val packed: Int, val size: Int, val flags: Int)

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
    private fun align16(n: Int) = (n + 15) and -16
    private fun ByteBuffer.cstring(): String {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = get().toInt() and 255
            if (b == 0) return out.toString("UTF-8")
            require(out.size() < 4096) { "Invalid UnityFS string" }
            out.write(b)
        }
    }
    private fun DataOutputStream.cstring(s: String) { write(s.toByteArray(Charsets.UTF_8)); writeByte(0) }

    // Raw LZ4 block decoding (UnityFS modes 2/3). Bounds checked; overlapping matches copy byte by byte.
    internal fun decodeLz4(input: ByteArray, from: Int, count: Int, size: Int): ByteArray {
        require(size in 0..(2 * 1024 * 1024) && from >= 0 && count >= 0 && from <= input.size - count)
        val output = ByteArray(size)
        var ip = from; val end = from + count; var op = 0
        fun next(): Int { require(ip < end) { "Truncated LZ4" }; return input[ip++].toInt() and 255 }
        fun extended(n: Int): Int {
            var len = n
            if (n == 15) do { val b = next(); require(len <= size - b) { "LZ4 length overflow" }; len += b } while (b == 255)
            return len
        }
        while (ip < end) {
            val token = next(); val literals = extended(token ushr 4)
            require(literals <= end - ip && literals <= size - op) { "Invalid LZ4 literals" }
            input.copyInto(output, op, ip, ip + literals); ip += literals; op += literals
            if (ip == end) break
            val distance = next() or (next() shl 8)
            val match = extended(token and 15) + 4
            require(distance in 1..op && match <= size - op) { "Invalid LZ4 match" }
            repeat(match) { output[op] = output[op - distance]; op++ }
        }
        require(ip == end && op == size) { "LZ4 output length mismatch" }
        return output
    }

    private fun patchSettings(source: ByteArray): ByteArray {
        require(source.size == 384632 && sha(source) == RES_SHA) { "Unexpected resources.assets" }
        val old = ByteBuffer.wrap(source).order(ByteOrder.LITTLE_ENDIAN)
        require(old.getInt(SETTINGS_OFFSET + FALLBACK_COUNT) == 0)
        require(old.getInt(SETTINGS_OFFSET + 0x50) == 3 && old.getLong(SETTINGS_OFFSET + 0x54) == 14546L)
        require(old.getLong(SETTINGS_RECORD) == 917L && old.getLong(SETTINGS_RECORD + 8) == (SETTINGS_OFFSET - DATA_OFFSET).toLong() && old.getInt(SETTINGS_RECORD + 16) == SETTINGS_SIZE)
        val insert = SETTINGS_OFFSET + FALLBACK_COUNT + 4
        val result = ByteArray(source.size + GROWTH)
        source.copyInto(result, 0, 0, insert)
        source.copyInto(result, insert + 12, insert, SETTINGS_OFFSET + SETTINGS_SIZE)
        source.copyInto(result, SETTINGS_OFFSET + SETTINGS_SIZE + GROWTH, SETTINGS_OFFSET + SETTINGS_SIZE, source.size)
        val out = ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(SETTINGS_OFFSET + FALLBACK_COUNT, 1)
        out.putInt(insert, 3) // Existing external file reference to sharedassets0.assets.
        out.putLong(insert + 4, 14545L) // BestTen-DOT SDF.
        out.putInt(SETTINGS_RECORD + 16, SETTINGS_SIZE + 12)
        for (i in 0 until OBJECT_COUNT) {
            val rec = OBJECT_TABLE + i * 24
            val rel = old.getLong(rec + 8)
            if (rel > SETTINGS_OFFSET - DATA_OFFSET) out.putLong(rec + 8, rel + GROWTH)
        }
        out.order(ByteOrder.BIG_ENDIAN).putLong(24, result.size.toLong())
        return result
    }

    fun patch(input: ByteArray, translations: Map<String, String>? = null, fontScale: Float? = null, enableCyrillic: Boolean = translations != null, extraTranslation: Boolean = true, russianOnly: Boolean = false): ByteArray {
        require(input.size == ORIGINAL_SIZE && sha(input) == ORIGINAL_SHA) { "Unsupported Dungeon Squad Unity bundle (expected exact 1.08.12 input)" }
        val header = ByteBuffer.wrap(input)
        require(header.cstring() == "UnityFS" && header.int == 8)
        require(header.cstring() == "5.x.x" && header.cstring() == "2021.3.45f1")
        val sizeField = header.position()
        require(header.long == input.size.toLong())
        val packedInfo = header.int; val rawInfo = header.int; val flags = header.int
        require(flags == 0x243 && packedInfo == 4301 && rawInfo == 12141)
        val infoStart = align16(header.position())
        val info = ByteBuffer.wrap(decodeLz4(input, infoStart, packedInfo, rawInfo))
        val hash = ByteArray(16).also { info.get(it) }; require(hash.all { it == 0.toByte() })
        val blockCount = info.int; require(blockCount == 1151)
        var offset = 0; var inputOffset = align16(infoStart + packedInfo)
        val blocks = List(blockCount) {
            val size = info.int; val packed = info.int; val mode = info.short.toInt() and 65535
            require(size in 1..BLOCK_SIZE && packed > 0 && mode == 3 && inputOffset <= input.size - packed)
            Block(offset, packed, size, mode, inputOffset).also { offset += size; inputOffset += packed }
        }
        require(inputOffset == input.size)
        val nodeCount = info.int; require(nodeCount == 15)
        val nodes = List(nodeCount) { Node(info.long.toInt(), info.long.toInt(), info.int, info.cstring()) }
        require(!info.hasRemaining() && nodes.zipWithNext().all { (a,b) -> a.offset + a.size == b.offset } && nodes.last().offset + nodes.last().size == offset)
        val shared = nodes.single { it.name == "sharedassets0.assets" }
        val resources = nodes.single { it.name == "resources.assets" }
        require(shared.offset == 1467192 && shared.size == 75078672 && resources.offset == 149306576)
        data class Edit(val offset: Int, val size: Int, val bytes: ByteArray)
        fun blockAt(position: Int) = blocks.indexOfFirst { position in it.offset until it.offset + it.size }.also { require(it >= 0) }
        fun read(start: Int, count: Int): ByteArray {
            require(count > 0 && start >= 0 && start <= offset - count)
            val result = ByteArray(count)
            for (i in blockAt(start)..blockAt(start + count - 1)) {
                val block = blocks[i]
                val plain = decodeLz4(input, block.input, block.packed, block.size)
                val from = maxOf(start, block.offset); val to = minOf(start + count, block.offset + block.size)
                plain.copyInto(result, from - start, from - block.offset, to - block.offset)
            }
            return result
        }
        require(fontScale == null || (fontScale.isFinite() && fontScale in 0.40f..1.00f)) { "Invalid font scale" }
        require(!russianOnly || translations != null) { "Russian-only requires dictionary" }
        require(translations == null || enableCyrillic) { "Russian requires Cyrillic fallback" }
        val edits = mutableListOf<Edit>()
        if (enableCyrillic) {
            val fontFlag = shared.offset + BEST_TEN_OFFSET + MULTI_ATLAS
            require(read(fontFlag, 1)[0] == 0.toByte())
            edits.add(Edit(fontFlag, 1, byteArrayOf(1)))
            edits.add(Edit(resources.offset, resources.size, patchSettings(read(resources.offset, resources.size))))
        }
        if (fontScale != null) {
            val scaleOffset = shared.offset + BEST_TEN_OFFSET + FACE_SCALE
            require(ByteBuffer.wrap(read(scaleOffset, 4)).order(ByteOrder.LITTLE_ENDIAN).float == 0.76f)
            if (fontScale != 0.76f) {
                val scale = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(fontScale).array()
                edits.add(Edit(scaleOffset, 4, scale))
            }
        }
        if (translations != null) {
            for (edit in DungeonEnglishTable.edits({ start, count -> read(shared.offset + start, count) }, translations, extraTranslation, russianOnly)) {
                edits.add(Edit(shared.offset + edit.offset, edit.size, edit.bytes))
            }
        }
        if (translations != null && (extraTranslation || russianOnly)) {
            for (scene in nodes.filter { it.name in setOf("level0", "level1", "level2") }) {
                for (edit in DungeonEnglishTable.sceneEdits(scene.name, extraTranslation, russianOnly) { start, count -> read(scene.offset + start, count) }) {
                    edits.add(Edit(scene.offset + edit.offset, edit.size, edit.bytes))
                }
            }
        }
        if (edits.isEmpty()) return input
        edits.sortBy { it.offset }
        require(edits.zipWithNext().all { (a,b) -> a.offset + a.size <= b.offset })
        val pieces = ArrayList<Piece>(blocks.size + 8)
        var index = 0; var ei = 0
        while (index < blocks.size) {
            if (ei >= edits.size || blockAt(edits[ei].offset) > index) {
                val block = blocks[index++]
                pieces.add(Piece(input, block.input, block.packed, block.size, block.flags))
                continue
            }
            val start = blocks[index].offset
            var last = blockAt(edits[ei].offset + edits[ei].size - 1)
            var endEdit = ei + 1
            while (endEdit < edits.size && blockAt(edits[endEdit].offset) <= last) {
                last = maxOf(last, blockAt(edits[endEdit].offset + edits[endEdit].size - 1)); endEdit++
            }
            val end = blocks[last].offset + blocks[last].size
            val region = read(start, end - start)
            val out = ByteArrayOutputStream(region.size + edits.subList(ei,endEdit).sumOf { it.bytes.size - it.size }.coerceAtLeast(0))
            var previous = start
            while (ei < endEdit) {
                val edit = edits[ei++]
                out.write(region, previous - start, edit.offset - previous)
                out.write(edit.bytes)
                previous = edit.offset + edit.size
            }
            out.write(region, previous - start, end - previous)
            val grown = out.toByteArray()
            var pos = 0
            while (pos < grown.size) { val n = minOf(BLOCK_SIZE, grown.size - pos); pieces.add(Piece(grown, pos, n, n, 0)); pos += n }
            index = last + 1
        }
        val directory = ByteArrayOutputStream().also { bytes -> DataOutputStream(bytes).use { out ->
            out.write(hash); out.writeInt(pieces.size)
            for (p in pieces) { out.writeInt(p.size); out.writeInt(p.packed); out.writeShort(p.flags) }
            out.writeInt(nodes.size)
            for (node in nodes) {
                out.writeLong(node.offset.toLong() + edits.filter { it.offset < node.offset }.sumOf { it.bytes.size - it.size })
                out.writeLong(node.size.toLong() + edits.filter { it.offset in node.offset until node.offset + node.size }.sumOf { it.bytes.size - it.size })
                out.writeInt(node.flags); out.cstring(node.name)
            }
        } }.toByteArray()
        val dataStart = align16(infoStart + directory.size)
        val outputSize = dataStart + pieces.sumOf { it.packed }
        val result = ByteArray(outputSize)
        input.copyInto(result, 0, 0, infoStart)
        ByteBuffer.wrap(result).position(sizeField).putLong(outputSize.toLong()).putInt(directory.size).putInt(directory.size).putInt(flags and 63.inv())
        directory.copyInto(result, infoStart)
        var pos = dataStart
        for (p in pieces) { p.bytes.copyInto(result, pos, p.from, p.from + p.packed); pos += p.packed }
        require(pos == result.size)
        return result
    }
}
