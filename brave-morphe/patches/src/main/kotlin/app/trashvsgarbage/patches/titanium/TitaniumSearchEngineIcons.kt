package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef
import com.android.tools.smali.dexlib2.immutable.ImmutableDexFile
import com.android.tools.smali.dexlib2.immutable.ImmutableField
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore
import com.android.tools.smali.dexlib2.writer.pool.DexPool
import java.io.ByteArrayInputStream

private val ADAPTER get() = if (isTitanium159()) titanium159Ref("Lysd;", "Latd;") else "Lisd;"
private const val IMAGE = "Landroid/widget/ImageView;"
private const val VIEW = "Landroid/view/View;"
private const val TEXT = "Landroid/widget/TextView;"
private const val GURL = "Lorg/chromium/url/GURL;"
private val LOADER get() = if (isTitanium159()) titanium159Ref("Lod8;", "Lqd8;") else "Lpc8;"
private const val CALLBACK = "Lorg/chromium/components/favicon/LargeIconBridge\$LargeIconCallback;"
private const val ICON_CALLBACK = "Lapp/trashvsgarbage/titanium/SearchEngineIconCallback;"

/**
 * Stock Titanium .107 Lisd.getView constructs a favicon GURL but skips
 * requesting it, hides the logo view and rewrites text margins. Restore
 * the original layout and use the adapter's existing LargeIconBridge.
 * No external favicon endpoint, permission or network client is added.
 */
internal fun restoreTitaniumSearchEngineIcons() {
    val target = Fingerprint(definingClass = ADAPTER, name = "getView",
        returnType = VIEW, parameters = listOf("I", VIEW, "Landroid/view/ViewGroup;")).method
    val body = checkNotNull(target.implementation)
    val v159 = isTitanium159()
    check(body.registerCount == (if (v159) 14 else 15) && (target.accessFlags and 8) == 0)
    val insns = body.instructions
    check((if (v159) setOf(0x7f01075e, 0x7f010878, 0x7f010e45, 0x7f0e038b) else setOf(0x7f01074c, 0x7f010866, 0x7f010e1d, 0x7f0e0387)).all { id ->
        insns.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == id }
    }) { "Titanium search-engine row layout changed" }
    val urlCtor = insns.indices.single { i ->
        val op = insns[i]
        val r = (op as? ReferenceInstruction)?.reference as? MethodReference
        op.opcode == Opcode.INVOKE_DIRECT && r?.definingClass == GURL &&
            r.name == "<init>" && r.returnType == "V" &&
            r.parameterTypes.map { it.toString() } == listOf("Ljava/lang/String;")
    }
    val ctor = insns[urlCtor] as FiveRegisterInstruction
    check(ctor.registerCount == 2 && ctor.registerC == (if (v159) 7 else 8) && ctor.registerD == (if (v159) 10 else 12) &&
        insns[urlCtor + 1].opcode == Opcode.IF_EQZ &&
        (insns[urlCtor + 1] as OneRegisterInstruction).registerA == (if (v159) 4 else 6))
    val hide = insns.indices.single { i ->
        val op = insns[i]
        val r = (op as? ReferenceInstruction)?.reference as? MethodReference
        op.opcode == Opcode.INVOKE_VIRTUAL && r?.definingClass == IMAGE &&
            r.name == "setVisibility" && r.parameterTypes.map { it.toString() } == listOf("I")
    }
    val hideCall = insns[hide] as FiveRegisterInstruction
    check(hide > urlCtor && hideCall.registerCount == 2 && hideCall.registerC == (if (v159) 4 else 6) &&
        hideCall.registerD == (if (v159) 6 else 7) &&
        insns[hide + 1].opcode == Opcode.INVOKE_VIRTUAL &&
        ((insns[hide + 1] as ReferenceInstruction).reference as? MethodReference)?.name ==
            "setImportantForAccessibility") { "Titanium logo-hiding block changed" }
    val clazz = mutableClassDefBy(ADAPTER)
    check(clazz.fields.any { it.name == "u" && it.type == LOADER })
    val loader = Fingerprint(definingClass = LOADER, name = "b", returnType = "Z",
        parameters = listOf(GURL, "I", "I", CALLBACK)).method
    check((loader.accessFlags and 1) != 0)

    val helperName = "tvgBindSearchEngineIcon"
    check(clazz.methods.none { it.name == helperName })
    val helper = iconMethod(ADAPTER, helperName,
        listOf(ADAPTER, IMAGE, GURL, TEXT), 0x000a, 9)
    helper.addInstructionsWithLabels(0, """
        if-eqz p1, :done
        const/4 v0, 0x0
        invoke-virtual {p1, v0}, $VIEW->setVisibility(I)V
        const v0, ${if (v159) 0x7f09046f else 0x7f090469}
        if-eqz p3, :fallback
        invoke-virtual {p3}, $TEXT->getText()Ljava/lang/CharSequence;
        move-result-object v1
        if-eqz v1, :fallback
        invoke-interface {v1}, Ljava/lang/CharSequence;->toString()Ljava/lang/String;
        move-result-object v1
        const-string v2, "google.com"
        invoke-virtual {v2, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
        move-result v1
        if-eqz v1, :fallback
        const v0, ${if (v159) 0x7f090398 else 0x7f090393}
        :fallback
        invoke-virtual {p1, v0}, $IMAGE->setImageResource(I)V
        new-instance v0, $ICON_CALLBACK
        invoke-direct {v0, p1}, $ICON_CALLBACK-><init>($IMAGE)V
        invoke-virtual {p1, v0}, $VIEW->setTag(Ljava/lang/Object;)V
        iget-object v1, p0, $ADAPTER->u:$LOADER
        if-eqz v1, :done
        if-eqz p2, :done
        invoke-virtual {p1}, $VIEW->getResources()Landroid/content/res/Resources;
        move-result-object v2
        const v3, 0x7f080bb7
        invoke-virtual {v2, v3}, Landroid/content/res/Resources;->getDimensionPixelSize(I)I
        move-result v2
        if-lez v2, :done
        invoke-virtual {v1, p2, v2, v2, v0}, $LOADER->b(${GURL}II$CALLBACK)Z
        :done
        return-void
    """.trimIndent())
    check(clazz.methods.add(helper))

    // Keep the stock accessibility and click handling. Skip just the
    // old block that collapsed the logo and rewrote text start margins.
    // In 159 the compiler reuses p0 for the TemplateUrl and then its URL.
    // Preserve the adapter across that short, audited straight-line region.
    val preserve = if (v159) insns.indices.single { i ->
        val ref = (insns[i] as? ReferenceInstruction)?.reference as? MethodReference
        ref?.definingClass == ADAPTER && ref.name == "b" &&
            ref.parameterTypes.map { it.toString() } == listOf("I")
    } else -1
    val newUrl = if (v159) insns.indices.single { i ->
        insns[i].opcode == Opcode.NEW_INSTANCE &&
            (insns[i] as? ReferenceInstruction)?.reference.toString() == GURL
    } else -1
    if (v159) check(preserve < newUrl && newUrl < urlCtor &&
        (insns[preserve] as FiveRegisterInstruction).registerC == 10 &&
        (insns[newUrl] as OneRegisterInstruction).registerA == 7)
    target.addInstructionsWithLabels(urlCtor + 1, """
        invoke-static {${if (v159) "v6, v4, v7, v11" else "p0, v6, v8, v4"}}, $ADAPTER->$helperName($ADAPTER$IMAGE$GURL$TEXT)V
        goto :after_logo
    """.trimIndent(), ExternalLabel("after_logo", hide + 1))
    if (v159) {
        target.addInstructions(newUrl, "move-object v6, v7")
        target.addInstructions(preserve, "move-object v7, p0")
    }
}


