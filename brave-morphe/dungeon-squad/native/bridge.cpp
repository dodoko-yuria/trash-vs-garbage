#include "lookup.hpp"
#include <jni.h>
#include <dlfcn.h>
#include <link.h>
#include <shadowhook.h>
#include <atomic>
#include <cstring>
#include <memory>
#include <mutex>
#include <initializer_list>

namespace {
struct Il2CppString;
using Get2 = Il2CppString* (*)(Il2CppString*, Il2CppString*, const void*);
using Get3 = Il2CppString* (*)(Il2CppString*, Il2CppString*, uint8_t*, const void*);
using Chars = const char16_t* (*)(Il2CppString*);
using Length = int32_t (*)(Il2CppString*);
using NewString = Il2CppString* (*)(const char16_t*, int32_t);
struct Target { uintptr_t rva; unsigned char head[16]; };
#if defined(__aarch64__)
constexpr Target T2{0x1ce0c84, {0xf6,0x0f,0x1d,0xf8,0xf5,0x53,0x01,0xa9,0xf3,0x7b,0x02,0xa9,0xd6,0x6d,0x01,0xb0}};
constexpr Target T3{0x1ce2298, {0xff,0x03,0x01,0xd1,0xf7,0x5b,0x01,0xa9,0xf5,0x53,0x02,0xa9,0xf3,0x7b,0x03,0xa9}};
#elif defined(__arm__)
constexpr Target T2{0x1c84348, {0xf0,0x48,0x2d,0xe9,0x08,0xd0,0x4d,0xe2,0x08,0x61,0x9f,0xe5,0x00,0x50,0xa0,0xe1}};
constexpr Target T3{0x1c86078, {0xf0,0x41,0x2d,0xe9,0x08,0xd0,0x4d,0xe2,0x20,0x71,0x9f,0xe5,0x00,0x60,0xa0,0xe1}};
#else
#error Unsupported Dungeon Squad ABI
#endif
std::shared_ptr<const dungeon::Dictionary> dictionary;
std::atomic<bool> enabled{false}, ready{false};
std::mutex installMutex;
void* original2 = nullptr;
void* original3 = nullptr;
void* retainedLibrary = nullptr;
void* hook2 = nullptr;
void* hook3 = nullptr;
bool permanentFailure = false;
Chars chars = nullptr;
Length length = nullptr;
NewString makeString = nullptr;

struct SegmentCheck { uintptr_t base, address; bool found; };
int checkSegment(dl_phdr_info* info, size_t, void* context) {
    auto& q = *static_cast<SegmentCheck*>(context);
    if (info->dlpi_addr != q.base) return 0;
    for (size_t i = 0; i < info->dlpi_phnum; ++i) {
        const auto& p = info->dlpi_phdr[i];
        if (p.p_type != PT_LOAD || (p.p_flags & (PF_R | PF_X)) != (PF_R | PF_X)) continue;
        uintptr_t start = q.base + p.p_vaddr;
        if (q.address >= start && p.p_memsz >= 16 && q.address - start <= p.p_memsz - 16) { q.found = true; break; }
    }
    return 1;
}
void* verifyTarget(uintptr_t base, const Target& target) {
    SegmentCheck check{base, base + target.rva, false};
    dl_iterate_phdr(checkSegment, &check);
    auto* address = reinterpret_cast<void*>(check.address);
    return check.found && std::memcmp(address, target.head, sizeof(target.head)) == 0 ? address : nullptr;
}
Il2CppString* translated(Il2CppString* category, Il2CppString* key) {
    if (!ready.load(std::memory_order_acquire) || !enabled.load(std::memory_order_acquire) || !category || !key) return nullptr;
    auto data = std::atomic_load(&dictionary);
    if (!data) return nullptr;
    int32_t a = length(category), b = length(key);
    if (a <= 0 || b <= 0 || a >= static_cast<int32_t>(dungeon::MaxKey) || b > static_cast<int32_t>(dungeon::MaxKey) - a - 1) return nullptr;
    const auto* ca = chars(category); const auto* cb = chars(key);
    if (!ca || !cb) return nullptr;
    const auto* value = dungeon::find(*data, {ca, static_cast<size_t>(a)}, {cb, static_cast<size_t>(b)});
    return value ? makeString(value->data(), static_cast<int32_t>(value->size())) : nullptr;
}
Il2CppString* proxy2(Il2CppString* category, Il2CppString* key, const void* method) {
    if (auto* value = translated(category, key)) return value;
    return reinterpret_cast<Get2>(original2)(category, key, method);
}
Il2CppString* proxy3(Il2CppString* category, Il2CppString* key, uint8_t* found, const void* method) {
    if (found) if (auto* value = translated(category, key)) { *found = 1; return value; }
    return reinterpret_cast<Get3>(original3)(category, key, found, method);
}
JavaVM* vm = nullptr;
jclass javaBridge = nullptr;
jmethodID selectionCallback = nullptr;

bool persistSelection(bool russian) {
    if (!vm || !javaBridge || !selectionCallback) return false;
    JNIEnv* env = nullptr;
    bool attached = false;
    jint result = vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6);
    if (result == JNI_EDETACHED) {
        if (vm->functions->AttachCurrentThread(vm, reinterpret_cast<void**>(&env), nullptr) != JNI_OK) return false;
        attached = true;
    } else if (result != JNI_OK) return false;
    jboolean saved = env->CallStaticBooleanMethod(javaBridge, selectionCallback, russian ? JNI_TRUE : JNI_FALSE);
    bool ok = !env->ExceptionCheck() && saved == JNI_TRUE;
    if (env->ExceptionCheck()) { env->ExceptionDescribe(); env->ExceptionClear(); }
    if (attached) vm->DetachCurrentThread();
    return ok;
}
#include "menu.hpp"

