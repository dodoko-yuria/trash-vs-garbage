package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x

private const val P3A = "brave.p3a.enabled"
private const val PING = "brave.stats.reporting_enabled"
private const val WDP = "brave.web_discovery_enabled"
private const val SHARED = "Lorg/chromium/base/shared_preferences/SharedPreferencesManager;"
private const val CRASH_CONSENT = "Chrome.Privacy.UsageAndCrashReportingPermittedByUser"

private fun installLocalTelemetryDefaults() {
    val callback = method(PROFILE_MANAGER, "onProfileAdded", "V", listOf(PROFILE))
    check(checkNotNull(callback.implementation).registerCount == 3 &&
        (callback.accessFlags and 8) != 0)
    val clazz = mutableClassDefBy(PROFILE_MANAGER)
    val name = "tvgDisableLocalTelemetry"
    check(clazz.methods.none { it.name == name })
    val helper = MutableMethod(ImmutableMethod(
        PROFILE_MANAGER, name, emptyList(), "V", 0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(3, listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())
    ))
    val writes = listOf(P3A, PING).mapIndexed { i, key ->
        """
        const-string v1, "$key"
        invoke-virtual {v0, v1}, $PREFS->e(Ljava/lang/String;)Z
        move-result v2
        if-nez v2, :skip_$i
        invoke-virtual {v0, v1}, $PREFS->b(Ljava/lang/String;)Z
        move-result v2
        if-eqz v2, :skip_$i
        const/4 v2, 0x0
        invoke-virtual {v0, v1, v2}, $PREFS->f(Ljava/lang/String;Z)V
        :skip_$i
        nop
        """.trimIndent()
    }.joinToString("\n")
    helper.addInstructionsWithLabels(0, """
        invoke-static {}, Ldb2;->a()$PREFS
        move-result-object v0
        if-eqz v0, :shared
        $writes
        :shared
        sget-object v0, $SHARED->a:$SHARED
        if-eqz v0, :done
        const-string v1, "$CRASH_CONSENT"
        const/4 v2, 0x0
        invoke-virtual {v0, v1, v2}, $SHARED->k(Ljava/lang/String;Z)V
        :done
        nop
    """.trimIndent())
    check(clazz.methods.add(helper))
    callback.addInstructions(0, "invoke-static {}, $PROFILE_MANAGER->$name()V")
}

@Suppress("unused")
val disableBraveTelemetry = patch(
    name = "Disable telemetry preferences",
    description = "Disables P3A, daily usage ping, Web Discovery and crash consent/uploads. Combine with Kveld Block Telemetry for native endpoint blocking.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val consent = method("Lp6f;", "c", "Z", emptyList(), CRASH_CONSENT)
        val setter = method("Lcal;", "a", "V", listOf("I", "Z"), CRASH_CONSENT)
        val shared = method(SHARED, "k", "V", listOf("Ljava/lang/String;", "Z"))
        val upload = method("Lorg/chromium/chrome/browser/crash/MinidumpUploadServiceImpl;",
            "tryUploadCrashDumpWithLocalId", "V", listOf("Ljava/lang/String;"))
        val job = method("Lorg/chromium/chrome/browser/crash/ChromeMinidumpUploadJobService;",
            "onStartJob", "Z", listOf("Landroid/app/job/JobParameters;"))
        check(checkNotNull(setter.implementation).registerCount == 5 &&
            (setter.accessFlags and 8) != 0 && checkNotNull(shared.implementation).registerCount == 3 &&
            (shared.accessFlags and 8) == 0)
        preventPrefEnable(listOf(P3A, PING, WDP))
        consent.forceBoolean(false)
        setter.addInstructions(0, "const/4 p1, 0x0")
        // p2 is the incoming boolean. When true, use it for the comparison,
        // then restore the boolean type and value before entering original code.
        shared.addInstructionsWithLabels(0, """
            if-eqz p2, :original
            const-string p2, "$CRASH_CONSENT"
            invoke-virtual {p2, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
            move-result p2
            xor-int/lit8 p2, p2, 0x1
        """.trimIndent(), ExternalLabel("original", 0))
        upload.addInstructions(0, "return-void")
        job.forceBoolean(false)
        installProfileDefaults("tvgDisableWebDiscovery", listOf(WDP to false))
        installLocalTelemetryDefaults()
        hidePreferenceKeys(listOf(
            "send_p3a_analytics", "brave_stats_usage_ping", "send_crash_reports",
            "send_web_discovery", "web_discovery_project_switch",
            "usage_and_crash_reports", "usage_stats_reporting"
        ))
        println("[Disable telemetry preferences] Local-state/profile defaults, consent and uploads guarded")
    }
}
