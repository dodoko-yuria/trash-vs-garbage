package app.trashvsgarbage.patches.dungeonsquad
import java.io.File
import java.util.zip.ZipFile
fun main(args: Array<String>) {
    val source = ZipFile(args[0]).use { zip -> zip.getInputStream(zip.getEntry("assets/bin/Data/data.unity3d")).use { it.readBytes() } }
    val result = DungeonFontBundle.patch(source, enableCyrillic = true)
    check(runCatching { DungeonFontBundle.patch(result) }.isFailure)
    check(runCatching { DungeonFontBundle.patch(source.copyOf().also { it[100] = 0 }) }.isFailure)
    check(runCatching { DungeonFontBundle.decodeLz4(byteArrayOf(0,0,0),0,3,4) }.isFailure)
    File(args[1]).writeBytes(result)
    println("UnityFS patched: ${source.size} -> ${result.size} bytes; invalid input rejected")
}
