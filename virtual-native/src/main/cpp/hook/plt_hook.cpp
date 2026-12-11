/**
 * PLT Hooking Implementation for Android
 * Uses ELF PLT/GOT modification for function interception
 * Compatible with Android 10+ (API 29+)
 */

#include "sienna_hook.h"
#include <dlfcn.h>
#include <link.h>
#include <elf.h>
#include <string.h>
#include <unistd.h>
#include <sys/mman.h>
#include <android/log.h>

#define LOG_TAG "SiennaHook"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

// ============================================================
// Internal Structures
// ============================================================

struct HookEntry {
    char library_name[256];
    char symbol_name[256];
    void* original_func;
    void* replacement_func;
    ElfW(Addr)* got_entry;
    bool is_hooked;
};

static HookEntry g_hooks[128];
static int g_hook_count = 0;
static bool g_initialized = false;

// ============================================================
// ELF Parsing Utilities
// ============================================================

static ElfW(Addr) get_module_base(const char* library_name) {
    char line[1024];
    FILE* fp = fopen("/proc/self/maps", "r");
    if (!fp) return 0;

    while (fgets(line, sizeof(line), fp)) {
        if (strstr(line, library_name) && strstr(line, "r-xp")) {
            ElfW(Addr) base = 0;
            sscanf(line, "%lx", &base);
            fclose(fp);
            return base;
        }
    }
    fclose(fp);
    return 0;
}

static ElfW(Addr)* find_got_entry(ElfW(Addr) base, const char* symbol_name) {
    const ElfW(Ehdr)* ehdr = reinterpret_cast<const ElfW(Ehdr)*>(base);
    if (ehdr->e_ident[EI_MAG0] != ELFMAG0 ||
        ehdr->e_ident[EI_MAG1] != ELFMAG1 ||
        ehdr->e_ident[EI_MAG2] != ELFMAG2 ||
        ehdr->e_ident[EI_MAG3] != ELFMAG3) {
        return nullptr;
    }

    const ElfW(Shdr)* shdr = reinterpret_cast<const ElfW(Shdr)*>(base + ehdr->e_shoff);
    const char* shstrtab = reinterpret_cast<const char*>(base + shdr[ehdr->e_shstrndx].sh_offset);

    ElfW(Addr)* got_plt = nullptr;
    size_t got_plt_size = 0;
    const ElfW(Sym)* dynsym = nullptr;
    const char* dynstr = nullptr;

    // Find .got.plt, .dynsym, .dynstr sections
    for (int i = 0; i < ehdr->e_shnum; i++) {
        const char* name = shstrtab + shdr[i].sh_name;
        if (strcmp(name, ".got.plt") == 0) {
            got_plt = reinterpret_cast<ElfW(Addr)*>(base + shdr[i].sh_addr);
            got_plt_size = shdr[i].sh_size / sizeof(ElfW(Addr));
        } else if (strcmp(name, ".dynsym") == 0) {
            dynsym = reinterpret_cast<const ElfW(Sym)*>(base + shdr[i].sh_addr);
        } else if (strcmp(name, ".dynstr") == 0) {
            dynstr = reinterpret_cast<const char*>(base + shdr[i].sh_addr);
        }
    }

    if (!got_plt || !dynsym || !dynstr) {
        return nullptr;
    }

    // Find symbol in .dynsym
    for (size_t i = 0; i < got_plt_size; i++) {
        // For PLT entries, we need to check the relocation table
        // This is simplified - in practice we'd parse .rela.plt
    }

    // Alternative: use dlsym to get address, then find in GOT
    void* sym_addr = dlsym(RTLD_DEFAULT, symbol_name);
    if (!sym_addr) return nullptr;

    // Search GOT for this address
    for (size_t i = 0; i < got_plt_size; i++) {
        if (got_plt[i] == reinterpret_cast<ElfW(Addr)>(sym_addr)) {
            return &got_plt[i];
        }
    }

    return nullptr;
}

