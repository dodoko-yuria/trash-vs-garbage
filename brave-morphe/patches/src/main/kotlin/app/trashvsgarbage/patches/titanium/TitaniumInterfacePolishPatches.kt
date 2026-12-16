package app.trashvsgarbage.patches.titanium

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.intOption
import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31i
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference

private const val MENU_OWNER = "Lspg;"
private const val MENU_ITEM = "Lby8;"
private const val MENU_LIST = "Lfn8;"
private const val VIEW = "Landroid/view/View;"
private const val TEXT_VIEW = "Landroid/widget/TextView;"
private const val PREFERENCE = "Landroidx/preference/Preference;"
private val POPUP get() = if (isTitanium159()) "Lx70;" else "Lh80;"
private val POPUP_LAYOUT get() = if (isTitanium159()) "Lf70;" else "Lp70;"
private const val DRAWABLE = "Landroid/graphics/drawable/Drawable;"
private const val GRADIENT = "Landroid/graphics/drawable/GradientDrawable;"

private fun MutableMethod.polishCalls(owner: String, name: String, result: String, args: List<String>) =
    checkNotNull(implementation).instructions.mapIndexedNotNull { i, op ->
        val r = (op as? ReferenceInstruction)?.reference as? MethodReference
        i.takeIf { op is FiveRegisterInstruction &&
            op.opcode == Opcode.INVOKE_VIRTUAL && r?.definingClass == owner &&
            r.name == name && r.returnType == result &&
            r.parameterTypes.map { it.toString() } == args }
    }

private fun MutableMethod.polishReplace(i: Int, ref: ImmutableMethodReference) {
    val body = checkNotNull(implementation)
    val old = body.instructions[i] as FiveRegisterInstruction
    check(old.registerCount == ref.parameterTypes.size)
    body.replaceInstruction(i, BuilderInstruction35c(Opcode.INVOKE_STATIC,
        old.registerCount, old.registerC, old.registerD, old.registerE, old.registerF, old.registerG, ref))
}

