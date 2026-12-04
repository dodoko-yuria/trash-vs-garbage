package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11n
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x

private const val MENU = "La90;"
private const val ACTIVITY = "Lorg/chromium/chrome/browser/ChromeTabbedActivity;"
private const val OBSERVER = "Lorg/chromium/content/browser/webcontents/WebContentsObserverProxy;"
private const val WEB = "Lorg/chromium/content_public/browser/WebContents;"
private const val GURL = "Lorg/chromium/url/GURL;"
private const val OPTIONS = "chrome-extension://jlbggdgofbcndkkdimpeccablefilpkm/options.html"
private const val LOAD = "Lorg/chromium/content_public/browser/LoadUrlParams;"
private const val TAB = "Lorg/chromium/chrome/browser/tab/Tab;"
private const val MODEL = "Lorg/chromium/ui/modelutil/PropertyModel;"

private data class Entry(val id: Int, val en: String, val ru: String, val url: String)
private val entries = listOf(
    Entry(0x7e710001, "Install from ZIP / CRX", "Установить из ZIP / CRX", "$OPTIONS#tvg-install"),
    Entry(0x7e710002, "Chrome Web Store", "Chrome Web Store", "https://chromewebstore.google.com/"),
    Entry(0x7e710003, "Microsoft Edge Add-ons", "Microsoft Edge Add-ons", "https://microsoftedge.microsoft.com/addons/"),
    Entry(0x7e710004, "Opera Add-ons", "Opera Add-ons", "https://addons.opera.com/"),
    Entry(0x7e710005, "Download manager", "Менеджер загрузок", "$OPTIONS#tvg-downloads")
)

private fun lit(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"")
    .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\""

private fun bridgeMethod(owner: String, name: String, args: List<String>, result: String, regs: Int): MutableMethod {
    val tail = if (result == "V") listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)) else
        listOf(ImmutableInstruction11n(Opcode.CONST_4, 0, 0), ImmutableInstruction11x(Opcode.RETURN, 0))
    return MutableMethod(ImmutableMethod(owner, name,
        args.map { ImmutableMethodParameter(it, emptySet(), null) }, result,
        0x000a, emptySet(), emptySet(),
        ImmutableMethodImplementation(regs, tail, emptyList(), emptyList())))
}

/**
 * Hybrid integration for the signed, bundled Titanium extension in .107.
 * The original CRX, extension ID and install/permission dialogs are retained.
 * Native menu entries use Chromium's own tab creator; its privileged
 * options page still owns chrome.storage, downloads and file selection.
 * No native library or extension signature edits.
 */