private fun iconMethod(owner: String, name: String, args: List<String>,
    access: Int, registers: Int): MutableMethod =
    MutableMethod(ImmutableMethod(owner, name,
        args.map { ImmutableMethodParameter(it, emptySet(), null) }, "V",
        access, emptySet(), emptySet(),
        ImmutableMethodImplementation(registers,
            listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))

/** A tiny generated callback DEX. Hold the row weakly and compare the tag
 * by identity, so callbacks cannot paint the wrong recycled ListView row.
 * Keep the existing fallback drawable if the cache has no bitmap. */
internal fun createTitaniumSearchEngineIconCallbackDex(): ByteArrayInputStream {
    val weak = "Ljava/lang/ref/WeakReference;"
    val ctor = iconMethod(ICON_CALLBACK, "<init>", listOf(IMAGE), 0x10001, 3)
    ctor.addInstructions(0, """
        invoke-direct {p0}, Ljava/lang/Object;-><init>()V
        new-instance v0, $weak
        invoke-direct {v0, p1}, $weak-><init>(Ljava/lang/Object;)V
        iput-object v0, p0, $ICON_CALLBACK->view:$weak
    """.trimIndent())
    val callback = iconMethod(ICON_CALLBACK, "onLargeIconAvailable",
        listOf("Landroid/graphics/Bitmap;", "I", "Z", "I"), 0x0001, 7)
    callback.addInstructionsWithLabels(0, """
        if-eqz p1, :done
        iget-object v0, p0, $ICON_CALLBACK->view:$weak
        invoke-virtual {v0}, $weak->get()Ljava/lang/Object;
        move-result-object v0
        if-eqz v0, :done
        check-cast v0, $IMAGE
        invoke-virtual {v0}, $VIEW->getTag()Ljava/lang/Object;
        move-result-object v1
        if-ne v1, p0, :done
        invoke-virtual {v0, p1}, $IMAGE->setImageBitmap(Landroid/graphics/Bitmap;)V
        :done
        return-void
    """.trimIndent())
    val clazz = ImmutableClassDef(ICON_CALLBACK, 0x0011, "Ljava/lang/Object;",
        listOf(CALLBACK), null, emptySet(),
        listOf(ImmutableField(ICON_CALLBACK, "view", weak, 0x0012, null,
            emptySet(), emptySet())),
        listOf(ctor, callback))
    val store = MemoryDataStore()
    return try {
        DexPool.writeTo(store, ImmutableDexFile(Opcodes.forApi(29), listOf(clazz)))
        ByteArrayInputStream(store.data)
    } finally {
        store.close()
    }
}