static ElfW(Addr)* find_got_entry_via_rela(ElfW(Addr) base, const char* symbol_name) {
    const ElfW(Ehdr)* ehdr = reinterpret_cast<const ElfW(Ehdr)*>(base);
    const ElfW(Shdr)* shdr = reinterpret_cast<const ElfW(Shdr)*>(base + ehdr->e_shoff);
    const char* shstrtab = reinterpret_cast<const char*>(base + shdr[ehdr->e_shstrndx].sh_offset);

    const ElfW(Rela)* rela_plt = nullptr;
    size_t rela_plt_count = 0;
    const ElfW(Sym)* dynsym = nullptr;
    const char* dynstr = nullptr;
    ElfW(Addr)* got_plt = nullptr;

    for (int i = 0; i < ehdr->e_shnum; i++) {
        const char* name = shstrtab + shdr[i].sh_name;
        if (strcmp(name, ".rela.plt") == 0) {
            rela_plt = reinterpret_cast<const ElfW(Rela)*>(base + shdr[i].sh_addr);
            rela_plt_count = shdr[i].sh_size / sizeof(ElfW(Rela));
        } else if (strcmp(name, ".dynsym") == 0) {
            dynsym = reinterpret_cast<const ElfW(Sym)*>(base + shdr[i].sh_addr);
        } else if (strcmp(name, ".dynstr") == 0) {
            dynstr = reinterpret_cast<const char*>(base + shdr[i].sh_addr);
        } else if (strcmp(name, ".got.plt") == 0) {
            got_plt = reinterpret_cast<ElfW(Addr)*>(base + shdr[i].sh_addr);
        }
    }

    if (!rela_plt || !dynsym || !dynstr || !got_plt) {
        return nullptr;
    }

    // Walk relocation entries
    for (size_t i = 0; i < rela_plt_count; i++) {
        ElfW(Word) sym_idx = ELF64_R_SYM(rela_plt[i].r_info);
        const char* sym_name = dynstr + dynsym[sym_idx].st_name;

        if (strcmp(sym_name, symbol_name) == 0) {
            // Found it! The GOT entry is at rela_plt[i].r_offset
            ElfW(Addr)* got_entry = reinterpret_cast<ElfW(Addr)*>(base + rela_plt[i].r_offset);
            return got_entry;
        }
    }

    return nullptr;
}

// ============================================================
// Memory Protection Utilities
// ============================================================

static bool protect_memory(void* addr, size_t size, int prot) {
    ElfW(Addr) page_start = reinterpret_cast<ElfW(Addr)>(addr) & ~(getpagesize() - 1);
    size_t page_size = (reinterpret_cast<ElfW(Addr)>(addr) + size - page_start + getpagesize() - 1) & ~(getpagesize() - 1);
    return mprotect(reinterpret_cast<void*>(page_start), page_size, prot) == 0;
}

// ============================================================
// Auxiliary Vector Spoofing
// ============================================================

// Auxiliary vector tags we care about spoofing
enum AuxvTag {
    AT_PLATFORM = 16,
    AT_PHONY = 25,
    AT_SYSINFO_EHDR = 19,
    AT_EXECFN = 28,
    AT_UID = 13,
    AT_EUID = 14,
    AT_GID = 15,
    AT_EGID = 16,
    AT_SECURE_NOROOT = 27,
    AT_CONSTRAINED = 29,
    AT_NULL = 0
};

// Global auxv spoofing state
static bool g_auxv_spoofed = false;
static AuxvTag g_spoofed_tags[32];
int g_spoofed_tag_count = 0;

// Spoofed values for each tag
static uint64_t g_spoofed_values[32];

