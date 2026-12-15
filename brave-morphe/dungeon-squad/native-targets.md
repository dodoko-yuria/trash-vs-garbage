# Pinned native localization targets

Dungeon Squad 1.08.12, Unity 2021.3.45f1, IL2CPP metadata version 31. Inspection of the supplied APK, not a runtime trace.

| Input | SHA-256 |
| --- | --- |
| global-metadata.dat | 1205518cd3c780c15425d38265eff926b6c52b600c0f3537540f4f2b88d7ee2d |
| arm64-v8a/libil2cpp.so | 785184c56559c4069b666e4d7c579113f1b8a3b7e9a7784ccf69493d4d092de6 |
| armeabi-v7a/libil2cpp.so | 49e7de05628dab38e0b46a96ab3d6d3cbce7a82a7d124ee645627294b4a74097 |

Both ABIs export il2cpp_domain_get, il2cpp_domain_get_assemblies, il2cpp_class_from_name, il2cpp_class_get_method_from_name, il2cpp_string_new_utf16, il2cpp_thread_attach, il2cpp_runtime_invoke and il2cpp_field_get_offset.

## Metadata candidates

Global namespace type TableDataMgr (type definition 687) contains dataStrings, fontBase, font_JP, font_TC, font_SC, and the following methods. Type indices are metadata indices, not addresses or CLR type names.

| Method | Metadata token | Parameter type indices | Return type index |
| --- | --- | --- | --- |
| GetString | 0x060044e2 | 14185, 13439 | 21632 |
| GetString | 0x060044e8 | 14185, 21239, 16777, 11101 | 21632 |
| GetString | 0x06004509 | 16777 | 21632 |
| GetString | 0x06004514 | 14185, 16777 | 21632 |
| GetString | 0x0600452c | 14185, 21239, 13439, 11101 | 21632 |
| GetString | 0x0600453d | 14185 | 21632 |
| GetString | 0x06004541 | 21632, 21632, 8140 | 21632 |
| GetString | 0x06004545 | 17181, 11101 | 21632 |
| GetString | 0x06004588 | 21632, 21632 | 21632 |
| GetString | 0x0600458c | 14185, 21239, 11101 | 21632 |
| get_settingLanguage | 0x0600454b | none | 21763 |
| ChangeLanguage | 0x0600455f | 21763 | 23013 |

Static disassembly establishes that GetString 0x06004588 and 0x06004541 are static string-table lookups. The former accepts category/key and returns the original key on lookup failure; the latter also writes a one-byte success flag. Full coverage and formatter ordering still require runtime tests. Do not select overloads by arity alone. Resolve exact parameter types/tokens and confirm actual category/key flow before installing a hook. PopupLanguage contains OnClickEN, OnClickKR, OnClickJA, OnClickSC and OnClickTC. FontMgr exposes FontConvert. No sixth option or enum value has been verified.

## Cyrillic

The embedded source font cmaps were inspected with fontTools. BestTen-DOT, NotoSerifSC-Regular and NotoSerifTC-Regular cover all 66 Russian alphabet code points; Galmuri9 covers none. Source font coverage is not evidence that a TextMeshPro SDF atlas includes the glyphs. Verify TMP atlas population mode and fallback list, then provide an appropriate dynamic or baked fallback without replacing original fonts.

## Integration constraints

- Keep five serialized language fields and the original locale enum intact until proven extensible.
- Use a separate Russian-mode state; delegate unknown keys and disabled mode to the original lookup.
- Install hooks only on validated ABI and version. Confirm IL2CPP thread affinity and managed allocation requirements.
- Add a sixth menu entry and refresh path only after the actual callback and serialized prefab structure are understood.
- No protection, licensing or purchase logic is modified. No original APK or extracted game binary is included.


## Verified native addresses (RVA, not absolute addresses)

Recovered from the Assembly-CSharp.dll code-generation module by reading ELF relative relocations and indexing method pointers by metadata token RID minus one. Both methods have static flags 0x0096. ARMv7 targets use ARM instructions, not Thumb.

| Token | ARM64 RVA | ARMv7 RVA |
| --- | --- | --- |
| 0x06004588 | 0x1ce0c84 | 0x1c84348 |
| 0x06004541 | 0x1ce2298 | 0x1c86078 |

The 16-byte prologues are pinned in native/bridge.cpp. ARM64 branch decoding located 4,416 direct branches/calls to the two-string method and 21 to the three-argument method. These are static instruction references, not a runtime coverage measurement. An ARM64 caller at 0xd10e00 passes the literal UI as the first argument (metadata literal 8300); the common key builder uses a hyphen literal (797). The native overlay instead uses the original category/key dictionary separator and folds ASCII case after verifying no collisions among all 4,064 keys. Trailing spaces are preserved.

The two-argument method is called with an additional IL2CPP method-info argument. The three-argument method takes a pointer to a one-byte success flag followed by method info. Its caller at 0x1ce2220 consumes that flag. Unknown/disabled lookups delegate to the original method. No claim is made that every remaining overload reaches these two methods.

The native bridge is experimental and not automatically installed. Native allocation is performed using the game's own il2cpp_string_new_utf16 export on the original managed caller thread. There is no JNI call or file access during text lookup.
