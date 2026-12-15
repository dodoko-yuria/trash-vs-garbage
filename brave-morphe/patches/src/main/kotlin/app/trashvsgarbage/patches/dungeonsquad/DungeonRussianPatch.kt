package app.trashvsgarbage.patches.dungeonsquad

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile

// The editable JSON is compiled to UTF-8 records during the patchset build.
private fun russianDictionary(): Map<String, String> {
    val stream = DungeonFontBundle::class.java.getResourceAsStream("/tvg-dungeon-squad/ru.bin")
        ?: throw PatchException("Dungeon Squad: missing Russian dictionary")
    return DungeonDictionary.read(stream)
}

@Suppress("unused")
val dungeonRussianLocalization = patch(
    name = "Dungeon Squad: Russian language",
    description = "Replace English with Russian (4,064 translated strings), rename the original language button and enable Cyrillic font fallback. Other four languages are preserved.",
    default = false,
) {
    compatibleWith(Compatibility(
        name = "Dungeon Squad",
        packageName = "com.GameCoaster.DungeonSquad",
        apkFileType = ApkFileType.APK,
        targets = listOf(AppTarget(version = "1.08.12", isExperimental = true)),
    ))
    execute {
        val bundle = resourceFile("assets/bin/Data/data.unity3d")
        if (!bundle.isFile || bundle.length() != 33095523L)
            throw PatchException("Dungeon Squad: missing or unsupported original UnityFS bundle")
        val modified = try {
            DungeonFontBundle.patch(bundle.readBytes(), russianDictionary())
        } catch (e: Exception) {
            throw PatchException("Dungeon Squad Russian resource patch refused: " + e.message)
        }
        bundle.writeBytes(modified)
        println("Dungeon Squad: English replaced with Russian; 4064 strings, language button and TMP fallback")
    }
}
