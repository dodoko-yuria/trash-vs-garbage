// Included from bridge.cpp inside its anonymous namespace.
namespace menu {
using Ptr = void*;
using Method = const void*;
using Unary = void (*)(Ptr, const void*);
using Select = void (*)(Ptr, int32_t, const void*);
#if defined(__aarch64__)
constexpr Target Awake{0x1dcc0ec,{0xf5,0x53,0xbe,0xa9,0xf3,0x7b,0x01,0xa9,0x75,0x66,0x01,0xb0,0x74,0x50,0x01,0xb0}};
constexpr Target Press{0x3877548,{0xf4,0x0f,0x1e,0xf8,0xf3,0x7b,0x01,0xa9,0x94,0x91,0x00,0xb0,0x88,0x4a,0x4f,0x39}};
constexpr Target Choose{0x1dcbf14,{0xf5,0x53,0xbe,0xa9,0xf3,0x7b,0x01,0xa9,0x75,0x66,0x01,0xd0,0x74,0x51,0x01,0x90}};
constexpr Target Open{0x1b48570,{0xf4,0x0f,0x1e,0xf8,0xf3,0x7b,0x01,0xa9,0x94,0x7a,0x01,0x90,0x73,0x65,0x01,0xf0}};
#elif defined(__arm__)
constexpr Target Awake{0x1db625c,{0x30,0x48,0x2d,0xe9,0x8c,0x50,0x9f,0xe5,0x00,0x40,0xa0,0xe1,0x05,0x50,0x8f,0xe0}};
constexpr Target Press{0x3f5cb94,{0x30,0x48,0x2d,0xe9,0x98,0x50,0x9f,0xe5,0x00,0x40,0xa0,0xe1,0x05,0x50,0x8f,0xe0}};
constexpr Target Choose{0x1db6024,{0x30,0x48,0x2d,0xe9,0xc8,0x50,0x9f,0xe5,0x01,0x40,0xa0,0xe1,0x05,0x50,0x8f,0xe0}};
constexpr Target Open{0x1a6a214,{0x10,0x40,0x2d,0xe9,0x90,0x40,0x9f,0xe5,0x04,0x40,0x8f,0xe0,0x00,0x00,0xd4,0xe5}};
#endif

struct Api {
    Ptr (*domain)();
    const Ptr* (*assemblies)(Ptr, size_t*);
    Ptr (*image)(Ptr);
    const char* (*imageName)(Ptr);
    Ptr (*klass)(Ptr,const char*,const char*);
    Ptr (*objectClass)(Ptr);
    Ptr (*parent)(Ptr);
    Method (*methods)(Ptr,void**);
    const char* (*methodName)(Method);
    uint32_t (*paramCount)(Method);
    Ptr (*param)(Method,uint32_t);
    char* (*typeName)(Ptr);
    bool (*generic)(Method);
    uint32_t (*flags)(Method,uint32_t*);
    Ptr (*invoke)(Method,Ptr,void**,Ptr*);
    Ptr (*classType)(Ptr);
    Ptr (*typeObject)(Ptr);
    void (*release)(void*);
} api{};
void *origAwake=nullptr,*origPress=nullptr,*origChoose=nullptr,*origOpen=nullptr;
thread_local bool russianPress=false;
constexpr auto RussianName = u"TVG_Russian";

bool bind(Ptr lib) {
#define BIND(field, symbol) api.field = reinterpret_cast<decltype(api.field)>(dlsym(lib, "il2cpp_" symbol)); if (!api.field) return false
    BIND(domain,"domain_get"); BIND(assemblies,"domain_get_assemblies");
    BIND(image,"assembly_get_image"); BIND(imageName,"image_get_name");
    BIND(klass,"class_from_name"); BIND(objectClass,"object_get_class"); BIND(parent,"class_get_parent");
    BIND(methods,"class_get_methods"); BIND(methodName,"method_get_name"); BIND(paramCount,"method_get_param_count");
    BIND(param,"method_get_param"); BIND(typeName,"type_get_name"); BIND(generic,"method_is_generic");
    BIND(flags,"method_get_flags"); BIND(invoke,"runtime_invoke"); BIND(classType,"class_get_type");
    BIND(typeObject,"type_get_object"); BIND(release,"free");
#undef BIND
    return true;
}
Ptr klass(const char* image, const char* ns, const char* name) {
    auto domain=api.domain();
    if (!domain) return nullptr;
    size_t count=0; auto assemblies=api.assemblies(domain,&count);
    if (!assemblies || count>4096) return nullptr;
    for (size_t i=0;i<count;++i) {
        auto img=api.image(assemblies[i]); auto n=img?api.imageName(img):nullptr;
        if(n && !std::strcmp(n,image)) return api.klass(img,ns,name);
    }
    return nullptr;
}
Method method(Ptr c,const char* name,std::initializer_list<const char*> types,bool isStatic) {
    for (;c;c=api.parent(c)) {
        void* iter=nullptr; Method found=nullptr;
        while(auto m=api.methods(c,&iter)) {
            const char* n=api.methodName(m); uint32_t impl=0;
            if(!n || std::strcmp(n,name) || api.generic(m) || api.paramCount(m)!=types.size() ||
               bool(api.flags(m,&impl)&0x10)!=isStatic) continue;
            uint32_t i=0; bool equal=true;
            for(auto expected:types) {
                auto p=api.param(m,i++);
                auto type=p?api.typeName(p):nullptr;
                if(!type || std::strcmp(type,expected)) equal=false;
                if(type) api.release(type);
            }
            if(equal) { if(found) return nullptr; found=m; }
        }
        if(found) return found;
    }
    return nullptr;
}
struct Invocation {
    bool ok=false;
    Ptr value=nullptr;
};
Invocation call(Method m,Ptr obj,std::initializer_list<Ptr> args={}) {
    if(!m || args.size()>4) return {};
    Ptr argv[4]={}; size_t i=0;
    for(auto arg:args) argv[i++]=arg;
    Ptr exception=nullptr;
    auto value=api.invoke(m,obj,args.size()?argv:nullptr,&exception);
    return {!exception,exception?nullptr:value};
}
Invocation member(Ptr obj,const char* name,std::initializer_list<const char*> types={},std::initializer_list<Ptr> args={}) {
    return obj?call(method(api.objectClass(obj),name,types,false),obj,args):Invocation{};
}
Il2CppString* text(dungeon::View s) { return makeString(s.data(),static_cast<int32_t>(s.size())); }
bool equal(Ptr value,dungeon::View expected) {
    auto str=static_cast<Il2CppString*>(value);
    return str && length(str)==static_cast<int32_t>(expected.size()) && chars(str) &&
        dungeon::View(chars(str),expected.size())==expected;
}
Ptr child(Ptr transform,dungeon::View path) {
    auto name=text(path);
    return name?member(transform,"Find",{"System.String"},{name}).value:nullptr;
}
void addRussian(Ptr rootTransform) {
    if(!rootTransform) return;
    auto block=child(rootTransform,u"Panel/LanguageBlock");
    if(!block || child(block,RussianName)) return;
    auto en=child(block,u"EN");
    auto go=member(en,"get_gameObject").value;
    if(!go) return;
    auto objectClass=klass("UnityEngine.CoreModule.dll","UnityEngine","Object");
    auto tmpClass=klass("Unity.TextMeshPro.dll","TMPro","TextMeshProUGUI");
    auto instantiate=method(objectClass,"Instantiate",{"UnityEngine.Object","UnityEngine.Transform","System.Boolean"},true);
    auto destroy=method(objectClass,"Destroy",{"UnityEngine.Object"},true);
    auto component=method(api.objectClass(go),"GetComponent",{"System.Type"},false);
    auto rename=method(api.objectClass(go),"set_name",{"System.String"},false);
    auto setActive=method(api.objectClass(go),"SetActive",{"System.Boolean"},false);
    auto setText=method(tmpClass,"set_text",{"System.String"},false);
    auto type=tmpClass?api.typeObject(api.classType(tmpClass)):nullptr;
    auto name=text(RussianName), label=text(u"РУССКИЙ");
    // All methods must be resolved before cloning. The original EN is untouched.
    if(!instantiate || !destroy || !component || !rename || !setActive || !setText || !type || !name || !label ||
       !call(component,go,{type}).value) return;
    bool worldPositionStays=false;
    auto clone=call(instantiate,nullptr,{go,block,&worldPositionStays}).value;
    if(!clone) return;
    auto tmp=call(component,clone,{type}).value;
    if(!tmp || !call(rename,clone,{name}).ok || !call(setText,tmp,{label}).ok) {
        bool inactive=false;
        call(setActive,clone,{&inactive});
        call(destroy,nullptr,{clone});
        return;
    }
    // Unity's existing VerticalLayoutGroup orders the new sibling.
    auto transform=member(clone,"get_transform").value;
    member(transform,"SetAsLastSibling");
}
void awake(Ptr self,const void* mi) {
    reinterpret_cast<Unary>(origAwake)(self,mi);
    if(ready.load(std::memory_order_acquire)) addRussian(member(self,"get_transform").value);
}
void open(Ptr self,const void* mi) {
    reinterpret_cast<Unary>(origOpen)(self,mi);
    if(!ready.load(std::memory_order_acquire)) return;
    auto goClass=klass("UnityEngine.CoreModule.dll","UnityEngine","GameObject");
    auto find=method(goClass,"Find",{"System.String"},true);
    for(auto name:{u"PopupLanguage",u"PopupLanguage(Clone)"}) {
        auto str=text(name);
        if(!str) continue;
        auto go=call(find,nullptr,{str}).value;
        if(go) addRussian(member(go,"get_transform").value);
    }
}
void press(Ptr self,const void* mi) {
    bool previous=russianPress;
    russianPress=false;
    if(ready.load(std::memory_order_acquire)) {
        auto go=member(self,"get_gameObject").value;
        if(equal(member(go,"get_name").value,RussianName)) {
            auto t=member(go,"get_transform").value;
            auto p=member(t,"get_parent").value;
            russianPress=equal(member(p,"get_name").value,u"LanguageBlock");
        }
    }
    reinterpret_cast<Unary>(origPress)(self,mi);
    russianPress=previous;
}
void choose(Ptr self,int32_t language,const void* mi) {
    if(ready.load(std::memory_order_acquire)) {
        // Original callbacks use EN=10, KR=23, JA=22, SC=40, TC=41.
        if(language==10 || language==23 || language==22 || language==40 || language==41) {
            bool ru=russianPress && language==10;
            if(persistSelection(ru)) enabled.store(ru,std::memory_order_release);
        }
    }
    reinterpret_cast<Select>(origChoose)(self,language,mi);
}
bool install(Ptr lib,uintptr_t base) {
    if(!bind(lib)) return false;
    auto a=verifyTarget(base,Awake),p=verifyTarget(base,Press),c=verifyTarget(base,Choose),o=verifyTarget(base,Open);
    if(!a || !p || !c || !o) return false;
    return shadowhook_hook_func_addr(c,reinterpret_cast<void*>(choose),&origChoose) && origChoose &&
        shadowhook_hook_func_addr(p,reinterpret_cast<void*>(press),&origPress) && origPress &&
        shadowhook_hook_func_addr(a,reinterpret_cast<void*>(awake),&origAwake) && origAwake &&
        shadowhook_hook_func_addr(o,reinterpret_cast<void*>(open),&origOpen) && origOpen;
}
}
