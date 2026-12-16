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
        AppTarget(version = "159.0.8154.58", description = "Statically audited ARM64 target; Android runtime validation pending"),
        AppTarget(version = "159.0.8154.107", description = "Statically audited ARM64 target; Android runtime validation pending")
    )
)

/** Stable AndroidX descriptor and exact public preference parent field.
 * Each supported APK has a distinct parent; never infer a revision by
 * looking for the existence of an obfuscated class (names can be reused).
 */
private fun titaniumRevision(): Int {
    val parent = classDefBy("Landroidx/preference/Preference;").fields.single {
        it.name == "b0" && (it.accessFlags and 1) != 0
    }
    return when (parent.type) {
        "Lf7c;" -> 158
        "Lh7c;" -> 15958
        "Lj7c;" -> 159107
        else -> error("Unsupported Titanium preference parent: " + parent.type)
    }
}

internal fun isTitanium159(): Boolean = titaniumRevision() != 158

internal fun titaniumTargetVersion(): String = when (titaniumRevision()) {
    158 -> "158.0.8127.107"
    15958 -> "159.0.8154.58"
    159107 -> "159.0.8154.107"
    else -> error("Unsupported Titanium revision")
}

/** 159.0.8154.107 retains the audited .58 register layouts and resource IDs,
 * but obfuscates many classes under new names. Select the corresponding
 * descriptor (or smali reference) without changing the existing .158 path.
 */
internal fun titanium159Ref(previous: String, updated: String): String =
    if (titaniumRevision() == 159107) updated else previous
