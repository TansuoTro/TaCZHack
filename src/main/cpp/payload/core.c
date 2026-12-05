#include "core.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

struct AuditCore {
    int side;
    int hud;
    uint32_t active;
    int chain;
    int last_chain;
    int64_t last_send[TP_MODULE_COUNT];
    int alt;
    int64_t sent_count;
    int64_t rate_window_start;
    int64_t rate_base;
    double rate;
    int64_t last_offset;
    int64_t last_ammo;
    int64_t server_confirmed;
    int64_t reload_cycle_start;
    int reload_phase;
    int64_t timing_cycle_start;
    int timing_phase;
    TpCallbacks cb;
    TpTickCtx last_ctx;
    char status[160];
};

static const int MODULE_INTERVAL[TP_MODULE_COUNT] = {
    20, 100, 50, 50, 0, 50, 60, 200, 100, 100, 100, 0, 100, 100, 100, 500, 500, 500
};

static const uint32_t CHAIN_MODULES[TP_CHAIN_COUNT] = {
    (1u << TP_MODULE_SPEED) | (1u << TP_MODULE_AIM) | (1u << TP_MODULE_NORCOC) | (1u << TP_MODULE_CRITICALS),
    (1u << TP_MODULE_MELEE) | (1u << TP_MODULE_CRITICALS) | (1u << TP_MODULE_QUICKDRAW),
    (1u << TP_MODULE_RELOAD) | (1u << TP_MODULE_CANCELRELOAD) | (1u << TP_MODULE_FIRESELECT) | (1u << TP_MODULE_SPEED),
    (1u << TP_MODULE_SYNCSPAM) | (1u << TP_MODULE_SPEED) | (1u << TP_MODULE_BOLT),
    (1u << TP_MODULE_CRAFT) | (1u << TP_MODULE_REFIT) | (1u << TP_MODULE_UNLOAD),
    (1u << TP_MODULE_CRAWL) | (1u << TP_MODULE_ZOOM) | (1u << TP_MODULE_DEADSHOT)
};

static int module_is_shooter(int m)
{
    return m == TP_MODULE_SPEED || m == TP_MODULE_RUNSHOOT || m == TP_MODULE_DEADSHOT;
}

static int module_blocks_shooting(int m)
{
    return m == TP_MODULE_BOLT || m == TP_MODULE_RELOAD || m == TP_MODULE_CANCELRELOAD
        || m == TP_MODULE_SYNCSPAM || m == TP_MODULE_FIRESELECT;
}

static int module_conflicts(int a, int b)
{
    if (a == b) return 0;
    if (module_is_shooter(a) && module_is_shooter(b)) return 1;
    if (module_is_shooter(a) && module_blocks_shooting(b)) return 1;
    if (module_blocks_shooting(a) && module_is_shooter(b)) return 1;
    return 0;
}

static int is_active(AuditCore* c, int m)
{
    return (c->active & (1u << m)) != 0;
}

static void do_send(AuditCore* c, int type, const void* data, int len)
{
    if (c->cb.send) {
        c->cb.send(type, (const uint8_t*)data, len);
    }
}

static void send_simple(AuditCore* c, int type)
{
    do_send(c, type, NULL, 0);
}

static int active_count(AuditCore* c)
{
    int n = 0;
    for (int m = 0; m < TP_MODULE_COUNT; m++) {
        if (is_active(c, m)) n++;
    }
    return n;
}

static void tick_reload_race(AuditCore* c, int64_t now)
{
    const int64_t CYCLE = 700;
    const int64_t SAFE = 180;

    if (c->reload_cycle_start == 0) {
        c->reload_cycle_start = now;
        c->reload_phase = -1;
    }
    int64_t elapsed = now - c->reload_cycle_start;
    if (elapsed >= CYCLE) {
        c->reload_cycle_start = now;
        elapsed = 0;
        c->reload_phase = -1;
    }
    int phase = elapsed < SAFE ? 0 : 1;
    if (phase == c->reload_phase) return;
    c->reload_phase = phase;
    if (phase == 0) {
        send_simple(c, TP_SEND_RELOAD);
        send_simple(c, TP_SEND_FIRE_SELECT);
    } else {
        send_simple(c, TP_SEND_CANCEL_RELOAD);
    }
}

