#include "payload/core.h"

#include <stdio.h>
#include <string.h>

static int fails = 0;
#define CHECK(c) do { if (!(c)) { printf("FAIL line %d: %s\n", __LINE__, #c); fails++; } } while (0)

#define MAX_EV 64
static int g_types[MAX_EV];
static int g_ntypes;
static int g_shoot;
static int g_aim;

static void on_send(int type, const uint8_t* data, int len)
{
    (void)data;
    if (g_ntypes < MAX_EV) g_types[g_ntypes] = type;
    g_ntypes++;
}

static void on_shoot(void) { g_shoot++; }
static void on_aim(int on) { g_aim = on; }
static void on_draw(int64_t* out) { if (out) *out = 0; }
static void on_recoil(void) {}

static void reset_events(void)
{
    g_ntypes = 0;
    g_shoot = 0;
    g_aim = 0;
}

static int has_type(int type)
{
    for (int i = 0; i < g_ntypes; i++) {
        if (g_types[i] == type) return 1;
    }
    return 0;
}

static void ctx_init(TpTickCtx* t)
{
    memset(t, 0, sizeof(*t));
    t->nowMs = 1000000;
    t->baseTimestamp = 900000;
    t->hasGun = 1;
    t->gunAmmo = 10;
    t->lastAmmo = 10;
    t->x = 1.0; t->y = 2.0; t->z = 3.0;
    t->yaw = 0.0f; t->pitch = 0.0f; t->health = 20.0f;
}

int main(void)
{
    setvbuf(stdout, NULL, _IONBF, 0);

    AuditCore* c = tp_create(0);
    TpCallbacks cb = { on_send, on_shoot, on_aim, on_draw, on_recoil };
    tp_set_callbacks(c, &cb);

    TpTickCtx t;
    ctx_init(&t);

    CHECK(tp_force_aim(c, 0) == 0);
    tp_set_module(c, TP_MODULE_AIM, 1);
    CHECK(tp_force_aim(c, 0) == 1);
    CHECK(tp_quick_draw(c) == 0);
    tp_set_module(c, TP_MODULE_QUICKDRAW, 1);
    CHECK(tp_quick_draw(c) == 1);
    CHECK(tp_no_recoil(c) == 0);
    tp_set_module(c, TP_MODULE_NORCOC, 1);
    CHECK(tp_no_recoil(c) == 1);
    tp_set_module(c, TP_MODULE_AIM, 0);
    tp_set_module(c, TP_MODULE_QUICKDRAW, 0);
    tp_set_module(c, TP_MODULE_NORCOC, 0);

    tp_set_module(c, TP_MODULE_SPEED, 1);
    reset_events();
    CHECK(tp_local_tick(c, (const uint8_t*)&t, sizeof(t)) == 1);
    CHECK(g_ntypes == 1 && g_types[0] == TP_SEND_SHOOT_TS);
    CHECK(tp_local_tick(c, (const uint8_t*)&t, sizeof(t)) == 1);
    CHECK(g_ntypes == 2 && g_types[1] == TP_SEND_SHOOT_TS);
    CHECK(strcmp(tp_status(c), "") != 0);

    t.baseTimestamp = -1;
    CHECK(tp_local_tick(c, (const uint8_t*)&t, sizeof(t)) == 0);
    t.baseTimestamp = 900000;

    reset_events();
    tp_tick(c, t.nowMs, (const uint8_t*)&t, sizeof(t));
    CHECK(g_shoot == 1);

    tp_set_module(c, TP_MODULE_SPEED, 0);
    tp_set_module(c, TP_MODULE_RELOAD, 1);
    tp_set_module(c, TP_MODULE_BOLT, 1);
    CHECK(tp_force_aim(c, 0) == 0);
    tp_set_module(c, TP_MODULE_RELOAD, 0);
    tp_set_module(c, TP_MODULE_BOLT, 0);

    tp_set_chain(c, TP_CHAIN_RELOAD_RACE);
    t.nowMs = 2000000;
    reset_events();
    tp_tick(c, t.nowMs, (const uint8_t*)&t, sizeof(t));
    CHECK(has_type(TP_SEND_RELOAD));
    CHECK(has_type(TP_SEND_FIRE_SELECT));
    t.nowMs = 2000180;
    reset_events();
    tp_tick(c, t.nowMs, (const uint8_t*)&t, sizeof(t));
    CHECK(has_type(TP_SEND_CANCEL_RELOAD));

    tp_set_chain(c, TP_CHAIN_TIMING);
    t.nowMs = 3000000;
    reset_events();
    tp_tick(c, t.nowMs, (const uint8_t*)&t, sizeof(t));
    CHECK(has_type(TP_SEND_SYNC));
    CHECK(has_type(TP_SEND_BOLT));

    tp_destroy(c);

    if (fails == 0) {
        printf("CORE PASS\n");
        return 0;
    }
    printf("%d FAIL\n", fails);
    return 1;
}