private fun polishHelper(owner: String, name: String, args: List<String>, registers: Int): MutableMethod =
    MutableMethod(ImmutableMethod(owner, name,
        args.map { ImmutableMethodParameter(it, emptySet(), null) }, "V",
        0x000a, emptySet(), emptySet(), ImmutableMethodImplementation(registers,
            listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))

/** Aggregate selected visibility patches once per patching run. The unnamed
 * dependency is reset on execute and finalized after all selected patches.
 * No global setting in the APK and no per-item runtime hooks. */
// Exact resource-name matches from both original resources.arsc tables.
private val titanium159MenuIds by lazy { mapOf(
    0x7f010528 to 0x7f01052c,
    0x7f01076a to 0x7f01077c,
    0x7f01052f to 0x7f010533,
    0x7f010511 to 0x7f010515,
    0x7f01060d to 0x7f01061f,
    0x7f010994 to 0x7f0109a6,
    0x7f0100d5 to 0x7f0100d5,
    0x7f010b04 to 0x7f010b1f,
    0x7f010bc0 to 0x7f010bdc,
    0x7f01037d to 0x7f010381,
    0x7f010ba4 to 0x7f010bc0,
    0x7f010a52 to 0x7f010a64,
    0x7f010655 to 0x7f010666,
    0x7f010a92 to 0x7f010aa4,
    0x7f0107f9 to 0x7f01080b,
    0x7f010a1d to 0x7f010a2f,
    0x7f010969 to 0x7f01097b,
    0x7f01088a to 0x7f01089c,
    0x7f010897 to 0x7f0108a9,
    0x7f01089a to 0x7f0108ac,
    0x7f01088b to 0x7f01089d,
    0x7f010454 to 0x7f010458,
    0x7f0101f4 to 0x7f0101f5,
    0x7f01055c to 0x7f010560,
    0x7f010ab2 to 0x7f010ac4,
    0x7f010ab3 to 0x7f010ac5,
    0x7f01014a to 0x7f01014b,
    0x7f01014b to 0x7f01014c,
    0x7f0109f4 to 0x7f010a06,
    0x7f010668 to 0x7f010679,
    0x7f0106ca to 0x7f0106db,
    0x7f01095d to 0x7f01096f,
    0x7f010e11 to 0x7f010e39,
    0x7f010712 to 0x7f010723,
    0x7f0105e4 to 0x7f0105e8,
    0x7f010a7a to 0x7f010a8c,
    0x7f010728 to 0x7f010739,
    0x7f0108f4 to 0x7f010906,
    0x7f010910 to 0x7f010922,
    0x7f0104b1 to 0x7f0104b5,
    0x7f010426 to 0x7f01042a,
    0x7f0105f2 to 0x7f010604,
    0x7f010dfb to 0x7f010e1e,
    0x7f010801 to 0x7f010813,
    0x7f010765 to 0x7f010777,
    0x7f0107c3 to 0x7f0107d5,
    0x7f0102cc to 0x7f0102ce,
    0x7f0102d2 to 0x7f0102d4,
    0x7f0103d4 to 0x7f0103d8,
    0x7f010687 to 0x7f010698
) }
private val selectedMenuIds = linkedSetOf<Int>()
private val selectedLegacyMenuActions = linkedSetOf<String>()
private val titaniumMenuVisibility = patch {
    execute {
        selectedMenuIds.clear()
        selectedLegacyMenuActions.clear()
    }
    finalize {
        try {
            println("[TVG/Titanium] Menu visibility: requested IDs=${selectedMenuIds.joinToString { "0x" + it.toString(16) }}, legacy actions=$selectedLegacyMenuActions (158 canonical IDs)")
            if (selectedMenuIds.isNotEmpty() || selectedLegacyMenuActions.isNotEmpty()) {
                val v159 = isTitanium159()
                val menu = Fingerprint(definingClass = if (v159) titanium159Ref("Larg;", "Lcrg;") else MENU_OWNER, name = if (v159) "f" else "g",
                    returnType = if (v159) titanium159Ref("Laz8;", "Lcz8;") else "Lcy8;", parameters = emptyList()).method
                check(checkNotNull(menu.implementation).registerCount == 35)
                if (selectedLegacyMenuActions.isNotEmpty()) removeTitaniumLegacyMenuRows(menu,
                    "hideBrowsingData" in selectedLegacyMenuActions,
                    "hidePasswords" in selectedLegacyMenuActions,
                    "hideTranslate" in selectedLegacyMenuActions)
                if (selectedMenuIds.isNotEmpty()) {
                    val ids = if (v159) selectedMenuIds.map { titanium159MenuIds.getValue(it) }.toSet() else selectedMenuIds
                    filterTitaniumMenuRows(menu, ids)
                    println("[TVG/Titanium] Menu visibility: installed filter for ${ids.size} target IDs: ${ids.joinToString { "0x" + it.toString(16) }}")
                }
            }
        } finally {
            selectedMenuIds.clear()
            selectedLegacyMenuActions.clear()
        }
    }
}

@Suppress("unused")
val titaniumMenuHideBrowsingData = patch(
    name = "Titanium: Hide Delete browsing data (menu)",
    description = "Remove the menu shortcut; clearing data in Settings remains available.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedLegacyMenuActions.add("hideBrowsingData") }
}

@Suppress("unused")
val titaniumMenuHideTranslate = patch(
    name = "Titanium: Hide Translate (menu)",
    description = "Remove the Translate menu action without changing translation preferences.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedLegacyMenuActions.add("hideTranslate") }
}

@Suppress("unused")
val titaniumHideExtensionsMenu = patch(
    name = "Titanium: Hide Extensions menu",
    description = "Hide the Extensions parent entry or selected commands in its static submenu. To keep the submenu accessible, turn off Hide Extensions and select only the child commands. Installed extensions are not disabled.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    val hideExtensions by booleanOption(key = "hideExtensions", default = true,
        title = "Hide Extensions", description = "Hides the Extensions parent submenu. Installed extensions remain enabled. The separate Open extensions menu command has its own option.", required = true)
    val hideManageExtensions by booleanOption(key = "hideManageExtensions", default = false,
        title = "Hide Manage extensions (submenu)", description = "Hides Manage extensions in the Extensions submenu. Installed extensions and chrome://extensions/ remain accessible by other routes.", required = true)
    val hideExtensionStore by booleanOption(key = "hideExtensionStore", default = false,
        title = "Hide Chrome Web Store (submenu)", description = "Hides the Chrome Web Store shortcut in the Extensions submenu. Does not block the store website.", required = true)
    val hideOpenExtensionMenu by booleanOption(key = "hideOpenExtensionMenu", default = false,
        title = "Hide Open extensions menu", description = "Hides the Open extensions menu command wherever this audited item ID is used, including the Extensions submenu.", required = true)
    execute {
        println("[TVG/Titanium] Extensions menu: parent=${hideExtensions != false}, manage=${hideManageExtensions == true}, store=${hideExtensionStore == true}, open=${hideOpenExtensionMenu == true}")
        if (hideExtensions != false) selectedMenuIds.addAll(listOf(0x7f010528))
        if (hideManageExtensions == true) selectedMenuIds.addAll(listOf(0x7f01076a))
        if (hideExtensionStore == true) selectedMenuIds.addAll(listOf(0x7f01052f))
        if (hideOpenExtensionMenu == true) selectedMenuIds.addAll(listOf(0x7f010511))
    }
}

@Suppress("unused")
val titaniumHidePasswordsMenu = patch(
    name = "Titanium: Hide Passwords and autofill menu",
    description = "Hide the parent menu or individual shortcuts to passwords, payment methods and addresses. Turn off the parent option to retain access to unhidden submenu entries. Does not change saved passwords or Autofill.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    val hidePasswords by booleanOption(key = "hidePasswords", default = true,
        title = "Hide Passwords and autofill", description = "Remove the browser menu entry without disabling Android Autofill.", required = true)
    val hideGooglePasswords by booleanOption(key = "hideGooglePasswords", default = false,
        title = "Hide Google Password Manager (submenu)", description = "Hides the Google Password Manager shortcut in the Passwords and autofill submenu. Does not change password saving or Android Autofill.", required = true)
    val hidePaymentMethods by booleanOption(key = "hidePaymentMethods", default = false,
        title = "Hide Payment methods (submenu)", description = "Hides the payment-methods shortcut in the Passwords and autofill submenu. Saved payment methods are retained.", required = true)
    val hideAddresses by booleanOption(key = "hideAddresses", default = false,
        title = "Hide Addresses (submenu)", description = "Hides the addresses/contact-info shortcut in the Passwords and autofill submenu. Does not delete saved addresses.", required = true)
    execute {
        if (hidePasswords != false) selectedLegacyMenuActions.add("hidePasswords")
        if (hideGooglePasswords == true) selectedMenuIds.addAll(listOf(0x7f01060d))
        if (hidePaymentMethods == true) selectedMenuIds.addAll(listOf(0x7f010994))
        if (hideAddresses == true) selectedMenuIds.addAll(listOf(0x7f0100d5))
    }
}