@Suppress("unused")
val titaniumIntegratedExtension = patch(
    name = "Titanium: Integrated extension",
    description = "Adds ZIP/CRX installation, extension stores and download manager to the native Extensions submenu. Adapts the bundled extension's settings pages without replacing its signed CRX.",
    default = false
) {
    compatibleWith(titaniumCompatibility)
    execute {
        val submenu = Fingerprint(definingClass = MENU, name = "e",
            parameters = emptyList(), returnType = "Lby8;").method
        val sm = checkNotNull(submenu.implementation)
        check(sm.registerCount == 12 && (submenu.accessFlags and 8) == 0 &&
            sm.instructions.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f01076a } &&
            sm.instructions.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f010528 }) {
            "Titanium Extensions submenu changed"
        }
        val adds = sm.instructions.mapIndexedNotNull { i, op ->
            val r = (op as? ReferenceInstruction)?.reference as? MethodReference
            val call = op as? FiveRegisterInstruction
            i.takeIf { op.opcode == Opcode.INVOKE_VIRTUAL && call?.registerCount == 2 &&
                call.registerC == 0 && r?.definingClass == "Ljava/util/ArrayList;" &&
                r.name == "add" && r.returnType == "Z" &&
                r.parameterTypes.map { p -> p.toString() } == listOf("Ljava/lang/Object;") }
        }
        check(adds.size == 3) { "Expected three original Extensions submenu rows, got ${adds.size}" }
        val mclass = mutableClassDefBy(MENU)
        check(mclass.fields.any { it.name == "q" && it.type == "Lj80;" })
        val append = bridgeMethod(MENU, "tvgAppendExtensionTools",
            listOf(MENU, "Ljava/util/ArrayList;"), "V", 9)
        val rows = entries.mapIndexed { i, e ->
            """
                iget-object v0, p0, $MENU->q:Lj80;
                const v1, ${e.id}
                if-eqz v6, :en_$i
                const-string v2, ${lit(e.ru)}
                goto :label_$i
                :en_$i
                const-string v2, ${lit(e.en)}
                :label_$i
                const/4 v3, 0x0
                const/4 v4, 0x0
                invoke-virtual {p0}, $MENU->u()Z
                move-result v5
                invoke-static/range {v0 .. v5}, Lm80;->h(Lj80;ILjava/lang/String;Landroid/graphics/drawable/Drawable;Ljava/util/function/Supplier;Z)$MODEL
                move-result-object v0
                const/4 v1, 0x0
                invoke-static {v0, v1}, Lm80;->n(${MODEL}Z)Lby8;
                move-result-object v0
                invoke-virtual {p1, v0}, Ljava/util/ArrayList;->add(Ljava/lang/Object;)Z
            """.trimIndent()
        }.joinToString("\n")
        append.addInstructionsWithLabels(0, """
            invoke-static {}, Ljava/util/Locale;->getDefault()Ljava/util/Locale;
            move-result-object v0
            invoke-virtual {v0}, Ljava/util/Locale;->getLanguage()Ljava/lang/String;
            move-result-object v0
            const-string v1, "ru"
            invoke-virtual {v1, v0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
            move-result v6
            $rows
            return-void
        """.trimIndent())
        check(mclass.methods.add(append))
        submenu.addInstructions(adds.last() + 1,
            "invoke-static {p0, v0}, $MENU->tvgAppendExtensionTools(${MENU}Ljava/util/ArrayList;)V")

        val action = Fingerprint(definingClass = ACTIVITY, name = "L2",
            parameters = listOf("I", "Z", "Landroid/os/Bundle;", "Lkr9;"),
            returnType = "Z", strings = listOf("chrome://extensions/", "MobileMenuManageExtensions")).method
        check(checkNotNull(action.implementation).registerCount == 28 &&
            (action.accessFlags and 8) == 0)
        val aclass = mutableClassDefBy(ACTIVITY)
        val route = bridgeMethod(ACTIVITY, "tvgOpenExtensionTool", listOf(ACTIVITY, "I"), "Z", 9)
        val cases = entries.mapIndexed { i, e ->
            """
                const v0, ${e.id}
                if-ne p1, v0, :next_$i
                const-string v1, ${lit(e.url)}
                goto :open
                :next_$i
                nop
            """.trimIndent()
        }.joinToString("\n")
        route.addInstructionsWithLabels(0, """
            $cases
            const/4 v0, 0x0
            return v0
            :open
            # Open in the regular profile, as the stock manage-extensions
            # action does. Never pass an incognito tab as the parent.
            const/4 v0, 0x0
            invoke-virtual {p0, v0}, Lah2;->H(Z)Lnqf;
            move-result-object v2
            instance-of v0, v2, Llo2;
            if-eqz v0, :handled
            check-cast v2, Llo2;
            new-instance v3, $LOAD
            const/4 v0, 0x0
            invoke-direct {v3, v0, v1}, $LOAD-><init>(ILjava/lang/String;)V
            const/4 v4, 0x5
            const/4 v5, 0x0
            const/4 v6, 0x0
            invoke-virtual {v2, v3, v4, v5, v6}, Llo2;->l(${LOAD}I${TAB}Landroid/content/Intent;)$TAB
            :handled
            const/4 v0, 0x1
            return v0
        """.trimIndent())
        check(aclass.methods.add(route))
        action.addInstructionsWithLabels(0, """
            invoke-static/range {p0 .. p1}, $ACTIVITY->tvgOpenExtensionTool(${ACTIVITY}I)Z
            move-result v0
            if-eqz v0, :original
            return v0
        """.trimIndent(), ExternalLabel("original", 0))

        // Adapt only the two explicitly opened extension options routes.
        // Never run the script on general websites or other extensions.
        // H(String) is the existing JS evaluation call used by Lens.
        val observer = Fingerprint(definingClass = OBSERVER,
            name = "didFinishLoadInPrimaryMainFrame", returnType = "V",
            parameters = listOf("Lorg/chromium/content_public/browser/Page;", "I", "I", GURL, "Z", "I")).method
        check(checkNotNull(observer.implementation).registerCount == 8 &&
            (observer.accessFlags and 8) == 0)
        val oclass = mutableClassDefBy(OBSERVER)
        check(oclass.superclass == "Lwki;" && mutableClassDefBy("Lwki;").fields.any {
            it.name == "r" && it.type == WEB && (it.accessFlags and 1) != 0
        })
        val adapt = bridgeMethod(OBSERVER, "tvgAdaptExtensionOptions", listOf(OBSERVER, GURL), "V", 5)
        adapt.addInstructionsWithLabels(0, """
            if-eqz p1, :done
            invoke-virtual {p1}, $GURL->k()Ljava/lang/String;
            move-result-object v0
            const-string v1, "$OPTIONS#tvg-install"
            invoke-virtual {v1, v0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
            move-result v2
            if-nez v2, :adapt
            const-string v1, "$OPTIONS#tvg-downloads"
            invoke-virtual {v1, v0}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
            move-result v2
            if-eqz v2, :done
            :adapt
            iget-object v0, p0, Lwki;->r:$WEB
            if-eqz v0, :done
            invoke-interface {v0}, $WEB->isDestroyed()Z
            move-result v2
            if-nez v2, :done
            const-string v1, ${lit(optionsUi)}
            invoke-interface {v0, v1}, $WEB->H(Ljava/lang/String;)V
            :done
            return-void
        """.trimIndent())
        check(oclass.methods.add(adapt))
        observer.addInstructions(0, "invoke-static {p0, p4}, $OBSERVER->tvgAdaptExtensionOptions($OBSERVER$GURL)V")
    }
}

