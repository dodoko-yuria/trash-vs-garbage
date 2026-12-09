package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.classDefBy

private const val TITANIUM_PACKAGE = "io.github.jqssun.helium"

/** Supported original ARM64 targets for the version-specific Titanium patches. */
internal val titaniumCompatibility158And159 = Compatibility(
    name = "Titanium Browser",
    packageName = TITANIUM_PACKAGE,
    apkFileType = ApkFileType.APK,
    targets = listOf(
        AppTarget(version = "158.0.8127.107", description = "Audited ARM64 target"),
        AppTarget(version = "159.0.8154.58", description = "Statically audited ARM64 target; Android runtime validation pending")
    )
)

/** Stable AndroidX descriptor, exact public parent field on both audited DEXes.
 * Fail closed rather than choosing an obfuscated descriptor by guesswork. */
internal fun isTitanium159(): Boolean {
    val parent = classDefBy("Landroidx/preference/Preference;").fields.single {
        it.name == "b0" && (it.accessFlags and 1) != 0
    }
    return when (parent.type) {
        "Lf7c;" -> false
        "Lh7c;" -> true
        else -> error("Unsupported Titanium preference parent: " + parent.type)
    }
}