@Suppress("unused")
val titaniumHideShareMenu = patch(
    name = "Titanium: Hide Save and share menu",
    description = "Hide the parent menu or individual audited sharing commands. Turn off Hide Save and share to keep the submenu. Android sharing and the clipboard are unaffected.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    val hideSaveShare by booleanOption(key = "hideSaveShare", default = true,
        title = "Hide Save and share", description = "Hides the Save and share parent menu and its audited variants. Does not disable sharing via Android or other browser surfaces.", required = true)
    val hideCopyLink by booleanOption(key = "hideCopyLink", default = false,
        title = "Hide Copy link (submenu)", description = "Hides the Copy link menu command. Clipboard access and copying text elsewhere are unchanged.", required = true)
    val hideSendDevice by booleanOption(key = "hideSendDevice", default = false,
        title = "Hide Send to your device (submenu)", description = "Hides Send to your device from the audited menu. Does not disable sync.", required = true)
    val hideQr by booleanOption(key = "hideQr", default = false,
        title = "Hide Create QR code (submenu)", description = "Hides the Create QR code command. Does not remove the QR generation implementation.", required = true)
    execute {
        if (hideSaveShare != false) selectedMenuIds.addAll(listOf(0x7f010b04, 0x7f010bc0))
        if (hideCopyLink == true) selectedMenuIds.addAll(listOf(0x7f01037d))
        if (hideSendDevice == true) selectedMenuIds.addAll(listOf(0x7f010ba4))
        if (hideQr == true) selectedMenuIds.addAll(listOf(0x7f010a52))
    }
}

@Suppress("unused")
val titaniumHideHistoryMenu = patch(
    name = "Titanium: Hide History menu",
    description = "Hide History or the separate Recent tabs command. Turn off Hide History to retain the parent entry. Does not erase or disable history.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    val hideHistory by booleanOption(key = "hideHistory", default = true,
        title = "Hide History", description = "Hides the browser history shortcut. Visits continue to be recorded according to the existing profile settings.", required = true)
    val hideRecentTabs by booleanOption(key = "hideRecentTabs", default = false,
        title = "Hide Recent tabs", description = "Hides Recent tabs, including access to recently closed and synced tabs from this menu. Does not clear their data.", required = true)
    execute {
        if (hideHistory != false) selectedMenuIds.addAll(listOf(0x7f010655))
        if (hideRecentTabs == true) selectedMenuIds.addAll(listOf(0x7f010a92))
    }
}

@Suppress("unused")
val titaniumHideMoreToolsMenu = patch(
    name = "Titanium: Hide More tools menu",
    description = "Hide the More tools parent entry or selected audited tool commands. Child item IDs are filtered wherever present in the supported menus. Turn off the parent option to retain access.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    val hideMoreTools by booleanOption(key = "hideMoreTools", default = true,
        title = "Hide More tools", description = "Hides the More tools parent row, including access to its child actions from the browser menu.", required = true)
    val hidePrint by booleanOption(key = "hidePrint", default = false,
        title = "Hide Print", description = "Hides the Print menu action. Does not disable Android's print service.", required = true)
    val hidePaintPreview by booleanOption(key = "hidePaintPreview", default = false,
        title = "Hide Paint preview (submenu)", description = "Hides Show Paint Preview from the audited menu. Does not change page rendering.", required = true)
    execute {
        if (hideMoreTools != false) selectedMenuIds.addAll(listOf(0x7f0107f9))
        if (hidePrint == true) selectedMenuIds.addAll(listOf(0x7f010a1d))
        if (hidePaintPreview == true) selectedMenuIds.addAll(listOf(0x7f010969))
    }
}

@Suppress("unused")
val titaniumReplaceIncognitoMenuIcon = patch(
    name = "Titanium: Replace Incognito menu icon",
    description = "Use the original hat-and-glasses icon instead of the generic new-tab icon.",
    default = false
) {
    category("Appearance")
    compatibleWith(titaniumCompatibility158And159)
    execute {
        val v159 = isTitanium159()
        val incognito = Fingerprint(definingClass = if (v159) titanium159Ref("Larg;", "Lcrg;") else MENU_OWNER, name = if (v159) "P" else "Q",
            returnType = if (v159) titanium159Ref("Lzy8;", "Lbz8;") else MENU_ITEM, parameters = emptyList()).method
        val ib = checkNotNull(incognito.implementation)
        check(ib.registerCount == 7 && ib.instructions.any {
            (it as? NarrowLiteralInstruction)?.narrowLiteral == (if (v159) 0x7f01089c else 0x7f01088a)
        })
        val icon = ib.instructions.indices.single {
            (ib.instructions[it] as? NarrowLiteralInstruction)?.narrowLiteral == (if (v159) 0x7f0902e3 else 0x7f0902df)
        }
        val reg = (ib.instructions[icon] as OneRegisterInstruction).registerA
        check(reg == 4 && ib.instructions[icon].opcode == Opcode.CONST)
        ib.replaceInstruction(icon, BuilderInstruction31i(Opcode.CONST, reg, if (v159) 0x7f09037f else 0x7f09037a))
    }
}