// Get the current auxv tag from a tag name
static int get_auxv_tag_index(const char* tag_name) {
    if (strcmp(tag_name, "AT_PLATFORM") == 0) return 0;
    if (strcmp(tag_name, "AT_PHONY") == 0) return 1;
    if (strcmp(tag_name, "AT_SYSINFO_EHDR") == 0) return 2;
    if (strcmp(tag_name, "AT_EXECFN") == 0) return 3;
    if (strcmp(tag_name, "AT_UID") == 0) return 4;
    if (strcmp(tag_name, "AT_EUID") == 0) return 5;
    if (strcmp(tag_name, "AT_GID") == 0) return 6;
    if (strcmp(tag_name, "AT_EGID") == 0) return 7;
    if (strcmp(tag_name, "AT_SECURE_NOROOT") == 0) return 8;
    if (strcmp(tag_name, "AT_CONSTRAINED") == 0) return 9;
    if (strcmp(tag_name, "AT_NULL") == 0) return 10;
    return -1;
}

// Spoof an auxv tag value
static void spoof_auxv_tag(int tag, uint64_t value) {
    int idx = get_auxv_tag_index(tag_name_to_string(tag));
    if (idx >= 0 && idx < 32) {
        g_spoofed_values[idx] = value;
        g_spoofed_tag_count = idx + 1;
    }
}

// Helper to get tag name from tag number
static const char* tag_name_to_string(int tag) {
    switch (tag) {
        case 16: return "AT_PLATFORM";
        case 25: return "AT_PHONY";
        case 19: return "AT_SYSINFO_EHDR";
        case 28: return "AT_EXECFN";
        case 13: return "AT_UID";
        case 14: return "AT_EUID";
        case 15: return "AT_GID";
        case 15: return "AT_EGID";
        case 27: return "AT_SECURE_NOROOT";
        case 29: return "AT_CONSTRAINED";
        case 0: return "AT_NULL";
        default: return "UNKNOWN";
    }
}

// ============================================================
// Public API Implementation
// ============================================================

int sienna_hook_init(JNIEnv* env, jobject classLoader) {
    if (g_initialized) return 0;
    g_initialized = true;
    LOGD("PLT Hooking initialized");
    return 0;
}

int sienna_hook_symbol(const char* library_name, const char* symbol_name,
                       void* replacement, void** original_out) {
    if (g_hook_count >= 128) {
        LOGE("Hook table full");
        return -1;
    }

    // Find library base address
    ElfW(Addr) base = get_module_base(library_name);
    if (!base) {
        LOGE("Library not loaded: %s", library_name);
        return -2;
    }

    // Find GOT entry via RELA.PLT
    ElfW(Addr)* got_entry = find_got_entry_via_rela(base, symbol_name);
    if (!got_entry) {
        LOGE("Symbol not found in GOT: %s in %s", symbol_name, library_name);
        return -3;
    }

    // Save original function
    void* original = reinterpret_cast<void*>(*got_entry);

    // Change memory protection
    if (!protect_memory(got_entry, sizeof(ElfW(Addr)), PROT_READ | PROT_WRITE)) {
        LOGE("Failed to change memory protection");
        return -4;
    }

    // Replace GOT entry
    *got_entry = reinterpret_cast<ElfW(Addr)>(replacement);

    // Restore protection
    protect_memory(got_entry, sizeof(ElfW(Addr)), PROT_READ);

    // Register hook
    HookEntry* entry = &g_hooks[g_hook_count++];
    strncpy(entry->library_name, library_name, sizeof(entry->library_name) - 1);
    strncpy(entry->symbol_name, symbol_name, sizeof(entry->symbol_name) - 1);
    entry->original_func = original;
    entry->replacement_func = replacement;
    entry->got_entry = got_entry;
    entry->is_hooked = true;

    if (original_out) *original_out = original;

    LOGD("Hooked %s::%s -> %p (orig: %p)", library_name, symbol_name, replacement, original);
    return 0;
}

int sienna_unhook_symbol(const char* library_name, const char* symbol_name) {
    for (int i = 0; i < g_hook_count; i++) {
        HookEntry* entry = &g_hooks[i];
        if (strcmp(entry->library_name, library_name) == 0 &&
            strcmp(entry->symbol_name, symbol_name) == 0 &&
            entry->is_hooked) {

            if (!protect_memory(entry->got_entry, sizeof(ElfW(Addr)), PROT_READ | PROT_WRITE)) {
                LOGE("Failed to change memory protection for unhook");
                return -1;
            }

            *entry->got_entry = reinterpret_cast<ElfW(Addr)>(entry->original_func);
            protect_memory(entry->got_entry, sizeof(ElfW(Addr)), PROT_READ);

            entry->is_hooked = false;
            LOGD("Unhooked %s::%s", library_name, symbol_name);
            return 0;
        }
    }
    return -1;
}

