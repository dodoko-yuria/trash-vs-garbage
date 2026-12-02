package app.trashvsgarbage.patches.brave

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch

@Suppress("unused")
val blockFirebaseTelemetry = patch(
    name = "Block Firebase logging transport",
    description = "Stops the audited Google DataTransport CCT upload before opening any socket. Locally discards the upload batch without claiming it was sent. Does not block normal HTTPS or other Firebase APIs.",
    default = false
) {
    compatibleWith(braveCompatibility)
    dependsOn(nativeExtraction)
    execute {
        val transport = method("Lhf3;", "a", "Ljf3;", listOf("Lif3;"),
            "CctTransportBackend", "TRuntime.CctTransportBackend")
        val response = method("Ljf3;", "<init>", "V",
            listOf("I", "Ljava/net/URL;", "J", "Ljava/lang/String;"))
        check(checkNotNull(transport.implementation).registerCount == 20 &&
            (transport.accessFlags and 8) == 0 &&
            (response.accessFlags and 1) != 0 &&
            transport.invokes("Ljava/net/URL;", "openConnection", "Ljava/net/URLConnection;",
                emptyList()).size == 1)
        // hf3.a is the CCT HTTP operation shown in the device log.
        // Return a terminal local 400 result, as the backend already does
        // for an unencodable request. No URL.openConnection, no TLS, no
        // event body upload. 400 is non-success; do not report delivery.
        // The original method has 18 locals, six contiguous ones suffice.
        transport.addInstructions(0, """
            new-instance v0, Ljf3;
            const/16 v1, 0x190
            const/4 v2, 0x0
            const-wide/16 v3, 0x0
            const/4 v5, 0x0
            invoke-direct/range {v0 .. v5}, Ljf3;-><init>(ILjava/net/URL;JLjava/lang/String;)V
            return-object v0
        """.trimIndent())
        println("[Block Firebase logging transport] CCT HTTP operation short-circuited")
    }
}