static void tick_timing(AuditCore* c, int64_t now)
{
    const int64_t CYCLE = 900;
    const int64_t SAFE = 200;

    if (c->timing_cycle_start == 0) {
        c->timing_cycle_start = now;
        c->timing_phase = -1;
    }
    int64_t elapsed = now - c->timing_cycle_start;
    if (elapsed >= CYCLE) {
        c->timing_cycle_start = now;
        elapsed = 0;
        c->timing_phase = -1;
    }
    int phase = elapsed < SAFE ? 0 : 1;
    if (phase == c->timing_phase) return;
    c->timing_phase = phase;
    if (phase == 0) {
        send_simple(c, TP_SEND_SYNC);
        send_simple(c, TP_SEND_BOLT);
    }
}

static void fire_module(AuditCore* c, int m, const TpTickCtx* t)
{
    switch (m) {
    case TP_MODULE_SPEED:
        if (c->cb.shoot) c->cb.shoot();
        break;
    case TP_MODULE_DEADSHOT:
        if (t->isDead && c->cb.shoot) c->cb.shoot();
        break;
    case TP_MODULE_AIM:
        if (c->cb.aim) c->cb.aim(1);
        break;
    case TP_MODULE_RUNSHOOT:
        if (c->cb.aim) c->cb.aim(1);
        if (c->cb.shoot) c->cb.shoot();
        break;
    case TP_MODULE_MELEE:
        send_simple(c, TP_SEND_MELEE);
        break;
    case TP_MODULE_BOLT:
        send_simple(c, TP_SEND_BOLT);
        break;
    case TP_MODULE_SYNCSPAM:
        send_simple(c, TP_SEND_SYNC);
        break;
    case TP_MODULE_RELOAD:
        send_simple(c, TP_SEND_RELOAD);
        break;
    case TP_MODULE_CANCELRELOAD:
        send_simple(c, TP_SEND_CANCEL_RELOAD);
        break;
    case TP_MODULE_FIRESELECT:
        send_simple(c, TP_SEND_FIRE_SELECT);
        break;
    case TP_MODULE_ZOOM:
        send_simple(c, TP_SEND_ZOOM);
        break;
    case TP_MODULE_CRAWL:
        send_simple(c, TP_SEND_CRAWL);
        break;
    case TP_MODULE_CRITICALS:
        send_simple(c, TP_SEND_CRITICALS);
        break;
    case TP_MODULE_CRAFT:
        send_simple(c, TP_SEND_CRAFT);
        break;
    case TP_MODULE_REFIT:
        send_simple(c, TP_SEND_REFIT);
        break;
    case TP_MODULE_UNLOAD:
        send_simple(c, TP_SEND_UNLOAD);
        break;
    default:
        break;
    }
}

TP_API AuditCore* tp_create(int side)
{
    AuditCore* c = (AuditCore*)calloc(1, sizeof(AuditCore));
    if (!c) return NULL;
    c->side = side;
    c->chain = -1;
    c->last_chain = -1;
    c->reload_phase = -1;
    c->timing_phase = -1;
    c->last_ammo = -1;
    c->rate_window_start = 0;
    return c;
}

TP_API void tp_destroy(AuditCore* c)
{
    free(c);
}

TP_API int tp_version(void)
{
    return 1234;
}

TP_API void tp_tick(AuditCore* c, int64_t nowMs, const uint8_t* ctx, int ctxLen)
{
    if (!c || !ctx || ctxLen < (int)sizeof(TpTickCtx)) return;

    memcpy(&c->last_ctx, ctx, sizeof(TpTickCtx));
    const TpTickCtx* t = &c->last_ctx;

    if (c->last_chain != c->chain) {
        if (c->last_chain == TP_CHAIN_RELOAD_RACE) {
            send_simple(c, TP_SEND_CANCEL_RELOAD);
            c->reload_cycle_start = 0;
            c->reload_phase = -1;
        }
        if (c->last_chain == TP_CHAIN_TIMING) {
            send_simple(c, TP_SEND_SYNC);
            c->timing_cycle_start = 0;
            c->timing_phase = -1;
        }
    }
    c->last_chain = c->chain;

    if (c->chain == TP_CHAIN_RELOAD_RACE) tick_reload_race(c, nowMs);
    if (c->chain == TP_CHAIN_TIMING) tick_timing(c, nowMs);

    for (int m = 0; m < TP_MODULE_COUNT; m++) {
        if (!is_active(c, m)) continue;
        if (c->chain == TP_CHAIN_RELOAD_RACE
            && (m == TP_MODULE_RELOAD || m == TP_MODULE_CANCELRELOAD || m == TP_MODULE_FIRESELECT)) {
            continue;
        }
        if (c->chain == TP_CHAIN_TIMING
            && (m == TP_MODULE_SYNCSPAM || m == TP_MODULE_BOLT)) {
            continue;
        }
        int interval = MODULE_INTERVAL[m];
        if (interval <= 0) continue;
        if (nowMs - c->last_send[m] < interval) continue;
        c->last_send[m] = nowMs;
        fire_module(c, m, t);
    }

    if (t->hasGun) {
        if (c->last_ammo >= 0 && t->gunAmmo >= 0 && t->gunAmmo < c->last_ammo) {
            c->server_confirmed += c->last_ammo - t->gunAmmo;
        }
        c->last_ammo = t->gunAmmo;
    } else {
        c->last_ammo = -1;
    }
}