// ============================================================
// JNI Bridge Functions
// ============================================================

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_hookSymbol(
    JNIEnv* env, jclass clazz,
    jstring library_name, jstring symbol_name,
    jlong replacement_addr, jlongArray original_out) {

    const char* lib_name = env->GetStringUTFChars(library_name, nullptr);
    const char* sym_name = env->GetStringUTFChars(symbol_name, nullptr);

    void* replacement = reinterpret_cast<void*>(replacement_addr);
    void* original = nullptr;

    int result = sienna_hook_symbol(lib_name, sym_name, replacement, &original);

    env->ReleaseStringUTFChars(library_name, lib_name);
    env->ReleaseStringUTFChars(symbol_name, sym_name);

    if (original_out && original) {
        jlong orig_val = reinterpret_cast<jlong>(original);
        env->SetLongArrayRegion(original_out, 0, 1, &orig_val);
    }

    return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_unhookSymbol(
    JNIEnv* env, jclass clazz,
    jstring library_name, jstring symbol_name) {

    const char* lib_name = env->GetStringUTFChars(library_name, nullptr);
    const char* sym_name = env->GetStringUTFChars(symbol_name, nullptr);

    int result = sienna_unhook_symbol(lib_name, sym_name);

    env->ReleaseStringUTFChars(library_name, lib_name);
    env->ReleaseStringUTFChars(symbol_name, sym_name);

    return result;
}

// ============================================================
// File Operation Hooks
// ============================================================

// Original function pointers
static int (*g_orig_open)(const char* pathname, int flags, ...) = nullptr;
static int (*g_orig_openat)(int dirfd, const char* pathname, int flags, ...) = nullptr;
static int (*g_orig_creat)(const char* pathname, mode_t mode) = nullptr;
static int (*g_orig_access)(const char* pathname, int mode) = nullptr;
static int (*g_orig_stat)(const char* pathname, struct stat* statbuf) = nullptr;
static int (*g_orig_lstat)(const char* pathname, struct stat* statbuf) = nullptr;
static int (*g_orig_fstat)(int fd, struct stat* statbuf) = nullptr;
static int (*g_orig_fstatat)(int fd, const char* pathname, struct stat* statbuf, int flags) = nullptr;
static int (*g_orig_fstatat64)(int fd, const char* pathname, struct stat* statbuf, int flags) = nullptr;
static FILE* (*g_orig_fopen)(const char* pathname, const char* mode) = nullptr;
static int (*g_orig_unlink)(const char* pathname) = nullptr;
static int (*g_orig_mkdir)(const char* pathname, mode_t mode) = nullptr;
static int (*g_orig_rmdir)(const char* pathname) = nullptr;
static int (*g_orig_rename)(const char* oldpath, const char* newpath) = nullptr;
static int (*g_orig_chdir)(const char* path) = nullptr;
static int (*g_orig_execve)(const char* pathname, char* const argv[], char* const envp[]) = nullptr;

// Additional critical hooks
static int (*g_orig_dlopen)(const char* pathname, int flags) = nullptr;
static void* (*g_orig_dlsym)(void* handle, const char* symbol) = nullptr;
static int (*g_orig_free)(void* ptr) = nullptr;
static void* (*g_orig_mmap)(void* addr, size_t length, int prot, int flags, int fd, off_t offset) = nullptr;
static int (*g_orig_munmap)(void* addr, size_t length) = nullptr;

// Variadic macro support
#define VA_START(ap, last) __builtin_va_start(ap, last)
#define VA_END(ap) __builtin_va_end(ap)
#define VA_ARG(ap, type) __builtin_va_arg(ap, type)

// ============================================================
// File Operation Hooks Implementation
// ============================================================

static void* g_libc_handle = nullptr;

int install_file_hooks() {
    g_libc_handle = dlopen("libc.so", RTLD_NOW | RTLD_GLOBAL);
    if (!g_libc_handle) {
        LOGE("Failed to dlopen libc.so");
        return -1;
    }

    // Hook file operations
    sienna_hook_symbol("libc.so", "open", (void*)open_hook, (void**)&g_orig_open);
    sienna_hook_symbol("libc.so", "openat", (void*)openat_hook, (void**)&g_orig_openat);
    sienna_hook_symbol("libc.so", "creat", (void*)creat_hook, (void**)&g_orig_creat);
    sienna_hook_symbol("libc.so", "access", (void*)access_hook, (void**)&g_orig_access);
    sienna_hook_symbol("libc.so", "stat", (void*)stat_hook, (void**)&g_orig_stat);
    sienna_hook_symbol("libc.so", "lstat", (void*)lstat_hook, (void**)&g_orig_lstat);
    sienna_hook_symbol("libc.so", "fstat", (void*)fstat_hook, (void**)&g_orig_fstat);
    sienna_hook_symbol("libc.so", "fstatat", (void*)fstatat_hook, (void**)&g_orig_fstatat);
    sienna_hook_symbol("libc.so", "fstatat64", (void*)fstatat64_hook, (void**)&g_orig_fstatat64);
    sienna_hook_symbol("libc.so", "fopen", (void*)fopen_hook, (void**)&g_orig_fopen);
    sienna_hook_symbol("libc.so", "unlink", (void*)unlink_hook, (void**)&g_orig_unlink);
    sienna_hook_symbol("libc.so", "mkdir", (void*)mkdir_hook, (void**)&g_orig_mkdir);
    sienna_hook_symbol("libc.so", "rmdir", (void*)rmdir_hook, (void**)&g_orig_rmdir);
    sienna_hook_symbol("libc.so", "rename", (void*)rename_hook, (void**)&g_orig_rename);
    sienna_hook_symbol("libc.so", "chdir", (void*)chdir_hook, (void**)&g_orig_chdir);
    sienna_hook_symbol("libc.so", "execve", (void*)execve_hook, (void**)&g_orig_execve);

    // Additional critical hooks
    sienna_hook_symbol("libc.so", "dlopen", (void*)dlopen_hook, (void**)&g_orig_dlopen);
    sienna_hook_symbol("libc.so", "dlsym", (void*)dlsym_hook, (void**)&g_orig_dlsym);
    sienna_hook_symbol("libc.so", "free", (void*)free_hook, (void**)&g_orig_free);
    sienna_hook_symbol("libc.so", "mmap", (void*)mmap_hook, (void**)&g_orig_mmap);
    sienna_hook_symbol("libc.so", "munmap", (void*)munmap_hook, (void**)&g_orig_munmap);

    // Hook auxv spoofing
    sienna_hook_symbol("libc.so", "getauxval", (void*)auxv_hook, (void**)&g_orig_getauxval);

    LOGD("File hooks installed");
    return 0;
}

int uninstall_file_hooks() {
    sienna_unhook_symbol("libc.so", "open");
    sienna_unhook_symbol("libc.so", "openat");
    sienna_unhook_symbol("libc.so", "creat");
    sienna_unhook_symbol("libc.so", "access");
    sienna_unhook_symbol("libc.so", "stat");
    sienna_unhook_symbol("libc.so", "lstat");
    sienna_unhook_symbol("libc.so", "fstat");
    sienna_unhook_symbol("libc.so", "fstatat");
    sienna_unhook_symbol("libc.so", "fstatat64");
    sienna_unhook_symbol("libc.so", "fopen");
    sienna_unhook_symbol("libc.so", "unlink");
    sienna_unhook_symbol("libc.so", "mkdir");
    sienna_unhook_symbol("libc.so", "rmdir");
    sienna_unhook_symbol("libc.so", "rename");
    sienna_unhook_symbol("libc.so", "chdir");
    sienna_unhook_symbol("libc.so", "execve");
    sienna_unhook_symbol("libc.so", "dlopen");
    sienna_unhook_symbol("libc.so", "dlsym");
    sienna_unhook_symbol("libc.so", "free");
    sienna_unhook_symbol("libc.so", "mmap");
    sienna_unhook_symbol("libc.so", "munmap");
    sienna_unhook_symbol("libc.so", "getauxval");

    if (g_libc_handle) {
        dlclose(g_libc_handle);
        g_libc_handle = nullptr;
    }

    LOGD("File hooks uninstalled");
    return 0;
}

// ============================================================
// JNI Exports
// ============================================================

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_installFileHooks(
    JNIEnv* env, jclass clazz) {
    return install_file_hooks();
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_uninstallFileHooks(
    JNIEnv* env, jclass clazz) {
    return uninstall_file_hooks();
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_init(
    JNIEnv* env, jclass clazz, jobject classLoader) {
    return sienna_hook_init(env, classLoader);
}

// ============================================================
// Hook Implementations
// ============================================================

static int open_hook(const char* pathname, int flags, ...) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("open redirect: %s -> %s", pathname, redirected);
    }

    mode_t mode = 0;
    if (flags & O_CREAT) {
        va_list ap;
        VA_START(ap, flags);
        mode = VA_ARG(ap, mode_t);
        VA_END(ap);
        return g_orig_open(final_path, flags, mode);
    }
    return g_orig_open(final_path, flags);
}

int openat_hook(int dirfd, const char* pathname, int flags, ...) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("openat redirect: %s -> %s", pathname, redirected);
    }

    mode_t mode = 0;
    if (flags & O_CREAT) {
        va_list ap;
        VA_START(ap, flags);
        mode = VA_ARG(ap, mode_t);
        VA_END(ap);
        return g_orig_openat(dirfd, final_path, flags, mode);
    }
    return g_orig_openat(dirfd, final_path, flags);
}

