package app.trashvsgarbage.patches.dungeonsquad

import java.io.ByteArrayInputStream
import java.io.File
import java.util.Base64
import java.util.zip.ZipFile

fun main(args: Array<String>) {
    val bytes = File(args[0]).readBytes()
    val expected = File(args[1]).readLines().associate { line ->
        val i = line.indexOf('\t')
        line.substring(0, i) to String(Base64.getDecoder().decode(line.substring(i + 1)), Charsets.UTF_8)
    }
    fun parse(data: ByteArray) = DungeonDictionary.read(ByteArrayInputStream(data))
    val dictionary = parse(bytes)
    check(dictionary == expected && dictionary.size == 4064)
    fun reject(data: ByteArray) { check(runCatching { parse(data) }.isFailure) }
    reject(bytes.copyOf(bytes.size - 1))
    reject(bytes + byteArrayOf(0))
    reject(bytes.copyOf().also { it[0] = 0 })
    reject(bytes.copyOf().also { it[7] = 0 })
    reject(bytes.copyOf().also { it[8] = 127 })
    reject(bytes.copyOf().also { it[12] = 0xff.toByte() })
    // Replace the second key with the first, adjusting its encoded length.
    val buffer = java.nio.ByteBuffer.wrap(bytes)
    val firstLength = buffer.getInt(8)
    val valueOffset = 12 + firstLength
    val secondOffset = valueOffset + 4 + buffer.getInt(valueOffset)
    val secondLength = buffer.getInt(secondOffset)
    reject(bytes.copyOfRange(0, secondOffset) + bytes.copyOfRange(8, 12 + firstLength) +
        bytes.copyOfRange(secondOffset + 4 + secondLength, bytes.size))
    println("Dictionary resource: 4064 entries match; malformed inputs rejected")
    if (args.size == 4) {
        val source = ZipFile(args[2]).use { z -> z.getInputStream(z.getEntry("assets/bin/Data/data.unity3d")).use { it.readBytes() } }
        val metadata = ZipFile(args[2]).use { z -> z.getInputStream(z.getEntry("assets/bin/Data/Managed/Metadata/global-metadata.dat")).use { it.readBytes() } }
        val newMetadata = DungeonEnglishTable.patchMetadata(metadata)
        val oldHeader = java.nio.ByteBuffer.wrap(metadata).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val newHeader = java.nio.ByteBuffer.wrap(newMetadata).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val literalIds = setOf(1355,3034,3098,4019,4260,5139,6497,6609,8800)
        val literalTable = oldHeader.getInt(8)
        val pool = oldHeader.getInt(16)
        val poolSize = oldHeader.getInt(20)
        check(newHeader.getInt(16) == metadata.size)
        check(newMetadata.copyOfRange(metadata.size, metadata.size + poolSize).contentEquals(metadata.copyOfRange(pool,pool+poolSize)))
        for (i in 0 until oldHeader.getInt(12) / 8) {
            val entry = literalTable + i*8
            if (i !in literalIds) {
                check(oldHeader.getLong(entry) == newHeader.getLong(entry))
            } else {
                check(newHeader.getInt(entry+4) >= poolSize)
            }
        }
        val masked = newMetadata.copyOf(metadata.size)
        for (i in literalIds) metadata.copyInto(masked, literalTable+i*8, literalTable+i*8, literalTable+i*8+8)
        metadata.copyInto(masked,16,16,24)
        check(masked.contentEquals(metadata))
        println("IL2CPP: nine literal records updated; all other original bytes preserved")
        val output = DungeonFontBundle.patch(source, dictionary)
        File(args[3] + ".basic").writeBytes(DungeonFontBundle.patch(source, dictionary, extraTranslation = false))
        File(args[3] + ".russian-only").writeBytes(DungeonFontBundle.patch(source, dictionary, extraTranslation = false, russianOnly = true))
        File(args[3] + ".russian-only-extra").writeBytes(DungeonFontBundle.patch(source, dictionary, russianOnly = true))
        File(args[3] + ".compact").writeBytes(DungeonFontBundle.patch(source, dictionary, 0.56f))
        File(args[3] + ".size-only").writeBytes(DungeonFontBundle.patch(source, fontScale = 0.50f))
        check(DungeonFontBundle.patch(source, fontScale = 0.76f).contentEquals(source))
        for (invalid in listOf(Float.NaN, 0.39f, 1.01f)) {
            check(runCatching { DungeonFontBundle.patch(source, fontScale = invalid) }.isFailure)
        }
        File(args[3]).writeBytes(output)
        println("UnityFS rewrite: ${source.size} -> ${output.size} bytes")
    }
}
