#include <windows.h>
#include <stdint.h>

#include "crypto/crypto.h"
#include "pe_mapper.h"
#include "driver_payload_data.h"

typedef struct AuditCore AuditCore;

typedef struct {
    void (*send)(int type, const uint8_t* data, int len);
    void (*shoot)(void);
    void (*aim)(int on);
    void (*drawTime)(int64_t* out);
    void (*noRecoil)(void);
} TpCallbacks;

typedef int (*fn_version)(void);
typedef AuditCore* (*fn_create)(int);
typedef void (*fn_destroy)(AuditCore*);
typedef void (*fn_tick)(AuditCore*, int64_t, const uint8_t*, int);
typedef void (*fn_set_module)(AuditCore*, int, int);
typedef void (*fn_set_chain)(AuditCore*, int);
typedef void (*fn_set_hud)(AuditCore*, int);
typedef int (*fn_build)(AuditCore*, int, const uint8_t*, int, uint8_t*, int);
typedef void (*fn_snapshot)(AuditCore*, const uint8_t*, int);
typedef const char* (*fn_status)(AuditCore*);
typedef void (*fn_set_cb)(AuditCore*, const TpCallbacks*);
typedef int (*fn_local_tick)(AuditCore*, const uint8_t*, int);
typedef int (*fn_force_aim)(AuditCore*, int);
typedef int (*fn_quick_draw)(AuditCore*);
typedef int (*fn_no_recoil)(AuditCore*);
typedef unsigned int (*fn_get_active)(AuditCore*);
typedef int (*fn_get_chain)(AuditCore*);

static tacz_mapped_image g_img;
static int g_installed = 0;

#define RESOLVE(var, name, type) type var = (type)tacz_pe_get_export(g_img.base, name)

__declspec(dllexport) int tp_install(void)
{
    if (g_installed) return 0;

    uint8_t* pe = NULL;
    size_t peLen = 0;
    int r = tacz_payload_decrypt(g_payload_blob, g_payload_blob_len,
                                 g_payload_seed, g_payload_seed_len, &pe, &peLen);
    if (r) return r;

    r = tacz_map_pe(pe, peLen, &g_img);
    tacz_payload_free(pe);
    if (r) return -100 - r;

    g_installed = 1;
    return 0;
}

__declspec(dllexport) int tp_version(void)
{
    if (!g_installed) return -1;
    RESOLVE(f, "tp_version", fn_version);
    return f ? f() : -2;
}

__declspec(dllexport) AuditCore* tp_create(int side)
{
    if (!g_installed) return NULL;
    RESOLVE(f, "tp_create", fn_create);
    return f ? f(side) : NULL;
}

__declspec(dllexport) void tp_destroy(AuditCore* c)
{
    if (!g_installed || !c) return;
    RESOLVE(f, "tp_destroy", fn_destroy);
    if (f) f(c);
}

__declspec(dllexport) void tp_tick(AuditCore* c, int64_t nowMs,
                                  const uint8_t* ctx, int ctxLen)
{
    if (!g_installed || !c) return;
    RESOLVE(f, "tp_tick", fn_tick);
    if (f) f(c, nowMs, ctx, ctxLen);
}

__declspec(dllexport) void tp_set_module(AuditCore* c, int id, int on)
{
    if (!g_installed || !c) return;
    RESOLVE(f, "tp_set_module", fn_set_module);
    if (f) f(c, id, on);
}

__declspec(dllexport) void tp_set_chain(AuditCore* c, int id)
{
    if (!g_installed || !c) return;
    RESOLVE(f, "tp_set_chain", fn_set_chain);
    if (f) f(c, id);
}

__declspec(dllexport) void tp_set_hud(AuditCore* c, int on)
{
    if (!g_installed || !c) return;
    RESOLVE(f, "tp_set_hud", fn_set_hud);
    if (f) f(c, on);
}

__declspec(dllexport) int tp_build_packet(AuditCore* c, int moduleId,
                                          const uint8_t* ctx, int ctxLen,
                                          uint8_t* out, int outCap)
{
    if (!g_installed || !c) return -1;
    RESOLVE(f, "tp_build_packet", fn_build);
    return f ? f(c, moduleId, ctx, ctxLen, out, outCap) : -1;
}

__declspec(dllexport) void tp_on_snapshot(AuditCore* c, const uint8_t* raw, int len)
{
    if (!g_installed || !c) return;
    RESOLVE(f, "tp_on_snapshot", fn_snapshot);
    if (f) f(c, raw, len);
}

__declspec(dllexport) const char* tp_status(AuditCore* c)
{
    if (!g_installed) return "not-installed";
    RESOLVE(f, "tp_status", fn_status);
    return f ? f(c) : "missing";
}

__declspec(dllexport) void tp_set_callbacks(AuditCore* c, const TpCallbacks* cb)
{
    if (!g_installed || !c) return;
    RESOLVE(f, "tp_set_callbacks", fn_set_cb);
    if (f) f(c, cb);
}

__declspec(dllexport) int tp_local_tick(AuditCore* c, const uint8_t* ctx, int ctxLen)
{
    if (!g_installed || !c) return 0;
    RESOLVE(f, "tp_local_tick", fn_local_tick);
    return f ? f(c, ctx, ctxLen) : 0;
}

__declspec(dllexport) int tp_force_aim(AuditCore* c, int isAim)
{
    if (!g_installed || !c) return isAim;
    RESOLVE(f, "tp_force_aim", fn_force_aim);
    return f ? f(c, isAim) : isAim;
}

__declspec(dllexport) int tp_quick_draw(AuditCore* c)
{
    if (!g_installed || !c) return 0;
    RESOLVE(f, "tp_quick_draw", fn_quick_draw);
    return f ? f(c) : 0;
}

__declspec(dllexport) int tp_no_recoil(AuditCore* c)
{
    if (!g_installed || !c) return 0;
    RESOLVE(f, "tp_no_recoil", fn_no_recoil);
    return f ? f(c) : 0;
}

__declspec(dllexport) unsigned int tp_get_active(AuditCore* c)
{
    if (!g_installed || !c) return 0;
    RESOLVE(f, "tp_get_active", fn_get_active);
    return f ? f(c) : 0;
}

__declspec(dllexport) int tp_get_chain(AuditCore* c)
{
    if (!g_installed || !c) return -1;
    RESOLVE(f, "tp_get_chain", fn_get_chain);
    return f ? f(c) : -1;
}

BOOL WINAPI DllMain(HINSTANCE hinst, DWORD reason, LPVOID reserved)
{
    (void)hinst;
    (void)reserved;
    return TRUE;
}
