package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x

private const val P3A = "brave.p3a.enabled"
private const val PING = "brave.stats.reporting_enabled"
private const val WDP = "brave.web_discovery_enabled"
private const val SHARED = "Lorg/chromium/base/shared_preferences/SharedPreferencesManager;"
private const val CRASH_CONSENT = "Chrome.Privacy.UsageAndCrashReportingPermittedByUser"

/** Native local state owns P3A and daily ping; Web Discovery is profile-scoped. */
private fun installLocalTelemetryDefaults() {
    val callback = method(PROFILE_MANAGER, "onProfileAdded", "V", listOf(PROFILE))
    check(checkNotNull(callback.implementation).registerCount == 3 &&
        (callback.accessFlags and 0x8) != 0)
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
        if-nez v2, :local_done_$i
        invoke-virtual {v0, v1}, $PREFS->b(Ljava/lang/String;)Z
        move-result v2
        if-eqz v2, :local_done_$i
        const/4 v2, 0x0
        invoke-virtual {v0, v1, v2}, $PREFS->f(Ljava/lang/String;Z)V
        :local_done_$i
        nop
        """.trimIndent()
    }.joinToString("\n")
    helper.addInstructionsWithLabels(0, """
        invoke-static {}, Ldb2;->a()$PREFS
        move-result-object v0
        if-eqz v0, :shared
        $writes
        :shared
        invoke-static {}, Lorg/chromium/chrome/browser/preferences/ChromeSharedPreferences;->getInstance()$SHARED
        move-result-object v0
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
    description = "Turns off P3A, daily usage ping, Web Discovery and crash consent; prevents Java re-enabling and crash uploads. Use Kveld Block Telemetry for native endpoint blocking.",
    default = true
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val setter = method(PREFS, "f", "V", listOf("Ljava/lang/String;", "Z"))
        val consent = method("Lp6f;", "c", "Z", emptyList(), CRASH_CONSENT)
        val consentSetter = method("Lcal;", "a", "V", listOf("I", "Z"), CRASH_CONSENT)
        val crashUpload = method(
            "Lorg/chromium/chrome/browser/crash/MinidumpUploadServiceImpl;",
            "tryUploadCrashDumpWithLocalId", "V", listOf("Ljava/lang/String;")
        )
        val crashJob = method(
            "Lorg/chromium/chrome/browser/crash/ChromeMinidumpUploadJobService;",
            "onStartJob", "Z", listOf("Landroid/app/job/JobParameters;")
        )
        check(checkNotNull(setter.implementation).registerCount == 5 &&
            checkNotNull(consentSetter.implementation).registerCount == 5)
        // Write the real pref value, not just a false return from its UI getter.
        // Match only the three known telemetry keys; unrelated preferences are untouched.
        val tests = listOf(P3A, PING, WDP).joinToString("\n") { key ->
            """
            const-string v0, "$key"
            invoke-virtual {v0, p1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
            move-result v0
            if-nez v0, :force_off
            """.trimIndent()
        }
        setter.addInstructionsWithLabels(0, """
            $tests
            goto :original
            :force_off
            const/4 p2, 0x0
        """.trimIndent(), ExternalLabel("original", 0))
        consent.forceBoolean(false)
        consentSetter.addInstructions(0, "const/4 p1, 0x0")
        // These entry guards are compatible with Kveld's identical early-return hooks.
        // Do not touch libchrome.so or duplicate its offset-based endpoint rewrite.
        crashUpload.addInstructions(0, "return-void")
        crashJob.forceBoolean(false)

        installProfileDefaults("tvgDisableWebDiscovery", listOf(WDP to false))
        installLocalTelemetryDefaults()
        hidePreferencesEarly(listOf(
            "send_p3a_analytics", "brave_stats_usage_ping", "send_crash_reports",
            "send_web_discovery", "web_discovery_project_switch",
            "usage_and_crash_reports", "usage_stats_reporting",
            "privacy_preserving_analytics_switch", "statistics_reporting_switch"
        ))
        println("[Disable telemetry preferences] Local state, profile, crash consent/upload and settings patched")
    }
}

private const val HUB = "Lorg/chromium/chrome/browser/hub/HubToolbarView;"
private const val SEARCH_COORDINATOR = "Lqbh;"

