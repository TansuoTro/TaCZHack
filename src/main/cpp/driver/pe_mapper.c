#include "pe_mapper.h"

#include <windows.h>
#include <winnt.h>

#include <string.h>

static int check_headers(const uint8_t* pe, size_t peLen, PIMAGE_NT_HEADERS* outNt)
{
    if (peLen < sizeof(IMAGE_DOS_HEADER)) return -1;
    PIMAGE_DOS_HEADER dos = (PIMAGE_DOS_HEADER)pe;
    if (dos->e_magic != IMAGE_DOS_SIGNATURE) return -1;
    if (dos->e_lfanew <= 0 || (size_t)dos->e_lfanew + sizeof(IMAGE_NT_HEADERS) > peLen) return -1;

    PIMAGE_NT_HEADERS nt = (PIMAGE_NT_HEADERS)(pe + dos->e_lfanew);
    if (nt->Signature != IMAGE_NT_SIGNATURE) return -1;
    if (nt->OptionalHeader.Magic != IMAGE_NT_OPTIONAL_HDR64_MAGIC) return -1;
    if (nt->OptionalHeader.SizeOfHeaders > peLen) return -1;
    if (nt->FileHeader.NumberOfSections == 0) return -1;
    *outNt = nt;
    return 0;
}

static void apply_relocations(void* base, PIMAGE_NT_HEADERS nt)
{
    DWORD64 delta = (DWORD64)((uint8_t*)base - (uint8_t*)nt->OptionalHeader.ImageBase);
    if (delta == 0) return;

    DWORD relocRva = nt->OptionalHeader.DataDirectory[IMAGE_DIRECTORY_ENTRY_BASERELOC].VirtualAddress;
    DWORD relocSize = nt->OptionalHeader.DataDirectory[IMAGE_DIRECTORY_ENTRY_BASERELOC].Size;
    if (relocRva == 0 || relocSize == 0) return;

    uint8_t* p = (uint8_t*)base + relocRva;
    uint8_t* end = p + relocSize;
    while (p + 8 <= end) {
        DWORD pageRva = *(DWORD*)p;
        DWORD blockSize = *(DWORD*)(p + 4);
        p += 8;
        if (blockSize < 8 || p + blockSize - 8 > end) break;
        DWORD count = (blockSize - 8) / 2;
        for (DWORD i = 0; i < count; i++) {
            WORD e = *(WORD*)p;
            p += 2;
            WORD type = (WORD)((e >> 12) & 0xF);
            WORD off = (WORD)(e & 0xFFF);
            if (type == 0) continue;
            uint8_t* slot = (uint8_t*)base + pageRva + off;
            if (type == IMAGE_REL_BASED_DIR64) {
                *(DWORD64*)slot += delta;
            } else if (type == IMAGE_REL_BASED_HIGHLOW) {
                *(DWORD32*)slot += (DWORD32)delta;
            }
        }
    }
}

static int resolve_imports(void* base, PIMAGE_NT_HEADERS nt)
{
    DWORD impRva = nt->OptionalHeader.DataDirectory[IMAGE_DIRECTORY_ENTRY_IMPORT].VirtualAddress;
    DWORD impSize = nt->OptionalHeader.DataDirectory[IMAGE_DIRECTORY_ENTRY_IMPORT].Size;
    if (impRva == 0 || impSize == 0) return 0;

    PIMAGE_IMPORT_DESCRIPTOR iid = (PIMAGE_IMPORT_DESCRIPTOR)((uint8_t*)base + impRva);
    for (; iid->Name != 0; iid++) {
        const char* name = (const char*)((uint8_t*)base + iid->Name);
        HMODULE hmod = LoadLibraryA(name);
        if (!hmod) return -1;

        PIMAGE_THUNK_DATA thunk = (PIMAGE_THUNK_DATA)((uint8_t*)base +
            (iid->OriginalFirstThunk ? iid->OriginalFirstThunk : iid->FirstThunk));
        PIMAGE_THUNK_DATA iat = (PIMAGE_THUNK_DATA)((uint8_t*)base + iid->FirstThunk);

        for (; thunk->u1.AddressOfData != 0; thunk++, iat++) {
            FARPROC fn = NULL;
            if (IMAGE_SNAP_BY_ORDINAL(thunk->u1.Ordinal)) {
                fn = GetProcAddress(hmod, (LPCSTR)IMAGE_ORDINAL(thunk->u1.Ordinal));
            } else {
                PIMAGE_IMPORT_BY_NAME ibn = (PIMAGE_IMPORT_BY_NAME)((uint8_t*)base + thunk->u1.AddressOfData);
                fn = GetProcAddress(hmod, ibn->Name);
            }
            if (!fn) return -1;
            iat->u1.Function = (ULONG_PTR)fn;
        }
    }
    return 0;
}