@Suppress("unused")
val titaniumMenuHideNewTab = patch(
    name = "Titanium: Hide New tab (menu)",
    description = "Removes the New tab command from the overflow menu. The tab overview can still create tabs.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f010897)) }
}

@Suppress("unused")
val titaniumMenuHideIncognitoTab = patch(
    name = "Titanium: Hide New Incognito tab (menu)",
    description = "Removes the New Incognito tab command. Does not disable private browsing or close existing private tabs.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f01088a)) }
}

@Suppress("unused")
val titaniumMenuHideNewWindow = patch(
    name = "Titanium: Hide New window / Incognito window (menu)",
    description = "Hides both regular and private new-window commands where Titanium offers multi-window browsing.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f01089a, 0x7f01088b)) }
}

@Suppress("unused")
val titaniumMenuHideDownloads = patch(
    name = "Titanium: Hide Downloads (menu)",
    description = "Hides the downloads-list shortcut. Downloading files and Android download notifications continue to work.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f010454)) }
}

@Suppress("unused")
val titaniumMenuHideBookmarks = patch(
    name = "Titanium: Hide Bookmarks and lists (menu)",
    description = "Hides the Bookmarks and lists entry. Saved bookmarks, reading lists and bookmark actions remain intact.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f0101f4)) }
}

@Suppress("unused")
val titaniumMenuHideFind = patch(
    name = "Titanium: Hide Find in page (menu)",
    description = "Hides Find in page from the overflow menu. Does not change page content or ordinary address-bar search.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f01055c)) }
}

@Suppress("unused")
val titaniumMenuHideDesktopSite = patch(
    name = "Titanium: Hide Desktop site (menu)",
    description = "Hides the desktop-site toggle in both ordinary and checked-row variants. The current website mode and site settings remain unchanged.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f010ab2, 0x7f010ab3)) }
}

@Suppress("unused")
val titaniumMenuHideDarkTheme = patch(
    name = "Titanium: Hide Dark theme (menu)",
    description = "Hides the audited Dark theme menu variants. Does not change the active browser theme or darken-websites preference.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f01014a, 0x7f01014b)) }
}

@Suppress("unused")
val titaniumMenuHideSettings = patch(
    name = "Titanium: Hide Settings (menu)",
    description = "Hides the Settings shortcut in the overflow menu. Browser preferences and stored values are retained; repatch with this option off to restore the entry.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f0109f4)) }
}

@Suppress("unused")
val titaniumMenuHideHome = patch(
    name = "Titanium: Hide Homepage (menu)",
    description = "Hides the Homepage menu entry, not the homepage setting or the home toolbar button.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f010668)) }
}

@Suppress("unused")
val titaniumMenuHideSiteControls = patch(
    name = "Titanium: Hide Site controls / Page info (menu)",
    description = "Hides the audited Site controls and Page info menu actions. Does not alter permissions, certificate checks or the address-bar security indicator.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f0106ca)) }
}

@Suppress("unused")
val titaniumMenuHideZoom = patch(
    name = "Titanium: Hide Zoom (menu)",
    description = "Hides the Zoom command from the menu. Existing zoom levels and accessibility settings are preserved.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f01095d)) }
}

@Suppress("unused")
val titaniumMenuHideInstall = patch(
    name = "Titanium: Hide Install and create shortcut (menu)",
    description = "Hides the Install and create shortcut action. Existing installed web apps and home-screen shortcuts are retained.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f010e11)) }
}

@Suppress("unused")
val titaniumMenuHideLens = patch(
    name = "Titanium: Hide Google Lens (menu)",
    description = "Hides the Google Lens search action for the current tab. Does not remove the Lens implementation or affect other search providers.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f010712)) }
}

@Suppress("unused")
val titaniumMenuHideImageDescriptions = patch(
    name = "Titanium: Hide Image descriptions (menu)",
    description = "Hides the menu action that starts or stops automatic image descriptions. Does not turn off accessibility services.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f0105e4)) }
}

@Suppress("unused")
val titaniumMenuHideListen = patch(
    name = "Titanium: Hide Listen to page / feed (menu)",
    description = "Hides Listen to this page and Listen to the feed where these actions are available. Does not stop existing playback.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f010a7a, 0x7f010728)) }
}

@Suppress("unused")
val titaniumMenuHideOpenInApp = patch(
    name = "Titanium: Hide Open in app (menu)",
    description = "Hides the Open in app and Open with menu variants. Android link handling outside the menu remains unchanged.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f0108f4, 0x7f010910)) }
}

@Suppress("unused")
val titaniumMenuHideTrackPrice = patch(
    name = "Titanium: Hide Price tracking (menu)",
    description = "Hides Track price and Stop tracking price actions. Existing price tracking is not cancelled.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f0104b1, 0x7f010426)) }
}

@Suppress("unused")
val titaniumMenuHideGemini = patch(
    name = "Titanium: Hide Ask Gemini (menu)",
    description = "Hides Ask Gemini from the menu. Does not disable the underlying service or its other entry points.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f0105f2)) }
}

