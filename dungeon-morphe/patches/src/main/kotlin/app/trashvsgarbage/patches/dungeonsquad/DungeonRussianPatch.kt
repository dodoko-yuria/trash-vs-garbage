package app.trashvsgarbage.patches.dungeonsquad

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.booleanOption

// The editable JSON is compiled to UTF-8 records during the patchset build.
private fun russianDictionary(): Map<String, String> {
    val stream = DungeonFontBundle::class.java.getResourceAsStream("/tvg-dungeon-squad/ru.bin")
        ?: throw PatchException("Dungeon Squad: missing Russian dictionary")
    return DungeonDictionary.read(stream)
}

@Suppress("unused")
val dungeonRussianLocalization = patch(
    name = "Dungeon Squad: Russian language",
    description = "Replace English with Russian (4,064 translated strings), rename the original language button and enable Cyrillic font fallback. Text size is unchanged unless the separate Text size patch is enabled. Optional extra translation affects shared UI and loading messages in all languages; the four other tables remain unchanged unless Russian-only is enabled.",
    default = false,
) {
    compatibleWith(Compatibility(
        name = "Dungeon Squad",
        packageName = "com.GameCoaster.DungeonSquad",
        apkFileType = ApkFileType.APK,
        targets = listOf(AppTarget(version = "1.08.12", isExperimental = true)),
    ))
    dependsOn(dungeonBundleEdits)
    val extra = booleanOption(
        key = "extraTranslation",
        default = true,
        title = "Дополнительный перевод",
        description = "Перевод общих надписей Unity и строк IL2CPP. Эти надписи не зависят от выбранного языка.",
        required = true,
    )
    execute {
        dungeonExtraTranslation = extra.value ?: true
        dungeonTranslation = try {
            russianDictionary()
        } catch (e: Exception) {
            throw PatchException("Dungeon Squad dictionary refused: " + e.message, e)
        }
    }
}
