package app.trashvsgarbage.patches.dungeonsquad

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile

@Suppress("unused")
val dungeonCyrillicFont = patch(
    name = "Dungeon Squad: Cyrillic font fallback",
    description = "Enable dynamic BestTen-DOT fallback in TextMeshPro without replacing existing fonts. Experimental; does not translate text by itself.",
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
            DungeonFontBundle.patch(bundle.readBytes())
        } catch (e: IllegalArgumentException) {
            throw PatchException("Dungeon Squad font patch refused: " + e.message)
        }
        // The entire replacement is prepared and validated before the staged asset is written.
        bundle.writeBytes(modified)
        println("Dungeon Squad: TMP fallback added, BestTen-DOT multi-atlas enabled")
    }
}