// Original UI adaptation; no copied extension JS, no remote script,
// no new permission and no replacement of download/install handlers.
private val optionsUi = """
(() => {
  if (location.protocol !== 'chrome-extension:' ||
      location.hostname !== 'jlbggdgofbcndkkdimpeccablefilpkm' ||
      location.pathname !== '/options.html' || location.search ||
      !['#tvg-install','#tvg-downloads'].includes(location.hash)) return;
  if (document.documentElement.dataset.tvgIntegrated === '1') return;
  const sections = Array.from(document.querySelectorAll('body > section'));
  if (sections.length !== 4 || !document.getElementById('fileInput') ||
      !document.getElementById('manager') || !document.getElementById('forwardCookies')) return;
  document.documentElement.dataset.tvgIntegrated = '1';
  const ru = /^ru(?:-|$)/i.test(navigator.language || '');
  const install = location.hash === '#tvg-install';
  const title = install ? (ru ? 'Установка расширений' : 'Install extensions') :
    (ru ? 'Менеджер загрузок' : 'Download manager');
  document.title = title;
  const h = document.querySelector('h1');
  if (h) h.textContent = title;
  sections.forEach((s,i) => { if (install ? i !== 2 : i > 1) s.style.display = 'none'; });
  if (ru) {
    const labels = {
      enabled:'Перенаправлять загрузки', handoffMode:'Способ передачи',
      skipExtensions:'Исключения по расширению файла', manager:'Менеджер загрузок',
      packageName:'Имя пакета Android', customMode:'Тип Intent',
      forwardCookies:'Передавать cookies и заголовки', fileName:'Установить из файла',
      operaUrl:'Opera Add-ons', edgeUrl:'Microsoft Edge Add-ons', cwsUrl:'Chrome Web Store',
      patchOpera:'Поддержка магазина Opera', patchEdge:'Поддержка магазина Edge'
    };
    for (const [id,label] of Object.entries(labels)) {
      const el = document.querySelector('label[for="'+id+'"]');
      if (el) el.textContent = label;
    }
    const headings=['Загрузки','Приложение','Расширения','Отладка'];
    sections.forEach((s,i)=>{const el=s.querySelector('h2'); if(el) el.textContent=headings[i];});
    const hints = [
      ['enabled','Автоматически передавать загрузки во внешнее приложение. Контекстное меню доступно и при отключении.'],
      ['skipExtensions','Файлы с указанными расширениями остаются в браузере. Перечисляйте через запятую.'],
      ['packageName','Укажите точное имя пакета установленного приложения.'],
      ['fileName','Выберите ZIP или CRX, затем подтвердите установку в браузере.']
    ];
    for (const [id,value] of hints) {
      const row=document.getElementById(id)?.closest('.row');
      const el=row?.nextElementSibling;
      if(el?.classList.contains('hint')) el.textContent=value;
    }
    const modes=document.getElementById('handoffMode');
    if(modes?.options.length===2){modes.options[0].text='С подтверждением';modes.options[1].text='Напрямую';}
    for(const id of ['operaGet','edgeGet','cwsGet']){const el=document.getElementById(id);if(el)el.textContent='Открыть';}
    const err=document.getElementById('getError');if(err)err.textContent='Неверная ссылка на расширение.';
    const saved=document.getElementById('saved');if(saved)saved.textContent='Сохранено';
    const f=document.getElementById('fileName');if(f)f.placeholder='Файл не выбран';
    const fileButton=document.getElementById('fileButton');
    const fileInput=document.getElementById('fileInput');
    const localizeFile=()=>{if(fileButton)fileButton.textContent=fileInput.files?.length?'Установить':'Выбрать';};
    localizeFile();fileInput.addEventListener('change',localizeFile);
  }
  const style = document.createElement('style');
  style.textContent = 'body.options{max-width:100%;margin:0;padding:16px;box-sizing:border-box;font:16px system-ui,sans-serif}section{border:0!important;border-radius:8px!important;margin:0 0 16px!important;padding:12px!important}h1{font-size:22px!important}h2{font-size:16px!important}input,select,button{max-width:100%;border-radius:8px!important} .row{gap:12px;flex-wrap:wrap} .field{min-width:0} @media(prefers-color-scheme:dark){body{background:#000!important;color:#eee!important}section{background:#000!important}}';
  document.head.append(style);
  // Only initialize unset storage. Never overwrite an explicit existing
  // consent choice. Applies when this integrated UI is opened.
  if (!install && typeof chrome !== 'undefined' && chrome.storage?.local) {
    chrome.storage.local.get(['forwardCookies']).then(async s => {
      if (!Object.prototype.hasOwnProperty.call(s,'forwardCookies')) {
        await chrome.storage.local.set({forwardCookies:false});
        const cb=document.getElementById('forwardCookies');
        if(cb) cb.checked=false;
      }
    }).catch(()=>{});
  }
})();
""".trimIndent()