@Suppress("unused")
val titaniumMenuHideTtc = patch(
    name = "Titanium: Hide TTC (menu)",
    description = "Hides the TTC action exposed by Titanium. Does not alter the TTC feature state.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f010dfb)) }
}

@Suppress("unused")
val titaniumMenuHideWindowManagement = patch(
    name = "Titanium: Hide Move / manage windows (menu)",
    description = "Hides Move to other window and Manage windows. Existing browser windows remain open.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f010801, 0x7f010765)) }
}

@Suppress("unused")
val titaniumMenuHideSelectTabs = patch(
    name = "Titanium: Hide Select tabs (menu)",
    description = "Hides the Select tabs command in the tab overview overflow menu. Does not remove existing tabs.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f0107c3)) }
}

@Suppress("unused")
val titaniumMenuHideCloseTabs = patch(
    name = "Titanium: Hide Close all tabs / Incognito tabs (menu)",
    description = "Hides Close all tabs and Close all Incognito tabs. Individual tab closing remains available.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f0102cc, 0x7f0102d2)) }
}

@Suppress("unused")
val titaniumMenuHideSetDefault = patch(
    name = "Titanium: Hide Make Titanium default (menu)",
    description = "Hides the browser-menu invitation to make Titanium the default. The separate Hide default browser setting patch controls Settings.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f0103d4)) }
}

@Suppress("unused")
val titaniumMenuHideQuickActions = patch(
    name = "Titanium: Hide entire top quick-action row (menu)",
    description = "Hides the complete quick-action row (navigation, bookmark, download, reload and related actions). The regular toolbar is unaffected.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    dependsOn(titaniumMenuVisibility)
    execute { selectedMenuIds.addAll(listOf(0x7f010687)) }
}

/** Keep the three original, separately validated append-site removals. */
private fun removeTitaniumLegacyMenuRows(menu: MutableMethod, hideBrowsingData: Boolean,
    hidePasswords: Boolean, hideTranslate: Boolean) {
    val v159 = isTitanium159()
    val menuOwner = if (v159) titanium159Ref("Larg;", "Lcrg;") else MENU_OWNER
    val menuItem = if (v159) titanium159Ref("Lzy8;", "Lbz8;") else MENU_ITEM
    val menuList = if (v159) titanium159Ref("Leo8;", "Lgo8;") else MENU_LIST
    val appendName = if (v159) "G" else "E"
    val body = checkNotNull(menu.implementation)
    check(body.registerCount == 35)
    val insns = body.instructions
    val remove = mutableListOf<Int>()
    val producers = buildList {
        if (hideBrowsingData) add(MenuProducer(menuOwner, if (v159) "T" else "U", emptyList(), 4))
        if (hideTranslate) add(MenuProducer(if (v159) "Lq80;" else "La90;", if (v159) "n" else "o", listOf("Z"), 2))
    }
    for ((owner, name, args, expected) in producers) {
        val producer = Fingerprint(definingClass = owner, name = name,
            returnType = menuItem, parameters = args).method
        val id = if (owner == menuOwner) (if (v159) 0x7f010a71 else 0x7f010a5f) else (if (v159) 0x7f010e1c else 0x7f010df9)
        check(checkNotNull(producer.implementation).instructions.any {
            (it as? NarrowLiteralInstruction)?.narrowLiteral == id
        })
        val calls = menu.polishCalls(owner, name, menuItem, args)
        check(calls.size == expected) { "Menu producer changed: $owner/$name" }
        calls.forEach { i ->
            check(i + 2 < insns.size && insns[i + 1].opcode == Opcode.MOVE_RESULT_OBJECT)
            val add = insns[i + 2] as? FiveRegisterInstruction
            val r = (add as? ReferenceInstruction)?.reference as? MethodReference
            check(add?.opcode == Opcode.INVOKE_VIRTUAL && add.registerCount == 2 &&
                add.registerD == (insns[i + 1] as OneRegisterInstruction).registerA &&
                r?.definingClass == menuList && r.name == appendName &&
                r.returnType == "V" && r.parameterTypes.map { it.toString() } == listOf("Ljava/lang/Object;"))
            remove.add(i + 2)
        }
    }
    if (hidePasswords) {
        val parent = insns.indices.single { (insns[it] as? NarrowLiteralInstruction)?.narrowLiteral == (if (v159) 0x7f010998 else 0x7f010986) }
        val parentAdd = parent + 6
        val add = insns[parentAdd] as? FiveRegisterInstruction
        val ref = (add as? ReferenceInstruction)?.reference as? MethodReference
        val factory = (insns[parent + 3] as? ReferenceInstruction)?.reference as? MethodReference
        val ctor = (insns[parent + 5] as? ReferenceInstruction)?.reference as? MethodReference
        check(factory?.definingClass == (if (v159) "Lc80;" else "Lm80;") && factory.name == (if (v159) "j" else "i") &&
            insns[parent + 4].opcode == Opcode.MOVE_RESULT_OBJECT &&
            ctor?.definingClass == menuItem && ctor.name == "<init>" &&
            add?.opcode == Opcode.INVOKE_VIRTUAL && add.registerCount == 2 &&
            ref?.definingClass == menuList && ref.name == appendName && ref.returnType == "V")
        remove.add(parentAdd)
    }

    check(remove.distinct().size == producers.sumOf { it.expected } + (if (hidePasswords) 1 else 0))
    remove.forEach { body.replaceInstruction(it, BuilderInstruction10x(Opcode.NOP)) }
}

