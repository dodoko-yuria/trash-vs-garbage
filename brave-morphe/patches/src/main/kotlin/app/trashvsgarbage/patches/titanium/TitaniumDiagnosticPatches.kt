package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.patch
import org.w3c.dom.Element

private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
private const val TITANIUM_PACKAGE = "io.github.jqssun.helium"

internal val titaniumCompatibility = Compatibility(
    name = "Titanium Browser",
    packageName = TITANIUM_PACKAGE,
    apkFileType = ApkFileType.APK,
    targets = listOf(AppTarget(
        version = "158.0.8127.107",
        description = "Statically audited Titanium 158.0.8127.107 ARM64; runtime validation pending"
    ))
)

/**
 * Baseline experiment: change only the application label in the manifest.
 * No DEX hooks, native extraction changes, permissions, package rename,
 * or Brave dependencies. Some launcher activities may override the label.
 */
@Suppress("unused")
val titaniumRepackDiagnostic = patch(
    name = "Titanium: Test manifest repack",
    description = "Experimental. Changes the application label to Titanium TVG test. Enable alone to test whether a Morphe-repacked APK starts.",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    execute {
        document("AndroidManifest.xml").use { doc ->
            check(doc.documentElement.getAttribute("package") == TITANIUM_PACKAGE) {
                "Unexpected Titanium manifest package"
            }
            val app = doc.getElementsByTagName("application").item(0) as? Element
                ?: error("Missing application in Titanium manifest")
            app.setAttributeNS(ANDROID_NS, "android:label", "Titanium TVG test")
        }
    }
}

/**
 * Independent alternative to isolate installation-time native extraction.
 * Never changes the native library contents. Not a confirmed SIGILL fix.
 * Test on a fresh original APK, with every other patch disabled.
 */
@Suppress("unused")
val titaniumNativeExtractionDiagnostic = patch(
    name = "Titanium: Test native extraction",
    description = "Experimental. Sets extractNativeLibs to true. Test separately if the baseline repack crashes. Does not modify native libraries.",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    execute {
        document("AndroidManifest.xml").use { doc ->
            check(doc.documentElement.getAttribute("package") == TITANIUM_PACKAGE) {
                "Unexpected Titanium manifest package"
            }
            val app = doc.getElementsByTagName("application").item(0) as? Element
                ?: error("Missing application in Titanium manifest")
            app.setAttributeNS(ANDROID_NS, "android:extractNativeLibs", "true")
        }
    }
}
