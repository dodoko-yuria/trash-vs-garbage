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
        val output = DungeonFontBundle.patch(source, dictionary)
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