private data class MenuProducer(val owner: String, val name: String, val args: List<String>, val expected: Int)

/**
 * Filter the completed, newly constructed list, not the shared append API.
 * This is independent of the existing group and separator patches. The
 * original item models and callbacks of retained entries stay intact.
 * The original list is retained if filtering would leave an empty popup.
 */
private fun filterTitaniumMenuRows(menu: MutableMethod, ids: Set<Int>) {
    val v159 = isTitanium159()
    val menuOwner = if (v159) titanium159Ref("Larg;", "Lcrg;") else MENU_OWNER
    val menuItem = if (v159) titanium159Ref("Lzy8;", "Lbz8;") else MENU_ITEM
    val keyType = if (v159) titanium159Ref("Lahc;", "Lchc;") else "Lygc;"
    val propertyType = if (v159) titanium159Ref("Lwgc;", "Lygc;") else "Lugc;"
    val model = "Lorg/chromium/ui/modelutil/PropertyModel;"
    val list = "Ljava/util/ArrayList;"
    val listOwner = if (v159) titanium159Ref("Leo8;", "Lgo8;") else "Lfn8;"
    val modelList = if (v159) titanium159Ref("Laz8;", "Lcz8;") else "Lcy8;"
    val supplier = if (v159) "Lp80;" else "Lz80;"
    val itemKey = if (v159) "Ly70;" else "Li80;"
    check(classDefBy(menuItem).fields.any {
        it.name == "b" && it.type == model && (it.accessFlags and 1) != 0
    })
    check(classDefBy(listOwner).fields.any {
        it.name == "s" && it.type == list && (it.accessFlags and 1) != 0
    })
    check(classDefBy(itemKey).fields.any {
        it.name == "a" && it.type == keyType && (it.accessFlags and 9) == 9
    })
    val keyInit = Fingerprint(definingClass = itemKey, name = "<clinit>",
        returnType = "V", parameters = emptyList(), strings = listOf("MENU_ITEM_ID")).method
    check(checkNotNull(keyInit.implementation).instructions.isNotEmpty())
    val getId = Fingerprint(definingClass = model, name = "e",
        returnType = "I", parameters = listOf(propertyType)).method
    val keys = Fingerprint(definingClass = model, name = "j",
        returnType = list, parameters = emptyList()).method
    check(listOf(getId, keys).all { (it.accessFlags and 1) != 0 })
    val owner = mutableClassDefBy(menuOwner)
    val filterName = "tvgFilterMenuEntries"
    val mainName = "tvgFilterMainMenu"
    check(owner.methods.none { it.name == filterName || it.name == mainName })
    val filter = MutableMethod(ImmutableMethod(menuOwner, filterName,
        listOf(ImmutableMethodParameter(list, emptySet(), null)), "V",
        0x0009, emptySet(), emptySet(), ImmutableMethodImplementation(10,
            listOf(ImmutableInstruction10x(Opcode.RETURN_VOID)), emptyList(), emptyList())))
    val tests = ids.sorted().joinToString("\n") { id ->
        "const v6, 0x" + id.toString(16) + "\nif-eq v5, v6, :removed"
    }
    filter.addInstructionsWithLabels(0, """
        if-eqz p0, :done
        invoke-virtual {p0}, $list->size()I
        move-result v8
        if-lez v8, :done
        new-instance v0, $list
        invoke-direct {v0, v8}, $list-><init>(I)V
        const/4 v7, 0x0
        const/4 v2, 0x0
        :loop
        if-ge v7, v8, :finish
        invoke-virtual {p0, v7}, $list->get(I)Ljava/lang/Object;
        move-result-object v3
        add-int/lit8 v7, v7, 0x1
        instance-of v4, v3, $menuItem
        if-eqz v4, :keep
        check-cast v3, $menuItem
        iget-object v4, v3, $menuItem->b:$model
        if-eqz v4, :keep
        invoke-virtual {v4}, $model->j()$list
        move-result-object v5
        sget-object v6, $itemKey->a:$keyType
        invoke-virtual {v5, v6}, $list->contains(Ljava/lang/Object;)Z
        move-result v5
        if-eqz v5, :keep
        invoke-virtual {v4, v6}, $model->e($propertyType)I
        move-result v5
        $tests
        :keep
        invoke-virtual {v0, v3}, $list->add(Ljava/lang/Object;)Z
        goto :loop
        :removed
        const/4 v2, 0x1
        goto :loop
        :finish
        if-eqz v2, :done

        # Type 7 is the audited separator row (Lm80.o/p). Collapse
        # empty groups only after an actual item has been filtered.
        invoke-virtual {v0}, $list->size()I
        move-result v1
        const/4 v3, 0x0
        const/4 v4, 0x1
        :trim
        if-ge v3, v1, :tail
        invoke-virtual {v0, v3}, $list->get(I)Ljava/lang/Object;
        move-result-object v5
        instance-of v6, v5, $menuItem
        if-eqz v6, :regular
        check-cast v5, $menuItem
        iget v5, v5, $menuItem->a:I
        const/4 v6, 0x7
        if-ne v5, v6, :regular
        if-eqz v4, :separator
        invoke-virtual {v0, v3}, $list->remove(I)Ljava/lang/Object;
        add-int/lit8 v1, v1, -0x1
        goto :trim
        :separator
        const/4 v4, 0x1
        goto :advance
        :regular
        const/4 v4, 0x0
        :advance
        add-int/lit8 v3, v3, 0x1
        goto :trim
        :tail
        if-lez v1, :done
        if-eqz v4, :apply
        add-int/lit8 v1, v1, -0x1
        invoke-virtual {v0, v1}, $list->remove(I)Ljava/lang/Object;
        if-lez v1, :done
        :apply
        invoke-virtual {p0}, $list->clear()V
        invoke-virtual {p0, v0}, $list->addAll(Ljava/util/Collection;)Z
        :done
        return-void
    """.trimIndent())
    check(owner.methods.add(filter))
    val main = polishHelper(menuOwner, mainName, listOf(modelList), 2)
    main.addInstructionsWithLabels(0, """
        instance-of v0, p0, $listOwner
        if-eqz v0, :done
        check-cast p0, $listOwner
        iget-object v0, p0, $listOwner->s:$list
        invoke-static {v0}, $menuOwner->$filterName($list)V
        :done
        return-void
    """.trimIndent())
    check(owner.methods.add(main))
    val body = checkNotNull(menu.implementation)
    val returns = body.instructions.indices.filter { body.instructions[it].opcode == Opcode.RETURN_OBJECT }
    check(returns.size == 3 && returns.all {
        (body.instructions[it] as OneRegisterInstruction).registerA == 4
    }) { "Titanium menu model return paths changed" }
    returns.asReversed().forEach { index ->
        // Replace rather than prepend, so existing branch targets cannot
        // bypass the filter. The original object remains in v4.
        body.replaceInstruction(index, BuilderInstruction35c(Opcode.INVOKE_STATIC,
            1, 4, 0, 0, 0, 0, ImmutableMethodReference(menuOwner, mainName, listOf(modelList), "V")))
        menu.addInstructions(index + 1, "return-object v4")
    }

    // Lz80 is the stock static-list supplier used by Extensions, Passwords
    // and Save/share. Filter those lists at handoff; do not touch dynamic
    // history/bookmark suppliers or general RecyclerView models.
    val staticList = Fingerprint(definingClass = supplier, name = "get",
        returnType = "Ljava/lang/Object;", parameters = emptyList()).method
    val sb = checkNotNull(staticList.implementation)
    check(sb.registerCount == 1 && sb.instructions.size == 2 &&
        sb.instructions[0].opcode == Opcode.IGET_OBJECT &&
        (sb.instructions[0] as? ReferenceInstruction)?.reference.let {
            val f = it as? com.android.tools.smali.dexlib2.iface.reference.FieldReference
            f?.definingClass == supplier && f.name == "r" && f.type == list
        } && sb.instructions[1].opcode == Opcode.RETURN_OBJECT &&
        (sb.instructions[1] as OneRegisterInstruction).registerA == 0) {
        "Titanium static submenu supplier changed"
    }
    sb.replaceInstruction(1, BuilderInstruction35c(Opcode.INVOKE_STATIC,
        1, 0, 0, 0, 0, 0, ImmutableMethodReference(menuOwner, filterName, listOf(list), "V")))
    staticList.addInstructions(2, "return-object v0")
}