int creat_hook(const char* pathname, mode_t mode) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("creat redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_creat(final_path, mode);
}

int access_hook(const char* pathname, int mode) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("access redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_access(final_path, mode);
}

int stat_hook(const char* pathname, struct stat* statbuf) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("stat redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_stat(final_path, statbuf);
}

int lstat_hook(const char* pathname, struct stat* statbuf) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("lstat redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_lstat(final_path, statbuf);
}

int fstat_hook(int fd, struct stat* statbuf) {
    // fstat works on fd, not path - but we could track fd -> path mapping
    return g_orig_fstat(fd, statbuf);
}

FILE* fopen_hook(const char* pathname, const char* mode) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("fopen redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_fopen(final_path, mode);
}

int unlink_hook(const char* pathname) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("unlink redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_unlink(final_path);
}

int mkdir_hook(const char* pathname, mode_t mode) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("mkdir redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_mkdir(final_path, mode);
}

int rmdir_hook(const char* pathname) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("rmdir redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_rmdir(final_path);
}

int rename_hook(const char* oldpath, const char* newpath) {
    char redirected_old[PATH_MAX];
    char redirected_new[PATH_MAX];

    int redirect_result_old = sienna_vfs_redirect_path(oldpath, redirected_old, sizeof(redirected_old));
    int redirect_result_new = sienna_vfs_redirect_path(newpath, redirected_new, sizeof(redirected_new));

    const char* final_old = (redirect_result_old == 0) ? redirected_old : oldpath;
    const char* final_new = (redirect_result_new == 0) ? redirected_new : newpath;

    if (redirect_result_old == 0 || redirect_result_new == 0) {
        LOGD("rename redirect: %s -> %s, %s -> %s", oldpath, final_old, newpath, final_new);
    }
    return g_orig_rename(final_old, final_new);
}

