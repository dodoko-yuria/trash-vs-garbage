package app.trashvsgarbage.patches.dungeonsquad

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.floatSliderOption
import app.morphe.patcher.patch.patch

@Suppress("unused")
val dungeonTextSize = patch(
    name = "Dungeon Squad: Text size",
    description = "Adjust the BestTen-DOT TextMeshPro font scale independently of Russian localization. Original 0.76; previous compact size 0.56. Other font assets and scrolling are unchanged.",
    default = false,
) {
    compatibleWith(Compatibility(
        name = "Dungeon Squad",
        packageName = "com.GameCoaster.DungeonSquad",
        apkFileType = ApkFileType.APK,
        targets = listOf(AppTarget(version = "1.08.12", isExperimental = true)),
    ))
    dependsOn(dungeonBundleEdits)
    val scale = floatSliderOption(
        key = "fontScale",
        min = 0.40f,
        max = 1.00f,
        step = 0.01f,
        default = 0.56f,
        title = "Масштаб текста (BestTen-DOT)",
        description = "0,76 — исходный размер; 0,56 — прежний компактный вариант. Меньшее число уменьшает текст.",
        required = true,
    )
    execute {
        val value = scale.value ?: throw PatchException("Dungeon Squad: font scale is required")
        if (!value.isFinite() || value !in 0.40f..1.00f)
            throw PatchException("Dungeon Squad: invalid font scale")
        dungeonFontScale = value
    }
}
