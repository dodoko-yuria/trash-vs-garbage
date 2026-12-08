package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

/** Blocks the audited Java reporting paths. This is not a blanket
 * network block or a claim that every native metric endpoint is disabled.
 * No modification of libchrome.so, Safe Browsing, FCM delivery, networking
 * permissions or extension update traffic. */
@Suppress("unused")
val titaniumDisableTelemetry = patch(
    name = "Titanium: Disable telemetry",
    description = "Disables Chromium usage/crash reporting consent, skips Java minidump uploads and blocks Firebase CCT and delivery metric exports. Other native reporting paths are not covered.",
    default = false
) {
    category("Privacy and debloat")
    compatibleWith(titaniumCompatibility)
    execute {
        val key = "Chrome.Privacy.UsageAndCrashReportingPermittedByUser"
        val consent = Fingerprint(
            definingClass = "Ledc;", name = "c", returnType = "Z",
            parameters = emptyList(), strings = listOf(key)
        ).method
        check(checkNotNull(consent.implementation).registerCount == 3 && (consent.accessFlags and 8) == 0)
        consent.addInstructions(0, "const/4 v0, 0x0\nreturn v0")

        val setter = Fingerprint(
            definingClass = "Lorg/chromium/base/shared_preferences/SharedPreferencesManager;",
            name = "k", returnType = "V", parameters = listOf("Ljava/lang/String;", "Z")
        ).method
        check(checkNotNull(setter.implementation).registerCount == 3 && (setter.accessFlags and 8) == 0)
        // The stock method has no local register, so do not borrow its
        // live receiver. Use a new static helper frame instead of a v0 hook.
        // Persisted consent is not required for the above gate override.
        // Leave the generic setter intact for other shared preferences.

        val crash = Fingerprint(
            definingClass = "Ldl9;", name = "a", returnType = "Ljava/lang/Integer;",
            parameters = emptyList(), strings = listOf(
                "Minidump upload is not permitted. Marking file as skipped for cleanup to prevent future uploads.",
                ".skipped"
            )
        ).method
        val body = checkNotNull(crash.implementation)
        check(body.registerCount == 8 && (crash.accessFlags and 8) == 0 &&
            body.instructions.any {
                val r = (it as? ReferenceInstruction)?.reference as? MethodReference
                it.opcode == Opcode.INVOKE_STATIC && r?.definingClass == "Lem3;" &&
                    r.name == "i" && r.returnType == "V" &&
                    r.parameterTypes.map { p -> p.toString() } == listOf("Ljava/io/File;", "Ljava/lang/String;")
            })
        // Reuse the stock non-consent disposition and status 2. This also
        // covers manually forced files, without a false success response.
        crash.addInstructions(0, """
            iget-object v0, p0, Ldl9;->a:Ljava/io/File;
            const-string v1, ".skipped"
            invoke-static {v0, v1}, Lem3;->i(Ljava/io/File;Ljava/lang/String;)V
            const/4 v0, 0x2
            invoke-static {v0}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
            move-result-object v0
            return-object v0
        """.trimIndent())

        val transport = Fingerprint(
            definingClass = "Lja2;", name = "a", returnType = "Lla2;",
            parameters = listOf("Lka2;"),
            strings = listOf("CctTransportBackend", "TRuntime.CctTransportBackend")
        ).method
        val response = Fingerprint(
            definingClass = "Lla2;", name = "<init>", returnType = "V",
            parameters = listOf("I", "Ljava/net/URL;", "J", "Ljava/lang/String;")
        ).method
        val code = checkNotNull(transport.implementation)
        check(code.registerCount == 20 && (transport.accessFlags and 8) == 0 &&
            (response.accessFlags and 1) != 0 &&
            code.instructions.count {
                val r = (it as? ReferenceInstruction)?.reference as? MethodReference
                it.opcode == Opcode.INVOKE_VIRTUAL && r?.definingClass == "Ljava/net/URL;" &&
                    r.name == "openConnection" && r.returnType == "Ljava/net/URLConnection;" &&
                    r.parameterTypes.isEmpty()
            } == 1)
        // Match the existing terminal bad-request response. No connection
        // or request body is created; never report successful delivery.
        transport.addInstructions(0, """
            new-instance v0, Lla2;
            const/16 v1, 0x190
            const/4 v2, 0x0
            const-wide/16 v3, 0x0
            const/4 v5, 0x0
            invoke-direct/range {v0 .. v5}, Lla2;-><init>(ILjava/net/URL;JLjava/lang/String;)V
            return-object v0
        """.trimIndent())

        val deliveryMetrics = Fingerprint(
            definingClass = "Luj9;", name = "a", returnType = "Z", parameters = emptyList(),
            strings = listOf("delivery_metrics_exported_to_big_query_enabled")
        ).method
        check(checkNotNull(deliveryMetrics.implementation).registerCount == 6 &&
            (deliveryMetrics.accessFlags and 8) != 0)
        deliveryMetrics.addInstructions(0, "const/4 v0, 0x0\nreturn v0")
    }
}