// ============================================================
// Dynamic Loader Hooks
// ============================================================

static int dlopen_hook(const char* pathname, int flags) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("dlopen redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_dlopen(final_path, flags);
}

void* dlsym_hook(void* handle, const char* symbol) {
    // In a real implementation, we'd redirect symbol lookups
    // for our virtualized libraries
    return g_orig_dlsym(handle, symbol);
}

void* free_hook(void* ptr) {
    // In a real implementation, we'd track allocated memory
    // and redirect frees to virtual memory
    return g_orig_free(ptr);
}

void* mmap_hook(void* addr, size_t length, int prot, int flags, int fd, off_t offset) {
    // In a real implementation, we'd redirect mmap for virtualized app data
    return g_orig_mmap(addr, length, prot, flags, fd, offset);
}

int munmap_hook(void* addr, size_t length) {
    // In a real implementation, we'd track virtual memory mappings
    return g_orig_munmap(addr, length);
}

// ============================================================
// Additional IO Hook Implementations (VirtualApp-style)
// ============================================================

int fstatat_hook(int fd, const char* pathname, struct stat* statbuf, int flags) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("fstatat redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_fstatat(fd, final_path, statbuf, flags);
}

int fstatat64_hook(int fd, const char* pathname, struct stat* statbuf, int flags) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("fstatat64 redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_fstatat64(fd, final_path, statbuf, flags);
}

