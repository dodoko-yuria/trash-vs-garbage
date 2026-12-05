package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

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
