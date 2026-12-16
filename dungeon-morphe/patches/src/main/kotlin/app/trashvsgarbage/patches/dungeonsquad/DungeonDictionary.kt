package app.trashvsgarbage.patches.dungeonsquad

import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Read the build-generated flat dictionary without any external runtime libraries. */
internal object DungeonDictionary {
    private const val MAGIC = 0x44535231 // DSR1
    private const val COUNT = 4064
    private const val MAX_BYTES = 2 * 1024 * 1024

    fun read(stream: InputStream): Map<String, String> = DataInputStream(stream.buffered()).use { input ->
        require(input.readInt() == MAGIC && input.readInt() == COUNT) { "Invalid dictionary header" }
        var remaining = MAX_BYTES - 8
        fun string(limit: Int): String {
            require(remaining >= 4) { "Dictionary size limit exceeded" }
            val size = input.readInt()
            remaining -= 4
            require(size in 1..limit && size <= remaining) { "Invalid dictionary string length" }
            remaining -= size
            val bytes = ByteArray(size)
            input.readFully(bytes)
            return Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString().also {
                    require('\u0000' !in it && it.isNotBlank()) { "Invalid dictionary string" }
                }
        }
        val result = LinkedHashMap<String, String>(COUNT * 2)
        repeat(COUNT) {
            val key = string(128)
            val value = string(65536)
            require(result.put(key, value) == null) { "Duplicate localization key: $key" }
        }
        require(input.read() == -1) { "Trailing dictionary data" }
        result
    }
}