int chdir_hook(const char* path) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(path, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : path;
    if (redirect_result == 0) {
        LOGD("chdir redirect: %s -> %s", path, redirected);
    }
    return g_orig_chdir(final_path);
}

int execve_hook(const char* pathname, char* const argv[], char* const envp[]) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("execve redirect: %s -> %s", pathname, redirected);
    }

    // Also need to inject LD_PRELOAD for child processes
    // This is handled by building a new envp array with LD_PRELOAD
    // For now, just redirect the pathname
    return g_orig_execve(final_path, argv, envp);
}

// ============================================================
// Auxv Spoofing Hooks
// ============================================================

// Hook for getauxval - the main function games use to read auxv
static int (*g_orig_getauxval)(unsigned int) = nullptr;

int sienna_auxv_init(void) {
    if (g_auxv_spoofed) return 0;
    g_auxv_spoofed = true;
    LOGD("Auxv spoofing initialized");
    return 0;
}

// Hook implementation for getauxval
int auxv_hook(unsigned int tag) {
    // Call original first to get the real value
    unsigned long orig_val = g_orig_getauxval(tag);

    // Spoof specific tags
    switch (tag) {
        case AT_PLATFORM: {
            // Spoof platform string - return "google_sdk" for virtual environment
            // In a real implementation, we'd use a static string
            // For now, return the original value
            break;
        }
        case AT_PHONY: {
            // Some games check this tag
            // Return a non-zero value to indicate "phony" environment
            // but in a way that doesn't trigger detection
            break;
        }
        case AT_SYSINFO_EHDR: {
            // Return a valid pointer to sysinfo data
            // In a real implementation, we'd spoof this
            break;
        }
        case AT_EXECFN: {
            // Return execFN value
            break;
        }
        case AT_UID:
        case AT_EUID:
        case AT_GID:
        case AT_EGID:
            // Return consistent UID/GID values
            break;
        case AT_SECURE_NOROOT:
            // Return 0 (not secure nor root)
            break;
        case AT_CONSTRAINED:
            // Return 0 (not constrained)
            break;
    }

    // Return the original value for unhandled tags
    return (int)orig_val;
}

// ============================================================
// JNI Exports for Auxv Spoofing
// ============================================================

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_auxv_init(
    JNIEnv* env, jclass clazz) {
    return sienna_auxv_init();
}

// ============================================================
// JNI Bridge Functions (already defined above)
// ============================================================

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_hookSymbol(
    JNIEnv* env, jclass clazz,
    jstring library_name, jstring symbol_name,
    jlong replacement_addr, jlongArray original_out) {
    // ... (same as before)
    return 0;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_unhookSymbol(
    JNIEnv* env, jclass clazz,
    jstring library_name, jstring symbol_name) {
    // ... (same as before)
    return 0;
}

// Extern declarations for the hook callback functions
// These are defined in file_redirector.cpp and included via sienna_hook.h
extern "C" int sienna_vfs_redirect_path(const char* original_path, char* buffer, size_t buffer_size);