/** The inflated root is a FrameLayout (res/_q1.xml); the actual visible
 * surface is its child app_menu_content_container (0x7f01011c). Apply the
 * shape immediately before PopupWindow.setContentView, after the optional
 * low-end root nine-patch and all stock geometry calculations. */
@Suppress("unused")
val titaniumCustomMenuCorners = patch(
    name = "Titanium: Custom menu corners",
    description = "Changes the visible browser menu corner radius in dp, preserving theme colors and stock padding. Removes the old fixed-radius outer background.",
    default = false
) {
    category("Browser menu")
    compatibleWith(titaniumCompatibility158And159)
    val radius by intOption(key = "radiusDp", default = 8,
        values = mapOf("Square (0 dp)" to 0, "4 dp" to 4, "8 dp" to 8, "12 dp" to 12, "16 dp" to 16, "24 dp" to 24),
        title = "Menu corner radius", description = "Corner radius of the browser menu.", required = true)
    execute {
        val radiusDp = radius ?: 8
        check(radiusDp in 0..24)
        println("[TVG/Titanium] Menu corners: radius=${radiusDp}dp")
        val popupWindow = "Landroid/widget/PopupWindow;"
        val target = Fingerprint(definingClass = POPUP, name = "l",
            parameters = listOf("Landroid/view/ContextThemeWrapper;", VIEW, "Z",
                "Ljava/lang/Integer;", "Landroid/graphics/Rect;", "Z", "Z"),
            returnType = "V").method
        val body = checkNotNull(target.implementation)
        check(body.registerCount == (if (isTitanium159()) 33 else 30) &&
            body.instructions.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == 0x7f01011e } &&
            body.instructions.any { (it as? NarrowLiteralInstruction)?.narrowLiteral == (if (isTitanium159()) 0x7f09061c else 0x7f090613) } &&
            body.instructions.any {
                val r = (it as? ReferenceInstruction)?.reference as? MethodReference
                it.opcode == Opcode.INVOKE_STATIC && r?.definingClass == POPUP_LAYOUT &&
                    r.name == "b" && r.returnType == "Landroid/view/ViewGroup;" &&
                    r.parameterTypes.map { p -> p.toString() } == listOf("Landroid/view/ContextThemeWrapper;", "Z")
            }) { "Titanium app menu layout fingerprint changed" }
        val sites = target.polishCalls(popupWindow, "setContentView", "V", listOf(VIEW))
        check(sites.size == 1) { "Expected one app menu setContentView, found ${sites.size}" }
        val call = body.instructions[sites.single()] as FiveRegisterInstruction
        check(call.registerCount == 2 && call.registerC == 7 && call.registerD == 5) {
            "Titanium app menu content registers changed"
        }
        val clazz = mutableClassDefBy(POPUP)
        val name = "tvgSetRoundedMenuContent"
        val args = listOf(popupWindow, VIEW)
        check(clazz.methods.none { it.name == name })
        val helper = polishHelper(POPUP, name, args, 10)
        helper.addInstructionsWithLabels(0, """
            if-eqz p1, :stock
            const v0, 0x7f01011c
            invoke-virtual {p1, v0}, ${VIEW}->findViewById(I)${VIEW}
            move-result-object v0
            instance-of v1, v0, Landroid/widget/LinearLayout;
            if-eqz v1, :stock

            # v0 is the visible menu surface, not the outer FrameLayout.
            invoke-virtual {v0}, ${VIEW}->getBackground()${DRAWABLE}
            move-result-object v1
            instance-of v2, v1, ${GRADIENT}
            if-eqz v2, :make_shape
            invoke-virtual {v1}, ${DRAWABLE}->mutate()${DRAWABLE}
            move-result-object v1
            check-cast v1, ${GRADIENT}
            goto :radius
            :make_shape
            instance-of v2, v1, Landroid/graphics/drawable/ColorDrawable;
            if-eqz v2, :theme_color
            check-cast v1, Landroid/graphics/drawable/ColorDrawable;
            invoke-virtual {v1}, Landroid/graphics/drawable/ColorDrawable;->getColor()I
            move-result v2
            goto :new_shape
            :theme_color
            # The stock low-end menu uses this semantic theme color.
            invoke-virtual {v0}, ${VIEW}->getContext()Landroid/content/Context;
            move-result-object v1
            const v2, ${if (isTitanium159()) 0x7f050187 else 0x7f050185}
            const-string v3, "SemanticColorUtils"
            invoke-static {v1, v2, v3}, ${if (isTitanium159()) titanium159Ref("Lk49;", "Lm49;") else "Ll39;"}->c(Landroid/content/Context;ILjava/lang/String;)I
            move-result v2
            :new_shape
            new-instance v1, ${GRADIENT}
            invoke-direct {v1}, ${GRADIENT}-><init>()V
            invoke-virtual {v1, v2}, ${GRADIENT}->setColor(I)V
            :radius
            invoke-virtual {v0}, ${VIEW}->getResources()Landroid/content/res/Resources;
            move-result-object v2
            invoke-virtual {v2}, Landroid/content/res/Resources;->getDisplayMetrics()Landroid/util/DisplayMetrics;
            move-result-object v2
            iget v2, v2, Landroid/util/DisplayMetrics;->density:F
            const/16 v3, $radiusDp
            int-to-float v3, v3
            mul-float v2, v2, v3
            invoke-virtual {v1, v2}, ${GRADIENT}->setCornerRadius(F)V

            # Replacing a background can change padding. Keep all four
            # original content insets and then clip children to the shape.
            invoke-virtual {v0}, ${VIEW}->getPaddingLeft()I
            move-result v2
            invoke-virtual {v0}, ${VIEW}->getPaddingTop()I
            move-result v3
            invoke-virtual {v0}, ${VIEW}->getPaddingRight()I
            move-result v4
            invoke-virtual {v0}, ${VIEW}->getPaddingBottom()I
            move-result v5
            invoke-virtual {v0, v1}, ${VIEW}->setBackground(${DRAWABLE})V
            invoke-virtual {v0, v2, v3, v4, v5}, ${VIEW}->setPadding(IIII)V
            const/4 v1, 0x1
            invoke-virtual {v0, v1}, ${VIEW}->setClipToOutline(Z)V
            invoke-virtual {v0}, ${VIEW}->invalidateOutline()V

            # Remove the old fixed-corner outer background, including the
            # low-end nine-patch, after the width/position calculation.
            invoke-virtual {p1}, ${VIEW}->getPaddingLeft()I
            move-result v2
            invoke-virtual {p1}, ${VIEW}->getPaddingTop()I
            move-result v3
            invoke-virtual {p1}, ${VIEW}->getPaddingRight()I
            move-result v4
            invoke-virtual {p1}, ${VIEW}->getPaddingBottom()I
            move-result v5
            const/4 v1, 0x0
            invoke-virtual {p1, v1}, ${VIEW}->setClipToOutline(Z)V
            invoke-virtual {p1, v1}, ${VIEW}->setBackgroundColor(I)V
            invoke-virtual {p1, v2, v3, v4, v5}, ${VIEW}->setPadding(IIII)V

            :stock
            invoke-virtual {p0, p1}, ${popupWindow}->setContentView(${VIEW})V
            return-void
        """.trimIndent())
        check(clazz.methods.add(helper))
        target.polishReplace(sites.single(), ImmutableMethodReference(POPUP, name, args, "V"))
    }
}
