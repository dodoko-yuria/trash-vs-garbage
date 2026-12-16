package app.trashvsgarbage.patches.dungeonsquad

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.patch

@Suppress("unused")
val dungeonRemoveLanguages = patch(
    name = "Dungeon Squad: Remove other languages",
    description = "Replace the other four language columns with Russian and hide their selection buttons and the main menu language shortcut. Preserves technical language slots and saved indices. Requires Russian language.",
    default = false,
) {
    compatibleWith(Compatibility(
        name = "Dungeon Squad",
        packageName = "com.GameCoaster.DungeonSquad",
        apkFileType = ApkFileType.APK,
        targets = listOf(AppTarget(version = "1.08.12", isExperimental = true)),
    ))
    dependsOn(dungeonRussianLocalization)
    execute {
        dungeonRussianOnly = true
    }
}
