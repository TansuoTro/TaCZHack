package com.tacz.guns.api.entity;

public enum ShootResult {
    SUCCESS,
    NOT_DRAW,
    NOT_GUN,
    ID_NOT_EXIST,
    UNKNOWN_FAIL,
    COOL_DOWN,
    NETWORK_FAIL,
    IS_RELOADING,
    IS_DRAWING,
    IS_BOLTING,
    IS_SPRINTING,
    IS_MELEE,
    NO_AMMO,
    NEED_BOLT,
    OVERHEATED,
    FORGE_EVENT_CANCEL
}