@Suppress("unused")
val hideTabSearch = patch(
    name = "Hide tab search",
    description = "Keeps the tab overview search box and its search button gone; skips their show animations.",
    default = true
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val binder = method("Lxz8;", "d", "V",
            listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"))
        val impl = checkNotNull(binder.implementation)
        check(impl.registerCount == 13)
        val fields = impl.instructions.mapNotNull {
            (it as? ReferenceInstruction)?.reference as? FieldReference
        }
        check(fields.any { it.definingClass == "Lj09;" && it.name == "d" && it.type == "Lebf;" } &&
            fields.any { it.definingClass == "Lj09;" && it.name == "f" && it.type == "Lebf;" } &&
            fields.any { it.definingClass == HUB && it.name == "C" && it.type == "Landroid/view/View;" } &&
            fields.any { it.definingClass == HUB && it.name == "H" && it.type == "Landroid/widget/ImageButton;" })
        // These two property keys exclusively bind search box/button visibility.
        // Their XML defaults are GONE. Never start the animation that shows them.
        binder.addInstructionsWithLabels(0, """
            sget-object v0, Lj09;->d:Lebf;
            if-eq p3, v0, :hide
            sget-object v0, Lj09;->f:Lebf;
            if-ne p3, v0, :original
            :hide
            move-object v1, p2
            check-cast v1, $HUB
            const/16 v2, 0x8
            iget-object v0, v1, $HUB->C:Landroid/view/View;
            if-eqz v0, :button
            invoke-virtual {v0, v2}, Landroid/view/View;->setVisibility(I)V
            :button
            iget-object v0, v1, $HUB->H:Landroid/widget/ImageButton;
            if-eqz v0, :done
            invoke-virtual {v0, v2}, Landroid/view/View;->setVisibility(I)V
            :done
            return-void
        """.trimIndent(), ExternalLabel("original", 0))
        println("[Hide tab search] Two Hub search visibility properties intercepted")
    }
}

@Suppress("unused")
val hideSettingsSearch = patch(
    name = "Hide settings search",
    description = "Hides the settings search menu item, compact search panel and expanded search controls. Leaves browser address bar and find-in-page intact.",
    default = true
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val createMenu = method("Lx9h;", "b", "V", listOf("Landroid/view/Menu;", "Luo3;", "Lw9h;"))
        val prepareMenu = method("Lx9h;", "d", "V", listOf("Landroid/view/Menu;", "Lw9h;"))
        val init = method(SEARCH_COORDINATOR, "r", "V", listOf("Landroid/os/Bundle;"))
        val layout = method(SEARCH_COORDINATOR, "G", "V", emptyList())
        val update = method(SEARCH_COORDINATOR, "H", "V", emptyList())
        check(checkNotNull(createMenu.implementation).registerCount == 6 &&
            checkNotNull(prepareMenu.implementation).registerCount == 4 &&
            checkNotNull(init.implementation).registerCount == 14 &&
            checkNotNull(layout.implementation).registerCount == 10 &&
            checkNotNull(update.implementation).registerCount == 2)
        val clazz = mutableClassDefBy(SEARCH_COORDINATOR)
        check(clazz.methods.any { it.name == "k" && it.returnType == "Landroid/view/View;" &&
            it.parameterTypes.map { p -> p.toString() } == listOf("I") })
        val helperName = "tvgHideSearchViews"
        check(clazz.methods.none { it.name == helperName })
        val helper = MutableMethod(ImmutableMethod(
            SEARCH_COORDINATOR, helperName, emptyList(), "V", 0x0002, emptySet(), emptySet(),
            ImmutableMethodImplementation(4, listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())
        ))
        // IDs verified in res/RUj.xml, res/mjS.xml and res/hrw.xml.
        // Resolve through settings coordinator only; same IDs are reused in other screens.
        val hideViews = listOf("0x7f010e13", "0x7f010e2a", "0x7f010e33").mapIndexed { i, id ->
            """
            const v0, $id
            invoke-virtual {p0, v0}, $SEARCH_COORDINATOR->k(I)Landroid/view/View;
            move-result-object v0
            if-eqz v0, :view_done_$i
            const/16 v1, 0x8
            invoke-virtual {v0, v1}, Landroid/view/View;->setVisibility(I)V
            :view_done_$i
            nop
            """.trimIndent()
        }.joinToString("\n")
        helper.addInstructionsWithLabels(0, hideViews)
        check(clazz.methods.add(helper))
        val hook = "invoke-direct {p0}, $SEARCH_COORDINATOR->$helperName()V"
        // In r(Bundle), R8 overwrites the receiver register with a View just
        // before returning. Insert at the final k(int) call instead, where
        // the original invoke-virtual proves that p0 is still the coordinator.
        val initInstructions = checkNotNull(init.implementation).instructions
        val lastLookup = initInstructions.indexOfLast { instruction ->
            val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
            val invoke = instruction as? FiveRegisterInstruction
            instruction.opcode == Opcode.INVOKE_VIRTUAL && invoke?.registerC == 12 &&
                invoke.registerCount == 2 && ref?.definingClass == SEARCH_COORDINATOR &&
                ref.name == "k" && ref.returnType == "Landroid/view/View;" &&
                ref.parameterTypes.map { it.toString() } == listOf("I")
        }
        check(lastLookup >= 0) { "Settings search initialization fingerprint changed" }
        init.addInstructions(lastLookup, hook)
        listOf(layout, update).forEach { it.beforeVoidReturns(hook, 2) }
        // x9h.b exclusively adds the settings search menu item (0x7f0109bc).
        createMenu.addInstructions(0, "return-void")
        prepareMenu.beforeVoidReturns("""
            const v0, 0x7f0109bc
            invoke-interface {p0, v0}, Landroid/view/Menu;->removeItem(I)V
        """.trimIndent(), 4)
        println("[Hide settings search] Menu and search coordinator patched")
    }
}