static void protect_sections(void* base, PIMAGE_NT_HEADERS nt)
{
    PIMAGE_SECTION_HEADER sec = IMAGE_FIRST_SECTION(nt);
    for (WORD i = 0; i < nt->FileHeader.NumberOfSections; i++, sec++) {
        DWORD protect = PAGE_NOACCESS;
        if (sec->Characteristics & IMAGE_SCN_MEM_EXECUTE) {
            protect = (sec->Characteristics & IMAGE_SCN_MEM_WRITE) ? PAGE_EXECUTE_READWRITE : PAGE_EXECUTE_READ;
        } else if (sec->Characteristics & IMAGE_SCN_MEM_WRITE) {
            protect = PAGE_READWRITE;
        } else {
            protect = PAGE_READONLY;
        }
        DWORD old = 0;
        SIZE_T size = sec->Misc.VirtualSize ? sec->Misc.VirtualSize : sec->SizeOfRawData;
        VirtualProtect((uint8_t*)base + sec->VirtualAddress, size, protect, &old);
    }

    DWORD old = 0;
    VirtualProtect(base, nt->OptionalHeader.SizeOfHeaders, PAGE_READONLY, &old);
}

int tacz_map_pe(const uint8_t* pe, size_t peLen, tacz_mapped_image* out)
{
    if (!pe || !out) return -1;

    PIMAGE_NT_HEADERS nt = NULL;
    if (check_headers(pe, peLen, &nt) != 0) return -1;

    SIZE_T imageSize = nt->OptionalHeader.SizeOfImage;
    void* base = VirtualAlloc(NULL, imageSize, MEM_COMMIT | MEM_RESERVE, PAGE_READWRITE);
    if (!base) return -1;

    memcpy(base, pe, nt->OptionalHeader.SizeOfHeaders);

    PIMAGE_SECTION_HEADER sec = IMAGE_FIRST_SECTION(nt);
    for (WORD i = 0; i < nt->FileHeader.NumberOfSections; i++, sec++) {
        if (sec->SizeOfRawData == 0) continue;
        uint8_t* dst = (uint8_t*)base + sec->VirtualAddress;
        const uint8_t* src = pe + sec->PointerToRawData;
        SIZE_T n = sec->SizeOfRawData;
        if (sec->PointerToRawData + n > peLen) {
            VirtualFree(base, 0, MEM_RELEASE);
            return -1;
        }
        memcpy(dst, src, n);
    }

    apply_relocations(base, nt);
    if (resolve_imports(base, nt) != 0) {
        VirtualFree(base, 0, MEM_RELEASE);
        return -1;
    }

    protect_sections(base, nt);

    if (nt->OptionalHeader.AddressOfEntryPoint != 0) {
        tacz_dll_main_fn entry = (tacz_dll_main_fn)((uint8_t*)base + nt->OptionalHeader.AddressOfEntryPoint);
        entry(base, DLL_PROCESS_ATTACH, NULL);
    }

    out->base = base;
    out->size = imageSize;
    out->entry = (tacz_dll_main_fn)((uint8_t*)base + nt->OptionalHeader.AddressOfEntryPoint);
    return 0;
}

void* tacz_pe_get_export(void* base, const char* name)
{
    if (!base || !name) return NULL;
    PIMAGE_DOS_HEADER dos = (PIMAGE_DOS_HEADER)base;
    PIMAGE_NT_HEADERS nt = (PIMAGE_NT_HEADERS)((uint8_t*)base + dos->e_lfanew);
    DWORD expRva = nt->OptionalHeader.DataDirectory[IMAGE_DIRECTORY_ENTRY_EXPORT].VirtualAddress;
    DWORD expSize = nt->OptionalHeader.DataDirectory[IMAGE_DIRECTORY_ENTRY_EXPORT].Size;
    if (expRva == 0 || expSize == 0) return NULL;

    PIMAGE_EXPORT_DIRECTORY exp = (PIMAGE_EXPORT_DIRECTORY)((uint8_t*)base + expRva);
    DWORD* names = (DWORD*)((uint8_t*)base + exp->AddressOfNames);
    WORD* ordinals = (WORD*)((uint8_t*)base + exp->AddressOfNameOrdinals);
    DWORD* functions = (DWORD*)((uint8_t*)base + exp->AddressOfFunctions);

    for (DWORD i = 0; i < exp->NumberOfNames; i++) {
        const char* n = (const char*)((uint8_t*)base + names[i]);
        if (strcmp(n, name) == 0) {
            WORD ord = ordinals[i];
            DWORD fnRva = functions[ord];
            return (uint8_t*)base + fnRva;
        }
    }
    return NULL;
}

void tacz_unmap_pe(tacz_mapped_image* img)
{
    if (img && img->base) {
        VirtualFree(img->base, 0, MEM_RELEASE);
        img->base = NULL;
        img->size = 0;
        img->entry = NULL;
    }
}
