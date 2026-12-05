#ifndef TACZ_PAYLOAD_CORE_H
#define TACZ_PAYLOAD_CORE_H

#include <stdint.h>

#ifdef TACZ_BUILDING_PAYLOAD
#define TP_API __declspec(dllexport)
#else
#define TP_API
#endif

typedef struct AuditCore AuditCore;

typedef struct {
    void (*send)(int type, const uint8_t* data, int len);
    void (*shoot)(void);
    void (*aim)(int on);
    void (*drawTime)(int64_t* out);
    void (*noRecoil)(void);
} TpCallbacks;

#pragma pack(push, 1)
typedef struct {
    int64_t nowMs;
    int32_t isDead;
    int32_t isSprinting;
    float sprintTimeS;
    double x;
    double y;
    double z;
    int32_t lastAmmo;
    int32_t hasGun;
    int32_t gunAmmo;
    int64_t baseTimestamp;
    float yaw;
    float pitch;
    float health;
} TpTickCtx;
#pragma pack(pop)

enum {
    TP_MODULE_SPEED = 0,
    TP_MODULE_AIM,
    TP_MODULE_DEADSHOT,
    TP_MODULE_RUNSHOOT,
    TP_MODULE_NORCOC,
    TP_MODULE_MELEE,
    TP_MODULE_BOLT,
    TP_MODULE_CRITICALS,
    TP_MODULE_SYNCSPAM,
    TP_MODULE_RELOAD,
    TP_MODULE_CANCELRELOAD,
    TP_MODULE_QUICKDRAW,
    TP_MODULE_FIRESELECT,
    TP_MODULE_ZOOM,
    TP_MODULE_CRAWL,
    TP_MODULE_CRAFT,
    TP_MODULE_REFIT,
    TP_MODULE_UNLOAD,
    TP_MODULE_COUNT
};

enum {
    TP_CHAIN_SUPPRESS = 0,
    TP_CHAIN_MELEE_COMBO,
    TP_CHAIN_RELOAD_RACE,
    TP_CHAIN_TIMING,
    TP_CHAIN_ITEM_ABUSE,
    TP_CHAIN_GHOST,
    TP_CHAIN_COUNT
};

enum {
    TP_SEND_SHOOT_TS = 1,
    TP_SEND_MELEE,
    TP_SEND_BOLT,
    TP_SEND_SYNC,
    TP_SEND_RELOAD,
    TP_SEND_CANCEL_RELOAD,
    TP_SEND_FIRE_SELECT,
    TP_SEND_ZOOM,
    TP_SEND_CRAWL,
    TP_SEND_CRITICALS,
    TP_SEND_CRAFT,
    TP_SEND_REFIT,
    TP_SEND_UNLOAD
};

TP_API AuditCore* tp_create(int side);
TP_API void tp_destroy(AuditCore* c);
TP_API int tp_version(void);
TP_API void tp_tick(AuditCore* c, int64_t nowMs, const uint8_t* ctx, int ctxLen);
TP_API void tp_set_module(AuditCore* c, int id, int on);
TP_API void tp_set_chain(AuditCore* c, int id);
TP_API void tp_set_hud(AuditCore* c, int on);
TP_API int tp_build_packet(AuditCore* c, int moduleId, const uint8_t* ctx, int ctxLen,
                           uint8_t* out, int outCap);
TP_API void tp_on_snapshot(AuditCore* c, const uint8_t* raw, int len);
TP_API const char* tp_status(AuditCore* c);
TP_API void tp_set_callbacks(AuditCore* c, const TpCallbacks* cb);
TP_API int tp_local_tick(AuditCore* c, const uint8_t* ctx, int ctxLen);
TP_API int tp_force_aim(AuditCore* c, int isAim);
TP_API int tp_quick_draw(AuditCore* c);
TP_API int tp_no_recoil(AuditCore* c);
TP_API uint32_t tp_get_active(AuditCore* c);
TP_API int tp_get_chain(AuditCore* c);

#endif