bool copyString(JNIEnv* env, jstring input, dungeon::Text& out, size_t limit) {
    if (!input) return false;
    jsize n = env->GetStringLength(input);
    if (n <= 0 || static_cast<size_t>(n) > limit) return false;
    out.resize(static_cast<size_t>(n));
    const jchar* value = env->GetStringChars(input, nullptr);
    if (!value) return false;
    for (jsize i = 0; i < n; ++i) out[static_cast<size_t>(i)] = static_cast<char16_t>(value[i]);
    env->ReleaseStringChars(input, value);
    return true;
}
}

extern "C" JNIEXPORT jboolean JNICALL
Java_app_trashvsgarbage_extension_dungeonsquad_NativeLocalizationBridge_nativePublish(
    JNIEnv* env, jclass, jobjectArray keys, jobjectArray values, jboolean active) {
    if (!keys || !values || env->GetArrayLength(keys) != static_cast<jsize>(dungeon::Count) || env->GetArrayLength(values) != static_cast<jsize>(dungeon::Count)) return JNI_FALSE;
    try {
        auto next = std::make_shared<dungeon::Dictionary>();
        next->reserve(dungeon::Count);
        for (jsize i = 0; i < static_cast<jsize>(dungeon::Count); ++i) {
            auto k = static_cast<jstring>(env->GetObjectArrayElement(keys, i));
            if (env->ExceptionCheck()) return JNI_FALSE;
            auto v = static_cast<jstring>(env->GetObjectArrayElement(values, i));
            if (env->ExceptionCheck()) { env->DeleteLocalRef(k); return JNI_FALSE; }
            dungeon::Entry e;
            bool ok = copyString(env, k, e.key, dungeon::MaxKey) && copyString(env, v, e.value, 16384);
            env->DeleteLocalRef(k); env->DeleteLocalRef(v);
            if (!ok) return JNI_FALSE;
            next->push_back(std::move(e));
        }
        if (!dungeon::finalize(*next)) return JNI_FALSE;
        std::atomic_store(&dictionary, std::shared_ptr<const dungeon::Dictionary>(std::move(next)));
        enabled.store(active == JNI_TRUE, std::memory_order_release);
        return JNI_TRUE;
    } catch (const std::bad_alloc&) { return JNI_FALSE; }
}

extern "C" JNIEXPORT void JNICALL
Java_app_trashvsgarbage_extension_dungeonsquad_NativeLocalizationBridge_nativeSetEnabled(JNIEnv*, jclass, jboolean active) {
    enabled.store(active == JNI_TRUE, std::memory_order_release);
}

// 0 installed; 1 library not loaded yet; negative means fail closed.
extern "C" JNIEXPORT jint JNICALL
Java_app_trashvsgarbage_extension_dungeonsquad_NativeLocalizationBridge_nativeInstall(JNIEnv* env, jclass cls) {
    std::lock_guard<std::mutex> lock(installMutex);
    if (ready.load(std::memory_order_acquire)) return 0;
    if (permanentFailure) return -5;
    if (!std::atomic_load(&dictionary)) return -1;
    void* lib = dlopen("libil2cpp.so", RTLD_NOW | RTLD_NOLOAD);
    if (!lib) return 1;
    auto* symbol = dlsym(lib, "il2cpp_string_chars");
    Dl_info info{};
    chars = reinterpret_cast<Chars>(symbol);
    length = reinterpret_cast<Length>(dlsym(lib, "il2cpp_string_length"));
    makeString = reinterpret_cast<NewString>(dlsym(lib, "il2cpp_string_new_utf16"));
    if (!chars || !length || !makeString || !dladdr(symbol, &info) || !info.dli_fbase) { dlclose(lib); return -2; }
    uintptr_t base = reinterpret_cast<uintptr_t>(info.dli_fbase);
    void* p2 = verifyTarget(base, T2); void* p3 = verifyTarget(base, T3);
    if (!p2 || !p3) { dlclose(lib); return -3; }
    if (shadowhook_init(SHADOWHOOK_MODE_UNIQUE, false) != 0) { dlclose(lib); return -4; }
    if (!javaBridge) {
        if (env->GetJavaVM(&vm) != JNI_OK) { dlclose(lib); return -9; }
        selectionCallback = env->GetStaticMethodID(cls, "onLanguageSelected", "(Z)Z");
        if (!selectionCallback) { env->ExceptionClear(); dlclose(lib); return -9; }
        javaBridge = static_cast<jclass>(env->NewGlobalRef(cls));
        if (!javaBridge) { dlclose(lib); return -9; }
    }
    retainedLibrary = lib;
    hook2 = shadowhook_hook_func_addr(p2, reinterpret_cast<void*>(proxy2), &original2);
    if (hook2 && original2) hook3 = shadowhook_hook_func_addr(p3, reinterpret_cast<void*>(proxy3), &original3);
    if (!hook2 || !hook3 || !original2 || !original3) {
        // Never tear down trampolines under running Unity threads. Any installed proxy stays pass-through.
        enabled.store(false, std::memory_order_release);
        permanentFailure = true;
        return -5;
    }
    if (!menu::install(lib, base)) {
        enabled.store(false, std::memory_order_release);
        permanentFailure = true;
        return -10;
    }
    ready.store(true, std::memory_order_release);
    return 0;
}