TP_API void tp_set_module(AuditCore* c, int id, int on)
{
    if (!c || id < 0 || id >= TP_MODULE_COUNT) return;
    if (on) {
        for (int m = 0; m < TP_MODULE_COUNT; m++) {
            if (m != id && module_conflicts(id, m)) {
                c->active &= ~(1u << m);
            }
        }
        c->active |= (1u << id);
        c->chain = -1;
    } else {
        c->active &= ~(1u << id);
    }
}

TP_API void tp_set_chain(AuditCore* c, int id)
{
    if (!c) return;
    c->active = 0;
    if (id >= 0 && id < TP_CHAIN_COUNT) {
        c->active = CHAIN_MODULES[id];
        c->chain = id;
    } else {
        c->chain = -1;
    }
}

TP_API void tp_set_hud(AuditCore* c, int on)
{
    if (c) c->hud = on;
}

TP_API int tp_build_packet(AuditCore* c, int moduleId, const uint8_t* ctx, int ctxLen,
                           uint8_t* out, int outCap)
{
    (void)c;
    (void)moduleId;
    (void)ctx;
    (void)ctxLen;
    (void)out;
    (void)outCap;
    return 0;
}

TP_API void tp_on_snapshot(AuditCore* c, const uint8_t* raw, int len)
{
    (void)c;
    (void)raw;
    (void)len;
}

TP_API const char* tp_status(AuditCore* c)
{
    if (!c) return "null";
    snprintf(c->status, sizeof(c->status),
             "modules=%d sent=%lld rate=%.1f/s offset=%+lld confirmed=%lld ammo=%lld dead=%d",
             active_count(c), (long long)c->sent_count, c->rate,
             (long long)c->last_offset, (long long)c->server_confirmed,
             (long long)c->last_ammo, c->last_ctx.isDead);
    return c->status;
}

TP_API void tp_set_callbacks(AuditCore* c, const TpCallbacks* cb)
{
    if (c && cb) c->cb = *cb;
}

TP_API int tp_local_tick(AuditCore* c, const uint8_t* ctx, int ctxLen)
{
    if (!c || !ctx || ctxLen < (int)sizeof(TpTickCtx)) return 0;

    memcpy(&c->last_ctx, ctx, sizeof(TpTickCtx));
    const TpTickCtx* t = &c->last_ctx;

    int active = is_active(c, TP_MODULE_SPEED)
              || is_active(c, TP_MODULE_RUNSHOOT)
              || (is_active(c, TP_MODULE_DEADSHOT) && t->isDead);
    if (!active) return 0;
    if (is_active(c, TP_MODULE_SPEED) && !t->hasGun) return 0;
    if (t->baseTimestamp == -1) return 0;

    int64_t offset = c->alt ? 280 : -280;
    c->alt = !c->alt;
    int64_t ts = t->nowMs - t->baseTimestamp + offset;
    do_send(c, TP_SEND_SHOOT_TS, &ts, 8);

    c->sent_count++;
    c->last_offset = offset;
    if (t->nowMs - c->rate_window_start >= 1000) {
        c->rate = (double)(c->sent_count - c->rate_base);
        c->rate_base = c->sent_count;
        c->rate_window_start = t->nowMs;
    }
    return 1;
}

TP_API int tp_force_aim(AuditCore* c, int isAim)
{
    if (!c) return isAim;
    return isAim || is_active(c, TP_MODULE_AIM);
}

TP_API int tp_quick_draw(AuditCore* c)
{
    if (!c) return 0;
    return is_active(c, TP_MODULE_QUICKDRAW);
}

TP_API int tp_no_recoil(AuditCore* c)
{
    if (!c) return 0;
    return is_active(c, TP_MODULE_NORCOC);
}

TP_API uint32_t tp_get_active(AuditCore* c)
{
    return c ? c->active : 0;
}

TP_API int tp_get_chain(AuditCore* c)
{
    return c ? c->chain : -1;
}
