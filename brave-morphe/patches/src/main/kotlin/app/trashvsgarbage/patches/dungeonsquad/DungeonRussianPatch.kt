package app.trashvsgarbage.patches.dungeonsquad

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.listApkEntries
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceFile
import java.security.MessageDigest
import org.w3c.dom.Element

private const val GAME = "com.GameCoaster.DungeonSquad"
private const val BOOTSTRAP = "app.trashvsgarbage.extension.dungeonsquad.DungeonStartupProvider"
private const val NS = "http://schemas.android.com/apk/res/android"
private val originalBinaries = mapOf(
    "assets/bin/Data/Managed/Metadata/global-metadata.dat" to "1205518cd3c780c15425d38265eff926b6c52b600c0f3537540f4f2b88d7ee2d",
    "lib/arm64-v8a/libil2cpp.so" to "785184c56559c4069b666e4d7c579113f1b8a3b7e9a7784ccf69493d4d092de6",
    "lib/armeabi-v7a/libil2cpp.so" to "49e7de05628dab38e0b46a96ab3d6d3cbce7a82a7d124ee645627294b4a74097",
)

@Suppress("unused")
val dungeonRussianLocalization = patch(
    name = "Dungeon Squad: Russian language",
    description = "Experimental sixth language, full Russian dictionary and independent language selection. Includes Cyrillic font and SAF provider.",
    default = false,
) {
    compatibleWith(Compatibility(
        name = "Dungeon Squad",
        packageName = GAME,
        apkFileType = ApkFileType.APK,
        targets = listOf(AppTarget(version = "1.08.12", isExperimental = true)),
    ))
    dependsOn(dungeonDocumentsProvider, dungeonCyrillicFont)
    execute {
        // Native libraries are excluded from listDecodableFiles in Morphe 2.7.0.
        val existing = listApkEntries().toSet()
        originalBinaries.forEach { (path, expected) ->
            if (path !in existing) throw PatchException("Dungeon Squad: missing " + path)
            val digest = MessageDigest.getInstance("SHA-256")
            resourceFile(path).inputStream().use { input ->
                val buffer = ByteArray(65536)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
            if (hash != expected) throw PatchException("Dungeon Squad: incompatible binary " + path)
        }

        val payload = linkedMapOf("assets/tvg-dungeon-squad/ru.json" to "ru.json")
        for (abi in listOf("arm64-v8a", "armeabi-v7a"))
            for (library in listOf("libtvg_dungeon_localization.so", "libshadowhook.so", "libshadowhook_nothing.so"))
                payload["lib/$abi/$library"] = "$abi/$library"
        payload["assets/tvg-dungeon-squad/SHADOWHOOK-LICENSE"] = "SHADOWHOOK-LICENSE"

        // Validate the entire payload before staging any newly introduced file.
        val entries = payload.mapValues { (path, source) ->
            if (path in existing) throw PatchException("Dungeon Squad: refusing to replace " + path)
            DungeonFontBundle::class.java.getResourceAsStream("/tvg-dungeon-squad/$source")?.use { it.readBytes() }
                ?.takeIf { it.isNotEmpty() } ?: throw PatchException("Dungeon Squad: missing build payload " + source)
        }
        document("AndroidManifest.xml").use { doc ->
            val manifest = doc.documentElement
            if (manifest.getAttribute("package") != GAME) throw PatchException("Dungeon Squad: unexpected package")
            val app = manifest.getElementsByTagName("application").item(0) as? Element
                ?: throw PatchException("Dungeon Squad: missing application")
            val authority = "$GAME.tvg.dungeon.startup"
            val providers = app.getElementsByTagName("provider")
            for (i in 0 until providers.length) {
                val p = providers.item(i) as Element
                if (p.getAttributeNS(NS, "name") == BOOTSTRAP ||
                    authority in p.getAttributeNS(NS, "authorities").split(';'))
                    throw PatchException("Dungeon Squad: startup provider already registered")
            }
            entries.forEach { (path, bytes) ->
                val target = resourceFile(path, false)
                target.parentFile?.mkdirs()
                target.writeBytes(bytes)
            }
            app.appendChild(doc.createElement("provider").apply {
                setAttributeNS(NS, "android:name", BOOTSTRAP)
                setAttributeNS(NS, "android:authorities", authority)
                setAttributeNS(NS, "android:exported", "false")
                setAttributeNS(NS, "android:grantUriPermissions", "false")
            })
        }
    }
}
