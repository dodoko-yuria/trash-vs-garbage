package app.trashvsgarbage.patches.dungeonsquad

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.patch
import org.w3c.dom.Element

private const val PACKAGE = "com.GameCoaster.DungeonSquad"
private const val PROVIDER = "app.trashvsgarbage.extension.dungeonsquad.DungeonDocumentsProvider"
private const val ANDROID = "http://schemas.android.com/apk/res/android"

@Suppress("unused")
val dungeonDocumentsProvider = patch(
    name = "Dungeon Squad: Documents provider",
    description = "Expose four app-owned storage directories via SAF: android_data, android_obb, data, user_de_data. Read and write access.",
    default = false,
) {
    compatibleWith(Compatibility(
        name = "Dungeon Squad",
        packageName = PACKAGE,
        apkFileType = ApkFileType.APK,
        targets = listOf(AppTarget(version = "1.08.12", isExperimental = true)),
    ))
    extendWith("dungeon-squad-documents.mpe")
    execute {
        document("AndroidManifest.xml").use { doc ->
            val manifest = doc.documentElement
            if (manifest.getAttribute("package") != PACKAGE) throw PatchException("Unexpected Dungeon Squad package")
            val app = manifest.getElementsByTagName("application").item(0) as? Element
                ?: throw PatchException("Missing application element")
            val authority = "$PACKAGE.tvg.dungeon.documents"
            val providers = app.getElementsByTagName("provider")
            for (i in 0 until providers.length) {
                val p = providers.item(i) as Element
                if (p.getAttributeNS(ANDROID, "name") == PROVIDER ||
                    authority in p.getAttributeNS(ANDROID, "authorities").split(';'))
                    throw PatchException("Dungeon Squad DocumentsProvider already registered")
            }
            val provider = doc.createElement("provider").apply {
                setAttributeNS(ANDROID, "android:name", PROVIDER)
                setAttributeNS(ANDROID, "android:authorities", authority)
                setAttributeNS(ANDROID, "android:exported", "true")
                setAttributeNS(ANDROID, "android:grantUriPermissions", "true")
                setAttributeNS(ANDROID, "android:permission", "android.permission.MANAGE_DOCUMENTS")
            }
            val filter = doc.createElement("intent-filter")
            filter.appendChild(doc.createElement("action").apply {
                setAttributeNS(ANDROID, "android:name", "android.content.action.DOCUMENTS_PROVIDER")
            })
            provider.appendChild(filter)
            app.appendChild(provider)
        }
    }
}
