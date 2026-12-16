package app.trashvsgarbage.patches.dungeonsquad

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile

// Morphe runs shared dependencies once, then finalizes in reverse execution order.
// Reset per patching session, collect requests from visible patches, and rewrite the
// original bundle once. No two patches independently overwrite the same file.
internal var dungeonTranslation: Map<String, String>? = null
internal var dungeonFontScale: Float? = null
internal var dungeonExtraTranslation = false
internal var dungeonRussianOnly = false

internal val dungeonBundleEdits = patch(default = false) {
    execute {
        dungeonTranslation = null
        dungeonFontScale = null
        dungeonExtraTranslation = false
        dungeonRussianOnly = false
    }
    finalize {
        val translation = dungeonTranslation
        val scale = dungeonFontScale
        try {
            require(!dungeonRussianOnly || translation != null) { "Russian-only requires Russian localization" }
            if (translation != null || scale != null) {
                val bundle = resourceFile("assets/bin/Data/data.unity3d")
                if (!bundle.isFile || bundle.length() != 33095523L)
                    throw PatchException("Dungeon Squad: missing or unsupported original UnityFS bundle")
                val modified = try {
                    DungeonFontBundle.patch(bundle.readBytes(), translation, scale,
                        extraTranslation = dungeonExtraTranslation, russianOnly = dungeonRussianOnly)
                } catch (e: Exception) {
                    throw PatchException("Dungeon Squad resource patch refused: " + e.message, e)
                }
                val metadata = if (translation != null && dungeonExtraTranslation)
                    resourceFile("assets/bin/Data/Managed/Metadata/global-metadata.dat") else null
                val modifiedMetadata = metadata?.let {
                    if (!it.isFile) throw PatchException("Dungeon Squad: missing IL2CPP metadata")
                    try {
                        DungeonEnglishTable.patchMetadata(it.readBytes())
                    } catch (e: Exception) {
                        throw PatchException("Dungeon Squad IL2CPP metadata refused: " + e.message, e)
                    }
                }
                bundle.writeBytes(modified)
                if (metadata != null && modifiedMetadata != null) metadata.writeBytes(modifiedMetadata)
                println("Dungeon Squad: UnityFS edits applied; Russian=" + (translation != null) + ", font scale=" + (scale ?: 0.76f))
            }
        } finally {
            dungeonTranslation = null
            dungeonFontScale = null
            dungeonExtraTranslation = false
            dungeonRussianOnly = false
        }
    }
}
